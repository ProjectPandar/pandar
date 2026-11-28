package zip.iptables.pandar.android.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.CreatedJoinLink
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.domain.model.TenantUser
import zip.iptables.pandar.android.ui.components.ConfirmAlertDialog
import zip.iptables.pandar.android.ui.components.DockedSearchBar
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.components.copyToClipboard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(
    state: UsersUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onRoleFilterChange: (RoleFilter) -> Unit,
    onUpdateRole: (userId: String, role: String) -> Unit,
    onRemoveUser: (userId: String) -> Unit,
    onCreateJoinLink: (role: String, email: String?, expiresSec: Long, maxUses: Int) -> Unit,
    onClearCreatedLink: () -> Unit,
    onRevokeJoinLink: (linkId: String) -> Unit,
) {
    val context = LocalContext.current
    var editingUser by remember { mutableStateOf<TenantUser?>(null) }
    var deletingUser by remember { mutableStateOf<TenantUser?>(null) }
    var showCreateInvite by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text("成员与邀请") },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateInvite = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("创建邀请") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "search") {
                DockedSearchBar(
                    query = state.searchQuery,
                    onQueryChange = onSearchChange,
                    placeholder = "搜索成员姓名或邮箱",
                )
            }

            item(key = "filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RoleFilter.entries) { filter ->
                        val selected = state.roleFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onRoleFilterChange(filter) },
                            label = { Text(filter.label) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                        )
                    }
                }
            }

            if (!state.toast.isNullOrBlank()) {
                item(key = "toast") { StatusBanner(message = state.toast, severity = Severity.INFO) }
            }
            if (!state.usersError.isNullOrBlank()) {
                item(key = "users-err") { StatusBanner(message = state.usersError, severity = Severity.CRITICAL) }
            }

            if (state.loading && state.users.isEmpty()) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                item(key = "members-header") {
                    SectionSubheader(title = "工作空间成员 (${state.filteredUsers.size})")
                }
                item(key = "members-card") {
                    TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, contentPadding = 0.dp) {
                        if (state.filteredUsers.isEmpty()) {
                            Text(
                                "暂无匹配的成员。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        } else {
                            state.filteredUsers.forEachIndexed { idx, user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            user.displayName.ifBlank { user.email },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${user.email} · ${user.role}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(onClick = { editingUser = user }, enabled = !state.busy) {
                                        Icon(Icons.Default.Edit, contentDescription = "修改角色", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { deletingUser = user }, enabled = !state.busy) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "移除成员",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                if (idx < state.filteredUsers.lastIndex) {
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

            item(key = "links-header") {
                SectionSubheader(title = "邀请链接 (${state.joinLinks.size})")
            }

            if (!state.linksError.isNullOrBlank()) {
                item(key = "links-err") { StatusBanner(message = state.linksError, severity = Severity.WARNING) }
            }

            item(key = "links-card") {
                TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, contentPadding = 0.dp) {
                    if (state.joinLinks.isEmpty()) {
                        Text(
                            "暂无邀请链接。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        state.joinLinks.forEachIndexed { idx, link ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "角色 ${link.role} · 已用 ${link.usedCount}/${link.maxUses}",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        listOfNotNull(
                                            link.emailConstraint?.let { "限 $it" },
                                            "截止 ${link.expiresAt.take(16).replace('T', ' ')}",
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusPill(
                                    rawStatus = if (link.isActive) "online" else "cancelled",
                                    overrideLabel = if (link.isActive) "有效" else "已失效",
                                )
                                if (link.isActive) {
                                    TextButton(onClick = { onRevokeJoinLink(link.id) }, enabled = !state.busy) {
                                        Text("撤销", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            if (idx < state.joinLinks.lastIndex) {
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

    editingUser?.let { user ->
        val roles = listOf("admin", "operator", "viewer")
        var selectedRole by remember(user.id) { mutableStateOf(user.role.lowercase()) }
        AlertDialog(
            onDismissRequest = { editingUser = null },
            icon = { Icon(Icons.Default.Edit, contentDescription = null) },
            title = { Text("修改成员角色") },
            shape = RoundedCornerShape(28.dp),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(user.displayName.ifBlank { user.email }, style = MaterialTheme.typography.bodyMedium)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        roles.forEachIndexed { idx, r ->
                            SegmentedButton(
                                selected = selectedRole == r,
                                onClick = { selectedRole = r },
                                shape = SegmentedButtonDefaults.itemShape(idx, roles.size),
                                label = { Text(r) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val uid = user.id
                    editingUser = null
                    onUpdateRole(uid, selectedRole)
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingUser = null }) { Text("取消") }
            },
        )
    }

    deletingUser?.let { user ->
        ConfirmAlertDialog(
            title = "移除成员？",
            message = "移除「${user.displayName.ifBlank { user.email }}」后，该用户将失去当前工作空间的访问权限。",
            confirmText = "确认移除",
            icon = Icons.Default.Delete,
            destructive = true,
            onConfirm = {
                val uid = user.id
                deletingUser = null
                onRemoveUser(uid)
            },
            onDismiss = { deletingUser = null },
        )
    }

    if (showCreateInvite) {
        CreateJoinLinkSheet(
            busy = state.busy,
            created = state.createdLink,
            onDismiss = {
                showCreateInvite = false
                onClearCreatedLink()
            },
            onCreate = onCreateJoinLink,
            onCopyToken = { token -> copyToClipboard(context, "Pandar Join Token", token) },
        )
    }
}
