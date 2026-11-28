package zip.iptables.pandar.android.ui.printers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.DockedSearchBar
import zip.iptables.pandar.android.ui.components.EmptyStateView
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.theme.LocalPandarStatusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintersScreen(
    state: PrintersUiState,
    onOpenPrinter: (String) -> Unit,
    onOpenJobs: () -> Unit,
    onOpenAgents: () -> Unit,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (PrinterFilter) -> Unit,
    onRefreshAgent: (String) -> Unit,
    onLinkPrinter: (agentId: String, family: PrinterFamily, host: String, accessCode: String, name: String?, onSuccess: () -> Unit) -> Unit,
    onClearLinkFeedback: () -> Unit,
) {
    var showLinkSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    onClearLinkFeedback()
                    showLinkSheet = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("连接打印机") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && state.printers.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "search") {
                    DockedSearchBar(
                        query = state.searchQuery,
                        onQueryChange = onSearchChange,
                        placeholder = "搜索打印机、序列号或型号",
                        trailing = {
                            LiveDotChip(
                                liveState = state.liveState,
                                tenantName = state.tenantDisplayName,
                            )
                        },
                    )
                }

                item(key = "hero") {
                    FleetHeroCard(state = state)
                }

                if (state.error != null) {
                    item(key = "error") {
                        StatusBanner(
                            message = state.error,
                            severity = Severity.CRITICAL,
                            actionLabel = "重试",
                            onAction = onRefresh,
                        )
                    }
                }

                if (state.attentionItems.isNotEmpty()) {
                    item(key = "attention") {
                        AttentionCard(
                            items = state.attentionItems,
                            onOpenPrinter = onOpenPrinter,
                            onOpenJobs = onOpenJobs,
                            onRefreshAgent = onRefreshAgent,
                        )
                    }
                }

                item(key = "filters") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PrinterFilter.entries) { filter ->
                            val selected = state.filter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterChange(filter) },
                                label = { Text(filter.label) },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }

                when {
                    state.loading && state.printers.isEmpty() -> {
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
                    state.printers.isEmpty() -> {
                        item(key = "empty") {
                            EmptyStateView(
                                icon = Icons.Default.Print,
                                title = "还没有连接任何打印机",
                                subtitle = "通过已配对的 Pandar Agent 接入 Bambu Lab 或 Klipper / Moonraker 设备。",
                                primaryActionLabel = "连接打印机",
                                onPrimaryAction = {
                                    onClearLinkFeedback()
                                    showLinkSheet = true
                                },
                                secondaryActionLabel = "管理与配对 Agent",
                                onSecondaryAction = onOpenAgents,
                            )
                        }
                    }
                    state.filteredPrinters.isEmpty() -> {
                        item(key = "empty-filter") {
                            EmptyStateView(
                                icon = Icons.Default.Print,
                                title = "没有匹配的打印机",
                                subtitle = "尝试清空搜索词或切换到「全部」视图。",
                                primaryActionLabel = "查看全部设备",
                                onPrimaryAction = {
                                    onSearchChange("")
                                    onFilterChange(PrinterFilter.ALL)
                                },
                            )
                        }
                    }
                    else -> {
                        item(key = "list-header") {
                            SectionSubheader(
                                title = "机队设备 (${state.filteredPrinters.size})",
                            )
                        }
                        items(state.filteredPrinters, key = { it.id }) { printer ->
                            PrinterCard(
                                printer = printer,
                                onClick = { onOpenPrinter(printer.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLinkSheet) {
        LinkPrinterSheet(
            agents = state.agents,
            linking = state.linking,
            statusMessage = state.linkMessage,
            errorMessage = state.linkError,
            onDismiss = { showLinkSheet = false },
            onOpenDiscovery = {
                showLinkSheet = false
                onOpenAgents()
            },
            onSubmit = { agentId, family, host, accessCode, name ->
                onLinkPrinter(agentId, family, host, accessCode, name) {
                    showLinkSheet = false
                }
            },
        )
    }
}

@Composable
private fun LiveDotChip(liveState: LiveState, tenantName: String?) {
    val statusColors = LocalPandarStatusColors.current
    val dotColor = when (liveState) {
        LiveState.CONNECTED -> statusColors.success
        LiveState.CONNECTING -> statusColors.warning
        LiveState.DISCONNECTED -> statusColors.critical
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = tenantName?.takeIf { it.isNotBlank() } ?: when (liveState) {
                    LiveState.CONNECTED -> "实时"
                    LiveState.CONNECTING -> "连接中"
                    LiveState.DISCONNECTED -> "离线"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FleetHeroCard(state: PrintersUiState) {
    TonalCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "机队概览",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
                Text(
                    text = "${state.onlinePrinters} / ${state.printers.size} 台在线",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "打印中 ${state.printingPrinters} 台",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "Agent ${state.connectedAgents}/${state.agents.size} 在线",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
private fun AttentionCard(
    items: List<AttentionItem>,
    onOpenPrinter: (String) -> Unit,
    onOpenJobs: () -> Unit,
    onRefreshAgent: (String) -> Unit,
) {
    val statusColors = LocalPandarStatusColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionSubheader(title = "需要关注 (${items.size})")
        TonalCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = 0.dp,
        ) {
            items.forEachIndexed { index, item ->
                val isCritical = item.severity == Severity.CRITICAL
                val iconTint = if (isCritical) statusColors.critical else statusColors.warning
                val iconBg = if (isCritical) statusColors.criticalContainer else statusColors.warningContainer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            when (item) {
                                is AttentionItem.PrinterAlert -> onOpenPrinter(item.printerId)
                                is AttentionItem.JobAlert -> onOpenJobs()
                                is AttentionItem.AgentOffline -> onRefreshAgent(item.agentId)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(iconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isCritical) Icons.Default.Error else Icons.Default.Warning,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    when (item) {
                        is AttentionItem.AgentOffline -> TextButton(
                            onClick = { onRefreshAgent(item.agentId) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("刷新")
                        }
                        else -> Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (index < items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                }
            }
        }
    }
}
