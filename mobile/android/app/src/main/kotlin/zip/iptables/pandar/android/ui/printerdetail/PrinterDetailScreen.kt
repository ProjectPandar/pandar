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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import okhttp3.OkHttpClient
import zip.iptables.pandar.android.domain.model.CoolingFan
import zip.iptables.pandar.android.domain.model.PrinterAxis
import zip.iptables.pandar.android.domain.model.PrinterControlIntent
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.ConfirmAlertDialog
import zip.iptables.pandar.android.ui.components.QuickControlTile
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill

private data class TempSheetRequest(
    val kind: TemperatureTargetKind,
    val extruderId: Int?,
    val initialValue: String,
    val subtitle: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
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
) {
    var showOverflow by remember { mutableStateOf(false) }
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
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = printer?.name ?: "打印机详情",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (printer != null) {
                            Text(
                                text = listOfNotNull(printer.family.label, printer.model, printer.serialNumber)
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !state.inFlight) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                    if (printer != null) {
                        Box {
                            IconButton(onClick = { showOverflow = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                            }
                            DropdownMenu(
                                expanded = showOverflow,
                                onDismissRequest = { showOverflow = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("编辑设备信息") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        showEditSheet = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("运行连通性诊断") },
                                    leadingIcon = { Icon(Icons.Default.Build, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        onOpenDiagnostics(printer.agentId, printer.serialNumber)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("移除设备", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showOverflow = false
                                        showDeleteConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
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

        val isPaused = printer.status.equals("paused", ignoreCase = true)
        val lightOn = printer.chamberLightOn == true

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
                cameraUrl = state.cameraStreamUrl,
                okHttpClient = okHttpClient,
            )

            // Quick Control 2x2 Grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionSubheader(title = "快捷控制")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickControlTile(
                        title = if (isPaused) "继续打印" else "暂停打印",
                        subtitle = if (isPaused) "恢复当前任务" else "暂挂当前任务",
                        icon = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        active = isPaused,
                        enabled = !state.inFlight,
                        modifier = Modifier.weight(1f),
                        onClick = if (isPaused) onResume else onPause,
                    )
                    QuickControlTile(
                        title = "停止打印",
                        subtitle = "中止当前作业",
                        icon = Icons.Default.Stop,
                        destructive = true,
                        enabled = !state.inFlight,
                        modifier = Modifier.weight(1f),
                        onClick = { showStopConfirm = true },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickControlTile(
                        title = "腔体照明",
                        subtitle = if (lightOn) "已开启" else "已关闭",
                        icon = Icons.Default.Lightbulb,
                        active = lightOn,
                        enabled = !state.inFlight,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleLight,
                    )
                    QuickControlTile(
                        title = "轴控与归零",
                        subtitle = "X / Y / Z 微调",
                        icon = Icons.Default.OpenWith,
                        enabled = !state.inFlight,
                        modifier = Modifier.weight(1f),
                        onClick = { showAxisSheet = true },
                    )
                }
            }

            // Print Speed SegmentedButton
            val speedModes = listOf(1 to "静音", 2 to "标准", 3 to "运动", 4 to "狂暴")
            val activeSpeed = printer.print?.speedLevel ?: 2
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSubheader(title = "打印速度档位")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    speedModes.forEachIndexed { idx, (mode, label) ->
                        SegmentedButton(
                            selected = activeSpeed == mode,
                            onClick = { onSetPrintSpeed(mode) },
                            enabled = !state.inFlight,
                            shape = SegmentedButtonDefaults.itemShape(idx, speedModes.size),
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
            }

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
                    tempSheet = TempSheetRequest(
                        kind = TemperatureTargetKind.BED,
                        extruderId = null,
                        initialValue = currentTarget,
                        subtitle = null,
                    )
                },
                onEditChamber = { currentTarget ->
                    tempSheet = TempSheetRequest(
                        kind = TemperatureTargetKind.CHAMBER,
                        extruderId = null,
                        initialValue = currentTarget,
                        subtitle = null,
                    )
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
