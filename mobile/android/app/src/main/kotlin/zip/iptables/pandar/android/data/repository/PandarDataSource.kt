package zip.iptables.pandar.android.data.repository

import kotlinx.coroutines.flow.StateFlow
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.domain.model.ArtifactMetadata
import zip.iptables.pandar.android.domain.model.AuditEvent
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.CameraTouchResult
import zip.iptables.pandar.android.domain.model.ClearJobsOutcome
import zip.iptables.pandar.android.domain.model.Command
import zip.iptables.pandar.android.domain.model.CreatedJoinLink
import zip.iptables.pandar.android.domain.model.CreatedTenantToken
import zip.iptables.pandar.android.domain.model.DispatchJobSpec
import zip.iptables.pandar.android.domain.model.Job
import zip.iptables.pandar.android.domain.model.JoinLink
import zip.iptables.pandar.android.domain.model.PandarState
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterControlIntent
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.TenantToken
import zip.iptables.pandar.android.domain.model.TenantUser
import zip.iptables.pandar.android.domain.model.WhoamiProfile

interface PandarDataSource {
    val state: StateFlow<PandarState>
    val liveState: StateFlow<LiveState>

    suspend fun refreshPrinters()
    suspend fun refreshPrinter(id: String)
    suspend fun refreshJobs()
    suspend fun agents(): List<Agent>
    suspend fun control(printerId: String, intent: PrinterControlIntent): Command
    suspend fun retry(jobId: String): Command
    suspend fun reprint(jobId: String): Command

    suspend fun whoami(): WhoamiProfile = error("not implemented")
    suspend fun updateTenantName(displayName: String): String = error("not implemented")
    suspend fun updatePrinter(printerId: String, name: String, host: String, accessCode: String): Printer =
        error("not implemented")
    suspend fun deletePrinter(printerId: String): Unit = error("not implemented")
    suspend fun refreshPrinterMaterials(printerId: String): Command = error("not implemented")
    suspend fun deleteJob(jobId: String): Unit = error("not implemented")
    suspend fun clearJobs(): ClearJobsOutcome = error("not implemented")
    suspend fun previewArtifactMetadata(filename: String, contentType: String, bytes: ByteArray): ArtifactMetadata? =
        error("not implemented")
    suspend fun createJob(spec: DispatchJobSpec): Job = error("not implemented")
    suspend fun refreshAgentPrinters(agentId: String): Command = error("not implemented")
    suspend fun discoverPrinters(agentId: String, timeoutSeconds: Int = 5): Command = error("not implemented")
    suspend fun diagnosePrinter(agentId: String, serialNumber: String): Command = error("not implemented")
    suspend fun linkPrinter(
        agentId: String,
        family: PrinterFamily,
        host: String,
        accessCode: String,
        name: String?,
    ): Command = error("not implemented")
    suspend fun pollCommand(commandId: String, maxAttempts: Int = 20, delayMs: Long = 1000L): Command =
        error("not implemented")
    suspend fun deleteAgent(agentId: String): Unit = error("not implemented")
    suspend fun createAgentPairing(name: String): AgentPairingBundle = error("not implemented")
    suspend fun rotateAgentCredential(agentId: String): String = error("not implemented")
    suspend fun listUsers(): List<TenantUser> = error("not implemented")
    suspend fun updateUserRole(userId: String, role: String): Unit = error("not implemented")
    suspend fun removeUser(userId: String): Unit = error("not implemented")
    suspend fun listJoinLinks(): List<JoinLink> = error("not implemented")
    suspend fun createJoinLink(role: String, emailConstraint: String?, expiresInSeconds: Long, maxUses: Int): CreatedJoinLink =
        error("not implemented")
    suspend fun revokeJoinLink(linkId: String): Unit = error("not implemented")
    suspend fun listTenantTokens(): List<TenantToken> = error("not implemented")
    suspend fun createTenantToken(name: String, scopes: List<String>, expiresAt: String?): CreatedTenantToken =
        error("not implemented")
    suspend fun rotateTenantToken(tokenId: String, expiresAt: String?): CreatedTenantToken =
        error("not implemented")
    suspend fun revokeTenantToken(tokenId: String): Unit = error("not implemented")
    suspend fun listAuditEvents(limit: Int = 30): List<AuditEvent> = error("not implemented")
    fun cameraStreamUrl(
        printerId: String,
        cameraId: String? = null,
        mjpeg: Boolean = false,
    ): String? = null
    suspend fun sendCameraTouch(
        printerId: String,
        cameraId: String,
        action: CameraTouchAction,
        x: Double,
        y: Double,
    ): CameraTouchResult = CameraTouchResult.Failed
}
