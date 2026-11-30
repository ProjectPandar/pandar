package zip.iptables.pandar.android.ui.printerdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.data.repository.PandarDataSource
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.CameraTouchResult
import zip.iptables.pandar.android.domain.model.Job
import zip.iptables.pandar.android.domain.model.PandarState
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterAxis
import zip.iptables.pandar.android.domain.model.PrinterCamera
import zip.iptables.pandar.android.domain.model.PrinterControlIntent
import zip.iptables.pandar.android.domain.model.moveAxisIntent

data class PrinterDetailUiState(
    val loading: Boolean = true,
    val printer: Printer? = null,
    val printerJobs: List<Job> = emptyList(),
    val cameras: List<PrinterCamera> = emptyList(),
    val selectedCamera: PrinterCamera? = null,
    val cameraStreamUrl: String? = null,
    val touchStatusText: String? = null,
    val inFlight: Boolean = false,
    val lastCommandId: String? = null,
    val lastCommandStatus: String? = null,
    val error: String? = null,
    val toast: String? = null,
)

internal data class PrinterDetailRequestState(
    val sessionGeneration: Long = 0,
    val loading: Boolean = true,
    val inFlight: Boolean = false,
    val selectedCameraId: String? = null,
    val touchStatusText: String? = null,
    val dismissedCommandId: String? = null,
    val error: String? = null,
    val toast: String? = null,
)

internal fun resolveSelectedCamera(
    cameras: List<PrinterCamera>,
    selectedCameraId: String?,
): PrinterCamera? =
    selectedCameraId?.let { id -> cameras.find { it.id == id } } ?: cameras.firstOrNull()

internal fun printerDetailUiState(
    domain: PandarState,
    printerId: String,
    request: PrinterDetailRequestState,
    cameraUrlBuilder: (cameraId: String?, mjpeg: Boolean) -> String? = { _, _ -> null },
): PrinterDetailUiState {
    val current = request.takeIf { it.sessionGeneration == domain.sessionGeneration }
        ?: PrinterDetailRequestState(sessionGeneration = domain.sessionGeneration)
    val printer = domain.printers.find { it.id == printerId }
    val cameras = printer?.cameras.orEmpty()
    val selectedCamera = resolveSelectedCamera(cameras, current.selectedCameraId)
    val command = domain.latestCommandsByPrinter[printerId]
    return PrinterDetailUiState(
        loading = current.loading,
        printer = printer,
        printerJobs = domain.jobs.filter { it.printerId == printerId }.take(6),
        cameras = cameras,
        selectedCamera = selectedCamera,
        cameraStreamUrl = cameraUrlBuilder(selectedCamera?.id, selectedCamera?.touchSupported == true),
        touchStatusText = current.touchStatusText,
        inFlight = current.inFlight,
        lastCommandId = command?.id,
        lastCommandStatus = command?.status,
        error = current.error,
        toast = command
            ?.takeUnless { it.id == current.dismissedCommandId }
            ?.let { "指令 ${it.id.take(8)}: ${it.status}" }
            ?: current.toast,
    )
}

