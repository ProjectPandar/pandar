package zip.iptables.pandar.android.ui.jobs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import zip.iptables.pandar.android.data.repository.PandarDataSource
import zip.iptables.pandar.android.domain.artifact.ArtifactMetadataParser
import zip.iptables.pandar.android.domain.model.ArtifactMetadata
import zip.iptables.pandar.android.domain.model.DispatchJobSpec
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterFamily

data class AmsSlotOption(
    val globalTrayId: Int,
    val amsId: Int,
    val slotId: Int,
    val label: String,
    val color: String?,
)

data class DispatchJobUiState(
    val printers: List<Printer> = emptyList(),
    val selectedPrinterId: String? = null,
    val filename: String? = null,
    val contentType: String = "application/octet-stream",
    val fileSizeBytes: Long = 0,
    val parsingMetadata: Boolean = false,
    val metadata: ArtifactMetadata? = null,
    val selectedPlateId: Int = 1,
    val useAms: Boolean = true,
    val timelapse: Boolean = false,
    val autoBedLeveling: Int = 1,
    val filamentMappings: Map<Int, AmsSlotOption> = emptyMap(),
    val submitting: Boolean = false,
    val error: String? = null,
) {
    val selectedPrinter: Printer?
        get() = printers.firstOrNull { it.id == selectedPrinterId }

    val availableAmsSlots: List<AmsSlotOption>
        get() {
            val units = selectedPrinter?.materials?.amsUnits.orEmpty()
            return buildList {
                units.forEachIndexed { uIdx, unit ->
                    val amsId = unit.unitId?.toIntOrNull() ?: uIdx
                    unit.trays.forEachIndexed { tIdx, tray ->
                        val slotId = tray.trayId?.toIntOrNull() ?: tIdx
                        val globalId = tray.globalTrayId ?: (amsId * 4 + slotId)
                        val typeLabel = tray.type?.takeIf { it.isNotBlank() } ?: "空槽"
                        add(
                            AmsSlotOption(
                                globalTrayId = globalId,
                                amsId = amsId,
                                slotId = slotId,
                                label = "AMS ${amsId + 1}-${slotId + 1} · $typeLabel",
                                color = tray.color,
                            ),
                        )
                    }
                }
            }
        }
}

class DispatchJobViewModel(private val pandar: PandarDataSource) : ViewModel() {
    private val _state = MutableStateFlow(DispatchJobUiState())
    val state: StateFlow<DispatchJobUiState> = _state.asStateFlow()

    private var fileBytes: ByteArray? = null
    private var previewJob: Job? = null

    init {
        viewModelScope.launch {
            pandar.state.collect { domain ->
                _state.update { current ->
                    val selected = current.selectedPrinterId
                        ?.takeIf { id -> domain.printers.any { it.id == id } }
                        ?: domain.printers.firstOrNull { it.status.equals("idle", ignoreCase = true) }?.id
                        ?: domain.printers.firstOrNull()?.id
                    current.copy(
                        printers = domain.printers,
                        selectedPrinterId = selected,
                    )
                }
            }
        }
        viewModelScope.launch {
            runCatching { pandar.refreshPrinters() }
        }
    }

    fun selectPrinter(printerId: String) {
        _state.update { current ->
            val printer = current.printers.firstOrNull { it.id == printerId }
            val defaultLeveling = printer?.compatibility?.bedLevelingDefault ?: current.autoBedLeveling
            val allowAms = printer?.family != PrinterFamily.Moonraker
            current.copy(
                selectedPrinterId = printerId,
                autoBedLeveling = defaultLeveling,
                useAms = allowAms && (printer?.materials?.amsUnits?.isNotEmpty() == true),
                filamentMappings = emptyMap(),
                error = null,
            )
        }
    }

