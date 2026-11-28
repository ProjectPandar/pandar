package zip.iptables.pandar.android.ui.printers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.DockedSearchBar
import zip.iptables.pandar.android.ui.components.EmptyStateView
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner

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
