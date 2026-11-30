package zip.iptables.pandar.android.domain.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArtifactMetadataParserTest {
    @Test
    fun `returns null for unsupported and malformed artifacts`() {
        assertNull(
            ArtifactMetadataParser.parse(
                "plain.gcode",
                "application/octet-stream",
                "G1 X1".toByteArray(),
            ),
        )
        assertNull(
            ArtifactMetadataParser.parse(
                "plate.3mf",
                "model/3mf",
                "not a zip".toByteArray(),
            ),
        )
    }

    @Test
    fun `extracts slice_info plates objects and filaments`() {
        val bytes = zipFixture(
            "Metadata/slice_info.config" to """
                <config>
                  <plate>
                    <metadata key="index" value="2"/>
                    <metadata key="prediction" value="3600"/>
                    <metadata key="weight" value="18.5"/>
                    <object name="body"/>
                    <object name="lid"/>
                    <filament id="1" tray_info_idx="GFA00" type="PLA" color="#ffffff" used_g="18.5" used_m="6.2"/>
                  </plate>
                </config>
            """.trimIndent(),
        )

        val metadata = ArtifactMetadataParser.parse("../Project File.gcode.3mf", "model/3mf", bytes)!!

        assertEquals("Project File", metadata.displayName)
        assertEquals(2, metadata.defaultPlateId)
        assertEquals(1, metadata.plateCount)
        assertEquals(2, metadata.plates[0].plateId)
        assertEquals(3600, metadata.plates[0].estimatedTimeSeconds)
        assertEquals(18.5, metadata.plates[0].filamentWeightGrams!!, 0.001)
        assertEquals(2, metadata.plates[0].objectCount)
        assertEquals(listOf("body", "lid"), metadata.plates[0].objects)
        assertEquals("1", metadata.plates[0].filaments[0].filamentId)
        assertEquals("GFA00", metadata.plates[0].filaments[0].trayInfoIdx)
        assertNull(metadata.plates[0].filaments[0].nozzleId)
        assertEquals("PLA", metadata.plates[0].filaments[0].filamentType)
        assertEquals("#ffffff", metadata.plates[0].filaments[0].color)
        assertEquals(18.5, metadata.plates[0].filaments[0].usedGrams!!, 0.001)
    }

    @Test
    fun `maps filament_maps to cloud nozzle ids per plate`() {
        val bytes = zipFixture(
            "Metadata/slice_info.config" to """
                <config>
                  <plate>
                    <metadata key="index" value="1"/>
                    <metadata key="filament_maps" value="1 2 invalid"/>
                    <filament id="1" type="PLA" color="#000000"/>
                    <filament id="2" type="PETG" color="#ffffff"/>
                    <filament id="3" type="ABS" color="#ff0000"/>
                  </plate>
                  <plate>
                    <metadata key="index" value="2"/>
                    <filament id="1" type="PLA" color="#000000"/>
                  </plate>
                </config>
            """.trimIndent(),
        )

        val metadata = ArtifactMetadataParser.parse("dual.gcode.3mf", "model/3mf", bytes)!!

        assertEquals(listOf(1, 0, null), metadata.plates[0].filaments.map { it.nozzleId })
        assertEquals(listOf<Int?>(null), metadata.plates[1].filaments.map { it.nozzleId })
    }

    @Test
    fun `prefers gcode source for default plate and applies model settings name`() {
        val bytes = zipFixture(
            "Metadata/plate_9.png" to "",
            "Metadata/plate_7.json" to """{"bbox_objects":[{"name":"json"}]}""",
            "Metadata/slice_info.config" to """<config><plate><metadata key="index" value="5"/></plate></config>""",
            "Metadata/plate_3.gcode" to "G1 X1",
            "Metadata/model_settings.config" to """
                <config>
                  <metadata key="plater_id" value="3"/>
                  <metadata key="plater_name" value="Engineering Plate"/>
                </config>
            """.trimIndent(),
        )

        val metadata = ArtifactMetadataParser.parse("part.3mf", "model/3mf", bytes)!!

        assertEquals(3, metadata.defaultPlateId)
        assertEquals(listOf(3, 5, 7, 9), metadata.plates.map { it.plateId })
        assertEquals("Engineering Plate", metadata.plates[0].name)
        assertEquals(listOf("json"), metadata.plates[2].objects)
    }

    @Test
    fun `ignores traversal entries and warns on oversized metadata file`() {
        val huge = "x".repeat(1024 * 1024 + 1)
        val bytes = zipFixture(
            "Metadata/../plate_1.gcode" to "",
            "Metadata/custom.xml" to "<x/>",
            "Metadata/plate_2.png" to "",
            "Metadata/plate_2.json" to huge,
        )

        val metadata = ArtifactMetadataParser.parse("part.3mf", "model/3mf", bytes)!!

        assertEquals(2, metadata.defaultPlateId)
        assertEquals(listOf("metadata_file_too_large"), metadata.warnings)
    }

    private fun zipFixture(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
