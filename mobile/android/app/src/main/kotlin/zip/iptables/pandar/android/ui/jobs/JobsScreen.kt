package zip.iptables.pandar.android.ui.jobs

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.Job
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.ConfirmAlertDialog
import zip.iptables.pandar.android.ui.components.DockedSearchBar
import zip.iptables.pandar.android.ui.components.EmptyStateView
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.components.formatBytes
import zip.iptables.pandar.android.ui.components.formatRemainingMinutes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobsScreen(
    state: JobsUiState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (JobFilter) -> Unit,
    onRetry: (String) -> Unit,
    onReprint: (String) -> Unit,
    onDeleteJob: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenDispatch: () -> Unit,
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("打印任务") },
                actions = {
                    if (state.jobs.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearConfirm = true },
                            enabled = !state.clearingHistory,
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "清除历史记录")
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onOpenDispatch,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("派发任务") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && state.jobs.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "search") {
                    DockedSearchBar(
                        query = state.searchQuery,
                        onQueryChange = onSearchChange,
                        placeholder = "搜索切片文件名、设备或状态",
                    )
                }

                item(key = "filters") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(JobFilter.entries) { filter ->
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

                if (!state.toast.isNullOrBlank()) {
                    item(key = "toast") {
                        StatusBanner(message = state.toast, severity = Severity.INFO)
                    }
                }
                if (!state.error.isNullOrBlank()) {
                    item(key = "error") {
                        StatusBanner(
                            message = state.error,
                            severity = Severity.CRITICAL,
                            actionLabel = "重试",
                            onAction = onRefresh,
                        )
                    }
                }

                when {
                    state.loading && state.jobs.isEmpty() -> {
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
                    state.jobs.isEmpty() -> {
                        item(key = "empty") {
                            EmptyStateView(
                                icon = Icons.Default.Layers,
                                title = "暂无打印任务",
                                subtitle = "上传 .3mf 或 .gcode 切片文件并直接下发到任意在线打印机。",
                                primaryActionLabel = "派发首个任务",
                                onPrimaryAction = onOpenDispatch,
                            )
                        }
                    }
                    state.filteredJobs.isEmpty() -> {
                        item(key = "empty-filter") {
                            EmptyStateView(
                                icon = Icons.Default.Layers,
                                title = "没有符合条件的任务",
                                subtitle = "调整筛选条件或搜索关键词以查看其他任务。",
                                primaryActionLabel = "显示全部任务",
                                onPrimaryAction = {
                                    onSearchChange("")
                                    onFilterChange(JobFilter.ALL)
                                },
                            )
                        }
                    }
                    else -> {
                        items(state.filteredJobs, key = { it.id }) { job ->
                            JobCard(
                                job = job,
                                printerName = state.printersById[job.printerId]?.name ?: job.printerId.take(8),
                                busy = state.inFlightId == job.id,
                                onRetry = { onRetry(job.id) },
                                onReprint = { onReprint(job.id) },
                                onDelete = { onDeleteJob(job.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        ConfirmAlertDialog(
            title = "清除历史任务记录？",
            message = "将删除所有已完成、失败或已取消的历史记录，正在进行中的任务会被保留。",
            confirmText = "确认清除",
            icon = Icons.Default.DeleteSweep,
            destructive = true,
            onConfirm = {
                showClearConfirm = false
                onClearHistory()
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JobCard(
    job: Job,
    printerName: String,
    busy: Boolean,
    onRetry: () -> Unit,
    onReprint: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember(job.id) { mutableStateOf(false) }
    val errorText = job.error ?: job.print.error
    val progress = job.print.progressPercent
    val showRetry = job.status.equals("failed", ignoreCase = true) ||
        job.status.equals("stalled", ignoreCase = true) ||
        job.print.status.equals("failed", ignoreCase = true)

    TonalCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = { expanded = !expanded },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.artifact.filename,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Print,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$printerName · ${formatBytes(job.artifact.sizeBytes)} · ${job.createdAt.take(16).replace('T', ' ')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            StatusPill(job.status)
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        if (progress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { (progress.coerceIn(0, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                )
                val meta = buildList {
                    add("$progress%")
                    if (job.print.currentLayer != null && job.print.totalLayers != null && job.print.totalLayers > 0) {
                        add("第 ${job.print.currentLayer}/${job.print.totalLayers} 层")
                    }
                    formatRemainingMinutes(job.print.remainingTimeMinutes)?.let { add("剩余 $it") }
                }.joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (!errorText.isNullOrBlank()) {
            StatusBanner(message = errorText, severity = Severity.CRITICAL)
        }

        if (job.materialSummary.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                job.materialSummary.forEach { summary ->
                    AssistChip(onClick = {}, label = { Text(summary, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "任务 ID: ${job.id.take(12)} · 指令状态: ${job.commandStatus} · 打印状态: ${job.print.status}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showRetry) {
                        FilledTonalButton(
                            onClick = onRetry,
                            enabled = !busy,
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("重试")
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onReprint,
                            enabled = !busy,
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("再次打印")
                        }
                    }
                    OutlinedButton(
                        onClick = onDelete,
                        enabled = !busy,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("删除记录")
                    }
                }
            }
        }
    }
}
