package zip.iptables.pandar.android.ui.printerdetail

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import okhttp3.OkHttpClient
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.ui.components.formatRemainingMinutes

@OptIn(UnstableApi::class)
@Composable
fun PrinterCameraPreview(
    printer: Printer,
    cameraUrl: String?,
    okHttpClient: OkHttpClient,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var streamEnabled by remember(printer.id) { mutableStateOf(false) }
    var retryEpoch by remember(printer.id) { mutableIntStateOf(0) }
    var isBuffering by remember(printer.id) { mutableStateOf(false) }
    var isPlaying by remember(printer.id) { mutableStateOf(false) }
    var streamError by remember(printer.id) { mutableStateOf<String?>(null) }
    var fullscreen by remember { mutableStateOf(false) }

    val player = remember(cameraUrl, streamEnabled, retryEpoch) {
        if (!streamEnabled || cameraUrl.isNullOrBlank()) {
            null
        } else {
            val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    volume = 0f
                    playWhenReady = true
                    setMediaItem(MediaItem.fromUri(cameraUrl))
                    prepare()
                }
        }
    }

    DisposableEffect(player) {
        if (player == null) {
            isBuffering = false
            isPlaying = false
            onDispose { }
        } else {
            isBuffering = true
            streamError = null
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        streamError = null
                    }
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlayerError(error: PlaybackException) {
                    isBuffering = false
                    isPlaying = false
                    streamError = error.localizedMessage ?: "无法连接摄像头视频流"
                }
            }
            player.addListener(listener)
            onDispose {
                player.removeListener(listener)
                player.release()
            }
        }
    }

    val print = printer.print
    val progress = print?.progressPercent

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF101418),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            if (player != null && !fullscreen) {
                CameraPlayerSurface(player = player, modifier = Modifier.fillMaxSize())
            } else {
                CameraPlaceholder(
                    hasUrl = !cameraUrl.isNullOrBlank(),
                    streamEnabled = streamEnabled,
                    error = streamError,
                    onStart = {
                        streamError = null
                        streamEnabled = true
                        retryEpoch += 1
                    },
                )
            }

            if (isBuffering && streamError == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                }
            }

            if (streamError != null && streamEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xB80E1216)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(20.dp),
                    ) {
                        Icon(
                            Icons.Default.VideocamOff,
                            contentDescription = null,
                            tint = Color(0xFFF2B8B5),
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = streamError ?: "视频流中断",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = {
                            streamError = null
                            retryEpoch += 1
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(" 重试", color = Color.White)
                        }
                    }
                }
            }

            // Top overlay: LIVE badge + fullscreen / stop buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0x99101418),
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
                                .background(if (isPlaying) Color(0xFF4ADE80) else Color(0xFF94A3B8)),
                        )
                        Text(
                            text = if (isPlaying) "LIVE" else if (streamEnabled) "连接中" else "摄像头",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (streamEnabled && player != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalIconButton(
                            onClick = { streamEnabled = false },
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0x88101418),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Default.VideocamOff, contentDescription = "关闭画面", modifier = Modifier.size(18.dp))
                        }
                        FilledTonalIconButton(
                            onClick = { fullscreen = true },
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0x88101418),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "全屏", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Bottom print progress overlay
            if (print?.activeFileName != null || progress != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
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
                            text = print?.activeFileName ?: "打印进度",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        val rightMeta = buildList {
                            if (progress != null) add("$progress%")
                            if (print?.currentLayer != null && print.totalLayers != null && print.totalLayers > 0) {
                                add("${print.currentLayer}/${print.totalLayers}层")
                            }
                            formatRemainingMinutes(print?.remainingTimeMinutes)?.let { add("剩 $it") }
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
        }
    }

    if (fullscreen && player != null) {
        CameraFullscreenDialog(player = player, onDismiss = { fullscreen = false })
    }
}
