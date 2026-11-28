package zip.iptables.pandar.android.ui.agents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.domain.model.DiscoveredPrinter
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton
import zip.iptables.pandar.android.ui.components.TonalCard

@Composable
internal fun DiscoveredPrintersCard(
    devices: List<DiscoveredPrinter>,
    onAdopt: (DiscoveredPrinter) -> Unit,
) {
    TonalCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = 0.dp,
    ) {
        devices.forEachIndexed { idx, device ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name ?: device.model ?: device.host,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(
                            device.host,
                            device.serialNumber,
                            device.source,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = { onAdopt(device) },
                    shape = RoundedCornerShape(50),
                ) { Text("接入") }
            }
            if (idx < devices.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
            }
        }
    }
}

@Composable
internal fun RotatedCredentialDialog(
    agentName: String,
    credential: String,
    onDismiss: () -> Unit,
    onCopyAndClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Key, contentDescription = null) },
        title = { Text("新凭证已生成") },
        shape = RoundedCornerShape(28.dp),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("请更新「$agentName」主机上的凭证，此凭证仅展示一次。")
                Text(
                    text = credential,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(10.dp),
                )
            }
        },
        confirmButton = {
            Button(onClick = onCopyAndClose) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("复制并关闭")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PairAgentSheet(
    inFlight: Boolean,
    created: AgentPairingBundle?,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    onCopyEnv: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }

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
            Text("配对新 Agent", style = MaterialTheme.typography.titleLarge)
            if (created == null) {
                LabeledTextField(
                    label = "Agent 名称",
                    value = name,
                    onChange = { name = it },
                    placeholder = "例如：车间主机 / 实验室树莓派",
                    enabled = !inFlight,
                )
                PrimaryButton(
                    text = if (inFlight) "生成中…" else "生成配对环境变量",
                    onClick = { onCreate(name.trim()) },
                    enabled = !inFlight && name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    "已创建「${created.agent.name}」。将下方环境变量写入目标主机的 .env 后启动 pandar-agent：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = created.agentEnv,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(12.dp),
                )
                PrimaryButton(
                    text = "复制环境变量",
                    onClick = { onCopyEnv(created.agentEnv) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
