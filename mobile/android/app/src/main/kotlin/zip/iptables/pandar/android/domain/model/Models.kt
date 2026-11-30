package zip.iptables.pandar.android.domain.model

data class Printer(
    val id: String,
    val tenantId: String,
    val agentId: String,
    val serialNumber: String,
    val family: PrinterFamily,
    val name: String,
    val model: String?,
    val status: String,
    val lastSeenAt: String,
    val createdAt: String,
    val nozzleTemperatures: List<PrinterNozzleTemp>,
    val activeNozzle: String?,
    val bedTemperatureCelsius: String?,
    val bedTargetTemperatureCelsius: String?,
    val chamberTemperatureCelsius: String?,
    val chamberTargetTemperatureCelsius: String? = null,
    val chamberLightOn: Boolean?,
    val coolingSystem: CoolingSystem? = null,
    val cameras: List<PrinterCamera> = emptyList(),
    val compatibility: PrinterCompatibility? = null,
    val print: PrinterPrint? = null,
    val materials: Materials?,
)

data class PrinterCamera(
    val id: String,
    val name: String,
    val aspectRatio: String? = null,
    val touchSupported: Boolean = false,
)

enum class CameraTouchAction(val wireValue: String) {
    Down("down"),
    Move("move"),
    Up("up"),
}

enum class CameraTouchResult {
    Sent,
    Forbidden,
    Failed,
}

enum class PrinterFamily(val label: String, val linkType: String) {
    BambuLab("Bambu Lab", "bambu_lab"),
    Moonraker("Klipper / Moonraker", "moonraker"),
}

data class PrinterNozzleTemp(
    val label: String?,
    val currentCelsius: String?,
    val targetCelsius: String?,
    val diameterMm: String? = null,
    val nozzleType: String? = null,
)

data class CoolingSystem(
    val mode: String?,
    val fans: List<CoolingFan>,
)

data class CoolingFan(
    val kind: String,
    val speedPercent: Int,
) {
    val fanIndex: Int?
        get() = when (kind) {
            "part_cooling" -> 1
            "auxiliary" -> 2
            "chamber" -> 3
            else -> null
        }

    val controllable: Boolean
        get() = fanIndex != null
}

data class PrinterCompatibility(
    val normalizedModel: String?,
    val externalStorage: String,
    val ftpsTls12Cap: Boolean,
    val chamberFan: String,
    val nozzleLayout: String,
    val chamberTemperature: String,
    val dualNozzle: String,
    val liveControls: String,
    val timelapseSupported: Boolean,
    val bedLevelingModes: List<Int>,
    val bedLevelingDefault: Int?,
)

data class HmsItem(
    val attr: Int,
    val code: Int,
) {
    val formattedCode: String
        get() = "%08X_%08X".format(attr, code)
}

data class PrinterPrint(
    val gcodeState: String?,
    val subtaskName: String?,
    val gcodeFile: String?,
    val progressPercent: Int?,
    val speedLevel: Int?,
    val remainingTimeMinutes: Int?,
    val currentLayer: Int?,
    val totalLayers: Int?,
    val printError: Int?,
    val hms: List<HmsItem> = emptyList(),
) {
    val activeFileName: String?
        get() = subtaskName?.takeIf { it.isNotBlank() } ?: gcodeFile?.takeIf { it.isNotBlank() }
}

data class Materials(
    val amsUnits: List<AmsUnit>,
    val externalSpools: List<ExternalSpool>,
    val activeTray: ActiveTray?,
    val observedAt: String,
)

data class AmsUnit(
    val unitId: String?,
    val unitKind: String?,
    val humidity: String?,
    val temperatureCelsius: String? = null,
    val toolhead: String? = null,
    val trays: List<AmsTray>,
)

data class AmsTray(
    val trayId: String?,
    val type: String?,
    val color: String?,
    val name: String?,
    val remainingEstimate: String?,
    val kValue: String?,
    val globalTrayId: Int?,
    val exists: Boolean?,
)

data class ExternalSpool(
    val externalId: String?,
    val trayId: String?,
    val type: String?,
    val color: String?,
    val name: String?,
    val remainingEstimate: String?,
    val kValue: String?,
    val globalTrayId: Int?,
    val exists: Boolean?,
)

data class ActiveTray(
    val kind: String?,
    val amsId: String?,
    val trayId: String?,
    val globalTrayId: Int?,
    val externalId: String?,
)

data class Agent(
    val id: String,
    val tenantId: String,
    val name: String,
    val status: String,
    val createdAt: String,
)

data class Command(
    val id: String,
    val tenantId: String,
    val agentId: String,
    val printerId: String?,
    val kind: String,
    val status: String,
    val payloadJson: String,
    val error: String?,
    val resultJson: String?,
    val createdAt: String,
    val updatedAt: String,
)

data class Job(
    val id: String,
    val printerId: String,
    val agentId: String,
    val artifactId: String,
    val commandId: String,
    val status: String,
    val error: String?,
    val createdAt: String,
    val updatedAt: String,
    val print: JobPrint,
    val artifact: JobArtifact,
    val commandStatus: String = status,
    val materialSummary: List<String> = emptyList(),
)

data class JobPrint(
    val status: String,
    val progressPercent: Int?,
    val remainingTimeMinutes: Int?,
    val currentLayer: Int?,
    val totalLayers: Int?,
    val activeFile: String?,
    val error: String?,
    val startedAt: String?,
    val finishedAt: String?,
    val updatedAt: String?,
)

data class ArtifactFilament(
    val filamentId: String?,
    val trayInfoIdx: String?,
    val nozzleId: Int?,
    val filamentType: String?,
    val color: String?,
    val usedGrams: Double?,
)

data class ArtifactPlate(
    val plateId: Int,
    val name: String,
    val estimatedTimeSeconds: Int?,
    val filamentWeightGrams: Double?,
    val objectCount: Int,
    val objects: List<String>,
    val filaments: List<ArtifactFilament>,
)

data class ArtifactMetadata(
    val displayName: String,
    val defaultPlateId: Int?,
    val plateCount: Int,
    val plates: List<ArtifactPlate>,
    val warnings: List<String>,
)

data class JobArtifact(
    val id: String,
    val filename: String,
    val contentType: String,
    val sizeBytes: Long,
    val createdAt: String,
    val metadata: ArtifactMetadata? = null,
)
