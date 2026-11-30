package zip.iptables.pandar.android.ui.printerdetail

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import java.util.concurrent.TimeUnit

private const val TOUCH_MOVE_THROTTLE_MS = 50L
private const val RIPPLE_DURATION_MS = 420L

private data class TouchRippleMark(
    val id: Long,
    val x: Float,
    val y: Float,
    val createdAtMs: Long,
)

@Composable
internal fun CameraTouchStreamSurface(
    streamUrl: String,
    aspectRatio: String?,
    armed: Boolean,
    retryEpoch: Int,
    okHttpClient: OkHttpClient,
    lockHintText: String,
    onTouch: (CameraTouchAction, Double, Double) -> Unit,
    onBufferingChanged: (Boolean) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onError: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var frame by remember(streamUrl, retryEpoch) { mutableStateOf<ImageBitmap?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val ripples = remember { mutableStateListOf<TouchRippleMark>() }
    var nextRippleId by remember { mutableLongStateOf(0L) }
    var rippleTick by remember { mutableLongStateOf(0L) }

    val latestOnTouch by rememberUpdatedState(onTouch)
    val latestOnBuffering by rememberUpdatedState(onBufferingChanged)
    val latestOnPlaying by rememberUpdatedState(onPlayingChanged)
    val latestOnError by rememberUpdatedState(onError)

    val streamClient = remember(okHttpClient) {
        okHttpClient.newBuilder()
            .readTimeout(0L, TimeUnit.MILLISECONDS)
            .build()
    }

    LaunchedEffect(ripples.size) {
        while (ripples.isNotEmpty()) {
            val now = System.currentTimeMillis()
            ripples.removeAll { now - it.createdAtMs >= RIPPLE_DURATION_MS }
            rippleTick = now
            delay(16L)
        }
    }

    LaunchedEffect(streamUrl, retryEpoch) {
        latestOnBuffering(true)
        latestOnPlaying(false)
        latestOnError(null)
        val request = Request.Builder()
            .url(streamUrl)
            .header("Cache-Control", "no-store")
            .build()
        val call = streamClient.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion {
            call.cancel()
        }
        try {
            withContext(Dispatchers.IO) {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        error("无法连接触控画面（HTTP ${response.code}）")
                    }
                    val body = response.body ?: error("摄像头响应体为空")
                    val boundary = MultipartFrameReader.parseBoundary(response.header("Content-Type"))
                    MultipartFrameReader.readFrames(
                        stream = body.byteStream(),
                        boundary = boundary,
                        isActive = { isActive },
                    ) { bytes ->
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        if (decoded != null) {
                            frame = decoded
                            latestOnBuffering(false)
                            latestOnPlaying(true)
                            latestOnError(null)
                        }
                    }
                }
            }
            if (isActive) {
                latestOnPlaying(false)
                latestOnBuffering(false)
                latestOnError("触控视频流已断开")
            }
        } catch (error: CancellationException) {
            call.cancel()
            throw error
        } catch (error: Throwable) {
            call.cancel()
            if (isActive) {
                latestOnBuffering(false)
                latestOnPlaying(false)
                latestOnError(error.localizedMessage ?: "无法连接触控画面")
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    val mediaWidth = frame?.width ?: 0
    val mediaHeight = frame?.height ?: 0
    val renderedRect = remember(containerSize, mediaWidth, mediaHeight, aspectRatio) {
        computeRenderedMediaRect(
            containerWidth = containerSize.width.toFloat(),
            containerHeight = containerSize.height.toFloat(),
            mediaWidth = mediaWidth,
            mediaHeight = mediaHeight,
            aspectRatio = aspectRatio,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070A0D))
            .onSizeChanged { containerSize = it }
            .pointerInput(armed, renderedRect) {
                if (!armed) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val downCoords = resolveTouchCoords(down.position.x, down.position.y, renderedRect)
                        ?: return@awaitEachGesture
                    down.consume()
                    val now = System.currentTimeMillis()
                    nextRippleId += 1
                    ripples.add(TouchRippleMark(nextRippleId, downCoords.surfaceX, downCoords.surfaceY, now))
                    latestOnTouch(CameraTouchAction.Down, downCoords.x, downCoords.y)

                    var lastMoveAt = now
                    var lastX = down.position.x
                    var lastY = down.position.y

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                        lastX = change.position.x
                        lastY = change.position.y
                        if (!change.pressed || event.type == PointerEventType.Release) {
                            change.consume()
                            val upCoords = resolveTouchCoords(lastX, lastY, renderedRect, clampOutside = true)
                            if (upCoords != null) {
                                latestOnTouch(CameraTouchAction.Up, upCoords.x, upCoords.y)
                            }
                            break
                        }
                        change.consume()
                        val moveAt = System.currentTimeMillis()
                        if (moveAt - lastMoveAt >= TOUCH_MOVE_THROTTLE_MS) {
                            val moveCoords = resolveTouchCoords(lastX, lastY, renderedRect, clampOutside = true)
                            if (moveCoords != null) {
                                lastMoveAt = moveAt
                                latestOnTouch(CameraTouchAction.Move, moveCoords.x, moveCoords.y)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        frame?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = "交互式打印机屏幕",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (ripples.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val now = maxOf(rippleTick, System.currentTimeMillis())
                ripples.forEach { mark ->
                    val progress = ((now - mark.createdAtMs).toFloat() / RIPPLE_DURATION_MS).coerceIn(0f, 1f)
                    val alpha = 1f - progress
                    val radius = (10f + 22f * progress).dp.toPx()
                    drawCircle(
                        color = Color(0xFFFB7185).copy(alpha = 0.22f * alpha),
                        radius = radius,
                        center = Offset(mark.x, mark.y),
                    )
                    drawCircle(
                        color = Color(0xFFFB7185).copy(alpha = 0.92f * alpha),
                        radius = radius,
                        center = Offset(mark.x, mark.y),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }

        if (!armed) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp, start = 12.dp, end = 12.dp),
                shape = RoundedCornerShape(50),
                color = Color(0xD10B0E12),
                border = BorderStroke(1.dp, Color(0x29FFFFFF)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color(0xFFE2E8F0),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = lockHintText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE2E8F0),
                    )
                }
            }
        }
    }
}
