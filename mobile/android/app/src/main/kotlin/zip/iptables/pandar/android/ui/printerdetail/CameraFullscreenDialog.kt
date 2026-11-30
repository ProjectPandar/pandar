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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
    player: ExoPlayer?,
    okHttpClient: OkHttpClient,
    touchStatusText: String?,
    onSelectCamera: (String) -> Unit,
    onTouchEvent: (CameraTouchAction, Double, Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val touchSupported = selectedCamera?.touchSupported == true
    var armed by remember(selectedCamera?.id) { mutableStateOf(true) }
    var retryEpoch by remember(selectedCamera?.id) { mutableIntStateOf(0) }
    var isBuffering by remember(selectedCamera?.id, retryEpoch) { mutableStateOf(touchSupported) }
    var isPlaying by remember(selectedCamera?.id, retryEpoch) { mutableStateOf(false) }
    var streamError by remember(selectedCamera?.id, retryEpoch) { mutableStateOf<String?>(null) }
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
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (touchSupported && !cameraUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF070A0D)),
                    ) {
                        CameraTouchStreamSurface(
                            streamUrl = cameraUrl,
                            aspectRatio = selectedCamera?.aspectRatio,
                            armed = armed,
                            retryEpoch = retryEpoch,
                            okHttpClient = okHttpClient,
                            lockHintText = "触摸已锁定 · 点击右上角恢复触控",
                            onTouch = onTouchEvent,
                            onBufferingChanged = { isBuffering = it },
                            onPlayingChanged = { isPlaying = it },
                            onError = { streamError = it },
                        )
                        if (isBuffering && streamError == null) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        if (streamError != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xB80E1216)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(streamError ?: "视频流中断", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { retryEpoch += 1 }) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Text(" 重连", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                } else if (player != null) {
                    CameraPlayerSurface(player = player, modifier = Modifier.fillMaxSize())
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
                                    .background(if (isPlaying) Color(0xFF4ADE80) else Color(0xFF94A3B8)),
                            )
                            Text(
                                text = touchStatusText ?: defaultStatus,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFFE2E8F0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { retryEpoch += 1 }) {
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
