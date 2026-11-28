package zip.iptables.pandar.android.domain.model

enum class ThemeMode(val wireValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromWire(value: String?): ThemeMode =
            entries.firstOrNull { it.wireValue == value } ?: SYSTEM
    }
}

enum class AppLanguage(val wireValue: String) {
    SYSTEM("system"),
    ZH("zh"),
    EN("en"),
    ;

    companion object {
        fun fromWire(value: String?): AppLanguage =
            entries.firstOrNull { it.wireValue == value } ?: SYSTEM
    }
}

data class HubProbeResult(
    val reachable: Boolean,
    val externalAuthEnabled: Boolean = false,
    val externalAuthReady: Boolean = false,
    val error: String? = null,
)

data class WhoamiUser(
    val id: String,
    val email: String,
    val displayName: String,
    val role: String,
)

data class WhoamiProfile(
    val tokenId: String,
    val tokenName: String,
    val tenantId: String,
    val tenantSlug: String,
    val tenantDisplayName: String,
    val scopes: List<String>,
    val effectiveRole: String?,
    val expiresAt: String?,
    val user: WhoamiUser?,
)

data class TenantUser(
    val id: String,
    val email: String,
    val displayName: String,
    val role: String,
    val providers: List<String>,
    val createdAt: String,
)

data class JoinLink(
    val id: String,
    val role: String,
    val emailConstraint: String?,
    val expiresAt: String,
    val maxUses: Int,
    val usedCount: Int,
    val revokedAt: String?,
    val createdAt: String,
) {
    val isActive: Boolean
        get() = revokedAt == null && usedCount < maxUses
}

data class CreatedJoinLink(
    val joinLink: JoinLink,
    val plaintextToken: String,
)

data class TenantToken(
    val id: String,
    val name: String,
    val scopes: List<String>,
    val createdAt: String,
    val lastUsedAt: String?,
    val expiresAt: String?,
    val revokedAt: String?,
) {
    val isActive: Boolean
        get() = revokedAt == null
}

data class CreatedTenantToken(
    val tenantToken: TenantToken,
    val plaintextToken: String,
)

data class AuditEvent(
    val id: String,
    val actorType: String,
    val userId: String?,
    val action: String,
    val targetType: String,
    val targetId: String?,
    val createdAt: String,
)

data class AgentPairingBundle(
    val agent: Agent,
    val agentEnv: String,
)

data class DiscoveredPrinter(
    val host: String,
    val serialNumber: String?,
    val name: String?,
    val model: String?,
    val source: String?,
) {
    val suggestedFamily: PrinterFamily
        get() = if (source.equals("mdns", ignoreCase = true) ||
            model.orEmpty().contains("snapmaker", ignoreCase = true) ||
            model.orEmpty().contains("klipper", ignoreCase = true)
        ) {
            PrinterFamily.Moonraker
        } else {
            PrinterFamily.BambuLab
        }
}

data class DiagnosticCheck(
    val id: String,
    val status: String,
    val message: String,
    val details: String?,
)

data class DiagnosticCompatibility(
    val normalizedModel: String?,
    val externalStorage: String?,
    val ftpsTls12Cap: Boolean?,
    val features: Map<String, String>,
)

data class DiagnosticResult(
    val serialNumber: String,
    val overall: String,
    val host: String?,
    val model: String?,
    val checks: List<DiagnosticCheck>,
    val compatibility: DiagnosticCompatibility?,
)

data class ClearJobsOutcome(
    val deletedCount: Int,
    val retainedActiveCount: Int,
)

data class DispatchJobSpec(
    val printerId: String,
    val filename: String,
    val contentType: String,
    val bytes: ByteArray,
    val plateId: Int,
    val useAms: Boolean,
    val timelapse: Boolean,
    val autoBedLeveling: Int,
    val amsMapping: List<Int>? = null,
    val amsMapping2: List<Pair<Int, Int>>? = null,
)
