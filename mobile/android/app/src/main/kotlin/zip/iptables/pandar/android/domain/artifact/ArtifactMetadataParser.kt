package zip.iptables.pandar.android.domain.artifact

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import zip.iptables.pandar.android.domain.model.ArtifactFilament
import zip.iptables.pandar.android.domain.model.ArtifactMetadata
import zip.iptables.pandar.android.domain.model.ArtifactPlate
import java.io.StringReader
import java.util.TreeMap
import java.util.TreeSet
import javax.xml.parsers.SAXParserFactory

object ArtifactMetadataParser {
    private const val MAX_ZIP_ENTRIES = 512
    private const val MAX_METADATA_FILE_BYTES = 1024 * 1024
    private const val MAX_TOTAL_METADATA_BYTES = 4 * 1024 * 1024
    private const val MAX_PLATES = 64
    private const val MAX_OBJECTS_PER_PLATE = 32
    private const val MAX_FILAMENTS_PER_PLATE = 32

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class PlateJson(
        @SerialName("bbox_objects")
        val bboxObjects: List<PlateJsonObject>? = null,
    )

    @Serializable
    private data class PlateJsonObject(
        val name: String? = null,
    )

    private enum class PlateSource(val rank: Int) {
        GCODE(0),
        SLICE_INFO(1),
        JSON(2),
        THUMBNAIL(3),
    }

    private class PlateDraft(
        val plateId: Int,
        var source: PlateSource,
    ) {
        var name: String = "Plate $plateId"
        var objectCount: Int = 0
        val objects: MutableList<String> = mutableListOf()
        var estimatedTimeSeconds: Int? = null
        var filamentWeightGrams: Double? = null
        val filaments: MutableList<ArtifactFilament> = mutableListOf()
    }

    private class Draft {
        val plates: TreeMap<Int, PlateDraft> = TreeMap()
        val warnings: TreeSet<String> = TreeSet()

        fun ensurePlate(plateId: Int, source: PlateSource): PlateDraft? {
            if (plateId <= 0) return null
            val existing = plates[plateId]
            if (existing != null) {
                if (source.rank < existing.source.rank) {
                    existing.source = source
                }
                return existing
            }
            if (plates.size >= MAX_PLATES) {
                warnings.add("plate_limit_reached")
                return null
            }
            return PlateDraft(plateId, source).also { plates[plateId] = it }
        }
    }

    fun isCandidate(filename: String, contentType: String): Boolean {
        val lower = filename.lowercase()
        return lower.endsWith(".3mf") ||
            lower.endsWith(".gcode.3mf") ||
            contentType.equals("model/3mf", ignoreCase = true)
    }

    fun parse(filename: String, contentType: String, bytes: ByteArray): ArtifactMetadata? {
        if (!isCandidate(filename, contentType)) {
            return null
        }
        val archive = ZipDirectoryReader.open(bytes, MAX_ZIP_ENTRIES) ?: return null
        val draft = Draft()
        if (archive.truncated) {
            draft.warnings.add("zip_entry_limit_reached")
        }

        var totalRead = 0
        for (entry in archive.entries) {
            if (!isAllowedMetadataName(entry.name)) continue

            val gcodePlateId = plateIdFromName(entry.name, ".gcode")
            if (gcodePlateId != null) {
                draft.ensurePlate(gcodePlateId, PlateSource.GCODE)
                continue
            }
            val pngPlateId = plateIdFromName(entry.name, ".png")
            if (pngPlateId != null) {
                draft.ensurePlate(pngPlateId, PlateSource.THUMBNAIL)
                continue
            }

            if (entry.uncompressedSize > MAX_METADATA_FILE_BYTES) {
                draft.warnings.add("metadata_file_too_large")
                continue
            }
            if (totalRead + entry.uncompressedSize > MAX_TOTAL_METADATA_BYTES) {
                draft.warnings.add("metadata_total_limit_reached")
                continue
            }

            val budget = minOf(MAX_METADATA_FILE_BYTES, MAX_TOTAL_METADATA_BYTES - totalRead)
            val contents = archive.readEntryText(entry, budget) ?: continue
            totalRead += contents.toByteArray(Charsets.UTF_8).size

            when (entry.name) {
                "Metadata/slice_info.config" -> parseSliceInfo(contents, draft)
                "Metadata/model_settings.config" -> parseModelSettings(contents, draft)
                else -> plateIdFromName(entry.name, ".json")?.let { plateId ->
                    parsePlateJson(plateId, contents, draft)
                }
            }
        }

        if (draft.plates.isEmpty()) {
            return null
        }

        val defaultPlateId = draft.plates.values
            .minWithOrNull(compareBy<PlateDraft>({ it.source.rank }, { it.plateId }))
            ?.plateId
        val plates = draft.plates.values.map { plate ->
            ArtifactPlate(
                plateId = plate.plateId,
                name = plate.name.ifEmpty { "Plate ${plate.plateId}" },
                estimatedTimeSeconds = plate.estimatedTimeSeconds,
                filamentWeightGrams = plate.filamentWeightGrams,
                objectCount = plate.objectCount,
                objects = plate.objects.take(MAX_OBJECTS_PER_PLATE),
                filaments = plate.filaments.take(MAX_FILAMENTS_PER_PLATE),
            )
        }
        return ArtifactMetadata(
            displayName = displayNameFromFilename(filename),
            defaultPlateId = defaultPlateId,
            plateCount = plates.size,
            plates = plates,
            warnings = draft.warnings.toList(),
        )
    }

