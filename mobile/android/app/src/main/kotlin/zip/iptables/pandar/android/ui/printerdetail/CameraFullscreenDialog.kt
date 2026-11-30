package zip.iptables.pandar.android.ui.printerdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.exoplayer.ExoPlayer
import okhttp3.OkHttpClient
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.PrinterCamera

@Composable
internal fun CameraFullscreenDialog(
    cameras: List<PrinterCamera>,
    selectedCamera: PrinterCamera?,
    cameraUrl: String?,
    streamState: CameraStreamState,
    player: ExoPlayer?,
    okHttpClient: OkHttpClient,
    touchStatusText: String?,
    onSelectCamera: (String) -> Unit,
    onReload: () -> Unit,
    onRetryNow: () -> Unit,
    onStreamConnected: () -> Unit,
    onStreamError: (String) -> Unit,
    onTouchEvent: (CameraTouchAction, Double, Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val touchSupported = selectedCamera?.touchSupported == true
    var armed by remember(selectedCamera?.id) { mutableStateOf(true) }
    val aspect = parseAspectRatio(selectedCamera?.aspectRatio) ?: (16f / 9f)
    val defaultStatus = if (armed) {
        "${selectedCamera?.aspectRatio?.replace(':', '×') ?: "触屏"} · 点击或拖拽直接操控"
    } else {
        "触摸已锁定 · 点击右上角恢复触控"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090C10))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0x1FFFFFFF),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "退出全屏")
                }
                CameraSwitcherRow(
                    cameras = cameras,
                    selectedCameraId = selectedCamera?.id,
                    onSelect = onSelectCamera,
                    darkSurface = true,
                    modifier = Modifier.weight(1f),
                )
                if (touchSupported) {
                    CameraTouchToggleChip(
                        armed = armed,
                        onToggle = { armed = !armed },
                        darkSurface = true,
                    )
                }
                FilledTonalIconButton(
                    onClick = onReload,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0x1FFFFFFF),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "重载画面")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CameraStreamStatusPill(
                        state = streamState,
                        cameraName = selectedCamera?.name,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (touchSupported) Modifier.aspectRatio(aspect) else Modifier.weight(1f),
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF070A0D)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (streamState.isActiveTransport && touchSupported && !cameraUrl.isNullOrBlank()) {
                        CameraTouchStreamSurface(
                            streamUrl = cameraUrl,
                            aspectRatio = selectedCamera?.aspectRatio,
                            armed = armed && streamState.phase == CameraStreamPhase.Live,
                            retryEpoch = streamState.epoch,
                            okHttpClient = okHttpClient,
                            lockHintText = "触摸已锁定 · 点击右上角恢复触控",
                            onTouch = onTouchEvent,
                            onBufferingChanged = { },
                            onPlayingChanged = { playing ->
                                if (playing) onStreamConnected()
                            },
                            onError = { err ->
                                if (err != null) onStreamError(err)
                            },
                        )
                    } else if (streamState.isActiveTransport && player != null) {
                        CameraPlayerSurface(player = player, modifier = Modifier.fillMaxSize())
                    }

                    CameraStreamStateOverlay(
                        state = streamState,
                        hasUrl = !cameraUrl.isNullOrBlank(),
                        onStart = onReload,
                        onRetryNow = onRetryNow,
                        onStop = onDismiss,
                        showStopAction = false,
                    )
                }
            }

            if (touchSupported) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xEB181D24),
                    border = BorderStroke(1.dp, Color(0x18FFFFFF)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (streamState.phase) {
                                            CameraStreamPhase.Live -> Color(0xFF4ADE80)
                                            CameraStreamPhase.Retrying -> Color(0xFFFBBF24)
                                            CameraStreamPhase.Failed -> Color(0xFFF87171)
                                            else -> Color(0xFF94A3B8)
                                        },
                                    ),
                            )
                            Text(
                                text = touchStatusText ?: defaultStatus,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFFE2E8F0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onReload) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF8FD0E3), modifier = Modifier.size(15.dp))
                                Text(" 重连", color = Color(0xFF8FD0E3), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Text(
                            text = "FIFO 顺序队列 · 仅 Operator 以上角色可发送触屏事件",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                }
            }
        }
    }
}
