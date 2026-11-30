package zip.iptables.pandar.android.ui.printerdetail

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterCamera

@OptIn(UnstableApi::class)
@Composable
fun PrinterCameraPreview(
    printer: Printer,
    cameras: List<PrinterCamera>,
    selectedCamera: PrinterCamera?,
    cameraUrl: String?,
    touchStatusText: String?,
    okHttpClient: OkHttpClient,
    onSelectCamera: (String) -> Unit,
    onTouchEvent: (CameraTouchAction, Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val touchSupported = selectedCamera?.touchSupported == true
    var streamState by remember(printer.id) { mutableStateOf(CameraStreamState()) }
    var inlineTouchArmed by remember(printer.id, selectedCamera?.id) { mutableStateOf(false) }
    var fullscreen by remember(printer.id) { mutableStateOf(false) }

    LaunchedEffect(streamState.phase, streamState.reconnecting, streamState.secondsRemaining) {
        if (
            streamState.phase == CameraStreamPhase.Retrying &&
            !streamState.reconnecting &&
            streamState.secondsRemaining > 0
        ) {
            delay(1000L)
            streamState = streamState.onRetryTick()
        }
    }

    val player = remember(cameraUrl, streamState.isActiveTransport, streamState.epoch, touchSupported) {
        if (!streamState.isActiveTransport || touchSupported || cameraUrl.isNullOrBlank()) {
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
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> streamState = streamState.onConnected()
                        Player.STATE_ENDED -> streamState = streamState.onStreamError("视频流已断开")
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    streamState = streamState.onStreamError(
                        error.localizedMessage ?: "无法连接摄像头视频流",
                    )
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
    val showToolbar = cameras.size > 1 || touchSupported
    val defaultTouchMessage = if (inlineTouchArmed) {
        "${selectedCamera?.aspectRatio?.replace(':', '×') ?: "触屏"} · 点击或拖拽发送触屏事件"
    } else {
        "触摸已锁定（防滑动误触）· 开启触摸或全屏操作"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showToolbar) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CameraSwitcherRow(
                    cameras = cameras,
                    selectedCameraId = selectedCamera?.id,
                    onSelect = { id ->
                        streamState = streamState.onCameraSwitched()
                        onSelectCamera(id)
                    },
                    modifier = Modifier.weight(1f),
                )
                if (touchSupported) {
                    CameraTouchToggleChip(
                        armed = inlineTouchArmed,
                        onToggle = { inlineTouchArmed = !inlineTouchArmed },
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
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
                if (streamState.isActiveTransport && touchSupported && !cameraUrl.isNullOrBlank() && !fullscreen) {
                    CameraTouchStreamSurface(
                        streamUrl = cameraUrl,
                        aspectRatio = selectedCamera?.aspectRatio,
                        armed = inlineTouchArmed && streamState.phase == CameraStreamPhase.Live,
                        retryEpoch = streamState.epoch,
                        okHttpClient = okHttpClient,
                        lockHintText = "触摸已锁定 · 开启触摸或点右上角全屏操作",
                        onTouch = onTouchEvent,
                        onBufferingChanged = { },
                        onPlayingChanged = { playing ->
                            if (playing) streamState = streamState.onConnected()
                        },
                        onError = { err ->
                            if (err != null) streamState = streamState.onStreamError(err)
                        },
                    )
                } else if (streamState.isActiveTransport && player != null && !fullscreen) {
                    CameraPlayerSurface(player = player, modifier = Modifier.fillMaxSize())
                }

                if (!fullscreen) {
                    CameraStreamStateOverlay(
                        state = streamState,
                        hasUrl = !cameraUrl.isNullOrBlank(),
                        onStart = { streamState = streamState.start() },
                        onRetryNow = { streamState = streamState.retryNow() },
                        onStop = {
                            fullscreen = false
                            streamState = streamState.stop()
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CameraStreamStatusPill(
                        state = streamState,
                        cameraName = selectedCamera?.name,
                    )

                    if (streamState.phase != CameraStreamPhase.Idle) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalIconButton(
                                onClick = { streamState = streamState.reload() },
                                modifier = Modifier.size(34.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color(0x88101418),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "重载画面", modifier = Modifier.size(18.dp))
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    fullscreen = false
                                    streamState = streamState.stop()
                                },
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

                if (!touchSupported && print != null && (print.activeFileName != null || progress != null)) {
                    CameraPrintProgressOverlay(
                        print = print,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        if (touchSupported) {
            CameraTouchStatusStrip(statusText = touchStatusText ?: defaultTouchMessage)
        }
    }

    if (fullscreen && streamState.phase != CameraStreamPhase.Idle) {
        CameraFullscreenDialog(
            cameras = cameras,
            selectedCamera = selectedCamera,
            cameraUrl = cameraUrl,
            streamState = streamState,
            player = player,
            okHttpClient = okHttpClient,
            touchStatusText = touchStatusText,
            onSelectCamera = { id ->
                streamState = streamState.onCameraSwitched()
                onSelectCamera(id)
            },
            onReload = { streamState = streamState.reload() },
            onRetryNow = { streamState = streamState.retryNow() },
            onStreamConnected = { streamState = streamState.onConnected() },
            onStreamError = { err -> streamState = streamState.onStreamError(err) },
            onTouchEvent = onTouchEvent,
            onDismiss = { fullscreen = false },
        )
    }
}
