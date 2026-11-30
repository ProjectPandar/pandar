package zip.iptables.pandar.android.ui.printerdetail

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.CameraTouchResult
import kotlin.math.roundToInt

internal data class CameraTouchEvent(
    val action: CameraTouchAction,
    val x: Double,
    val y: Double,
)

internal sealed interface CameraTouchStatus {
    data class Sent(val action: CameraTouchAction, val xPercent: Int, val yPercent: Int) : CameraTouchStatus
    data object Forbidden : CameraTouchStatus
    data object Failed : CameraTouchStatus
}

/**
 * Strictly FIFO single-in-flight touch dispatcher.
 * Coalesces consecutive pending [CameraTouchAction.Move] entries so slow links never build lag,
 * while guaranteeing [CameraTouchAction.Down] and [CameraTouchAction.Up] are never dropped or reordered.
 */
internal class CameraTouchDispatcher(
    private val scope: CoroutineScope,
    private val send: suspend (CameraTouchEvent) -> CameraTouchResult,
    private val onStatus: (CameraTouchStatus) -> Unit,
) {
    private val lock = Any()
    private val queue = ArrayDeque<CameraTouchEvent>()
    private var drainJob: Job? = null
    private var generation: Long = 0

    fun enqueue(action: CameraTouchAction, x: Double, y: Double) {
        val event = CameraTouchEvent(action, x.coerceIn(0.0, 1.0), y.coerceIn(0.0, 1.0))
        val shouldStart: Boolean
        val activeGen: Long
        synchronized(lock) {
            if (action == CameraTouchAction.Move && queue.lastOrNull()?.action == CameraTouchAction.Move) {
                queue[queue.lastIndex] = event
            } else {
                queue.addLast(event)
            }
            activeGen = generation
            shouldStart = drainJob?.isActive != true
            if (shouldStart) {
                drainJob = scope.launch { drain(activeGen) }
            }
        }
    }

    fun reset() {
        val jobToCancel: Job?
        synchronized(lock) {
            generation += 1
            queue.clear()
            jobToCancel = drainJob
            drainJob = null
        }
        jobToCancel?.cancel()
    }

    private suspend fun drain(expectedGeneration: Long) {
        while (true) {
            val next = synchronized(lock) {
                if (generation != expectedGeneration) return
                queue.removeFirstOrNull() ?: run {
                    drainJob = null
                    return
                }
            }
            onStatus(
                CameraTouchStatus.Sent(
                    action = next.action,
                    xPercent = (next.x * 100.0).roundToInt(),
                    yPercent = (next.y * 100.0).roundToInt(),
                ),
            )
            val result = try {
                send(next)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                CameraTouchResult.Failed
            }
            val stale = synchronized(lock) {
                if (generation != expectedGeneration) {
                    true
                } else {
                    if (result == CameraTouchResult.Forbidden) {
                        queue.clear()
                    }
                    false
                }
            }
            if (stale) return
            when (result) {
                CameraTouchResult.Sent -> Unit
                CameraTouchResult.Forbidden -> {
                    onStatus(CameraTouchStatus.Forbidden)
                    synchronized(lock) {
                        if (generation == expectedGeneration) drainJob = null
                    }
                    return
                }
                CameraTouchResult.Failed -> onStatus(CameraTouchStatus.Failed)
            }
        }
    }
}

internal data class RenderedMediaRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

internal data class ResolvedTouchCoords(
    val x: Double,
    val y: Double,
    val surfaceX: Float,
    val surfaceY: Float,
)

internal fun parseAspectRatio(aspectRatio: String?): Float? {
    if (aspectRatio.isNullOrBlank()) return null
    val parts = aspectRatio.split(':')
    if (parts.size != 2) return null
    val w = parts[0].trim().toFloatOrNull() ?: return null
    val h = parts[1].trim().toFloatOrNull() ?: return null
    return if (w > 0f && h > 0f) w / h else null
}

internal fun computeRenderedMediaRect(
    containerWidth: Float,
    containerHeight: Float,
    mediaWidth: Int,
    mediaHeight: Int,
    aspectRatio: String?,
): RenderedMediaRect {
    if (containerWidth <= 0f || containerHeight <= 0f) {
        return RenderedMediaRect(0f, 0f, 0f, 0f)
    }
    val ratio = if (mediaWidth > 0 && mediaHeight > 0) {
        mediaWidth.toFloat() / mediaHeight.toFloat()
    } else {
        parseAspectRatio(aspectRatio)
    } ?: return RenderedMediaRect(0f, 0f, containerWidth, containerHeight)

    val containerRatio = containerWidth / containerHeight
    return if (containerRatio > ratio) {
        val width = containerHeight * ratio
        RenderedMediaRect(
            left = (containerWidth - width) / 2f,
            top = 0f,
            width = width,
            height = containerHeight,
        )
    } else {
        val height = containerWidth / ratio
        RenderedMediaRect(
            left = 0f,
            top = (containerHeight - height) / 2f,
            width = containerWidth,
            height = height,
        )
    }
}

internal fun resolveTouchCoords(
    px: Float,
    py: Float,
    rect: RenderedMediaRect,
    clampOutside: Boolean = false,
): ResolvedTouchCoords? {
    if (rect.width <= 0f || rect.height <= 0f) return null
    if (!clampOutside && (px < rect.left || px > rect.left + rect.width || py < rect.top || py > rect.top + rect.height)) {
        return null
    }
    val x = ((px - rect.left) / rect.width).toDouble().coerceIn(0.0, 1.0)
    val y = ((py - rect.top) / rect.height).toDouble().coerceIn(0.0, 1.0)
    return ResolvedTouchCoords(
        x = x,
        y = y,
        surfaceX = px.coerceIn(rect.left, rect.left + rect.width),
        surfaceY = py.coerceIn(rect.top, rect.top + rect.height),
    )
}
