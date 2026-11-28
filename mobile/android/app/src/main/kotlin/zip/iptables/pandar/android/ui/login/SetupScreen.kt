package zip.iptables.pandar.android.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.ui.res.painterResource
import zip.iptables.pandar.android.R
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.domain.model.HubProbeResult
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.theme.LocalPandarStatusColors

@Composable
fun SetupScreen(
    initialHubUrl: String,
    onProbeHub: suspend (String) -> HubProbeResult,
    onSaveHubUrl: (String) -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    var hubUrl by remember(initialHubUrl) { mutableStateOf(initialHubUrl) }
    var probing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<HubProbeResult?>(null) }
    val scope = rememberCoroutineScope()
    val statusColors = LocalPandarStatusColors.current

    Scaffold(containerColor = MaterialTheme.colorScheme.surface) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_pandar_logo),
                    contentDescription = "Pandar",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("连接到 Pandar Hub", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "输入你的自托管 Pandar Hub 地址以同步打印机机队、任务与实时遥测。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                LabeledTextField(
                    label = "Hub 服务器地址",
                    value = hubUrl,
                    onChange = {
                        hubUrl = it
                        probeResult = null
                    },
                    placeholder = "https://pandar.example.com",
                    supportingText = "支持 HTTPS 公网地址或局域网 HTTP 地址",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                probing = true
                                probeResult = onProbeHub(hubUrl.trim())
                                probing = false
                            }
                        },
                        enabled = hubUrl.isNotBlank() && !probing,
                        shape = RoundedCornerShape(50),
                    ) {
                        if (probing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.size(8.dp))
                        }
                        Text(if (probing) "探测中…" else "测试连接")
                    }
                    Text(
                        text = "检查 /api/v1/auth/status",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                probeResult?.let { result ->
                    if (result.reachable) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(statusColors.successContainer)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = statusColors.success,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Hub 连接正常",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = statusColors.success,
                                )
                                val authSummary = when {
                                    result.externalAuthEnabled && result.externalAuthReady ->
                                        "外部 SSO 登录已就绪"
                                    result.externalAuthEnabled ->
                                        "外部 SSO 已启用但尚未就绪"
                                    else ->
                                        "未启用外部 SSO，请检查 Hub 登录配置"
                                }
                                Text(
                                    authSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColors.success,
                                )
                            }
                        }
                    } else {
                        StatusBanner(
                            message = result.error ?: "无法连接到 Hub",
                            severity = Severity.CRITICAL,
                        )
                    }
                }
            }

            TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text("安全提示", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    "登录将通过系统浏览器完成 OAuth / PKCE 授权，不会在客户端保存你的密码。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    text = "保存并继续",
                    onClick = { onSaveHubUrl(hubUrl.trim()) },
                    enabled = hubUrl.isNotBlank() && !probing,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onCancel != null) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("返回登录")
                    }
                }
            }
        }
    }
}
