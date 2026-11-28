package zip.iptables.pandar.android.ui.agents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton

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
