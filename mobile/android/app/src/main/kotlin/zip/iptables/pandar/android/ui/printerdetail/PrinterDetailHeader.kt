package zip.iptables.pandar.android.ui.printerdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.ui.components.QuickControlTile
import zip.iptables.pandar.android.ui.components.SectionSubheader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrinterDetailTopBar(
    printer: Printer?,
    inFlight: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDiagnostics: () -> Unit,
    onDelete: () -> Unit,
) {
    var showOverflow by remember { mutableStateOf(false) }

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
            IconButton(onClick = onRefresh, enabled = !inFlight) {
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
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("运行连通性诊断") },
                            leadingIcon = { Icon(Icons.Default.Build, contentDescription = null) },
                            onClick = {
                                showOverflow = false
                                onDiagnostics()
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
                                onDelete()
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun PrinterQuickControlsSection(
    printer: Printer,
    inFlight: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRequestStop: () -> Unit,
    onToggleLight: () -> Unit,
    onOpenAxis: () -> Unit,
    onSetPrintSpeed: (Int) -> Unit,
) {
    val isPaused = printer.status.equals("paused", ignoreCase = true)
    val lightOn = printer.chamberLightOn == true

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
                enabled = !inFlight,
                modifier = Modifier.weight(1f),
                onClick = if (isPaused) onResume else onPause,
            )
            QuickControlTile(
                title = "停止打印",
                subtitle = "中止当前作业",
                icon = Icons.Default.Stop,
                destructive = true,
                enabled = !inFlight,
                modifier = Modifier.weight(1f),
                onClick = onRequestStop,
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
                enabled = !inFlight,
                modifier = Modifier.weight(1f),
                onClick = onToggleLight,
            )
            QuickControlTile(
                title = "轴控与归零",
                subtitle = "X / Y / Z 微调",
                icon = Icons.Default.OpenWith,
                enabled = !inFlight,
                modifier = Modifier.weight(1f),
                onClick = onOpenAxis,
            )
        }
    }

    val speedModes = listOf(1 to "静音", 2 to "标准", 3 to "运动", 4 to "狂暴")
    val activeSpeed = printer.print?.speedLevel ?: 2
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionSubheader(title = "打印速度档位")
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            speedModes.forEachIndexed { idx, (mode, label) ->
                SegmentedButton(
                    selected = activeSpeed == mode,
                    onClick = { onSetPrintSpeed(mode) },
                    enabled = !inFlight,
                    shape = SegmentedButtonDefaults.itemShape(idx, speedModes.size),
                    label = { Text(label, maxLines = 1) },
                )
            }
        }
    }
}
