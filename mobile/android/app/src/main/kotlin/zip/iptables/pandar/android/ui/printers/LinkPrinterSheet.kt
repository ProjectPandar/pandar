package zip.iptables.pandar.android.ui.printers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton
import zip.iptables.pandar.android.ui.components.StatusBanner

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LinkPrinterSheet(
    agents: List<Agent>,
    linking: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    initialFamily: PrinterFamily = PrinterFamily.BambuLab,
    initialAgentId: String? = null,
    initialHost: String = "",
    initialName: String = "",
    onDismiss: () -> Unit,
    onOpenDiscovery: (() -> Unit)? = null,
    onSubmit: (agentId: String, family: PrinterFamily, host: String, accessCode: String, name: String?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var family by remember(initialFamily) { mutableStateOf(initialFamily) }
    var selectedAgentId by remember(agents, initialAgentId) {
        mutableStateOf(
            initialAgentId?.takeIf { id -> agents.any { it.id == id } }
                ?: agents.firstOrNull { it.status.equals("online", ignoreCase = true) }?.id
                ?: agents.firstOrNull()?.id.orEmpty(),
        )
    }
    var host by remember(initialHost) { mutableStateOf(initialHost) }
    var accessCode by remember { mutableStateOf("") }
    var name by remember(initialName) { mutableStateOf(initialName) }

    val families = listOf(PrinterFamily.BambuLab, PrinterFamily.Moonraker)
    val canSubmit = !linking && selectedAgentId.isNotBlank() && host.isNotBlank() &&
        (family == PrinterFamily.Moonraker || accessCode.isNotBlank())

    ModalBottomSheet(
        onDismissRequest = { if (!linking) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("连接打印机", style = MaterialTheme.typography.titleLarge)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                families.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = family == item,
                        onClick = { family = item },
                        shape = SegmentedButtonDefaults.itemShape(index, families.size),
                        label = { Text(item.label, maxLines = 1) },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "选择所属 Agent",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (agents.isEmpty()) {
                    StatusBanner(
                        message = "当前没有已配对的 Agent，请先前往 Agent 页完成配对。",
                        severity = Severity.WARNING,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        agents.forEach { agent ->
                            FilterChip(
                                selected = selectedAgentId == agent.id,
                                onClick = { selectedAgentId = agent.id },
                                label = { Text("${agent.name} (${agent.status})") },
                            )
                        }
                    }
                }
            }

            LabeledTextField(
                label = if (family == PrinterFamily.BambuLab) "打印机局域网 IP / 主机名" else "Moonraker 地址",
                value = host,
                onChange = { host = it },
                placeholder = if (family == PrinterFamily.BambuLab) "192.168.1.42" else "http://192.168.1.50:7125",
                enabled = !linking,
            )

            LabeledTextField(
                label = if (family == PrinterFamily.BambuLab) "局域网访问码（8 位）" else "API Key（可选）",
                value = accessCode,
                onChange = { accessCode = it },
                placeholder = if (family == PrinterFamily.BambuLab) "从打印机屏幕网络设置获取" else "留空表示无需鉴权",
                enabled = !linking,
            )

            LabeledTextField(
                label = "备注名称（可选）",
                value = name,
                onChange = { name = it },
                placeholder = if (family == PrinterFamily.BambuLab) "例如 X1C 车间-01" else "例如 Voron 2.4",
                enabled = !linking,
            )

            if (onOpenDiscovery != null) {
                TextButton(
                    onClick = onOpenDiscovery,
                    enabled = !linking,
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("使用局域网发现自动扫描设备")
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (linking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                    Text(
                        statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                StatusBanner(message = errorMessage, severity = Severity.CRITICAL)
            }

            Spacer(Modifier.height(4.dp))
            PrimaryButton(
                text = if (linking) "连接中…" else "确认连接",
                onClick = {
                    onSubmit(
                        selectedAgentId,
                        family,
                        host.trim(),
                        accessCode.trim(),
                        name.trim().takeIf { it.isNotEmpty() },
                    )
                },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
