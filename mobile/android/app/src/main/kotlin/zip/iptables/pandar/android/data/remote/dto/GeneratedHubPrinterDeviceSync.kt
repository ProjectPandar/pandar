// Generated from contracts/hub-client.openapi.json. Do not edit.
package zip.iptables.pandar.android.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BambuExtruderInfoDto(
    val id: Long? = null,
    val hnow: Long? = null,
    val snow: Long? = null,
    val stat: Long? = null,
    val info: Long? = null
)

@Serializable
data class BambuExtruderDto(
    val state: Long? = null,
    val info: List<BambuExtruderInfoDto>? = null
)

@Serializable
data class BambuFilamentSwitchDto(
    @SerialName("in")
    val input: List<Long>? = null,
    val out: List<Long>? = null,
    val stat: Long? = null,
    val info: Long? = null
)
