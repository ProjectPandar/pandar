package zip.iptables.pandar.android.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.BuildConfig
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.domain.model.AppLanguage
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.domain.model.ThemeMode
import zip.iptables.pandar.android.ui.components.ConfirmAlertDialog
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TonalCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onRenameWorkspace: (String) -> Unit,
    onUpdateHubUrl: (String) -> Unit,
    onReconnectLive: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenAccessSecurity: () -> Unit,
    onSignOut: () -> Unit,
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var showHubDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val workspaceName = state.whoami?.tenantDisplayName
        ?: state.snapshot.tenantName?.takeIf { it.isNotBlank() }
        ?: state.snapshot.tenantId?.take(12)
        ?: "默认工作空间"
    val roleLabel = state.whoami?.effectiveRole ?: state.whoami?.user?.role ?: "member"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(title = { Text("设置与工作空间") })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.toast.isNullOrBlank()) {
                StatusBanner(message = state.toast, severity = Severity.INFO)
            }
            if (!state.error.isNullOrBlank()) {
                StatusBanner(message = state.error, severity = Severity.CRITICAL)
            }

            // Workspace section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSubheader(title = "当前工作空间")
                TonalCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentPadding = 0.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                workspaceName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                buildString {
                                    state.whoami?.tenantSlug?.let { append("$it · ") }
                                    append("角色 $roleLabel")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { showRenameDialog = true }, enabled = !state.busy) {
                            Icon(Icons.Default.Edit, contentDescription = "重命名工作空间")
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    SettingsNavRow(
                        icon = Icons.Default.Group,
                        title = "成员与邀请链接",
                        subtitle = "管理团队角色与加入邀请",
                        onClick = onOpenUsers,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    SettingsNavRow(
                        icon = Icons.Default.Security,
                        title = "访问令牌与审计日志",
                        subtitle = "API Token 轮换、吊销与操作审计",
                        onClick = onOpenAccessSecurity,
                    )
                }
            }

            // Hub Connection section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSubheader(title = "Hub 连接与实时通道")
                TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("服务器地址", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                state.snapshot.hubBaseUrl ?: "未配置",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { showHubDialog = true }) { Text("修改") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val liveRaw = when (state.liveState) {
                            LiveState.CONNECTED -> "online"
                            LiveState.CONNECTING -> "queued"
                            LiveState.DISCONNECTED -> "offline"
                        }
                        val liveLabel = when (state.liveState) {
                            LiveState.CONNECTED -> "WebSocket 实时已连接"
                            LiveState.CONNECTING -> "正在重连…"
                            LiveState.DISCONNECTED -> "实时通道已断开"
                        }
                        StatusPill(rawStatus = liveRaw, overrideLabel = liveLabel)
                        OutlinedButton(onClick = onReconnectLive, shape = RoundedCornerShape(50)) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("重连")
                        }
                    }
                }
            }

            // Appearance & Language
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSubheader(title = "外观与语言")
                TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text("深色模式", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val themes = listOf(
                        ThemeMode.SYSTEM to "跟随系统",
                        ThemeMode.LIGHT to "浅色",
                        ThemeMode.DARK to "深色",
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        themes.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = state.snapshot.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, themes.size),
                                label = { Text(label) },
                            )
                        }
                    }

                    Text("界面语言", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val langs = listOf(
                        AppLanguage.SYSTEM to "跟随系统",
                        AppLanguage.ZH to "简体中文",
                        AppLanguage.EN to "English",
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        langs.forEachIndexed { idx, (lang, label) ->
                            SegmentedButton(
                                selected = state.snapshot.language == lang,
                                onClick = { onSetLanguage(lang) },
                                shape = SegmentedButtonDefaults.itemShape(idx, langs.size),
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            // Account section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSubheader(title = "账号与版本")
                TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                state.whoami?.user?.displayName
                                    ?: state.snapshot.userName
                                    ?: state.identitySubject
                                    ?: "已登录用户",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                state.whoami?.user?.email
                                    ?: state.identityIssuer
                                    ?: "Pandar Mobile Session",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("退出当前账号")
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        var nameInput by remember(workspaceName) { mutableStateOf(workspaceName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            icon = { Icon(Icons.Default.Edit, contentDescription = null) },
            title = { Text("重命名工作空间") },
            shape = RoundedCornerShape(28.dp),
            text = {
                LabeledTextField(
                    label = "工作空间名称",
                    value = nameInput,
                    onChange = { nameInput = it },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRenameDialog = false
                        onRenameWorkspace(nameInput)
                    },
                    enabled = nameInput.isNotBlank(),
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("取消") }
            },
        )
    }

    if (showHubDialog) {
        var urlInput by remember(state.snapshot.hubBaseUrl) { mutableStateOf(state.snapshot.hubBaseUrl.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showHubDialog = false },
            icon = { Icon(Icons.Default.Cloud, contentDescription = null) },
            title = { Text("修改 Hub 地址") },
            shape = RoundedCornerShape(28.dp),
            text = {
                LabeledTextField(
                    label = "Hub URL",
                    value = urlInput,
                    onChange = { urlInput = it },
                    placeholder = "https://pandar.example.com",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showHubDialog = false
                        onUpdateHubUrl(urlInput)
                    },
                    enabled = urlInput.isNotBlank(),
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showHubDialog = false }) { Text("取消") }
            },
        )
    }

    if (showSignOutConfirm) {
        ConfirmAlertDialog(
            title = "退出当前账号？",
            message = "退出后将清除本机保存的访问令牌，你可以随时重新通过浏览器登录。",
            confirmText = "退出登录",
            icon = Icons.AutoMirrored.Filled.Logout,
            destructive = true,
            onConfirm = {
                showSignOutConfirm = false
                onSignOut()
            },
            onDismiss = { showSignOutConfirm = false },
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
