package zip.iptables.pandar.android.ui.printerdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.CoolingFan
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterAxis
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton
import kotlin.math.roundToInt

enum class TemperatureTargetKind(val title: String, val presets: List<Int>, val maxTemp: Int) {
    HOTEND("喷嘴目标温度", listOf(0, 180, 200, 220, 250, 270), 320),
    BED("热床目标温度", listOf(0, 45, 55, 65, 80, 100), 120),
    CHAMBER("腔体目标温度", listOf(0, 35, 45, 55, 60), 70),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TemperatureTargetSheet(
    kind: TemperatureTargetKind,
    subtitle: String?,
    initialValue: String,
    onDismiss: () -> Unit,
    onApply: (tempCelsius: Int, wait: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember(kind, initialValue) { mutableStateOf(initialValue) }
    var waitForTemp by remember { mutableStateOf(false) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in 0..kind.maxTemp

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(kind.title, style = MaterialTheme.typography.titleLarge)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                kind.presets.forEach { preset ->
                    FilterChip(
                        selected = parsed == preset,
                        onClick = { text = preset.toString() },
                        label = { Text(if (preset == 0) "关闭 (0°C)" else "${preset}°C") },
                    )
                }
            }

            LabeledTextField(
                label = "目标温度 (°C)",
                value = text,
                onChange = { text = it.filter { ch -> ch.isDigit() } },
                placeholder = "0 – ${kind.maxTemp}",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("等待达到目标温度", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "开启后将阻塞至升温到位（M109 / M190）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = waitForTemp, onCheckedChange = { waitForTemp = it })
            }

            PrimaryButton(
                text = "应用温度",
                onClick = {
                    if (parsed != null) {
                        onApply(parsed, waitForTemp)
                        onDismiss()
                    }
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FanSpeedSheet(
    fan: CoolingFan,
    airduct: Boolean,
    onDismiss: () -> Unit,
    onApply: (speedPercent: Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var percent by remember(fan) { mutableFloatStateOf(fan.speedPercent.coerceIn(0, 100).toFloat()) }
    val rounded = percent.roundToInt()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(fanDisplayName(fan.kind), style = MaterialTheme.typography.titleLarge)
                Text(
                    "$rounded%",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Slider(
                value = percent,
                onValueChange = { percent = it },
                valueRange = 0f..100f,
                steps = 9,
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 30, 50, 70, 100).forEach { preset ->
                    FilterChip(
                        selected = rounded == preset,
                        onClick = { percent = preset.toFloat() },
                        label = { Text("$preset%") },
                    )
                }
            }

            Text(
                if (airduct) "当前冷却模式：风道系统（airduct）" else "当前冷却模式：标准风扇控制",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            PrimaryButton(
                text = "设置转速为 $rounded%",
                onClick = {
                    onApply(rounded)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AxisControlSheet(
    enabled: Boolean,
    onDismiss: () -> Unit,
    onHome: () -> Unit,
    onMoveAxis: (PrinterAxis, Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("轴控与自动归零", style = MaterialTheme.typography.titleLarge)
            Text(
                "仅建议在设备空闲时微调打印头位置，每次点击立即下发移动指令。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AxisControls(
                enabled = enabled,
                onHome = onHome,
                onMoveAxis = onMoveAxis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditPrinterSheet(
    printer: Printer,
    inFlight: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (name: String, host: String, accessCode: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(printer.id) { mutableStateOf(printer.name) }
    var host by remember(printer.id) { mutableStateOf("") }
    var accessCode by remember(printer.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = { if (!inFlight) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("编辑打印机信息", style = MaterialTheme.typography.titleLarge)
            LabeledTextField(
                label = "设备名称",
                value = name,
                onChange = { name = it },
                enabled = !inFlight,
            )
            LabeledTextField(
                label = "局域网地址 / IP",
                value = host,
                onChange = { host = it },
                placeholder = "填写最新 IP 或主机名",
                enabled = !inFlight,
            )
            LabeledTextField(
                label = "访问码 / API Key",
                value = accessCode,
                onChange = { accessCode = it },
                placeholder = "填写局域网访问码或 API Key",
                enabled = !inFlight,
            )
            Spacer(Modifier.height(4.dp))
            PrimaryButton(
                text = if (inFlight) "保存中…" else "保存修改",
                onClick = { onSubmit(name, host, accessCode) },
                enabled = !inFlight && name.isNotBlank() && host.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

internal fun fanDisplayName(kind: String): String = when (kind) {
    "part_cooling" -> "部件冷却风扇"
    "auxiliary" -> "辅助冷却风扇"
    "chamber" -> "腔体排风扇"
    "heatbreak" -> "喉管散热风扇"
    else -> kind
}
