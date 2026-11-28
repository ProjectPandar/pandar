package zip.iptables.pandar.android.data.repository

import kotlinx.coroutines.delay
import zip.iptables.pandar.android.data.remote.HubApiSession
import zip.iptables.pandar.android.data.remote.dto.CreateAgentPairingRequestDto
import zip.iptables.pandar.android.data.remote.dto.CreateJoinLinkRequestDto
import zip.iptables.pandar.android.data.remote.dto.CreateTenantTokenRequestDto
import zip.iptables.pandar.android.data.remote.dto.DiagnosePrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.DiscoverPrintersRequestDto
import zip.iptables.pandar.android.data.remote.dto.LinkPrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.RotateTenantTokenRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdateTenantRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdateUserRoleRequestDto
import zip.iptables.pandar.android.data.remote.dto.toDomain
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.domain.model.AuditEvent
import zip.iptables.pandar.android.domain.model.Command
import zip.iptables.pandar.android.domain.model.CreatedJoinLink
import zip.iptables.pandar.android.domain.model.CreatedTenantToken
import zip.iptables.pandar.android.domain.model.JoinLink
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.TenantToken
import zip.iptables.pandar.android.domain.model.TenantUser
import zip.iptables.pandar.android.domain.model.WhoamiProfile

internal class PandarAdminOperations(
    private val requireSession: () -> HubApiSession,
    private val ensureCurrent: (HubApiSession) -> Unit,
) {
    suspend fun whoami(): WhoamiProfile {
        val session = requireSession()
        val profile = session.api.whoami().toDomain()
        ensureCurrent(session)
        return profile
    }

    suspend fun updateTenantName(displayName: String): String {
        val session = requireSession()
        val updated = session.api.updateTenant(
            session.identity.tenantId,
            UpdateTenantRequestDto(displayName.trim()),
        )
        ensureCurrent(session)
        return updated.displayName
    }

    suspend fun refreshAgentPrinters(agentId: String): Command {
        val session = requireSession()
        val cmd = session.api.refreshAgentPrinters(session.identity.tenantId, agentId).toDomain()
        ensureCurrent(session)
        return cmd
    }

    suspend fun discoverPrinters(agentId: String, timeoutSeconds: Int): Command {
        val session = requireSession()
        val cmd = session.api.discoverPrinters(
            session.identity.tenantId,
            agentId,
            DiscoverPrintersRequestDto(timeoutSeconds),
        ).toDomain()
        ensureCurrent(session)
        return cmd
    }

    suspend fun diagnosePrinter(agentId: String, serialNumber: String): Command {
        val session = requireSession()
        val cmd = session.api.diagnosePrinter(
            session.identity.tenantId,
            agentId,
            DiagnosePrinterRequestDto(serialNumber),
        ).toDomain()
        ensureCurrent(session)
        return cmd
    }

    suspend fun linkPrinter(
        agentId: String,
        family: PrinterFamily,
        host: String,
        accessCode: String,
        name: String?,
    ): Command {
        val session = requireSession()
        val cmd = session.api.linkPrinter(
            session.identity.tenantId,
            agentId,
            LinkPrinterRequestDto(
                printerType = family.linkType,
                host = host.trim(),
                accessCode = accessCode.trim(),
                name = name?.trim()?.takeIf { it.isNotEmpty() },
            ),
        ).toDomain()
        ensureCurrent(session)
        return cmd
    }

    suspend fun pollCommand(commandId: String, maxAttempts: Int, delayMs: Long): Command {
        val session = requireSession()
        var latest = session.api.getCommand(session.identity.tenantId, commandId).toDomain()
        var attempt = 1
        while (attempt < maxAttempts && latest.status !in TERMINAL_STATUSES) {
            delay(delayMs)
            ensureCurrent(session)
            latest = session.api.getCommand(session.identity.tenantId, commandId).toDomain()
            attempt += 1
        }
        return latest
    }

    suspend fun deleteAgent(agentId: String) {
        val session = requireSession()
        session.api.deleteAgent(session.identity.tenantId, agentId)
        ensureCurrent(session)
    }

    suspend fun createAgentPairing(name: String): AgentPairingBundle {
        val session = requireSession()
        val bundle = session.api.createAgentPairing(
            session.identity.tenantId,
            CreateAgentPairingRequestDto(name.trim()),
        ).toDomain()
        ensureCurrent(session)
        return bundle
    }

    suspend fun rotateAgentCredential(agentId: String): String {
        val session = requireSession()
        val result = session.api.rotateAgentCredential(session.identity.tenantId, agentId)
        ensureCurrent(session)
        return result.credential
    }

    suspend fun listUsers(): List<TenantUser> {
        val session = requireSession()
        val users = session.api.listUsers(session.identity.tenantId).toDomain()
        ensureCurrent(session)
        return users
    }

    suspend fun updateUserRole(userId: String, role: String) {
        val session = requireSession()
        session.api.updateUserRole(session.identity.tenantId, userId, UpdateUserRoleRequestDto(role))
        ensureCurrent(session)
    }

    suspend fun removeUser(userId: String) {
        val session = requireSession()
        session.api.removeUser(session.identity.tenantId, userId)
        ensureCurrent(session)
    }

    suspend fun listJoinLinks(): List<JoinLink> {
        val session = requireSession()
        val links = session.api.listJoinLinks(session.identity.tenantId).joinLinks.map { it.toDomain() }
        ensureCurrent(session)
        return links
    }

    suspend fun createJoinLink(
        role: String,
        emailConstraint: String?,
        expiresInSeconds: Long,
        maxUses: Int,
    ): CreatedJoinLink {
        val session = requireSession()
        val created = session.api.createJoinLink(
            session.identity.tenantId,
            CreateJoinLinkRequestDto(
                role = role,
                emailConstraint = emailConstraint?.trim()?.takeIf { it.isNotEmpty() },
                expiresInSeconds = expiresInSeconds,
                maxUses = maxUses,
            ),
        ).toDomain()
        ensureCurrent(session)
        return created
    }

    suspend fun revokeJoinLink(linkId: String) {
        val session = requireSession()
        session.api.revokeJoinLink(session.identity.tenantId, linkId)
        ensureCurrent(session)
    }

    suspend fun listTenantTokens(): List<TenantToken> {
        val session = requireSession()
        val tokens = session.api.listTenantTokens(session.identity.tenantId).tenantTokens.map { it.toDomain() }
        ensureCurrent(session)
        return tokens
    }

    suspend fun createTenantToken(
        name: String,
        scopes: List<String>,
        expiresAt: String?,
    ): CreatedTenantToken {
        val session = requireSession()
        val created = session.api.createTenantToken(
            session.identity.tenantId,
            CreateTenantTokenRequestDto(name.trim(), scopes, expiresAt),
        ).toDomain()
        ensureCurrent(session)
        return created
    }

    suspend fun rotateTenantToken(tokenId: String, expiresAt: String?): CreatedTenantToken {
        val session = requireSession()
        val rotated = session.api.rotateTenantToken(
            session.identity.tenantId,
            tokenId,
            RotateTenantTokenRequestDto(expiresAt),
        ).toDomain()
        ensureCurrent(session)
        return rotated
    }

    suspend fun revokeTenantToken(tokenId: String) {
        val session = requireSession()
        val resp = session.api.revokeTenantToken(session.identity.tenantId, tokenId)
        if (!resp.isSuccessful) error("Revoke token failed (HTTP ${resp.code()})")
        ensureCurrent(session)
    }

    suspend fun listAuditEvents(limit: Int): List<AuditEvent> {
        val session = requireSession()
        val events = session.api.listAuditEvents(session.identity.tenantId, limit).auditEvents.map { it.toDomain() }
        ensureCurrent(session)
        return events
    }

    companion object {
        private val TERMINAL_STATUSES = setOf("succeeded", "failed", "cancelled")
    }
}
