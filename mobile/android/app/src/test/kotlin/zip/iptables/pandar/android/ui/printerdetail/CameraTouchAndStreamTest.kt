package zip.iptables.pandar.android.ui.printerdetail

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import zip.iptables.pandar.android.data.remote.appJson
import zip.iptables.pandar.android.data.remote.dto.CameraTouchActionDto
import zip.iptables.pandar.android.data.remote.dto.CameraTouchRequestDto
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.CameraTouchResult
import zip.iptables.pandar.android.domain.model.PandarState
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterCamera
import zip.iptables.pandar.android.domain.model.PrinterFamily
import java.io.ByteArrayInputStream

@OptIn(ExperimentalCoroutinesApi::class)
class CameraTouchAndStreamTest {

    @Test
    fun `touch dispatcher serializes in strict FIFO order and coalesces queued moves`() = runTest {
        val dispatched = mutableListOf<CameraTouchEvent>()
        val gates = mutableListOf<CompletableDeferred<CameraTouchResult>>()
        val statuses = mutableListOf<CameraTouchStatus>()

        val dispatcher = CameraTouchDispatcher(
            scope = this,
            send = { event ->
                dispatched.add(event)
                val gate = CompletableDeferred<CameraTouchResult>()
                gates.add(gate)
                gate.await()
            },
            onStatus = { statuses.add(it) },
        )

        // Enqueue down, two moves, and up while the first request (down) is still in flight.
        dispatcher.enqueue(CameraTouchAction.Down, 0.1, 0.5)
        advanceUntilIdle()
        assertEquals(1, dispatched.size)
        assertEquals(CameraTouchAction.Down, dispatched[0].action)

        dispatcher.enqueue(CameraTouchAction.Move, 0.2, 0.5)
        dispatcher.enqueue(CameraTouchAction.Move, 0.8, 0.5)
        dispatcher.enqueue(CameraTouchAction.Up, 0.8, 0.5)
        advanceUntilIdle()

        // Only down is in flight; move & up must wait strictly in order.
        assertEquals(1, dispatched.size)

        // Complete down -> coalesced latest move (0.8) runs next, skipping stale move (0.2).
        gates.removeAt(0).complete(CameraTouchResult.Sent)
        advanceUntilIdle()
        assertEquals(2, dispatched.size)
        assertEquals(CameraTouchEvent(CameraTouchAction.Move, 0.8, 0.5), dispatched[1])

        // Complete move -> up runs last.
        gates.removeAt(0).complete(CameraTouchResult.Sent)
        advanceUntilIdle()
        assertEquals(3, dispatched.size)
        assertEquals(CameraTouchEvent(CameraTouchAction.Up, 0.8, 0.5), dispatched[2])

        gates.removeAt(0).complete(CameraTouchResult.Sent)
        advanceUntilIdle()
        assertEquals(3, dispatched.size)
        assertEquals(3, statuses.size)
    }

    @Test
    fun `touch dispatcher clears remaining queue on forbidden response`() = runTest {
        val dispatched = mutableListOf<CameraTouchEvent>()
        val statuses = mutableListOf<CameraTouchStatus>()
        val gate = CompletableDeferred<CameraTouchResult>()

        val dispatcher = CameraTouchDispatcher(
            scope = this,
            send = { event ->
                dispatched.add(event)
                gate.await()
            },
            onStatus = { statuses.add(it) },
        )

        dispatcher.enqueue(CameraTouchAction.Down, 0.5, 0.5)
        dispatcher.enqueue(CameraTouchAction.Up, 0.5, 0.5)
        advanceUntilIdle()
        assertEquals(1, dispatched.size)

        gate.complete(CameraTouchResult.Forbidden)
        advanceUntilIdle()
        assertEquals(1, dispatched.size)
        assertEquals(CameraTouchStatus.Forbidden, statuses.last())
    }

    @Test
    fun `rendered media rect maps pillarboxed 480x320 coordinates accurately`() {
        // 16:9 container (1600x900) containing a 480:320 (3:2) screen -> 1350x900 centered with 125px bars.
        val rect = computeRenderedMediaRect(
            containerWidth = 1600f,
            containerHeight = 900f,
            mediaWidth = 480,
            mediaHeight = 320,
            aspectRatio = "480:320",
        )
        assertEquals(125f, rect.left, 0.01f)
        assertEquals(0f, rect.top, 0.01f)
        assertEquals(1350f, rect.width, 0.01f)
        assertEquals(900f, rect.height, 0.01f)

        // Outside the rendered screen on the left black bar -> rejected on down, clamped on move/up.
        assertNull(resolveTouchCoords(50f, 450f, rect, clampOutside = false))
        val clamped = resolveTouchCoords(50f, 450f, rect, clampOutside = true)!!
        assertEquals(0.0, clamped.x, 1e-6)
        assertEquals(0.5, clamped.y, 1e-6)

        val center = resolveTouchCoords(800f, 450f, rect, clampOutside = false)!!
        assertEquals(0.5, center.x, 1e-6)
        assertEquals(0.5, center.y, 1e-6)
    }

