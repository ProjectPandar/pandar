package zip.iptables.pandar.android.ui.printerdetail

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import zip.iptables.pandar.android.domain.model.PrinterCamera
import zip.iptables.pandar.android.domain.model.PrinterPrint
import zip.iptables.pandar.android.ui.components.formatRemainingMinutes

@OptIn(UnstableApi::class)
@Composable
internal fun CameraPlayerSurface(player: ExoPlayer, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                this.player = player
            }
        },
        update = { view ->
            if (view.player !== player) {
                view.player = player
            }
        },
    )
}

@Composable
internal fun CameraSwitcherRow(
    cameras: List<PrinterCamera>,
    selectedCameraId: String?,
    onSelect: (String) -> Unit,
    darkSurface: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (cameras.size <= 1) return
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cameras.forEach { camera ->
            val selected = camera.id == selectedCameraId
            val colors = if (darkSurface) {
                FilterChipDefaults.filterChipColors(
                    containerColor = Color(0x14FFFFFF),
                    labelColor = Color(0xFFCBD5E1),
                    iconColor = Color(0xFFCBD5E1),
                    selectedContainerColor = Color(0xFF2C6473),
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = Color.White,
                )
            } else {
                FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            FilterChip(
                selected = selected,
                onClick = { onSelect(camera.id) },
                label = { Text(camera.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        imageVector = if (camera.touchSupported) Icons.Default.TouchApp else Icons.Default.Videocam,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                colors = colors,
            )
        }
    }
}

@Composable
internal fun CameraTouchToggleChip(
    armed: Boolean,
    onToggle: () -> Unit,
    darkSurface: Boolean = false,
) {
    val colors = if (darkSurface) {
        FilterChipDefaults.filterChipColors(
            containerColor = Color(0x14FFFFFF),
            labelColor = Color(0xFFCBD5E1),
            iconColor = Color(0xFFCBD5E1),
            selectedContainerColor = Color(0xFF2C6473),
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White,
        )
    } else {
        FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
    FilterChip(
        selected = armed,
        onClick = onToggle,
        label = { Text(if (armed) "触摸已开启" else "开启触摸", maxLines = 1) },
        leadingIcon = {
            Icon(
                imageVector = if (armed) Icons.Default.LockOpen else Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
            )
        },
        colors = colors,
    )
}

@Composable
internal fun CameraTouchStatusStrip(
    statusText: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Text(
                    text = "低延迟 · FIFO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
internal fun CameraPrintProgressOverlay(
    print: PrinterPrint,
    modifier: Modifier = Modifier,
) {
    val progress = print.progressPercent
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xCC0D1115)),
                ),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = print.activeFileName ?: "打印进度",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val rightMeta = buildList {
                if (progress != null) add("$progress%")
                if (print.currentLayer != null && print.totalLayers != null && print.totalLayers > 0) {
                    add("${print.currentLayer}/${print.totalLayers}层")
                }
                formatRemainingMinutes(print.remainingTimeMinutes)?.let { add("剩 $it") }
            }.joinToString(" · ")
            if (rightMeta.isNotEmpty()) {
                Text(
                    text = rightMeta,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFE2E8F0),
                )
            }
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { (progress.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50)),
                color = Color(0xFF8FD0E3),
                trackColor = Color(0x44FFFFFF),
            )
        }
    }
}

@Composable
internal fun CameraPlaceholder(
    hasUrl: Boolean,
    streamEnabled: Boolean,
    error: String?,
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
        } else if (!streamEnabled && error == null) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(15.dp))
                    Text("点击加载实时摄像头画面", style = MaterialTheme.typography.labelMedium, color = Color(0xFFCBD5E1))
                }
            }
        }
    }
}