    internal fun displayNameFromFilename(filename: String): String {
        val basename = filename.substringAfterLast('/').substringAfterLast('\\').trim()
        val lower = basename.lowercase()
        for (suffix in listOf(".gcode.3mf", ".3mf", ".gcode")) {
            if (lower.endsWith(suffix)) {
                val stem = basename.dropLast(suffix.length).trim()
                if (stem.isNotEmpty()) return stem
            }
        }
        return basename.ifEmpty { "artifact" }
    }

    private fun isAllowedMetadataName(name: String): Boolean {
        if (!name.startsWith("Metadata/") || name.contains("..") || name.startsWith("/")) {
            return false
        }
        return name == "Metadata/slice_info.config" ||
            name == "Metadata/model_settings.config" ||
            plateIdFromName(name, ".json") != null ||
            plateIdFromName(name, ".png") != null ||
            plateIdFromName(name, ".gcode") != null
    }

    private fun plateIdFromName(name: String, suffix: String): Int? {
        if (!name.startsWith("Metadata/plate_") || !name.endsWith(suffix)) return null
        val value = name.removePrefix("Metadata/plate_").removeSuffix(suffix)
        return parsePositiveInt(value)
    }

    private fun parseSliceInfo(contents: String, draft: Draft) {
        val sliceObjects = HashSet<Int>()
        parseXml(contents, object : SafeXmlHandler() {
            private var insidePlate = false
            private var currentPlate: Int? = null
            private var filamentNozzleIds: List<Int?> = emptyList()

            override fun startElement(uri: String?, localName: String?, qName: String?, attrs: Attributes?) {
                val tag = qName.orEmpty().ifEmpty { localName.orEmpty() }
                if (tag == "plate") {
                    currentPlate = null
                    filamentNozzleIds = emptyList()
                    insidePlate = true
                    return
                }
                if (!insidePlate || attrs == null) return
                when (tag) {
                    "metadata" -> {
                        val key = attrs.getValue("key")
                        val value = attrs.getValue("value") ?: return
                        when (key) {
                            "index" -> {
                                currentPlate = parsePositiveInt(value)
                                currentPlate?.let { draft.ensurePlate(it, PlateSource.SLICE_INFO) }
                            }
                            "prediction" -> {
                                val plateId = currentPlate ?: return
                                val plate = draft.ensurePlate(plateId, PlateSource.SLICE_INFO) ?: return
                                if (plate.estimatedTimeSeconds == null) {
                                    plate.estimatedTimeSeconds = parsePositiveInt(value)
                                }
                            }
                            "weight" -> {
                                val plateId = currentPlate ?: return
                                val plate = draft.ensurePlate(plateId, PlateSource.SLICE_INFO) ?: return
                                if (plate.filamentWeightGrams == null) {
                                    plate.filamentWeightGrams = parseFiniteDouble(value)
                                }
                            }
                            "filament_maps" -> filamentNozzleIds = parseFilamentMaps(value)
                        }
                    }
                    "object" -> {
                        val plateId = currentPlate ?: return
                        val name = attrs.getValue("name")?.takeIf { it.isNotBlank() } ?: return
                        val plate = draft.ensurePlate(plateId, PlateSource.SLICE_INFO) ?: return
                        if (sliceObjects.add(plateId)) {
                            plate.objectCount = 0
                            plate.objects.clear()
                        }
                        pushObject(plate, name)
                    }
                    "filament" -> {
                        val plateId = currentPlate ?: return
                        val plate = draft.ensurePlate(plateId, PlateSource.SLICE_INFO) ?: return
                        if (plate.filaments.size >= MAX_FILAMENTS_PER_PLATE) {
                            draft.warnings.add("filament_limit_reached")
                            return
                        }
                        val filamentId = attrs.getValue("id")
                        val parsedId = filamentId?.let(::parsePositiveInt)
                        val nozzleId = parsedId?.let { filamentNozzleIds.getOrNull(it - 1) }
                        plate.filaments.add(
                            ArtifactFilament(
                                filamentId = filamentId,
                                trayInfoIdx = attrs.getValue("tray_info_idx"),
                                nozzleId = nozzleId,
                                filamentType = attrs.getValue("type"),
                                color = attrs.getValue("color"),
                                usedGrams = attrs.getValue("used_g")?.let(::parseFiniteDouble),
                            ),
                        )
                    }
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                if (qName.orEmpty().ifEmpty { localName.orEmpty() } == "plate") {
                    currentPlate = null
                    insidePlate = false
                }
            }
        })
    }

    private fun parseModelSettings(contents: String, draft: Draft) {
        parseXml(contents, object : SafeXmlHandler() {
            private var pendingPlateId: Int? = null

            override fun startElement(uri: String?, localName: String?, qName: String?, attrs: Attributes?) {
                if (qName.orEmpty().ifEmpty { localName.orEmpty() } != "metadata" || attrs == null) return
                val key = attrs.getValue("key")
                val value = attrs.getValue("value") ?: return
                when (key) {
                    "plater_id" -> pendingPlateId = parsePositiveInt(value)
                    "plater_name" -> {
                        val plateId = pendingPlateId ?: return
                        if (value.isNotBlank()) {
                            draft.ensurePlate(plateId, PlateSource.SLICE_INFO)?.name = value
                        }
                    }
                }
            }
        })
    }

    private fun parsePlateJson(plateId: Int, contents: String, draft: Draft) {
        val decoded = runCatching { json.decodeFromString<PlateJson>(contents) }.getOrNull() ?: return
        val objects = decoded.bboxObjects ?: return
        val plate = draft.ensurePlate(plateId, PlateSource.JSON) ?: return
        if (plate.objectCount > 0) return
        for (item in objects) {
            val name = item.name?.takeIf { it.isNotBlank() } ?: continue
            pushObject(plate, name)
        }
    }

    private fun parseXml(contents: String, handler: SafeXmlHandler) {
        runCatching {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = false
            factory.isValidating = false
            runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            factory.newSAXParser().parse(InputSource(StringReader(contents)), handler)
        }
    }

    private open class SafeXmlHandler : DefaultHandler() {
        override fun resolveEntity(publicId: String?, systemId: String?): InputSource {
            return InputSource(StringReader(""))
        }
    }

    private fun pushObject(plate: PlateDraft, name: String) {
        plate.objectCount += 1
        if (plate.objects.size < MAX_OBJECTS_PER_PLATE) {
            plate.objects.add(name)
        }
    }

    private fun parsePositiveInt(value: String): Int? = value.toIntOrNull()?.takeIf { it > 0 }

    private fun parseFiniteDouble(value: String): Double? = value.toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun parseFilamentMaps(value: String): List<Int?> {
        return value.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .map { token ->
                when (token) {
                    "1" -> 1
                    "2" -> 0
                    else -> null
                }
            }
    }
}
