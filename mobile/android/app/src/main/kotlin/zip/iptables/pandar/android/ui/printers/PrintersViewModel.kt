package zip.iptables.pandar.android.ui.printers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.data.repository.PandarDataSource
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.PandarState
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.domain.status.statusMeta

enum class PrinterFilter(val label: String) {
    ALL("全部"),
    PRINTING("打印中"),
    IDLE("空闲"),
    ISSUES("异常"),
}

sealed interface AttentionItem {
    val id: String
    val title: String
    val subtitle: String
    val severity: Severity

    data class PrinterAlert(
        override val id: String,
        val printerId: String,
        override val title: String,
        override val subtitle: String,
        override val severity: Severity,
    ) : AttentionItem

    data class JobAlert(
        override val id: String,
        val jobId: String,
        override val title: String,
        override val subtitle: String,
        override val severity: Severity,
    ) : AttentionItem

    data class AgentOffline(
        override val id: String,
        val agentId: String,
        override val title: String,
        override val subtitle: String,
        override val severity: Severity = Severity.CRITICAL,
    ) : AttentionItem
}

data class PrintersUiState(
    val loading: Boolean = true,
    val printers: List<Printer> = emptyList(),
    val agents: List<Agent> = emptyList(),
    val liveState: LiveState = LiveState.DISCONNECTED,
    val error: String? = null,
    val tenantDisplayName: String? = null,
    val searchQuery: String = "",
    val filter: PrinterFilter = PrinterFilter.ALL,
    val attentionItems: List<AttentionItem> = emptyList(),
    val linking: Boolean = false,
    val linkMessage: String? = null,
    val linkError: String? = null,
) {
    val onlinePrinters: Int
        get() = printers.count { statusMeta(it.status).severity != Severity.CRITICAL }
    val printingPrinters: Int
        get() = printers.count { it.status.equals("printing", ignoreCase = true) || it.status.equals("running", ignoreCase = true) }
    val connectedAgents: Int
        get() = agents.count { statusMeta(it.status).severity != Severity.CRITICAL }

    val filteredPrinters: List<Printer>
        get() = printers.filter { printer ->
            val matchesFilter = when (filter) {
                PrinterFilter.ALL -> true
                PrinterFilter.PRINTING -> printer.status.equals("printing", ignoreCase = true) ||
                    printer.status.equals("running", ignoreCase = true) ||
                    printer.status.equals("paused", ignoreCase = true)
                PrinterFilter.IDLE -> printer.status.equals("idle", ignoreCase = true) ||
                    printer.status.equals("online", ignoreCase = true)
                PrinterFilter.ISSUES -> {
                    val sev = statusMeta(printer.status).severity
                    sev == Severity.CRITICAL || sev == Severity.WARNING ||
                        (printer.print?.hms?.isNotEmpty() == true)
                }
            }
            if (!matchesFilter) return@filter false
            val q = searchQuery.trim()
            if (q.isEmpty()) return@filter true
            printer.name.contains(q, ignoreCase = true) ||
                printer.serialNumber.contains(q, ignoreCase = true) ||
                printer.model.orEmpty().contains(q, ignoreCase = true) ||
                printer.family.label.contains(q, ignoreCase = true)
        }
}

internal data class PrintersRequestState(
    val sessionGeneration: Long = 0,
    val loading: Boolean = true,
    val agents: List<Agent> = emptyList(),
    val error: String? = null,
    val tenantDisplayName: String? = null,
    val searchQuery: String = "",
    val filter: PrinterFilter = PrinterFilter.ALL,
    val linking: Boolean = false,
    val linkMessage: String? = null,
    val linkError: String? = null,
)

internal fun printersUiState(
    domain: PandarState,
    liveState: LiveState,
    request: PrintersRequestState,
): PrintersUiState {
    val current = request.takeIf { it.sessionGeneration == domain.sessionGeneration }
        ?: PrintersRequestState(sessionGeneration = domain.sessionGeneration)
    return PrintersUiState(
        loading = current.loading,
        printers = domain.printers,
        agents = current.agents,
        liveState = liveState,
        error = current.error,
        tenantDisplayName = current.tenantDisplayName,
        searchQuery = current.searchQuery,
        filter = current.filter,
        attentionItems = buildAttentionItems(domain, current.agents),
        linking = current.linking,
        linkMessage = current.linkMessage,
        linkError = current.linkError,
    )
}

