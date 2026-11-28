package zip.iptables.pandar.android.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import zip.iptables.pandar.android.data.remote.appJson
import zip.iptables.pandar.android.domain.model.DiagnosticCheck
import zip.iptables.pandar.android.domain.model.DiagnosticCompatibility
import zip.iptables.pandar.android.domain.model.DiagnosticResult
import zip.iptables.pandar.android.domain.model.DiscoveredPrinter

@Serializable
data class ExternalAuthStatusDto(
    val enabled: Boolean,
    val ready: Boolean,
)

@Serializable
data class AuthStatusResponseDto(
    @SerialName("external_auth")
    val externalAuth: ExternalAuthStatusDto,
)

@Serializable
data class WhoamiUserDto(
    val id: String,
    val email: String,
    @SerialName("display_name")
    val displayName: String,
    val role: String,
)

@Serializable
data class WhoamiResponseDto(
    @SerialName("token_id")
    val tokenId: String,
    @SerialName("token_name")
    val tokenName: String,
    @SerialName("tenant_id")
    val tenantId: String,
    @SerialName("tenant_slug")
    val tenantSlug: String,
    @SerialName("tenant_display_name")
    val tenantDisplayName: String,
    val scopes: List<String>,
    @SerialName("effective_role")
    val effectiveRole: String? = null,
    @SerialName("expires_at")
    val expiresAt: String? = null,
    val user: WhoamiUserDto? = null,
)

@Serializable
data class UpdateTenantRequestDto(
    @SerialName("display_name")
    val displayName: String,
)

@Serializable
data class TenantResponseDto(
    val id: String,
    val slug: String,
    @SerialName("display_name")
    val displayName: String,
    @SerialName("created_at")
    val createdAt: String,
)

@Serializable
data class LinkPrinterRequestDto(
    @SerialName("type")
    val printerType: String,
    val host: String,
    @SerialName("access_code")
    val accessCode: String,
    val name: String? = null,
)

@Serializable
data class UpdatePrinterRequestDto(
    val host: String,
    @SerialName("access_code")
    val accessCode: String,
    val name: String,
)

@Serializable
data class DiscoverPrintersRequestDto(
    @SerialName("timeout_seconds")
    val timeoutSeconds: Int = 5,
)

@Serializable
data class DiagnosePrinterRequestDto(
    @SerialName("serial_number")
    val serialNumber: String,
)

@Serializable
data class CreateAgentPairingRequestDto(
    val name: String,
)

@Serializable
data class AgentPairingResponseDto(
    val agent: AgentDto,
    @SerialName("agent_env")
    val agentEnv: String,
)

@Serializable
data class AgentCredentialRotateResponseDto(
    val agent: AgentDto,
    val credential: String,
)

@Serializable
data class ArtifactMetadataPreviewResponseDto(
    val metadata: ArtifactMetadataDto? = null,
)

@Serializable
data class ClearJobsOutcomeDto(
    @SerialName("deleted_count")
    val deletedCount: Int = 0,
    @SerialName("retained_active_count")
    val retainedActiveCount: Int = 0,
)

@Serializable
data class UserResponseDto(
    val id: String,
    @SerialName("tenant_id")
    val tenantId: String,
    val email: String,
    @SerialName("display_name")
    val displayName: String,
    val role: String,
    @SerialName("created_at")
    val createdAt: String,
)

@Serializable
data class UserIdentityResponseDto(
    val id: String,
    @SerialName("tenant_id")
    val tenantId: String,
    @SerialName("user_id")
    val userId: String,
    val provider: String,
    val subject: String,
    @SerialName("created_at")
    val createdAt: String,
)

@Serializable
data class UserListResponseDto(
    val users: List<UserResponseDto>,
    val identities: List<UserIdentityResponseDto> = emptyList(),
)

@Serializable
data class UpdateUserRoleRequestDto(
    val role: String,
)

@Serializable
data class JoinLinkResponseDto(
    val id: String,
    @SerialName("tenant_id")
    val tenantId: String,
    val role: String,
    @SerialName("email_constraint")
    val emailConstraint: String? = null,
    @SerialName("expires_at")
    val expiresAt: String,
    @SerialName("max_uses")
    val maxUses: Int,
    @SerialName("used_count")
    val usedCount: Int,
    @SerialName("created_by_user_id")
    val createdByUserId: String? = null,
    @SerialName("revoked_at")
    val revokedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String,
)

@Serializable
data class JoinLinkListResponseDto(
    @SerialName("join_links")
    val joinLinks: List<JoinLinkResponseDto>,
)

