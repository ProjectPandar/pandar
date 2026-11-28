package zip.iptables.pandar.android.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.CreatedJoinLink
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateJoinLinkSheet(
    busy: Boolean,
    created: CreatedJoinLink?,
    onDismiss: () -> Unit,
    onCreate: (role: String, email: String?, expiresSec: Long, maxUses: Int) -> Unit,
    onCopyToken: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var role by remember { mutableStateOf("operator") }
    var email by remember { mutableStateOf("") }
    var expiresSec by remember { mutableLongStateOf(86400L) }
    var maxUsesText by remember { mutableStateOf("1") }

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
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
            Text("创建工作空间邀请", style = MaterialTheme.typography.titleLarge)
            if (created == null) {
                val roles = listOf("admin", "operator", "viewer")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    roles.forEachIndexed { idx, r ->
                        SegmentedButton(
                            selected = role == r,
                            onClick = { role = r },
                            shape = SegmentedButtonDefaults.itemShape(idx, roles.size),
                            label = { Text(r) },
                        )
                    }
                }
                LabeledTextField(
                    label = "限定邮箱（可选）",
                    value = email,
                    onChange = { email = it },
                    placeholder = "留空允许任意邮箱加入",
                )
                val expiries = listOf(3600L to "1 小时", 86400L to "24 小时", 604800L to "7 天")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    expiries.forEachIndexed { idx, (sec, label) ->
                        SegmentedButton(
                            selected = expiresSec == sec,
                            onClick = { expiresSec = sec },
                            shape = SegmentedButtonDefaults.itemShape(idx, expiries.size),
                            label = { Text(label) },
                        )
                    }
                }
                LabeledTextField(
                    label = "最大使用次数",
                    value = maxUsesText,
                    onChange = { maxUsesText = it.filter(Char::isDigit) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                PrimaryButton(
                    text = if (busy) "创建中…" else "生成邀请令牌",
                    onClick = {
                        onCreate(
                            role,
                            email.trim().takeIf { it.isNotEmpty() },
                            expiresSec,
                            (maxUsesText.toIntOrNull() ?: 1).coerceAtLeast(1),
                        )
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text("邀请令牌已创建（仅显示一次）：", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = created.plaintextToken,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(12.dp),
                )
                PrimaryButton(
                    text = "复制邀请令牌",
                    onClick = { onCopyToken(created.plaintextToken) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
