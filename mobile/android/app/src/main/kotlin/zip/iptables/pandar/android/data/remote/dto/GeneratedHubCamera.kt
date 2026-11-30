// Generated from contracts/hub-client.openapi.json. Do not edit.
package zip.iptables.pandar.android.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PrinterCameraDto(
    val id: String,
    val name: String,
    @SerialName("aspect_ratio")
    val aspectRatio: String? = null,
    @SerialName("touch_supported")
    val touchSupported: Boolean
)

@Serializable
enum class CameraTouchActionDto(val wireValue: String) {
    @SerialName("down")
    DOWN("down"),
    @SerialName("move")
    MOVE("move"),
    @SerialName("up")
    UP("up")
}

@Serializable
data class CameraTouchRequestDto(
    val action: CameraTouchActionDto,
    val x: Double,
    val y: Double
)
