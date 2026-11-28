package zip.iptables.pandar.android.ui.printers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.components.formatRemainingMinutes
import zip.iptables.pandar.android.ui.theme.LocalPandarStatusColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrinterCard(printer: Printer, onClick: () -> Unit) {
    val statusColors = LocalPandarStatusColors.current
    val activeNozzle = printer.activeNozzle?.let { id ->
        printer.nozzleTemperatures.firstOrNull { it.label == id }
    } ?: printer.nozzleTemperatures.firstOrNull()
    val print = printer.print
    val progress = print?.progressPercent
    val showProgress = progress != null && (
        printer.status.equals("printing", ignoreCase = true) ||
            printer.status.equals("running", ignoreCase = true) ||
            printer.status.equals("paused", ignoreCase = true)
        )

    TonalCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = printer.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        printer.family.label,
                        printer.model,
                        printer.serialNumber,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(printer.status)
        }

        if (showProgress) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = print?.activeFileName ?: "当前打印任务",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${progress ?: 0}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = { ((progress ?: 0).coerceIn(0, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                )
                val metaParts = buildList {
                    if (print?.currentLayer != null && print.totalLayers != null && print.totalLayers > 0) {
                        add("第 ${print.currentLayer}/${print.totalLayers} 层")
                    }
                    formatRemainingMinutes(print?.remainingTimeMinutes)?.let { add("剩余 $it") }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (!print?.hms.isNullOrEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColors.warningContainer)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = statusColors.warning,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "${print!!.hms.size} 条 HMS 健康告警 · ${print.hms.first().formattedCode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColors.warning,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (activeNozzle != null && (activeNozzle.currentCelsius != null || activeNozzle.targetCelsius != null)) {
                TelemetryChip(
                    icon = Icons.Default.LocalFireDepartment,
                    text = formatTempChip("喷嘴", activeNozzle.currentCelsius, activeNozzle.targetCelsius),
                )
            }
            if (printer.bedTemperatureCelsius != null || printer.bedTargetTemperatureCelsius != null) {
                TelemetryChip(
                    icon = Icons.Default.Thermostat,
                    text = formatTempChip("热床", printer.bedTemperatureCelsius, printer.bedTargetTemperatureCelsius),
                )
            }
            printer.chamberLightOn?.let { lightOn ->
                TelemetryChip(
                    icon = Icons.Default.Lightbulb,
                    text = if (lightOn) "仓灯开" else "仓灯关",
                )
            }
            val trayCount = printer.materials?.amsUnits?.sumOf { it.trays.size } ?: 0
            if (trayCount > 0) {
                TelemetryChip(
                    icon = Icons.Default.ViewInAr,
                    text = "AMS $trayCount 槽",
                )
            }
        }
    }
}

@Composable
private fun TelemetryChip(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun formatTempChip(label: String, current: String?, target: String?): String = buildString {
    append(label)
    append(" ")
    append(current ?: "—")
    if (!target.isNullOrBlank()) {
        append(" / ")
        append(target)
    }
    append("°C")
}
