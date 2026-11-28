package zip.iptables.pandar.android.ui.agents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.domain.status.statusMeta
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.StatusPill
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.theme.LocalPandarStatusColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onBack: () -> Unit,
    onRerun: () -> Unit,
) {
    val statusColors = LocalPandarStatusColors.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Column {
                        Text("连通性诊断", style = MaterialTheme.typography.titleMedium)
                        Text(
                            state.serialNumber,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRerun, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "重新诊断")
                    }
                },
            )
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
            if (state.loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            "正在通过 Agent 执行 MQTT / FTPS / RTSP 连通性检查…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                return@Column
            }

            if (!state.error.isNullOrBlank()) {
                StatusBanner(
                    message = state.error,
                    severity = Severity.CRITICAL,
                    actionLabel = "重试",
                    onAction = onRerun,
                )
            }

            val result = state.result ?: return@Column
            val passedCount = result.checks.count { statusMeta(it.status).severity == Severity.SUCCESS }
            val issueCount = result.checks.size - passedCount

            // Hero Summary
            TonalCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${result.checks.size} 项检查完成",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "通过 $passedCount 项 · 异常 $issueCount 项",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                    StatusPill(result.overall)
                }
                val deviceMeta = listOfNotNull(result.model, result.host, result.serialNumber).joinToString(" · ")
                if (deviceMeta.isNotEmpty()) {
                    Text(
                        text = deviceMeta,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                }
            }

            // Checks list
            SectionSubheader(title = "诊断检查项")
            TonalCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = 0.dp,
            ) {
                result.checks.forEachIndexed { idx, check ->
                    val sev = statusMeta(check.status).severity
                    val rowBg = when (sev) {
                        Severity.CRITICAL -> statusColors.criticalContainer.copy(alpha = 0.45f)
                        Severity.WARNING -> statusColors.warningContainer.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val icon = when (sev) {
                        Severity.SUCCESS -> Icons.Default.CheckCircle
                        Severity.WARNING -> Icons.Default.Warning
                        else -> Icons.Default.Error
                    }
                    val tint = when (sev) {
                        Severity.SUCCESS -> statusColors.success
                        Severity.WARNING -> statusColors.warning
                        else -> statusColors.critical
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    check.id,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                                StatusPill(check.status)
                            }
                            Text(
                                check.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (!check.details.isNullOrBlank()) {
                                Text(
                                    check.details,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                        .padding(8.dp),
                                )
                            }
                        }
                    }
                    if (idx < result.checks.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                    }
                }
            }

            result.compatibility?.let { compat ->
                SectionSubheader(title = "设备能力与协议画像")
                TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        compat.normalizedModel?.let { AssistChip(onClick = {}, label = { Text("型号 $it") }) }
                        compat.externalStorage?.let { AssistChip(onClick = {}, label = { Text("存储 $it") }) }
                        compat.ftpsTls12Cap?.let {
                            AssistChip(onClick = {}, label = { Text(if (it) "FTPS TLS 1.2 上限" else "标准 FTPS TLS") })
                        }
                        compat.features.forEach { (k, v) ->
                            AssistChip(onClick = {}, label = { Text("$k: $v") })
                        }
                    }
                }
            }
        }
    }
}