class PrinterDetailViewModel(
    private val pandar: PandarDataSource,
    private val printerId: String,
) : ViewModel() {
    private val request = MutableStateFlow(
        PrinterDetailRequestState(sessionGeneration = pandar.state.value.sessionGeneration),
    )
    private var loadJob: CoroutineJob? = null
    private var controlJob: CoroutineJob? = null
    private val touchDispatcher = CameraTouchDispatcher(
        scope = viewModelScope,
        send = { event ->
            val cameraId = state.value.selectedCamera?.id ?: return@CameraTouchDispatcher CameraTouchResult.Failed
            pandar.sendCameraTouch(printerId, cameraId, event.action, event.x, event.y)
        },
        onStatus = { status ->
            val generation = pandar.state.value.sessionGeneration
            val message = when (status) {
                is CameraTouchStatus.Sent -> "已发送 ${status.action.wireValue} (${status.xPercent}%, ${status.yPercent}%)"
                CameraTouchStatus.Forbidden -> "当前角色为只读（需 Operator 以上权限）"
                CameraTouchStatus.Failed -> "发送触屏事件失败"
            }
            updateRequest(generation) { it.copy(touchStatusText = message) }
        },
    )

    val state: StateFlow<PrinterDetailUiState> = combine(
        pandar.state,
        request,
    ) { domain, request ->
        printerDetailUiState(domain, printerId, request) { cameraId, mjpeg ->
            pandar.cameraStreamUrl(printerId, cameraId, mjpeg)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        printerDetailUiState(pandar.state.value, printerId, request.value) { cameraId, mjpeg ->
            pandar.cameraStreamUrl(printerId, cameraId, mjpeg)
        },
    )

    init {
        viewModelScope.launch {
            pandar.state
                .map { it.sessionGeneration to it.hasSession }
                .distinctUntilChanged()
                .collect { (generation, hasSession) ->
                    if (request.value.sessionGeneration != generation) {
                        loadJob?.cancel()
                        controlJob?.cancel()
                        touchDispatcher.reset()
                        request.value = PrinterDetailRequestState(sessionGeneration = generation)
                        if (hasSession) load()
                    }
                }
        }
        if (pandar.state.value.hasSession) load()
    }

    fun selectCamera(cameraId: String) {
        touchDispatcher.reset()
        val generation = pandar.state.value.sessionGeneration
        updateRequest(generation) { it.copy(selectedCameraId = cameraId, touchStatusText = null) }
    }

    fun sendCameraTouch(action: CameraTouchAction, x: Double, y: Double) {
        val selected = state.value.selectedCamera ?: return
        if (!selected.touchSupported) return
        touchDispatcher.enqueue(action, x, y)
    }

    fun load() {
        loadJob?.cancel()
        val generation = pandar.state.value.sessionGeneration
        loadJob = viewModelScope.launch {
            updateRequest(generation) { it.copy(loading = true, error = null) }
            try {
                pandar.refreshPrinter(printerId)
                runCatching { pandar.refreshJobs() }
                updateRequest(generation) { it.copy(loading = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        loading = false,
                        error = error.message ?: "加载打印机详情失败",
                    )
                }
            }
        }
    }

    private fun control(intent: PrinterControlIntent) {
        val generation = pandar.state.value.sessionGeneration
        val commandId = pandar.state.value.latestCommandsByPrinter[printerId]?.id
        controlJob = viewModelScope.launch {
            updateRequest(generation) {
                it.copy(
                    inFlight = true,
                    dismissedCommandId = commandId,
                    error = null,
                    toast = null,
                )
            }
            try {
                pandar.control(printerId, intent)
                updateRequest(generation) { it.copy(inFlight = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(
                        inFlight = false,
                        error = error.message ?: "控制指令发送失败",
                        toast = "控制指令发送失败",
                    )
                }
            }
        }
    }

    fun refreshMaterials() {
        val generation = pandar.state.value.sessionGeneration
        viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlight = true, error = null) }
            try {
                val cmd = pandar.refreshPrinterMaterials(printerId)
                updateRequest(generation) {
                    it.copy(inFlight = false, toast = "已请求刷新耗材状态（${cmd.status}）")
                }
                pandar.refreshPrinter(printerId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(inFlight = false, error = error.message ?: "刷新耗材失败")
                }
            }
        }
    }

    fun updatePrinter(name: String, host: String, accessCode: String, onSuccess: () -> Unit) {
        val generation = pandar.state.value.sessionGeneration
        viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlight = true, error = null) }
            try {
                pandar.updatePrinter(printerId, name, host, accessCode)
                updateRequest(generation) { it.copy(inFlight = false, toast = "打印机信息已更新") }
                onSuccess()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(inFlight = false, error = error.message ?: "更新打印机失败")
                }
            }
        }
    }

    fun deletePrinter(onDeleted: () -> Unit) {
        val generation = pandar.state.value.sessionGeneration
        viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlight = true, error = null) }
            try {
                pandar.deletePrinter(printerId)
                updateRequest(generation) { it.copy(inFlight = false) }
                onDeleted()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(inFlight = false, error = error.message ?: "删除打印机失败")
                }
            }
        }
    }

    fun retryJob(jobId: String) = runJobAction("重试") { pandar.retry(jobId) }
    fun reprintJob(jobId: String) = runJobAction("重新打印") { pandar.reprint(jobId) }
    fun deleteJob(jobId: String) {
        val generation = pandar.state.value.sessionGeneration
        viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlight = true, error = null) }
            try {
                pandar.deleteJob(jobId)
                updateRequest(generation) { it.copy(inFlight = false, toast = "任务记录已删除") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(inFlight = false, error = error.message ?: "删除任务失败")
                }
            }
        }
    }

    private fun runJobAction(label: String, action: suspend () -> Any) {
        val generation = pandar.state.value.sessionGeneration
        viewModelScope.launch {
            updateRequest(generation) { it.copy(inFlight = true, error = null) }
            try {
                action()
                pandar.refreshJobs()
                updateRequest(generation) { it.copy(inFlight = false, toast = "已提交$label") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateRequest(generation) {
                    it.copy(inFlight = false, error = error.message ?: "${label}失败")
                }
            }
        }
    }

    private fun updateRequest(
        generation: Long,
        transform: (PrinterDetailRequestState) -> PrinterDetailRequestState,
    ) {
        request.update { current ->
            if (current.sessionGeneration == generation) transform(current) else current
        }
    }

    fun pause() = control(PrinterControlIntent.Pause)
    fun resume() = control(PrinterControlIntent.Resume)
    fun stop() = control(PrinterControlIntent.Stop)
    fun home() = control(PrinterControlIntent.Home())
    fun moveAxis(axis: PrinterAxis, deltaMm: Double) = control(moveAxisIntent(axis, deltaMm))
    fun toggleLight() = control(PrinterControlIntent.ToggleLight)
    fun setChamberLight(on: Boolean) = control(PrinterControlIntent.SetChamberLight(on))
    fun setHotend(temperatureCelsius: Int, wait: Boolean, extruderId: Int?) = control(
        PrinterControlIntent.SetHotendTemperature(temperatureCelsius, wait, extruderId),
    )
    fun setBed(temperatureCelsius: Int, wait: Boolean) = control(
        PrinterControlIntent.SetBedTemperature(temperatureCelsius, wait),
    )
    fun setChamber(temperatureCelsius: Int, wait: Boolean) = control(
        PrinterControlIntent.SetChamberTemperature(temperatureCelsius, wait),
    )
    fun setPrintSpeed(speedMode: Int) = control(PrinterControlIntent.SetPrintSpeed(speedMode))
    fun setFanSpeed(fanIndex: Int, speedPercent: Int, airduct: Boolean) = control(
        PrinterControlIntent.SetFanSpeed(fanIndex, speedPercent, airduct),
    )
    fun selectExtruder(extruderId: Int) = control(PrinterControlIntent.SelectExtruder(extruderId))
    fun amsReread(amsId: Int, slotId: Int) = control(PrinterControlIntent.AmsRereadRfid(amsId, slotId))
    fun amsLoad(intent: PrinterControlIntent.AmsLoadFilament) = control(intent)
    fun amsUnload(intent: PrinterControlIntent.AmsUnloadFilament) = control(intent)
}
