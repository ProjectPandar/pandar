package zip.iptables.pandar.android.ui.printerdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import okhttp3.OkHttpClient
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.CoolingFan
import zip.iptables.pandar.android.domain.model.PrinterAxis
import zip.iptables.pandar.android.domain.model.PrinterControlIntent
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.ConfirmAlertDialog
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill

private data class TempSheetRequest(
    val kind: TemperatureTargetKind,
    val extruderId: Int?,
    val initialValue: String,
    val subtitle: String?,
)

@Composable
fun PrinterDetailScreen(
    state: PrinterDetailUiState,
    okHttpClient: OkHttpClient,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDiagnostics: (agentId: String, serialNumber: String) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onToggleLight: () -> Unit,
    onHome: () -> Unit,
    onMoveAxis: (PrinterAxis, Double) -> Unit,
    onSetHotend: (Int, Boolean, Int?) -> Unit,
    onSetBed: (Int, Boolean) -> Unit,
    onSetChamber: (Int, Boolean) -> Unit,
    onSetPrintSpeed: (Int) -> Unit,
    onSetFanSpeed: (Int, Int, Boolean) -> Unit,
    onSelectExtruder: (Int) -> Unit,
    onAmsLoad: (PrinterControlIntent.AmsLoadFilament) -> Unit,
    onAmsUnload: (PrinterControlIntent.AmsUnloadFilament) -> Unit,
    onAmsReread: (Int, Int) -> Unit,
    onRefreshMaterials: () -> Unit,
    onUpdatePrinter: (name: String, host: String, accessCode: String, onSuccess: () -> Unit) -> Unit,
    onDeletePrinter: (onDeleted: () -> Unit) -> Unit,
    onRetryJob: (String) -> Unit,
    onReprintJob: (String) -> Unit,
    onDeleteJob: (String) -> Unit,
    onSelectCamera: (String) -> Unit = {},
    onSendCameraTouch: (CameraTouchAction, Double, Double) -> Unit = { _, _, _ -> },
) {
    var showStopConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAxisSheet by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var tempSheet by remember { mutableStateOf<TempSheetRequest?>(null) }
    var fanSheet by remember { mutableStateOf<CoolingFan?>(null) }
    var selectedExtruderIndex by remember { mutableIntStateOf(0) }

    val printer = state.printer

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            PrinterDetailTopBar(
                printer = printer,
                inFlight = state.inFlight,
                onBack = onBack,
                onRefresh = onRefresh,
                onEdit = { showEditSheet = true },
                onDiagnostics = {
                    if (printer != null) onOpenDiagnostics(printer.agentId, printer.serialNumber)
                },
                onDelete = { showDeleteConfirm = true },
            )
        },
    ) { padding ->
        if (printer == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                if (state.loading) {
                    CircularProgressIndicator()
                } else {
                    Text(state.error ?: "未找到该打印机", style = MaterialTheme.typography.bodyMedium)
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatusPill(printer.status)
                Text(
                    text = "最近同步 ${printer.lastSeenAt.take(19).replace('T', ' ')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!state.toast.isNullOrBlank()) {
                StatusBanner(message = state.toast, severity = Severity.INFO)
            }
            if (!state.error.isNullOrBlank()) {
                StatusBanner(message = state.error, severity = Severity.CRITICAL)
            }

            PrinterCameraPreview(
                printer = printer,
                cameras = state.cameras,
                selectedCamera = state.selectedCamera,
                cameraUrl = state.cameraStreamUrl,
                touchStatusText = state.touchStatusText,
                okHttpClient = okHttpClient,
                onSelectCamera = onSelectCamera,
                onTouchEvent = onSendCameraTouch,
            )

            PrinterQuickControlsSection(
                printer = printer,
                inFlight = state.inFlight,
                onPause = onPause,
                onResume = onResume,
                onRequestStop = { showStopConfirm = true },
                onToggleLight = onToggleLight,
                onOpenAxis = { showAxisSheet = true },
                onSetPrintSpeed = onSetPrintSpeed,
            )

            ThermalAndFansSection(
                printer = printer,
                selectedExtruderIndex = selectedExtruderIndex,
                onSelectExtruder = { idx ->
                    selectedExtruderIndex = idx
                    onSelectExtruder(idx)
                },
                onEditHotend = { extId, currentTarget ->
                    tempSheet = TempSheetRequest(
                        kind = TemperatureTargetKind.HOTEND,
                        extruderId = extId,
                        initialValue = currentTarget,
                        subtitle = extId?.let { "挤出机 T$it" },
                    )
                },
                onEditBed = { currentTarget ->
                    tempSheet = TempSheetRequest(TemperatureTargetKind.BED, null, currentTarget, null)
                },
                onEditChamber = { currentTarget ->
                    tempSheet = TempSheetRequest(TemperatureTargetKind.CHAMBER, null, currentTarget, null)
                },
                onEditFan = { fan -> fanSheet = fan },
            )

            MaterialsSection(
                printer = printer,
                inFlight = state.inFlight,
                onRefreshMaterials = onRefreshMaterials,
                onAmsLoad = onAmsLoad,
                onAmsUnload = onAmsUnload,
                onAmsReread = onAmsReread,
            )

            CompatibilityAndJobsSection(
                printer = printer,
                jobs = state.printerJobs,
                inFlight = state.inFlight,
                onRetryJob = onRetryJob,
                onReprintJob = onReprintJob,
                onDeleteJob = onDeleteJob,
            )
        }
    }

    tempSheet?.let { req ->
        TemperatureTargetSheet(
            kind = req.kind,
            subtitle = req.subtitle,
            initialValue = req.initialValue,
            onDismiss = { tempSheet = null },
            onApply = { temp, wait ->
                when (req.kind) {
                    TemperatureTargetKind.HOTEND -> onSetHotend(temp, wait, req.extruderId)
                    TemperatureTargetKind.BED -> onSetBed(temp, wait)
                    TemperatureTargetKind.CHAMBER -> onSetChamber(temp, wait)
                }
            },
        )
    }

    fanSheet?.let { fan ->
        val airduct = printer?.coolingSystem?.mode.equals("airduct", ignoreCase = true)
        FanSpeedSheet(
            fan = fan,
            airduct = airduct,
            onDismiss = { fanSheet = null },
            onApply = { pct ->
                fan.fanIndex?.let { index -> onSetFanSpeed(index, pct, airduct) }
            },
        )
    }

    if (showAxisSheet) {
        AxisControlSheet(
            enabled = !state.inFlight,
            onDismiss = { showAxisSheet = false },
            onHome = onHome,
            onMoveAxis = onMoveAxis,
        )
    }

    if (showEditSheet && printer != null) {
        EditPrinterSheet(
            printer = printer,
            inFlight = state.inFlight,
            onDismiss = { showEditSheet = false },
            onSubmit = { name, host, accessCode ->
                onUpdatePrinter(name, host, accessCode) { showEditSheet = false }
            },
        )
    }

    if (showStopConfirm) {
        ConfirmAlertDialog(
            title = "确认停止打印？",
            message = "停止后当前打印任务将立即中止且无法从中断处恢复。",
            confirmText = "停止打印",
            icon = Icons.Default.Warning,
            destructive = true,
            onConfirm = {
                showStopConfirm = false
                onStop()
            },
            onDismiss = { showStopConfirm = false },
        )
    }

    if (showDeleteConfirm && printer != null) {
        ConfirmAlertDialog(
            title = "移除打印机「${printer.name}」？",
            message = "移除后该设备将从当前工作空间解绑，历史任务记录不受影响。",
            confirmText = "确认移除",
            icon = Icons.Default.Delete,
            destructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDeletePrinter(onBack)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
