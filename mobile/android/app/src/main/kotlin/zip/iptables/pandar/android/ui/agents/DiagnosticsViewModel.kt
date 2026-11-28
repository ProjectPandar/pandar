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
import zip.iptables.pandar.android.domain.model.DiagnosticResult

data class DiagnosticsUiState(
    val loading: Boolean = true,
    val serialNumber: String = "",
    val commandStatus: String? = null,
    val result: DiagnosticResult? = null,
    val error: String? = null,
)

class DiagnosticsViewModel(
    private val pandar: PandarDataSource,
    private val agentId: String,
    private val serialNumber: String,
) : ViewModel() {
    private val _state = MutableStateFlow(DiagnosticsUiState(serialNumber = serialNumber))
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    init {
        runDiagnostics()
    }

    fun runDiagnostics() {
        viewModelScope.launch {
            _state.update {
                it.copy(loading = true, error = null, commandStatus = "queued")
            }
            try {
                val cmd = pandar.diagnosePrinter(agentId, serialNumber)
                _state.update { it.copy(commandStatus = cmd.status) }
                val done = pandar.pollCommand(cmd.id, maxAttempts = 20, delayMs = 1000L)
                val parsed = CommandResultParser.parseDiagnostic(done.resultJson)
                _state.update {
                    it.copy(
                        loading = false,
                        commandStatus = done.status,
                        result = parsed,
                        error = done.error ?: if (parsed == null) "诊断完成，但未返回检查报告（${done.status}）" else null,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = error.message ?: "执行设备诊断失败",
                    )
                }
            }
        }
    }
}
