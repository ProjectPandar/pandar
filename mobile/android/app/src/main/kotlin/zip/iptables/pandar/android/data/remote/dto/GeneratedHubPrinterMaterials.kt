// Generated from contracts/hub-client.openapi.json. Do not edit.
package zip.iptables.pandar.android.data.remote.dto

import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class AmsTrayDto(
    @SerialName("tray_id")
    val trayId: String? = null,
    val type: String? = null,
    val color: String? = null,
    val vendor: String? = null,
    @SerialName("sub_type")
    val subType: String? = null,
    @SerialName("color_type")
    val colorType: Int? = null,
    @SerialName("multi_color")
    val multiColor: List<String>? = null,
    @SerialName("filament_id")
    val filamentId: String? = null,
    @SerialName("setting_id")
    val settingId: String? = null,
    val name: String? = null,
    @SerialName("remaining_estimate")
    val remainingEstimate: JsonElement? = null,
    @SerialName("k_value")
    val kValue: JsonElement? = null,
    val toolhead: String? = null,
    @SerialName("global_tray_id")
    val globalTrayId: Int? = null,
    val exists: Boolean? = null
)

@Serializable
data class AmsUnitDto(
    val info: String? = null,
    @SerialName("unit_id")
    val unitId: String? = null,
    @SerialName("unit_kind")
    val unitKind: String? = null,
    val humidity: JsonElement? = null,
    @SerialName("humidity_level")
    val humidityLevel: JsonElement? = null,
    @SerialName("temperature_celsius")
    val temperatureCelsius: JsonElement? = null,
    @SerialName("dry_status")
    val dryStatus: JsonElement? = null,
    @SerialName("dry_time_minutes")
    val dryTimeMinutes: JsonElement? = null,
    val toolhead: String? = null,
    val trays: List<AmsTrayDto>? = null
)

@Serializable
data class ExternalSpoolDto(
    @SerialName("external_id")
    val externalId: String? = null,
    @SerialName("tray_id")
    val trayId: String? = null,
    val type: String? = null,
    val color: String? = null,
    val vendor: String? = null,
    @SerialName("sub_type")
    val subType: String? = null,
    @SerialName("color_type")
    val colorType: Int? = null,
    @SerialName("multi_color")
    val multiColor: List<String>? = null,
    @SerialName("filament_id")
    val filamentId: String? = null,
    @SerialName("setting_id")
    val settingId: String? = null,
    val name: String? = null,
    @SerialName("remaining_estimate")
    val remainingEstimate: JsonElement? = null,
    @SerialName("k_value")
    val kValue: JsonElement? = null,
    val toolhead: String? = null,
    @SerialName("global_tray_id")
    val globalTrayId: Int? = null,
    val exists: Boolean? = null
)

@Serializable
data class ActiveTrayDto(
    val kind: String? = null,
    @SerialName("ams_id")
    val amsId: String? = null,
    @SerialName("tray_id")
    val trayId: String? = null,
    @SerialName("global_tray_id")
    val globalTrayId: Int? = null,
    @SerialName("external_id")
    val externalId: String? = null
)

@Serializable
data class PrinterMaterialsDto(
    @SerialName("filament_switch")
    val filamentSwitch: BambuFilamentSwitchDto? = null,
    @SerialName("filament_switch_installed")
    val filamentSwitchInstalled: Boolean? = null,
    val cfg: String? = null,
    val aux: String? = null,
    val stat: String? = null,
    @SerialName("ams_units")
    val amsUnits: List<AmsUnitDto>,
    @SerialName("external_spools")
    val externalSpools: List<ExternalSpoolDto>,
    @SerialName("active_tray")
    @Required
    val activeTray: ActiveTrayDto?,
    @SerialName("observed_at")
    val observedAt: String
)
