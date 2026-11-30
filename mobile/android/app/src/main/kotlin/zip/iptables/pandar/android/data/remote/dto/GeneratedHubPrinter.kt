// Generated from contracts/hub-client.openapi.json. Do not edit.
package zip.iptables.pandar.android.data.remote.dto

import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
enum class CapabilityDto(val wireValue: String) {
    @SerialName("supported")
    SUPPORTED("supported"),
    @SerialName("unsupported")
    UNSUPPORTED("unsupported"),
    @SerialName("unknown")
    UNKNOWN("unknown")
}

@Serializable
enum class NozzleLayoutDto(val wireValue: String) {
    @SerialName("single")
    SINGLE("single"),
    @SerialName("main_auxiliary")
    MAIN_AUXILIARY("main_auxiliary"),
    @SerialName("left_right")
    LEFT_RIGHT("left_right"),
    @SerialName("unknown")
    UNKNOWN("unknown")
}

@Serializable
enum class CoolingModeDto(val wireValue: String) {
    @SerialName("cooling")
    COOLING("cooling"),
    @SerialName("heating")
    HEATING("heating"),
    @SerialName("exhaust")
    EXHAUST("exhaust"),
    @SerialName("full_cooling")
    FULL_COOLING("full_cooling")
}

@Serializable
enum class CoolingFanKindDto(val wireValue: String) {
    @SerialName("hotend")
    HOTEND("hotend"),
    @SerialName("part_cooling")
    PART_COOLING("part_cooling"),
    @SerialName("auxiliary")
    AUXILIARY("auxiliary"),
    @SerialName("chamber")
    CHAMBER("chamber"),
    @SerialName("hotend_second")
    HOTEND_SECOND("hotend_second"),
    @SerialName("controller")
    CONTROLLER("controller"),
    @SerialName("inner_loop")
    INNER_LOOP("inner_loop"),
    @SerialName("auxiliary_second")
    AUXILIARY_SECOND("auxiliary_second")
}

@Serializable
data class PrinterNozzleTempDto(
    val label: String? = null,
    @SerialName("current_celsius")
    val currentCelsius: String? = null,
    @SerialName("target_celsius")
    val targetCelsius: String? = null,
    @SerialName("diameter_mm")
    val diameterMm: String? = null,
    @SerialName("nozzle_type")
    val nozzleType: String? = null,
    val hnow: Long? = null,
    val snow: Long? = null
)

@Serializable
data class CalibrationOptionDto(
    val modes: List<Int>,
    @SerialName("default_mode")
    val defaultMode: Int
)

@Serializable
data class CompatibilityFeaturesDto(
    @SerialName("chamber_temperature")
    val chamberTemperature: CapabilityDto,
    val drying: CapabilityDto,
    @SerialName("dual_nozzle")
    val dualNozzle: CapabilityDto,
    @SerialName("flow_calibration")
    val flowCalibration: CapabilityDto,
    @SerialName("vibration_calibration")
    val vibrationCalibration: CapabilityDto,
    @SerialName("nozzle_offset_calibration")
    val nozzleOffsetCalibration: CapabilityDto,
    @SerialName("live_controls")
    val liveControls: CapabilityDto
)

@Serializable
data class PrintOptionCapabilitiesDto(
    val timelapse: Boolean,
    @SerialName("bed_leveling")
    @Required
    val bedLeveling: CalibrationOptionDto?,
    @SerialName("flow_calibration")
    @Required
    val flowCalibration: CalibrationOptionDto?,
    @SerialName("nozzle_offset_calibration")
    @Required
    val nozzleOffsetCalibration: CalibrationOptionDto?
)

@Serializable
data class PrinterCompatibilityDto(
    @SerialName("normalized_model")
    @Required
    val normalizedModel: String?,
    @SerialName("external_storage")
    val externalStorage: CapabilityDto,
    @SerialName("ftps_tls_1_2_cap")
    val ftpsTls_1_2Cap: Boolean,
    val features: CompatibilityFeaturesDto,
    @SerialName("print_options")
    val printOptions: PrintOptionCapabilitiesDto,
    @SerialName("chamber_fan")
    val chamberFan: CapabilityDto,
    @SerialName("nozzle_layout")
    val nozzleLayout: NozzleLayoutDto
)

@Serializable
data class CoolingFanDto(
    val kind: CoolingFanKindDto,
    @SerialName("speed_percent")
    val speedPercent: Int
)

@Serializable
data class CoolingSystemDto(
    val mode: CoolingModeDto? = null,
    val fans: List<CoolingFanDto>
)