    @Test
    fun `multipart frame reader decodes PNG and JPEG frames with and without Content-Length`() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2)
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x11, 0x22, 0xFF.toByte(), 0xD9.toByte())
        val payload = buildList<Byte> {
            addAll("--frame\r\nContent-Type: image/png\r\nContent-Length: ${pngBytes.size}\r\n\r\n".toByteArray().toList())
            addAll(pngBytes.toList())
            addAll("\r\n--frame\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray().toList())
            addAll(jpegBytes.toList())
            addAll("\r\n--frame--\r\n".toByteArray().toList())
        }.toByteArray()

        val frames = mutableListOf<ByteArray>()
        assertEquals("frame", MultipartFrameReader.parseBoundary("multipart/x-mixed-replace; boundary=frame"))
        MultipartFrameReader.readFrames(ByteArrayInputStream(payload), boundary = "frame") {
            frames.add(it)
        }

        assertEquals(2, frames.size)
        assertArrayEquals(pngBytes, frames[0])
        assertArrayEquals(jpegBytes, frames[1])
    }

    @Test
    fun `camera touch request encodes exact contract JSON and detail state switches dynamic cameras`() {
        val encoded = appJson.encodeToString(
            CameraTouchRequestDto(action = CameraTouchActionDto.DOWN, x = 0.5, y = 0.25),
        )
        assertEquals("""{"action":"down","x":0.5,"y":0.25}""", encoded)

        val cameras = listOf(
            PrinterCamera("cam-case", "case", "16:9", touchSupported = false),
            PrinterCamera("cam-gui", "gui", "480:320", touchSupported = true),
        )
        val domain = PandarState(
            sessionGeneration = 1,
            hasSession = true,
            printers = listOf(
                Printer(
                    id = "p1",
                    tenantId = "t1",
                    agentId = "a1",
                    serialNumber = "U1",
                    family = PrinterFamily.Moonraker,
                    name = "Index U1",
                    model = "Snapmaker U1",
                    status = "idle",
                    lastSeenAt = "2026-11-30T10:00:00Z",
                    createdAt = "2026-11-30T00:00:00Z",
                    nozzleTemperatures = emptyList(),
                    activeNozzle = null,
                    bedTemperatureCelsius = null,
                    bedTargetTemperatureCelsius = null,
                    chamberTemperatureCelsius = null,
                    chamberLightOn = true,
                    cameras = cameras,
                    materials = null,
                ),
            ),
        )

        val defaultState = printerDetailUiState(
            domain = domain,
            printerId = "p1",
            request = PrinterDetailRequestState(sessionGeneration = 1, loading = false),
            cameraUrlBuilder = { id, mjpeg -> "${if (mjpeg) "camera.mjpeg" else "camera.mp4"}?camera_id=$id" },
        )
        assertEquals("cam-case", defaultState.selectedCamera?.id)
        assertEquals("camera.mp4?camera_id=cam-case", defaultState.cameraStreamUrl)

        val guiState = printerDetailUiState(
            domain = domain,
            printerId = "p1",
            request = PrinterDetailRequestState(sessionGeneration = 1, loading = false, selectedCameraId = "cam-gui"),
            cameraUrlBuilder = { id, mjpeg -> "${if (mjpeg) "camera.mjpeg" else "camera.mp4"}?camera_id=$id" },
        )
        assertEquals("cam-gui", guiState.selectedCamera?.id)
        assertEquals("camera.mjpeg?camera_id=cam-gui", guiState.cameraStreamUrl)
    }

    @Test
    fun `camera stream state requires manual start, backs off on network error, recovers, and fails after max retries`() {
        var state = CameraStreamState()
        assertEquals(CameraStreamPhase.Idle, state.phase)
        assertEquals(false, state.isActiveTransport)

        // Switching camera while idle does not auto-start streaming.
        state = state.onCameraSwitched()
        assertEquals(CameraStreamPhase.Idle, state.phase)
        assertEquals(false, state.isActiveTransport)

        // Manual start enters Connecting.
        state = state.start()
        assertEquals(CameraStreamPhase.Connecting, state.phase)
        assertEquals(true, state.isActiveTransport)

        // First network error enters Retrying (1/5, 1s backoff) and releases transport during countdown.
        state = state.onStreamError("HTTP/2 protocol error")
        assertEquals(CameraStreamPhase.Retrying, state.phase)
        assertEquals(1, state.attempt)
        assertEquals(1, state.secondsRemaining)
        assertEquals(false, state.isActiveTransport)

        // Countdown tick reaches 0 -> reconnecting transport becomes active with bumped epoch.
        val epochBeforeReconnect = state.epoch
        state = state.onRetryTick()
        assertEquals(CameraStreamPhase.Retrying, state.phase)
        assertEquals(true, state.reconnecting)
        assertEquals(true, state.isActiveTransport)
        assertEquals(epochBeforeReconnect + 1, state.epoch)

        // Successful playback resets attempt counter and enters Live.
        state = state.onConnected()
        assertEquals(CameraStreamPhase.Live, state.phase)
        assertEquals(0, state.attempt)
        assertNull(state.errorMessage)

        // Exhaust all 5 backoff attempts (1, 2, 4, 8, 15s), then fail.
        for ((index, expectedDelay) in CAMERA_RETRY_BACKOFF_SECONDS.withIndex()) {
            state = state.onStreamError("stream reset")
            assertEquals(CameraStreamPhase.Retrying, state.phase)
            assertEquals(index + 1, state.attempt)
            assertEquals(expectedDelay, state.secondsRemaining)
            state = state.retryNow()
            assertEquals(true, state.isActiveTransport)
        }
        state = state.onStreamError("stream reset")
        assertEquals(CameraStreamPhase.Failed, state.phase)
        assertEquals(MAX_CAMERA_RETRIES, state.attempt)
        assertEquals(false, state.isActiveTransport)

        // Manual reconnect resets attempts; stop returns cleanly to Idle.
        state = state.retryNow()
        assertEquals(CameraStreamPhase.Connecting, state.phase)
        assertEquals(0, state.attempt)
        state = state.stop()
        assertEquals(CameraStreamPhase.Idle, state.phase)
        assertEquals(false, state.isActiveTransport)
    }
}