    fun onFilePicked(filename: String, contentType: String, bytes: ByteArray) {
        if (bytes.size > MAX_FILE_BYTES) {
            _state.update { it.copy(error = "文件超过 256 MB 限制，无法上传。") }
            return
        }
        previewJob?.cancel()
        fileBytes = bytes
        _state.update {
            it.copy(
                filename = filename,
                contentType = contentType,
                fileSizeBytes = bytes.size.toLong(),
                parsingMetadata = false,
                metadata = null,
                selectedPlateId = 1,
                filamentMappings = emptyMap(),
                error = null,
            )
        }
        if (ArtifactMetadataParser.isCandidate(filename, contentType)) {
            previewMetadata(filename, contentType, bytes)
        }
    }

    private fun previewMetadata(filename: String, contentType: String, bytes: ByteArray) {
        previewJob = viewModelScope.launch {
            _state.update { it.copy(parsingMetadata = true) }
            try {
                val meta = withContext(Dispatchers.Default) {
                    ArtifactMetadataParser.parse(filename, contentType, bytes)
                }
                _state.update { current ->
                    val defaultPlate = meta?.defaultPlateId ?: meta?.plates?.firstOrNull()?.plateId ?: 1
                    val slots = current.availableAmsSlots
                    val plateFilaments = meta?.plates?.firstOrNull { it.plateId == defaultPlate }?.filaments.orEmpty()
                    val autoMap = plateFilaments.mapIndexedNotNull { idx, fil ->
                        val matched = slots.firstOrNull { slot ->
                            !fil.filamentType.isNullOrBlank() &&
                                slot.label.contains(fil.filamentType, ignoreCase = true)
                        } ?: slots.getOrNull(idx)
                        matched?.let { idx to it }
                    }.toMap()
                    current.copy(
                        parsingMetadata = false,
                        metadata = meta,
                        selectedPlateId = defaultPlate,
                        filamentMappings = autoMap,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        parsingMetadata = false,
                        error = "元数据解析失败（仍可直接派发）：${error.message}",
                    )
                }
            }
        }
    }

    fun selectPlate(plateId: Int) {
        _state.update { it.copy(selectedPlateId = plateId) }
    }

    fun setUseAms(enabled: Boolean) {
        _state.update { it.copy(useAms = enabled) }
    }

    fun setTimelapse(enabled: Boolean) {
        _state.update { it.copy(timelapse = enabled) }
    }

    fun setAutoBedLeveling(mode: Int) {
        _state.update { it.copy(autoBedLeveling = mode) }
    }

    fun mapFilament(index: Int, slot: AmsSlotOption) {
        _state.update { current ->
            current.copy(filamentMappings = current.filamentMappings + (index to slot))
        }
    }

    fun submit(onSuccess: () -> Unit) {
        val current = _state.value
        val printer = current.selectedPrinter
        val bytes = fileBytes
        val filename = current.filename
        if (printer == null) {
            _state.update { it.copy(error = "请先选择目标打印机") }
            return
        }
        if (bytes == null || filename.isNullOrBlank()) {
            _state.update { it.copy(error = "请先选择要打印的切片文件") }
            return
        }
        if (printer.family == PrinterFamily.Moonraker && !filename.lowercase().endsWith(".gcode")) {
            _state.update { it.copy(error = "Klipper / Moonraker 设备仅支持 .gcode 文件") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null) }
            try {
                val sortedSlots = current.filamentMappings.entries
                    .sortedBy { it.key }
                    .map { it.value }
                val spec = DispatchJobSpec(
                    printerId = printer.id,
                    filename = filename,
                    contentType = current.contentType,
                    bytes = bytes,
                    plateId = current.selectedPlateId,
                    useAms = current.useAms,
                    timelapse = current.timelapse,
                    autoBedLeveling = current.autoBedLeveling,
                    amsMapping = sortedSlots.takeIf { current.useAms && it.isNotEmpty() }?.map { it.globalTrayId },
                    amsMapping2 = sortedSlots.takeIf { current.useAms && it.isNotEmpty() }?.map { it.amsId to it.slotId },
                )
                pandar.createJob(spec)
                _state.update { it.copy(submitting = false) }
                onSuccess()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        submitting = false,
                        error = error.message ?: "任务派发失败",
                    )
                }
            }
        }
    }

    companion object {
        private const val MAX_FILE_BYTES = 256 * 1024 * 1024
    }
}