@Serializable
data class NozzleInfoDto(
    val id: Int,
    val diameter: Double,
    val type: String,
    val stat: Int? = null,
    @SerialName("fila_id")
    val filaId: String? = null,
    val wear: Double? = null,
    @SerialName("p_t")
    val pT: Int? = null,
    @SerialName("color_m")
    val colorM: String? = null,
    @SerialName("addr_id")
    val addrId: Int? = null
)

@Serializable
data class NozzleRackDto(
    val exist: Int? = null,
    val state: Int? = null,
    @SerialName("src_id")
    val srcId: Int? = null,
    @SerialName("tar_id")
    val tarId: Int? = null,
    val info: List<NozzleInfoDto>
)

@Serializable
data class NozzleHolderDto(
    val stat: Int? = null,
    val pos: Int? = null,
    val info: Int? = null
)

@Serializable
data class NozzleSystemDto(
    val nozzle: NozzleRackDto,
    val holder: NozzleHolderDto? = null
)

@Serializable
data class HmsDto(
    val attr: Int,
    val code: Int
)

@Serializable
data class PrinterPrintDto(
    @SerialName("task_generation")
    val taskGeneration: Long,
    @SerialName("error_generation")
    val errorGeneration: Long,
    val hms: List<HmsDto>,
    @SerialName("job_state")
    @Required
    val jobState: Int?,
    @SerialName("gcode_state")
    @Required
    val gcodeState: String?,
    @SerialName("task_id")
    @Required
    val taskId: String?,
    @SerialName("subtask_id")
    @Required
    val subtaskId: String?,
    @SerialName("subtask_name")
    @Required
    val subtaskName: String?,
    @SerialName("gcode_file")
    @Required
    val gcodeFile: String?,
    @SerialName("progress_percent")
    @Required
    val progressPercent: Int?,
    @SerialName("speed_level")
    @Required
    val speedLevel: Int?,
    @SerialName("remaining_time_minutes")
    @Required
    val remainingTimeMinutes: Int?,
    @SerialName("current_layer")
    @Required
    val currentLayer: Int?,
    @SerialName("total_layers")
    @Required
    val totalLayers: Int?,
    @SerialName("print_error")
    @Required
    val printError: Int?,
    @SerialName("printer_job_id")
    @Required
    val printerJobId: String?,
    @SerialName("printer_type")
    val printerType: String? = null,
    @SerialName("home_flag")
    val homeFlag: Long? = null,
    @SerialName("nozzle_diameter")
    val nozzleDiameter: JsonElement? = null,
    @SerialName("nozzle_type")
    val nozzleType: String? = null,
    val flag3: Long? = null
)

@Serializable
enum class PrinterFamilyDto(val wireValue: String) {
    @SerialName("bambu_lab")
    BAMBU_LAB("bambu_lab"),
    @SerialName("moonraker")
    MOONRAKER("moonraker")
}

@Serializable
data class PrinterDto(
    val id: String,
    @SerialName("tenant_id")
    val tenantId: String,
    @SerialName("agent_id")
    val agentId: String,
    @SerialName("serial_number")
    val serialNumber: String,
    @SerialName("printer_family")
    val printerFamily: PrinterFamilyDto,
    val name: String,
    @Required
    val model: String?,
    val compatibility: PrinterCompatibilityDto,
    val status: String,
    @SerialName("last_seen_at")
    val lastSeenAt: String,
    @SerialName("created_at")
    val createdAt: String,
    @SerialName("nozzle_temperatures")
    val nozzleTemperatures: List<PrinterNozzleTempDto>? = null,
    @SerialName("active_nozzle")
    val activeNozzle: String? = null,
    @SerialName("bed_temperature_celsius")
    val bedTemperatureCelsius: String? = null,
    @SerialName("bed_target_temperature_celsius")
    val bedTargetTemperatureCelsius: String? = null,
    @SerialName("chamber_temperature_celsius")
    val chamberTemperatureCelsius: String? = null,
    @SerialName("chamber_target_temperature_celsius")
    val chamberTargetTemperatureCelsius: String? = null,
    @SerialName("chamber_light_on")
    val chamberLightOn: Boolean? = null,
    @SerialName("cooling_system")
    val coolingSystem: CoolingSystemDto? = null,
    val cameras: List<PrinterCameraDto>? = null,
    @Required
    val materials: PrinterMaterialsDto?,
    @SerialName("bambu_fun")
    val bambuFun: String? = null,
    val extruder: BambuExtruderDto? = null,
    @SerialName("nozzle_system")
    val nozzleSystem: NozzleSystemDto? = null,
    @SerialName("state_revision")
    val stateRevision: Long? = null,
    val print: PrinterPrintDto? = null
)

@Serializable
data class PrinterListDto(
    val printers: List<PrinterDto>
)
