package zip.iptables.pandar.android.ui.printerdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun CameraStreamStatusPill(
    state: CameraStreamState,
    cameraName: String?,
    modifier: Modifier = Modifier,
) {
    val labelName = cameraName?.takeIf { it.isNotBlank() }
    val containerColor = when (state.phase) {
        CameraStreamPhase.Retrying -> Color(0xD178350F)
        CameraStreamPhase.Failed -> Color(0xD67F1D1D)
        else -> Color(0x99101418)
    }
    val borderColor = when (state.phase) {
        CameraStreamPhase.Retrying -> Color(0x80FBBF24)
        CameraStreamPhase.Failed -> Color(0x80F87171)
        else -> Color(0x1AFFFFFF)
    }
    val dotColor = when (state.phase) {
        CameraStreamPhase.Idle -> Color(0xFF94A3B8)
        CameraStreamPhase.Connecting -> Color(0xFF38BDF8)
        CameraStreamPhase.Live -> Color(0xFF4ADE80)
        CameraStreamPhase.Retrying -> Color(0xFFFBBF24)
        CameraStreamPhase.Failed -> Color(0xFFF87171)
    }
    val textColor = when (state.phase) {
        CameraStreamPhase.Retrying -> Color(0xFFFEF3C7)
        CameraStreamPhase.Failed -> Color(0xFFFEE2E2)
        else -> Color.White
    }
    val label = when (state.phase) {
        CameraStreamPhase.Idle -> if (labelName != null) "$labelName · 待开启" else "摄像头 · 待开启"
        CameraStreamPhase.Connecting -> "连接中..."
        CameraStreamPhase.Live -> if (labelName != null) "LIVE · $labelName" else "LIVE"
        CameraStreamPhase.Retrying -> "重试中 ${state.attempt}/$MAX_CAMERA_RETRIES"
        CameraStreamPhase.Failed -> "连接失败"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
internal fun CameraStreamStateOverlay(
    state: CameraStreamState,
    hasUrl: Boolean,
    onStart: () -> Unit,
    onRetryNow: () -> Unit,
    onStop: () -> Unit,
    showStopAction: Boolean = true,
) {
    when (state.phase) {
        CameraStreamPhase.Live -> Unit
        CameraStreamPhase.Idle -> CameraPlaceholder(hasUrl = hasUrl, onStart = onStart)
        CameraStreamPhase.Connecting -> CameraConnectingOverlay(showStopAction = showStopAction, onStop = onStop)
        CameraStreamPhase.Retrying -> CameraRetryingOverlay(
            state = state,
            showStopAction = showStopAction,
            onRetryNow = onRetryNow,
            onStop = onStop,
        )
        CameraStreamPhase.Failed -> CameraFailedOverlay(
            state = state,
            showStopAction = showStopAction,
            onRetryNow = onRetryNow,
            onStop = onStop,
        )
    }
}

@Composable
private fun CameraConnectingOverlay(
    showStopAction: Boolean,
    onStop: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC70B0E12)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = "正在连接摄像头画面...",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
            )
            if (showStopAction) {
                OutlinedButton(
                    onClick = onStop,
                    border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Default.VideocamOff, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(" 取消", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun CameraRetryingOverlay(
    state: CameraStreamState,
    showStopAction: Boolean,
    onRetryNow: () -> Unit,
    onStop: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD60E1216)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0x38F59E0B),
                border = BorderStroke(1.dp, Color(0x6BFBBF24)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFFFCD34D),
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "自动重试中 · 第 ${state.attempt}/$MAX_CAMERA_RETRIES 次",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFCD34D),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                text = "视频流中断，正在自动重连",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (state.reconnecting) {
                    "正在尝试重新建立连接..."
                } else {
                    "将于 ${state.secondsRemaining}s 后自动重连"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFCBD5E1),
            )
            state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            CameraOverlayActionRow(
                primaryLabel = "立即重试",
                showStopAction = showStopAction,
                onPrimary = onRetryNow,
                onStop = onStop,
            )
        }
    }
}

@Composable
private fun CameraFailedOverlay(
    state: CameraStreamState,
    showStopAction: Boolean,
    onRetryNow: () -> Unit,
    onStop: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE00E1216)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0x38EF4444),
                border = BorderStroke(1.dp, Color(0x73F87171)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Default.WifiOff,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "已重试 $MAX_CAMERA_RETRIES/$MAX_CAMERA_RETRIES 次",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFCA5A5),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                text = "无法连接摄像头视频流",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = state.errorMessage ?: "请检查网络连接或打印机状态后重新尝试",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFCBD5E1),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            CameraOverlayActionRow(
                primaryLabel = "重新连接",
                showStopAction = showStopAction,
                onPrimary = onRetryNow,
                onStop = onStop,
            )
        }
    }
}

@Composable
private fun CameraOverlayActionRow(
    primaryLabel: String,
    showStopAction: Boolean,
    onPrimary: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(
            onClick = onPrimary,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = Color(0xFFDCE5EE),
                contentColor = Color(0xFF1F2933),
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(" $primaryLabel", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
        if (showStopAction) {
            OutlinedButton(
                onClick = onStop,
                border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Default.VideocamOff, contentDescription = null, modifier = Modifier.size(14.dp))
                Text(" 关闭画面", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun CameraPlaceholder(
    hasUrl: Boolean,
    onStart: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF182026), Color(0xFF0F1418)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!hasUrl) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.VideocamOff, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(28.dp))
                Text("暂无摄像头流地址", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = onStart,
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0x33FFFFFF),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "播放实时画面", modifier = Modifier.size(28.dp))
                }
                Text("点击加载实时摄像头画面", style = MaterialTheme.typography.labelMedium, color = Color(0xFFCBD5E1))
            }
        }
    }
}
