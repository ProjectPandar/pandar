package zip.iptables.pandar.android.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import zip.iptables.pandar.android.core.util.Logger
import zip.iptables.pandar.android.data.remote.HubApiSession
import zip.iptables.pandar.android.data.remote.HubSessionContext
import zip.iptables.pandar.android.data.remote.appJson
import zip.iptables.pandar.android.data.remote.dto.AmsMapping2Dto
import zip.iptables.pandar.android.data.remote.dto.CreateAgentPairingRequestDto
import zip.iptables.pandar.android.data.remote.dto.CreateJoinLinkRequestDto
import zip.iptables.pandar.android.data.remote.dto.CreateTenantTokenRequestDto
import zip.iptables.pandar.android.data.remote.dto.DiagnosePrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.DiscoverPrintersRequestDto
import zip.iptables.pandar.android.data.remote.dto.LinkPrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.PrinterEventDto
import zip.iptables.pandar.android.data.remote.dto.RecoveryReasonRequestDto
import zip.iptables.pandar.android.data.remote.dto.ReprintJobRequestDto
import zip.iptables.pandar.android.data.remote.dto.RotateTenantTokenRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdatePrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdateTenantRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdateUserRoleRequestDto
import zip.iptables.pandar.android.data.remote.dto.toDomain
import zip.iptables.pandar.android.data.remote.dto.toRequest
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.data.remote.ws.PrinterEventsRepository
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.domain.model.ArtifactMetadata
import zip.iptables.pandar.android.domain.model.AuditEvent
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
    fun cameraStreamUrl(printerId: String): String? = null
}

