package zip.iptables.pandar.android.ui.agents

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.domain.model.DiscoveredPrinter
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.ConfirmAlertDialog
import zip.iptables.pandar.android.ui.components.EmptyStateView
import zip.iptables.pandar.android.ui.components.LabeledTextField
import zip.iptables.pandar.android.ui.components.PrimaryButton
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.components.copyToClipboard
import zip.iptables.pandar.android.ui.printers.LinkPrinterSheet

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgentsScreen(
    state: AgentsUiState,
    onRefresh: () -> Unit,
    onDiscover: (String) -> Unit,
    onRefreshAgentPrinters: (String) -> Unit,
    onCreatePairing: (String) -> Unit,
    onClearCreatedPairing: () -> Unit,
    onRotateCredential: (Agent) -> Unit,
    onClearRotatedCredential: () -> Unit,
    onDeleteAgent: (String) -> Unit,
    onLinkPrinter: (agentId: String, family: PrinterFamily, host: String, accessCode: String, name: String?, onSuccess: () -> Unit) -> Unit,
    onClearLinkFeedback: () -> Unit,
    onOpenDiagnostics: (agentId: String, serialNumber: String) -> Unit,
) {
    val context = LocalContext.current
    var showPairSheet by remember { mutableStateOf(false) }
    var agentToDelete by remember { mutableStateOf<Agent?>(null) }
    var prefillDiscovery by remember { mutableStateOf<DiscoveredPrinter?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("Agent 与局域网") },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showPairSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("配对 Agent") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && state.agents.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!state.toast.isNullOrBlank()) {
                    item(key = "toast") {
                        StatusBanner(message = state.toast, severity = Severity.INFO)
                    }
                }
                if (!state.error.isNullOrBlank()) {
                    item(key = "error") {
                        StatusBanner(message = state.error, severity = Severity.CRITICAL)
                    }
                }

                when {
                    state.loading && state.agents.isEmpty() -> {
                        item(key = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    state.agents.isEmpty() -> {
                        item(key = "empty") {
                            EmptyStateView(
                                icon = Icons.Default.Dns,
                                title = "还没有配对的 Agent",
                                subtitle = "在局域网主机或树莓派上部署 pandar-agent，并生成配对凭证接入 Hub。",
                                primaryActionLabel = "生成配对凭证",
                                onPrimaryAction = { showPairSheet = true },
                            )
                        }
                    }
                    else -> {
                        item(key = "agents-header") {
                            SectionSubheader(title = "已配对 Agent (${state.agents.size})")
                        }
                        items(state.agents, key = { it.id }) { agent ->
                            val linkedCount = state.printers.count { it.agentId == agent.id }
                            val isScanning = state.discoveringAgentId == agent.id
                            val isBusy = state.busyAgentId == agent.id
                            TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            agent.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            "关联 $linkedCount 台设备 · ID ${agent.id.take(8)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    StatusPill(agent.status)
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = { onDiscover(agent.id) },
                                        enabled = !isScanning && !isBusy,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        if (isScanning) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.size(4.dp))
                                        Text(if (isScanning) "扫描中…" else "局域网发现")
                                    }
                                    OutlinedButton(
                                        onClick = { onRefreshAgentPrinters(agent.id) },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("同步")
                                    }
                                    OutlinedButton(
                                        onClick = { onRotateCredential(agent) },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("轮换密钥")
                                    }
                                    TextButton(
                                        onClick = { agentToDelete = agent },
                                        enabled = !isBusy,
                                    ) {
                                        Text("移除", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.discoveredPrinters.isNotEmpty()) {
                    item(key = "discovered-header") {
                        SectionSubheader(title = "局域网发现的设备 (${state.discoveredPrinters.size})")
                    }
                    item(key = "discovered-card") {
                        TonalCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentPadding = 0.dp,
                        ) {
                            state.discoveredPrinters.forEachIndexed { idx, device ->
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
                                        onClick = {
                                            onClearLinkFeedback()
                                            prefillDiscovery = device
                                        },
                                        shape = RoundedCornerShape(50),
                                    ) { Text("接入") }
                                }
                                if (idx < state.discoveredPrinters.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.printers.isNotEmpty()) {
                    item(key = "diag-header") {
                        SectionSubheader(title = "设备连通性诊断")
                    }
                    item(key = "diag-card") {
                        TonalCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentPadding = 0.dp,
                        ) {
                            state.printers.forEachIndexed { idx, printer ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            printer.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${printer.family.label} · ${printer.serialNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenDiagnostics(printer.agentId, printer.serialNumber) },
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("诊断")
                                    }
                                }
                                if (idx < state.printers.lastIndex) {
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

    if (showPairSheet) {
        PairAgentSheet(
            inFlight = state.pairingInFlight,
            created = state.createdPairing,
            onDismiss = {
                showPairSheet = false
                onClearCreatedPairing()
            },
            onCreate = onCreatePairing,
            onCopyEnv = { env -> copyToClipboard(context, "Pandar Agent Env", env) },
        )
    }

    state.rotatedCredential?.let { (agentName, credential) ->
        AlertDialog(
            onDismissRequest = onClearRotatedCredential,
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
                Button(onClick = {
                    copyToClipboard(context, "Agent Credential", credential)
                    onClearRotatedCredential()
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("复制并关闭")
                }
            },
        )
    }

    agentToDelete?.let { agent ->
        ConfirmAlertDialog(
            title = "移除 Agent「${agent.name}」？",
            message = "移除后该主机将断开与 Hub 的连接，如需恢复需重新配对。",
            confirmText = "确认移除",
            icon = Icons.Default.Delete,
            destructive = true,
            onConfirm = {
                val id = agent.id
                agentToDelete = null
                onDeleteAgent(id)
            },
            onDismiss = { agentToDelete = null },
        )
    }

    prefillDiscovery?.let { device ->
        LinkPrinterSheet(
            agents = state.agents,
            linking = state.linking,
            statusMessage = state.linkMessage,
            errorMessage = state.linkError,
            initialFamily = device.suggestedFamily,
            initialAgentId = state.discoveredForAgentId,
            initialHost = device.host,
            initialName = device.name ?: device.model.orEmpty(),
            onDismiss = { prefillDiscovery = null },
            onSubmit = { agentId, family, host, accessCode, name ->
                onLinkPrinter(agentId, family, host, accessCode, name) {
                    prefillDiscovery = null
                }
            },
        )
    }
}