@Serializable
data class CreateJoinLinkRequestDto(
    val role: String,
    @SerialName("email_constraint")
    val emailConstraint: String? = null,
    @SerialName("expires_in_seconds")
    val expiresInSeconds: Long? = null,
    @SerialName("max_uses")
    val maxUses: Int? = null,
)

@Serializable
data class JoinLinkWithPlaintextResponseDto(
    @SerialName("join_link")
    val joinLink: JoinLinkResponseDto,
    val token: String,
)

@Serializable
data class TenantTokenResponseDto(
    val id: String,
    @SerialName("tenant_id")
    val tenantId: String,
    val name: String,
    val scopes: List<String>,
    @SerialName("created_by_user_id")
    val createdByUserId: String? = null,
    @SerialName("created_at")
    val createdAt: String,
    @SerialName("last_used_at")
    val lastUsedAt: String? = null,
    @SerialName("expires_at")
    val expiresAt: String? = null,
    @SerialName("revoked_at")
    val revokedAt: String? = null,
)

@Serializable
data class TenantTokenListResponseDto(
    @SerialName("tenant_tokens")
    val tenantTokens: List<TenantTokenResponseDto>,
)

@Serializable
data class CreateTenantTokenRequestDto(
    val name: String,
    val scopes: List<String>,
    @SerialName("expires_at")
    val expiresAt: String? = null,
)

@Serializable
data class RotateTenantTokenRequestDto(
    @SerialName("expires_at")
    val expiresAt: String? = null,
)

@Serializable
data class TenantTokenWithPlaintextResponseDto(
    @SerialName("tenant_token")
    val tenantToken: TenantTokenResponseDto,
    val token: String,
)

@Serializable
data class RotatedTenantTokenResponseDto(
    @SerialName("tenant_token")
    val tenantToken: TenantTokenResponseDto,
    val token: String,
    @SerialName("rotated_from_token_id")
    val rotatedFromTokenId: String,
)

@Serializable
data class AuditEventResponseDto(
    val id: String,
    @SerialName("tenant_id")
    val tenantId: String,
    @SerialName("actor_type")
    val actorType: String,
    @SerialName("user_id")
    val userId: String? = null,
    val action: String,
    @SerialName("target_type")
    val targetType: String,
    @SerialName("target_id")
    val targetId: String? = null,
    @SerialName("created_at")
    val createdAt: String,
)

@Serializable
data class AuditEventListResponseDto(
    @SerialName("audit_events")
    val auditEvents: List<AuditEventResponseDto>,
)

object CommandResultParser {
    fun parseDiscovery(resultJson: String?): List<DiscoveredPrinter> {
        if (resultJson.isNullOrBlank()) return emptyList()
        val obj = runCatching { appJson.parseToJsonElement(resultJson).jsonObject }.getOrNull() ?: return emptyList()
        if (obj.str("type") != "printer_discovery") return emptyList()
        val array = obj["printers"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return array.mapNotNull { el ->
            val rec = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val host = rec.str("host") ?: return@mapNotNull null
            DiscoveredPrinter(
                host = host,
                serialNumber = rec.str("serial_number"),
                name = rec.str("name"),
                model = rec.str("model"),
                source = rec.str("source"),
            )
        }
    }

    fun parseDiagnostic(resultJson: String?): DiagnosticResult? {
        if (resultJson.isNullOrBlank()) return null
        val obj = runCatching { appJson.parseToJsonElement(resultJson).jsonObject }.getOrNull() ?: return null
        if (obj.str("type") != "printer_diagnostic") return null
        val serial = obj.str("serial_number") ?: return null
        val overall = obj.str("overall") ?: return null
        val checksArray = obj["checks"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        val checks = checksArray.mapNotNull { el ->
            val rec = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = rec.str("id") ?: return@mapNotNull null
            val status = rec.str("status") ?: return@mapNotNull null
            val message = rec.str("message") ?: return@mapNotNull null
            DiagnosticCheck(id = id, status = status, message = message, details = rec.str("details"))
        }
        val compatObj = obj["compatibility"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val compat = compatObj?.let { c ->
            val featuresObj = c["features"]?.let { runCatching { it.jsonObject }.getOrNull() }
            val features = featuresObj?.mapNotNull { (k, v) ->
                (v as? JsonPrimitive)?.contentOrNull?.let { k to it }
            }?.toMap().orEmpty()
            DiagnosticCompatibility(
                normalizedModel = c.str("normalized_model"),
                externalStorage = c.str("external_storage"),
                ftpsTls12Cap = c.bool("ftps_tls_1_2_cap"),
                features = features,
            )
        }
        return DiagnosticResult(
            serialNumber = serial,
            overall = overall,
            host = obj.str("host"),
            model = obj.str("model"),
            checks = checks,
            compatibility = compat,
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
