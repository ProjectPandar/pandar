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