private fun buildAttentionItems(domain: PandarState, agents: List<Agent>): List<AttentionItem> {
    val items = mutableListOf<AttentionItem>()
    val agentsById = agents.associateBy { it.id }

    domain.printers.forEach { printer ->
        val meta = statusMeta(printer.status)
        val hmsCount = printer.print?.hms?.size ?: 0
        val agentName = agentsById[printer.agentId]?.name ?: "Agent"
        when {
            meta.severity == Severity.CRITICAL -> items += AttentionItem.PrinterAlert(
                id = "printer-crit-${printer.id}",
                printerId = printer.id,
                title = "${printer.name} · ${meta.label}",
                subtitle = "$agentName · ${printer.serialNumber}",
                severity = Severity.CRITICAL,
            )
            hmsCount > 0 || meta.severity == Severity.WARNING -> items += AttentionItem.PrinterAlert(
                id = "printer-warn-${printer.id}",
                printerId = printer.id,
                title = "${printer.name} · ${meta.label}",
                subtitle = buildString {
                    append(agentName)
                    if (hmsCount > 0) append(" · $hmsCount 条 HMS 警告")
                },
                severity = Severity.WARNING,
            )
        }
    }

    domain.jobs.forEach { job ->
        val sev = statusMeta(job.status).severity
        if (sev == Severity.CRITICAL || job.status.equals("stalled", ignoreCase = true)) {
            items += AttentionItem.JobAlert(
                id = "job-${job.id}",
                jobId = job.id,
                title = "任务异常 · ${job.artifact.filename}",
                subtitle = job.error ?: job.print.error ?: "状态：${statusMeta(job.status).label}",
                severity = if (sev == Severity.CRITICAL) Severity.CRITICAL else Severity.WARNING,
            )
        }
    }

    agents.forEach { agent ->
        if (statusMeta(agent.status).severity == Severity.CRITICAL) {
            val count = domain.printers.count { it.agentId == agent.id }
            items += AttentionItem.AgentOffline(
                id = "agent-${agent.id}",
                agentId = agent.id,
                title = "${agent.name} 离线",
                subtitle = if (count > 0) "关联 $count 台设备失联" else "等待 Agent 重新连入 Hub",
            )
        }
    }

    return items.take(6)
}

class PrintersViewModel(
    private val pandar: PandarDataSource,
    private val reconnectLiveUpdates: () -> Unit,
) : ViewModel() {
    private val request = MutableStateFlow(
        PrintersRequestState(sessionGeneration = pandar.state.value.sessionGeneration),
    )
    private var loadJob: Job? = null

    val state: StateFlow<PrintersUiState> = combine(
        pandar.state,
        pandar.liveState,
        request,
        ::printersUiState,
    ).stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        printersUiState(pandar.state.value, pandar.liveState.value, request.value),
    )

    init {
        viewModelScope.launch {
            pandar.state
                .map { it.sessionGeneration to it.hasSession }
                .distinctUntilChanged()
                .collect { (generation, hasSession) ->
                    if (request.value.sessionGeneration != generation) {
                        loadJob?.cancel()
                        request.value = PrintersRequestState(sessionGeneration = generation)
                        if (hasSession) load()
                    }
                }
        }
        viewModelScope.launch {
            pandar.state
                .map { it.latestCommandsByPrinter }
                .distinctUntilChanged()
                .drop(1)
                .collect { commands ->
                    if (commands.isNotEmpty()) load()
                }
        }
        if (pandar.state.value.hasSession) load()
    }

    fun load() {
        loadJob?.cancel()
        val generation = pandar.state.value.sessionGeneration
        loadJob = viewModelScope.launch {
            updateRequest(generation) { it.copy(loading = true, error = null) }
            try {
                pandar.refreshPrinters()
                val agents = pandar.agents()
                val tenantName = runCatching { pandar.whoami().tenantDisplayName }.getOrNull()
                updateRequest(generation) {
                    it.copy(
                        loading = false,
                        agents = agents,
                        tenantDisplayName = tenantName ?: it.tenantDisplayName,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        loading = false,
                        error = error.message ?: "加载设备列表失败",
                    )
                }
            }
        }
    }

    fun refresh() {
        load()
        if (pandar.liveState.value != LiveState.CONNECTED) {
            reconnectLiveUpdates()
        }
    }

    fun setSearchQuery(query: String) {
        val generation = pandar.state.value.sessionGeneration
        updateRequest(generation) { it.copy(searchQuery = query) }
    }

    fun setFilter(filter: PrinterFilter) {
        val generation = pandar.state.value.sessionGeneration
        updateRequest(generation) { it.copy(filter = filter) }
    }

    fun refreshAgent(agentId: String) {
        val generation = pandar.state.value.sessionGeneration
        viewModelScope.launch {
            try {
                pandar.refreshAgentPrinters(agentId)
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) { it.copy(error = error.message ?: "刷新 Agent 失败") }
            }
        }
    }

    fun linkPrinter(
        agentId: String,
        family: PrinterFamily,
        host: String,
        accessCode: String,
        name: String?,
        onSuccess: () -> Unit,
    ) {
        val generation = pandar.state.value.sessionGeneration
        viewModelScope.launch {
            updateRequest(generation) { it.copy(linking = true, linkError = null, linkMessage = "正在下发连接指令…") }
            try {
                val cmd = pandar.linkPrinter(agentId, family, host, accessCode, name)
                val finalCmd = pandar.pollCommand(cmd.id, maxAttempts = 15, delayMs = 1000L)
                if (finalCmd.status == "failed" || finalCmd.status == "cancelled") {
                    updateRequest(generation) {
                        it.copy(
                            linking = false,
                            linkMessage = null,
                            linkError = finalCmd.error ?: "打印机连接失败（${finalCmd.status}）",
                        )
                    }
                } else {
                    pandar.refreshPrinters()
                    updateRequest(generation) {
                        it.copy(linking = false, linkMessage = "设备已接入机队", linkError = null)
                    }
                    onSuccess()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        linking = false,
                        linkMessage = null,
                        linkError = error.message ?: "连接打印机失败",
                    )
                }
            }
        }
    }

    fun clearLinkFeedback() {
        val generation = pandar.state.value.sessionGeneration
        updateRequest(generation) { it.copy(linkError = null, linkMessage = null) }
    }

    private fun updateRequest(
        generation: Long,
        transform: (PrintersRequestState) -> PrintersRequestState,
    ) {
        request.update { current ->
            if (current.sessionGeneration == generation) transform(current) else current
        }
    }
}
