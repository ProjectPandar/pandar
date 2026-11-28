package zip.iptables.pandar.android.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.domain.model.TenantToken
import zip.iptables.pandar.android.ui.components.ConfirmAlertDialog
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.components.copyToClipboard

private val AVAILABLE_SCOPES = listOf(
    "printers:read",
    "printers:write",
    "jobs:read",
    "jobs:write",
    "agents:read",
    "agents:write",
    "audit:read",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccessSecurityScreen(
    state: AccessSecurityUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCreateToken: (name: String, scopes: List<String>, expiresAt: String?) -> Unit,
    onRotateToken: (String) -> Unit,
    onRevokeToken: (String) -> Unit,
    onClearCreatedToken: () -> Unit,
) {
    val context = LocalContext.current
    var showCreateSheet by remember { mutableStateOf(false) }
    var revokingToken by remember { mutableStateOf<TenantToken?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text("访问令牌与审计") },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("新建令牌") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!state.toast.isNullOrBlank()) {
                item(key = "toast") { StatusBanner(message = state.toast, severity = Severity.INFO) }
            }
            if (!state.tokensError.isNullOrBlank()) {
                item(key = "tok-err") { StatusBanner(message = state.tokensError, severity = Severity.CRITICAL) }
            }

            if (state.loading && state.tokens.isEmpty() && state.auditEvents.isEmpty()) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                item(key = "tokens-header") {
                    SectionSubheader(title = "租户 API 令牌 (${state.tokens.size})")
                }
                if (state.tokens.isEmpty()) {
                    item(key = "tokens-empty") {
                        TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Text(
                                "尚未创建 API 令牌，可用于 CLI、CI/CD 或第三方自动化集成。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(state.tokens, key = { it.id }) { token ->
                        TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(token.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        buildString {
                                            append("创建于 ${token.createdAt.take(16).replace('T', ' ')}")
                                            token.lastUsedAt?.let { append(" · 最近使用 ${it.take(10)}") }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusPill(
                                    rawStatus = if (token.isActive) "online" else "cancelled",
                                    overrideLabel = if (token.isActive) "有效" else "已吊销",
                                )
                            }
                            if (token.scopes.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    token.scopes.forEach { scope ->
                                        AssistChip(onClick = {}, label = { Text(scope, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }
                            }
                            if (token.isActive) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onRotateToken(token.id) },
                                        enabled = !state.busy,
                                        shape = RoundedCornerShape(50),
                                    ) { Text("轮换") }
                                    TextButton(
                                        onClick = { revokingToken = token },
                                        enabled = !state.busy,
                                    ) { Text("吊销", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }

                item(key = "audit-header") {
                    SectionSubheader(title = "近期审计事件 (${state.auditEvents.size})")
                }
                if (!state.auditError.isNullOrBlank()) {
                    item(key = "audit-err") { StatusBanner(message = state.auditError, severity = Severity.WARNING) }
                }
                item(key = "audit-card") {
                    TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, contentPadding = 0.dp) {
                        if (state.auditEvents.isEmpty()) {
                            Text(
                                "暂无审计日志。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        } else {
                            state.auditEvents.forEachIndexed { idx, event ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            event.action,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                        Text(
                                            event.createdAt.take(16).replace('T', ' '),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        listOfNotNull(
                                            event.actorType,
                                            "${event.targetType}${event.targetId?.let { ":${it.take(8)}" }.orEmpty()}",
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (idx < state.auditEvents.lastIndex) {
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
        }
    }

    if (showCreateSheet) {
        CreateTokenSheet(
            busy = state.busy,
            onDismiss = { showCreateSheet = false },
            onCreate = { name, scopes ->
                showCreateSheet = false
                onCreateToken(name, scopes, null)
            },
        )
    }

    state.createdToken?.let { created ->
        AlertDialog(
            onDismissRequest = onClearCreatedToken,
            icon = { Icon(Icons.Default.Key, contentDescription = null) },
            title = { Text("令牌「${created.tenantToken.name}」") },
            shape = RoundedCornerShape(28.dp),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("请立即妥善保存下方明文令牌，关闭窗口后将无法再次查看。")
                    Text(
                        text = created.plaintextToken,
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
                Button(onClick = {
                    copyToClipboard(context, "Pandar Tenant Token", created.plaintextToken)
                    onClearCreatedToken()
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("复制并关闭")
                }
            },
        )
    }

    revokingToken?.let { token ->
        ConfirmAlertDialog(
            title = "吊销令牌「${token.name}」？",
            message = "吊销后使用该令牌的客户端将立即失去访问权限。",
            confirmText = "确认吊销",
            icon = Icons.Default.Key,
            destructive = true,
            onConfirm = {
                val id = token.id
                revokingToken = null
                onRevokeToken(id)
            },
            onDismiss = { revokingToken = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CreateTokenSheet(
    busy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, scopes: List<String>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var selectedScopes by remember { mutableStateOf(setOf("printers:read", "jobs:read", "jobs:write")) }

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
            Text("新建 API 令牌", style = MaterialTheme.typography.titleLarge)
            LabeledTextField(
                label = "令牌名称",
                value = name,
                onChange = { name = it },
                placeholder = "例如：CI 自动切片上传",
                enabled = !busy,
            )
            Text("权限范围（Scopes）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AVAILABLE_SCOPES.forEach { scope ->
                    val checked = scope in selectedScopes
                    FilterChip(
                        selected = checked,
                        onClick = {
                            selectedScopes = if (checked) selectedScopes - scope else selectedScopes + scope
                        },
                        label = { Text(scope, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
            PrimaryButton(
                text = if (busy) "创建中…" else "生成令牌",
                onClick = { onCreate(name.trim(), selectedScopes.toList()) },
                enabled = !busy && name.isNotBlank() && selectedScopes.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
