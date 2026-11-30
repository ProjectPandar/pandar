package zip.iptables.pandar.android.data.repository

import kotlinx.coroutines.CancellationException
import zip.iptables.pandar.android.core.util.Logger
import zip.iptables.pandar.android.data.remote.HubApiSession
import zip.iptables.pandar.android.data.remote.dto.CameraTouchRequestDto
import zip.iptables.pandar.android.data.remote.dto.toDto
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.CameraTouchResult

internal fun buildCameraStreamUrl(
    session: HubApiSession?,
    printerId: String,
    cameraId: String?,
    mjpeg: Boolean,
): String? {
    val active = session ?: return null
    val builder = active.identity.baseUrl.newBuilder()
        .addPathSegments("api/v1/tenants")
        .addPathSegment(active.identity.tenantId)
        .addPathSegment("printers")
        .addPathSegment(printerId)
        .addPathSegment(if (mjpeg) "camera.mjpeg" else "camera.mp4")
    cameraId?.trim()?.takeIf { it.isNotEmpty() }?.let { id ->
        builder.addQueryParameter("camera_id", id)
    }
    return builder.build().toString()
}

internal suspend fun dispatchCameraTouch(
    session: HubApiSession?,
    printerId: String,
    cameraId: String,
    action: CameraTouchAction,
    x: Double,
    y: Double,
    logger: Logger,
): CameraTouchResult {
    val active = session ?: return CameraTouchResult.Failed
    return try {
        val response = active.api.sendCameraTouch(
            tenant = active.identity.tenantId,
            printer = printerId,
            camera = cameraId,
            body = CameraTouchRequestDto(action = action.toDto(), x = x, y = y),
        )
        when {
            response.isSuccessful -> CameraTouchResult.Sent
            response.code() == 403 -> CameraTouchResult.Forbidden
            else -> CameraTouchResult.Failed
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        logger.w(error) { "Failed to dispatch Android camera touch event" }
        CameraTouchResult.Failed
    }
}
