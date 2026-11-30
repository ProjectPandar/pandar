package zip.iptables.pandar.android.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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
import zip.iptables.pandar.android.data.remote.dto.PrinterEventDto
import zip.iptables.pandar.android.data.remote.dto.RecoveryReasonRequestDto
import zip.iptables.pandar.android.data.remote.dto.ReprintJobRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdatePrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.toDomain
import zip.iptables.pandar.android.data.remote.dto.toRequest
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.data.remote.ws.PrinterEventsRepository
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.ArtifactMetadata
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.CameraTouchResult
import zip.iptables.pandar.android.domain.model.ClearJobsOutcome
import zip.iptables.pandar.android.domain.model.Command
import zip.iptables.pandar.android.domain.model.DispatchJobSpec
import zip.iptables.pandar.android.domain.model.Job
import zip.iptables.pandar.android.domain.model.PandarState
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterControlIntent
import zip.iptables.pandar.android.domain.model.PrinterFamily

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

    private val admin = PandarAdminOperations(::requireSession, ::ensureCurrent)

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

    override fun cameraStreamUrl(printerId: String, cameraId: String?, mjpeg: Boolean): String? =
        buildCameraStreamUrl(activeSession, printerId, cameraId, mjpeg)

    override suspend fun sendCameraTouch(
        printerId: String,
        cameraId: String,
        action: CameraTouchAction,
        x: Double,
        y: Double,
    ): CameraTouchResult = dispatchCameraTouch(activeSession, printerId, cameraId, action, x, y, logger)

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
        spec.amsMapping?.let { fields["ams_mapping"] = appJson.encodeToString(it).textPart() }
        spec.amsMapping2?.let { pairs ->
            fields["ams_mapping2"] = appJson.encodeToString(pairs.map { (a, s) -> AmsMapping2Dto(a, s) }).textPart()
        }
        val created = session.api.createJob(session.identity.tenantId, spec.printerId, filePart, fields).toDomain()
        ensureCurrent(session)
        applyCurrent(session, PrinterStateUpdate.JobProgress(created))
        return created
    }

    override suspend fun whoami() = admin.whoami()
    override suspend fun updateTenantName(displayName: String) = admin.updateTenantName(displayName)
    override suspend fun refreshAgentPrinters(agentId: String) = admin.refreshAgentPrinters(agentId)
    override suspend fun discoverPrinters(agentId: String, timeoutSeconds: Int) = admin.discoverPrinters(agentId, timeoutSeconds)
    override suspend fun diagnosePrinter(agentId: String, serialNumber: String) = admin.diagnosePrinter(agentId, serialNumber)
    override suspend fun linkPrinter(agentId: String, family: PrinterFamily, host: String, accessCode: String, name: String?) =
        admin.linkPrinter(agentId, family, host, accessCode, name)
    override suspend fun pollCommand(commandId: String, maxAttempts: Int, delayMs: Long) =
        admin.pollCommand(commandId, maxAttempts, delayMs)
    override suspend fun deleteAgent(agentId: String) = admin.deleteAgent(agentId)
    override suspend fun createAgentPairing(name: String) = admin.createAgentPairing(name)
    override suspend fun rotateAgentCredential(agentId: String) = admin.rotateAgentCredential(agentId)
    override suspend fun listUsers() = admin.listUsers()
    override suspend fun updateUserRole(userId: String, role: String) = admin.updateUserRole(userId, role)
    override suspend fun removeUser(userId: String) = admin.removeUser(userId)
    override suspend fun listJoinLinks() = admin.listJoinLinks()
    override suspend fun createJoinLink(role: String, emailConstraint: String?, expiresInSeconds: Long, maxUses: Int) =
        admin.createJoinLink(role, emailConstraint, expiresInSeconds, maxUses)
    override suspend fun revokeJoinLink(linkId: String) = admin.revokeJoinLink(linkId)
    override suspend fun listTenantTokens() = admin.listTenantTokens()
    override suspend fun createTenantToken(name: String, scopes: List<String>, expiresAt: String?) =
        admin.createTenantToken(name, scopes, expiresAt)
    override suspend fun rotateTenantToken(tokenId: String, expiresAt: String?) = admin.rotateTenantToken(tokenId, expiresAt)
    override suspend fun revokeTenantToken(tokenId: String) = admin.revokeTenantToken(tokenId)
    override suspend fun listAuditEvents(limit: Int) = admin.listAuditEvents(limit)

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
}

private fun PrinterEventDto.toStateUpdate(eventSequence: Long): PrinterStateUpdate = when (this) {
    is PrinterEventDto.PrinterSnapshot -> PrinterStateUpdate.PrinterSnapshot(printer.toDomain())
    is PrinterEventDto.JobProgress -> PrinterStateUpdate.JobProgress(job.toDomain())
    is PrinterEventDto.CommandResult -> PrinterStateUpdate.CommandResult(command.toDomain(), eventSequence)
}
