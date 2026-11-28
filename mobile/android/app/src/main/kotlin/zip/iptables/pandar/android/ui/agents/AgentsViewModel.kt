package zip.iptables.pandar.android.ui.agents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.data.remote.dto.CommandResultParser
import zip.iptables.pandar.android.data.repository.PandarDataSource
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.domain.model.DiscoveredPrinter
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterFamily

data class AgentsUiState(
    val loading: Boolean = true,
    val agents: List<Agent> = emptyList(),
    val printers: List<Printer> = emptyList(),
    val discoveringAgentId: String? = null,
    val discoveredForAgentId: String? = null,
    val discoveredPrinters: List<DiscoveredPrinter> = emptyList(),
    val busyAgentId: String? = null,
    val pairingInFlight: Boolean = false,
    val createdPairing: AgentPairingBundle? = null,
    val rotatedCredential: Pair<String, String>? = null, // agentName to credential
    val linking: Boolean = false,
    val linkMessage: String? = null,
    val linkError: String? = null,
    val toast: String? = null,
    val error: String? = null,
)

class AgentsViewModel(private val pandar: PandarDataSource) : ViewModel() {
    private val _state = MutableStateFlow(AgentsUiState())
    val state: StateFlow<AgentsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            pandar.state.collect { domain ->
                _state.update { it.copy(printers = domain.printers) }
            }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val agents = pandar.agents()
                runCatching { pandar.refreshPrinters() }
                _state.update { it.copy(loading = false, agents = agents) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(loading = false, error = error.message ?: "加载 Agent 失败") }
            }
        }
    }

    fun discoverPrinters(agentId: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    discoveringAgentId = agentId,
                    discoveredForAgentId = agentId,
                    error = null,
                    toast = "正在局域网扫描打印机（约 5 秒）…",
                )
            }
            try {
                val cmd = pandar.discoverPrinters(agentId, timeoutSeconds = 5)
                val done = pandar.pollCommand(cmd.id, maxAttempts = 16, delayMs = 1000L)
                if (done.status == "failed" || done.status == "cancelled") {
                    _state.update {
                        it.copy(
                            discoveringAgentId = null,
                            error = done.error ?: "局域网扫描失败（${done.status}）",
                            toast = null,
                        )
                    }
                } else {
                    val found = CommandResultParser.parseDiscovery(done.resultJson)
                    _state.update {
                        it.copy(
                            discoveringAgentId = null,
                            discoveredPrinters = found,
                            toast = if (found.isEmpty()) "未在局域网发现新的打印机" else "发现 ${found.size} 台局域网设备",
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        discoveringAgentId = null,
                        error = error.message ?: "扫描失败",
                        toast = null,
                    )
                }
            }
        }
    }

    fun refreshAgentPrinters(agentId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busyAgentId = agentId, error = null, toast = null) }
            try {
                val cmd = pandar.refreshAgentPrinters(agentId)
                pandar.refreshPrinters()
                _state.update {
                    it.copy(busyAgentId = null, toast = "已请求同步设备列表（${cmd.status}）")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(busyAgentId = null, error = error.message ?: "同步失败")
                }
            }
        }
    }

    fun createPairing(name: String) {
        viewModelScope.launch {
            _state.update { it.copy(pairingInFlight = true, error = null) }
            try {
                val bundle = pandar.createAgentPairing(name)
                val agents = runCatching { pandar.agents() }.getOrElse { _state.value.agents }
                _state.update {
                    it.copy(
                        pairingInFlight = false,
                        agents = agents,
                        createdPairing = bundle,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        pairingInFlight = false,
                        error = error.message ?: "创建 Agent 配对失败",
                    )
                }
            }
        }
    }

    fun clearCreatedPairing() {
        _state.update { it.copy(createdPairing = null) }
    }

    fun rotateCredential(agent: Agent) {
        viewModelScope.launch {
            _state.update { it.copy(busyAgentId = agent.id, error = null) }
            try {
                val credential = pandar.rotateAgentCredential(agent.id)
                _state.update {
                    it.copy(
                        busyAgentId = null,
                        rotatedCredential = agent.name to credential,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(busyAgentId = null, error = error.message ?: "轮换 Agent 凭证失败")
                }
            }
        }
    }

    fun clearRotatedCredential() {
        _state.update { it.copy(rotatedCredential = null) }
    }

    fun deleteAgent(agentId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busyAgentId = agentId, error = null) }
            try {
                pandar.deleteAgent(agentId)
                val agents = pandar.agents()
                _state.update {
                    it.copy(busyAgentId = null, agents = agents, toast = "已移除 Agent")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(busyAgentId = null, error = error.message ?: "移除 Agent 失败")
                }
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
        viewModelScope.launch {
            _state.update { it.copy(linking = true, linkError = null, linkMessage = "正在下发连接指令…") }
            try {
                val cmd = pandar.linkPrinter(agentId, family, host, accessCode, name)
                val done = pandar.pollCommand(cmd.id, maxAttempts = 15, delayMs = 1000L)
                if (done.status == "failed" || done.status == "cancelled") {
                    _state.update {
                        it.copy(
                            linking = false,
                            linkMessage = null,
                            linkError = done.error ?: "设备接入失败（${done.status}）",
                        )
                    }
                } else {
                    pandar.refreshPrinters()
                    _state.update {
                        it.copy(
                            linking = false,
                            linkMessage = null,
                            toast = "打印机已成功接入",
                        )
                    }
                    onSuccess()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        linking = false,
                        linkMessage = null,
                        linkError = error.message ?: "设备接入失败",
                    )
                }
            }
        }
    }

    fun clearLinkFeedback() {
        _state.update { it.copy(linkError = null, linkMessage = null) }
    }
}
