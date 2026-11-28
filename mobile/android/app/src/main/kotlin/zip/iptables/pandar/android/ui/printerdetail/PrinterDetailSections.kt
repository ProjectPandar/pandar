package zip.iptables.pandar.android.ui.printerdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.CoolingFan
import zip.iptables.pandar.android.domain.model.Job
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TelemetryTile
import zip.iptables.pandar.android.ui.components.TonalCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThermalAndFansSection(
    printer: Printer,
    selectedExtruderIndex: Int,
    onSelectExtruder: (Int) -> Unit,
    onEditHotend: (extruderId: Int?, currentTarget: String) -> Unit,
    onEditBed: (currentTarget: String) -> Unit,
    onEditChamber: (currentTarget: String) -> Unit,
    onEditFan: (CoolingFan) -> Unit,
) {
    val nozzles = printer.nozzleTemperatures
    val currentNozzle = nozzles.getOrNull(selectedExtruderIndex) ?: nozzles.firstOrNull()
    val hasMultiNozzle = nozzles.size > 1

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionSubheader(title = "温控与冷却")

        if (hasMultiNozzle) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                nozzles.forEachIndexed { index, nozzle ->
                    val label = nozzle.label ?: "T$index"
                    val isActive = printer.activeNozzle == nozzle.label
                    FilterChip(
                        selected = selectedExtruderIndex == index,
                        onClick = { onSelectExtruder(index) },
                        label = {
                            Text(
                                buildString {
                                    append(label)
                                    nozzle.diameterMm?.let { append(" ${it}mm") }
                                    if (isActive) append(" · 活动")
                                },
                            )
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TelemetryTile(
                label = if (hasMultiNozzle) "喷嘴 (${currentNozzle?.label ?: "T$selectedExtruderIndex"})" else "喷嘴",
                value = "${currentNozzle?.currentCelsius ?: "—"}°C",
                secondary = "目标 ${currentNozzle?.targetCelsius ?: "0"}°C",
                modifier = Modifier.weight(1f),
                onClick = {
                    onEditHotend(
                        if (hasMultiNozzle) selectedExtruderIndex else null,
                        currentNozzle?.targetCelsius ?: "0",
                    )
                },
            )
            TelemetryTile(
                label = "热床",
                value = "${printer.bedTemperatureCelsius ?: "—"}°C",
                secondary = "目标 ${printer.bedTargetTemperatureCelsius ?: "0"}°C",
                modifier = Modifier.weight(1f),
                onClick = { onEditBed(printer.bedTargetTemperatureCelsius ?: "0") },
            )
            if (printer.chamberTemperatureCelsius != null || printer.chamberTargetTemperatureCelsius != null) {
                TelemetryTile(
                    label = "腔体",
                    value = "${printer.chamberTemperatureCelsius ?: "—"}°C",
                    secondary = "目标 ${printer.chamberTargetTemperatureCelsius ?: "0"}°C",
                    modifier = Modifier.weight(1f),
                    onClick = { onEditChamber(printer.chamberTargetTemperatureCelsius ?: "0") },
                )
            }
        }

        val fans = printer.coolingSystem?.fans.orEmpty()
        if (fans.isNotEmpty()) {
            val rows = fans.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowFans ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowFans.forEach { fan ->
                            TelemetryTile(
                                label = fanDisplayName(fan.kind),
                                value = "${fan.speedPercent}%",
                                secondary = if (fan.controllable) "点击调节" else "自动监测",
                                modifier = Modifier.weight(1f),
                                onClick = if (fan.controllable) ({ onEditFan(fan) }) else null,
                            )
                        }
                        if (rowFans.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompatibilityAndJobsSection(
    printer: Printer,
    jobs: List<Job>,
    inFlight: Boolean,
    onRetryJob: (String) -> Unit,
    onReprintJob: (String) -> Unit,
    onDeleteJob: (String) -> Unit,
) {
    val hms = printer.print?.hms.orEmpty()
    if (hms.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionSubheader(title = "HMS 健康告警 (${hms.size})")
            hms.forEach { item ->
                StatusBanner(
                    message = "HMS ${item.formattedCode}",
                    severity = Severity.WARNING,
                )
            }
        }
    }

    printer.compatibility?.let { compat ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionSubheader(title = "设备能力与兼容性")
            TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    compat.normalizedModel?.let { AssistChip(onClick = {}, label = { Text("型号 $it") }) }
                    AssistChip(onClick = {}, label = { Text("外部存储 ${compat.externalStorage}") })
                    AssistChip(onClick = {}, label = { Text("喷嘴布局 ${compat.nozzleLayout}") })
                    AssistChip(onClick = {}, label = { Text(if (compat.timelapseSupported) "支持延时摄影" else "无延时摄影") })
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionSubheader(title = "该设备近期任务 (${jobs.size})")
        if (jobs.isEmpty()) {
            TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text(
                    "暂无任务记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            TonalCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = 0.dp,
            ) {
                jobs.forEachIndexed { idx, job ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = job.artifact.filename,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = job.createdAt.take(16).replace('T', ' '),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(job.status)
                        val isFailed = job.status.equals("failed", ignoreCase = true)
                        IconButton(
                            onClick = { if (isFailed) onRetryJob(job.id) else onReprintJob(job.id) },
                            enabled = !inFlight,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = if (isFailed) "重试" else "重新打印", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { onDeleteJob(job.id) },
                            enabled = !inFlight,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < jobs.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                    }
                }
            }
        }
    }
}