class PandarRepository(
    private val sessions: StateFlow<HubSessionContext?>,
    private val apiSession: (HubSessionContext) -> HubApiSession,
    private val ws: PrinterEventsRepository,
    scope: CoroutineScope,
    private val logger: Logger,
) : PandarDataSource {
    private val store = PrinterStateStore()
    private val _readySessions = MutableStateFlow<HubSessionContext?>(null)
    @Volatile
    private var activeSession: HubApiSession? = null

    internal val readySessions: StateFlow<HubSessionContext?> = _readySessions.asStateFlow()
    override val state: StateFlow<PandarState> = store.state
    override val liveState: StateFlow<LiveState> = ws.liveState

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            ws.events.collect { frame ->
                ws.consumeIfCurrent(frame) { event ->
                    store.apply(frame.session, event.toStateUpdate(frame.sequence))
                }
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            ws.commandRecoveryRequests.collect {
                ws.drainDroppedCommands().forEach { frame ->
                    store.apply(frame.session, frame.event.toStateUpdate(frame.sequence))
                }
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            ws.resyncRequests.collectLatest { identity ->
                val session = activeSession?.takeIf { it.context == identity } ?: return@collectLatest
                resync(session)
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            sessions.collectLatest { identity ->
                _readySessions.value = null
                val session = try {
                    identity?.let(apiSession)
                } catch (error: Throwable) {
                    activeSession = null
                    store.replaceOwner(null)
                    logger.e(error) { "Failed to create Android Hub API session" }
                    return@collectLatest
                }
                activeSession = session
                store.replaceOwner(identity)
                _readySessions.value = identity
                if (session != null) {
                    resync(session)
                }
            }
        }
    }

    override fun cameraStreamUrl(printerId: String): String? {
        val session = activeSession ?: return null
        return session.identity.baseUrl.newBuilder()
            .addPathSegments("api/v1/tenants")
            .addPathSegment(session.identity.tenantId)
            .addPathSegment("printers")
            .addPathSegment(printerId)
            .addPathSegment("camera.mp4")
            .build()
            .toString()
    }

    override suspend fun refreshPrinters() = refreshPrinters(requireSession())

    override suspend fun refreshPrinter(id: String) {
        val session = requireSession()
        val startedAtRevision = beginRead(session)
        val printer = session.api.getPrinter(session.identity.tenantId, id).toDomain()
        applyCurrent(session, PrinterStateUpdate.PrinterLoaded(printer, startedAtRevision))
    }

    override suspend fun refreshJobs() = refreshJobs(requireSession())

    override suspend fun agents(): List<Agent> {
        val session = requireSession()
        val agents = session.api.listAgents(session.identity.tenantId).agents.map { it.toDomain() }
        ensureCurrent(session)
        return agents
    }

    override suspend fun whoami(): WhoamiProfile {
        val session = requireSession()
        val profile = session.api.whoami().toDomain()
        ensureCurrent(session)
        return profile
    }

    override suspend fun updateTenantName(displayName: String): String {
        val session = requireSession()
        val updated = session.api.updateTenant(
            session.identity.tenantId,
            UpdateTenantRequestDto(displayName.trim()),
        )
        ensureCurrent(session)
        return updated.displayName
    }

    override suspend fun updatePrinter(
        printerId: String,
        name: String,
        host: String,
        accessCode: String,
    ): Printer {
        val session = requireSession()
        val startedAtRevision = beginRead(session)
        val updated = session.api.updatePrinter(
            session.identity.tenantId,
            printerId,
            UpdatePrinterRequestDto(host = host.trim(), accessCode = accessCode.trim(), name = name.trim()),
        ).toDomain()
        applyCurrent(session, PrinterStateUpdate.PrinterLoaded(updated, startedAtRevision))
        return updated
    }

    override suspend fun deletePrinter(printerId: String) {
        val session = requireSession()
        session.api.deletePrinter(session.identity.tenantId, printerId)
        ensureCurrent(session)
        refreshPrinters(session)
    }

    override suspend fun refreshPrinterMaterials(printerId: String): Command {
        val session = requireSession()
        val cmd = session.api.refreshPrinterMaterials(session.identity.tenantId, printerId).toDomain()
        ensureCurrent(session)
        return cmd
    }

    override suspend fun control(printerId: String, intent: PrinterControlIntent): Command {
        val session = requireSession()
        val startedAtRevision = beginRead(session)
        val command = session.api.control(
            session.identity.tenantId,
            printerId,
            intent.toRequest(),
        ).toDomain()
        ensureCurrent(session)
        applyCurrent(
            session,
            PrinterStateUpdate.CommandAccepted(
                command,
                startedAtRevision,
                ws.currentEventSequence(session.context),
            ),
        )
        return command
    }

    override suspend fun retry(jobId: String): Command {
        val session = requireSession()
        val startedAtRevision = beginRead(session)
        val job = session.api.retryDispatch(
            session.identity.tenantId,
            jobId,
            RecoveryReasonRequestDto(),
        )
        ensureCurrent(session)
        applyCurrent(session, PrinterStateUpdate.JobProgress(job.toDomain()))
        val command = session.api.getCommand(session.identity.tenantId, job.commandId).toDomain()
        ensureCurrent(session)
        applyCurrent(
            session,
            PrinterStateUpdate.CommandAccepted(
                command,
                startedAtRevision,
                ws.currentEventSequence(session.context),
            ),
        )
        return command
    }

    override suspend fun reprint(jobId: String): Command {
        val session = requireSession()
        val startedAtRevision = beginRead(session)
        val job = session.api.reprint(
            session.identity.tenantId,
            jobId,
            ReprintJobRequestDto(),
        )
        ensureCurrent(session)
        applyCurrent(session, PrinterStateUpdate.JobProgress(job.toDomain()))
        val command = session.api.getCommand(session.identity.tenantId, job.commandId).toDomain()
        ensureCurrent(session)
        applyCurrent(
            session,
            PrinterStateUpdate.CommandAccepted(
                command,
                startedAtRevision,
                ws.currentEventSequence(session.context),
            ),
        )
        return command
    }

    override suspend fun deleteJob(jobId: String) {
        val session = requireSession()
        val resp = session.api.deleteJob(session.identity.tenantId, jobId)
        if (!resp.isSuccessful) error("Delete job failed (HTTP ${resp.code()})")
        ensureCurrent(session)
        refreshJobs(session)
    }

    override suspend fun clearJobs(): ClearJobsOutcome {
        val session = requireSession()
        val outcome = session.api.clearJobs(session.identity.tenantId).toDomain()
        ensureCurrent(session)
        refreshJobs(session)
        return outcome
    }

    override suspend fun previewArtifactMetadata(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): ArtifactMetadata? {
        val session = requireSession()
        val filePart = MultipartBody.Part.createFormData(
            "file",
            filename,
            bytes.toRequestBody(contentType.toMediaType()),
        )
        val fields = mapOf(
            "filename" to filename.textPart(),
            "content_type" to contentType.textPart(),
        )
        val preview = session.api.previewArtifactMetadata(session.identity.tenantId, filePart, fields)
        ensureCurrent(session)
        return preview.metadata?.toDomain()
    }

    override suspend fun createJob(spec: DispatchJobSpec): Job {
        val session = requireSession()
        val filePart = MultipartBody.Part.createFormData(
            "file",
            spec.filename,
            spec.bytes.toRequestBody(spec.contentType.toMediaType()),
        )
        val fields = linkedMapOf(
            "filename" to spec.filename.textPart(),
            "content_type" to spec.contentType.textPart(),
            "plate_id" to spec.plateId.toString().textPart(),
            "use_ams" to spec.useAms.toString().textPart(),
            "bed_leveling" to (spec.autoBedLeveling != 0).toString().textPart(),
            "auto_bed_leveling" to spec.autoBedLeveling.toString().textPart(),
            "flow_cali" to "false".textPart(),
            "auto_flow_cali" to "0".textPart(),
            "auto_offset_cali" to "0".textPart(),
            "timelapse" to spec.timelapse.toString().textPart(),
        )
        spec.amsMapping?.let { mapping ->
            fields["ams_mapping"] = appJson.encodeToString(mapping).textPart()
        }
        spec.amsMapping2?.let { pairs ->
            val dtos = pairs.map { (amsId, slotId) -> AmsMapping2Dto(amsId, slotId) }
            fields["ams_mapping2"] = appJson.encodeToString(dtos).textPart()
        }
        val created = session.api.createJob(session.identity.tenantId, spec.printerId, filePart, fields).toDomain()
        ensureCurrent(session)
        applyCurrent(session, PrinterStateUpdate.JobProgress(created))
        return created
    }

    override suspend fun refreshAgentPrinters(agentId: String): Command {
        val session = requireSession()
        val cmd = session.api.refreshAgentPrinters(session.identity.tenantId, agentId).toDomain()
        ensureCurrent(session)
        return cmd
    }

    override suspend fun discoverPrinters(agentId: String, timeoutSeconds: Int): Command {
        val session = requireSession()
        val cmd = session.api.discoverPrinters(
            session.identity.tenantId,
            agentId,
            DiscoverPrintersRequestDto(timeoutSeconds),
        ).toDomain()
        ensureCurrent(session)
        return cmd
    }

    override suspend fun diagnosePrinter(agentId: String, serialNumber: String): Command {
        val session = requireSession()
        val cmd = session.api.diagnosePrinter(
            session.identity.tenantId,
            agentId,
            DiagnosePrinterRequestDto(serialNumber),
        ).toDomain()
        ensureCurrent(session)
        return cmd
    }

    override suspend fun linkPrinter(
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

    override suspend fun pollCommand(commandId: String, maxAttempts: Int, delayMs: Long): Command {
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

    override suspend fun deleteAgent(agentId: String) {
        val session = requireSession()
        session.api.deleteAgent(session.identity.tenantId, agentId)
        ensureCurrent(session)
    }

    override suspend fun createAgentPairing(name: String): AgentPairingBundle {
        val session = requireSession()
        val bundle = session.api.createAgentPairing(
            session.identity.tenantId,
            CreateAgentPairingRequestDto(name.trim()),
        ).toDomain()
        ensureCurrent(session)
        return bundle
    }

    override suspend fun rotateAgentCredential(agentId: String): String {
        val session = requireSession()
        val result = session.api.rotateAgentCredential(session.identity.tenantId, agentId)
        ensureCurrent(session)
        return result.credential
    }

    override suspend fun listUsers(): List<TenantUser> {
        val session = requireSession()
        val users = session.api.listUsers(session.identity.tenantId).toDomain()
        ensureCurrent(session)
        return users
    }

    override suspend fun updateUserRole(userId: String, role: String) {
        val session = requireSession()
        session.api.updateUserRole(session.identity.tenantId, userId, UpdateUserRoleRequestDto(role))
        ensureCurrent(session)
    }

    override suspend fun removeUser(userId: String) {
        val session = requireSession()
        session.api.removeUser(session.identity.tenantId, userId)
        ensureCurrent(session)
    }

    override suspend fun listJoinLinks(): List<JoinLink> {
        val session = requireSession()
        val links = session.api.listJoinLinks(session.identity.tenantId).joinLinks.map { it.toDomain() }
        ensureCurrent(session)
        return links
    }

    override suspend fun createJoinLink(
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

    override suspend fun revokeJoinLink(linkId: String) {
        val session = requireSession()
        session.api.revokeJoinLink(session.identity.tenantId, linkId)
        ensureCurrent(session)
    }

    override suspend fun listTenantTokens(): List<TenantToken> {
        val session = requireSession()
        val tokens = session.api.listTenantTokens(session.identity.tenantId).tenantTokens.map { it.toDomain() }
        ensureCurrent(session)
        return tokens
    }

    override suspend fun createTenantToken(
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

    override suspend fun rotateTenantToken(tokenId: String, expiresAt: String?): CreatedTenantToken {
        val session = requireSession()
        val rotated = session.api.rotateTenantToken(
            session.identity.tenantId,
            tokenId,
            RotateTenantTokenRequestDto(expiresAt),
        ).toDomain()
        ensureCurrent(session)
        return rotated
    }

    override suspend fun revokeTenantToken(tokenId: String) {
        val session = requireSession()
        val resp = session.api.revokeTenantToken(session.identity.tenantId, tokenId)
        if (!resp.isSuccessful) error("Revoke token failed (HTTP ${resp.code()})")
        ensureCurrent(session)
    }

    override suspend fun listAuditEvents(limit: Int): List<AuditEvent> {
        val session = requireSession()
        val events = session.api.listAuditEvents(session.identity.tenantId, limit).auditEvents.map { it.toDomain() }
        ensureCurrent(session)
        return events
    }

    private suspend fun resync(session: HubApiSession) {
        try {
            refreshPrinters(session)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            logger.w(error) { "Failed to resynchronize Android printers" }
        }
        try {
            refreshJobs(session)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            logger.w(error) { "Failed to resynchronize Android jobs" }
        }
    }

    private suspend fun refreshPrinters(session: HubApiSession) {
        val startedAtRevision = beginRead(session)
        val printers = session.api.listPrinters(session.identity.tenantId).printers.map { it.toDomain() }
        applyCurrent(session, PrinterStateUpdate.PrinterListLoaded(printers, startedAtRevision))
    }

    private suspend fun refreshJobs(session: HubApiSession) {
        val startedAtRevision = beginRead(session)
        val jobs = session.api.listJobs(session.identity.tenantId).jobs.map { it.toDomain() }
        applyCurrent(session, PrinterStateUpdate.JobListLoaded(jobs, startedAtRevision))
    }

    private fun beginRead(session: HubApiSession): Long =
        store.revision(session.context) ?: throw CancellationException("Hub session changed.")

    private fun requireSession(): HubApiSession {
        val session = requireNotNull(activeSession) { "Hub session is not configured." }
        if (!store.owns(session.context)) throw CancellationException("Hub session changed.")
        return session
    }

    private fun ensureCurrent(session: HubApiSession) {
        if (activeSession?.context != session.context || !store.owns(session.context)) {
            throw CancellationException("Hub session changed.")
        }
    }

    private fun applyCurrent(session: HubApiSession, update: PrinterStateUpdate) {
        if (!store.apply(session.context, update)) {
            throw CancellationException("Hub session changed.")
        }
    }

    private fun String.textPart(): RequestBody = toRequestBody("text/plain".toMediaType())

    companion object {
        private val TERMINAL_STATUSES = setOf("succeeded", "failed", "cancelled")
    }
}

private fun PrinterEventDto.toStateUpdate(eventSequence: Long): PrinterStateUpdate = when (this) {
    is PrinterEventDto.PrinterSnapshot -> PrinterStateUpdate.PrinterSnapshot(printer.toDomain())
    is PrinterEventDto.JobProgress -> PrinterStateUpdate.JobProgress(job.toDomain())
    is PrinterEventDto.CommandResult -> PrinterStateUpdate.CommandResult(command.toDomain(), eventSequence)
}
