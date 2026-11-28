package zip.iptables.pandar.android.ui.printers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.theme.LocalPandarStatusColors

@Composable
internal fun LiveDotChip(liveState: LiveState, tenantName: String?) {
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
internal fun FleetHeroCard(state: PrintersUiState) {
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
internal fun AttentionCard(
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
