package zip.iptables.pandar.android.ui.printerdetail

internal val CAMERA_RETRY_BACKOFF_SECONDS = listOf(1, 2, 4, 8, 15)
internal const val MAX_CAMERA_RETRIES = 5

internal enum class CameraStreamPhase {
    Idle,
    Connecting,
    Live,
    Retrying,
    Failed,
}

internal data class CameraStreamState(
    val phase: CameraStreamPhase = CameraStreamPhase.Idle,
    val epoch: Int = 0,
    val attempt: Int = 0,
    val secondsRemaining: Int = 0,
    val reconnecting: Boolean = false,
    val errorMessage: String? = null,
) {
    val isActiveTransport: Boolean
        get() = phase == CameraStreamPhase.Connecting ||
            phase == CameraStreamPhase.Live ||
            (phase == CameraStreamPhase.Retrying && reconnecting)

    fun start(): CameraStreamState = copy(
        phase = CameraStreamPhase.Connecting,
        epoch = epoch + 1,
        attempt = 0,
        secondsRemaining = 0,
        reconnecting = false,
        errorMessage = null,
    )

    fun stop(): CameraStreamState = copy(
        phase = CameraStreamPhase.Idle,
        epoch = epoch + 1,
        attempt = 0,
        secondsRemaining = 0,
        reconnecting = false,
        errorMessage = null,
    )

    fun reload(): CameraStreamState = copy(
        phase = CameraStreamPhase.Connecting,
        epoch = epoch + 1,
        attempt = 0,
        secondsRemaining = 0,
        reconnecting = false,
        errorMessage = null,
    )

    fun onCameraSwitched(): CameraStreamState =
        if (phase == CameraStreamPhase.Idle) {
            this
        } else {
            reload()
        }

    fun onConnected(): CameraStreamState =
        if (!isActiveTransport) {
            this
        } else {
            copy(
                phase = CameraStreamPhase.Live,
                attempt = 0,
                secondsRemaining = 0,
                reconnecting = false,
                errorMessage = null,
            )
        }

    fun onStreamError(message: String): CameraStreamState {
        if (!isActiveTransport) return this
        if (attempt >= MAX_CAMERA_RETRIES) {
            return copy(
                phase = CameraStreamPhase.Failed,
                attempt = MAX_CAMERA_RETRIES,
                secondsRemaining = 0,
                reconnecting = false,
                errorMessage = message,
            )
        }
        val nextAttempt = attempt + 1
        val delay = CAMERA_RETRY_BACKOFF_SECONDS.getOrElse(nextAttempt - 1) {
            CAMERA_RETRY_BACKOFF_SECONDS.last()
        }
        return copy(
            phase = CameraStreamPhase.Retrying,
            attempt = nextAttempt,
            secondsRemaining = delay,
            reconnecting = false,
            errorMessage = message,
        )
    }

    fun onRetryTick(): CameraStreamState {
        if (phase != CameraStreamPhase.Retrying || reconnecting) return this
        val nextSeconds = secondsRemaining - 1
        return if (nextSeconds > 0) {
            copy(secondsRemaining = nextSeconds)
        } else {
            copy(
                secondsRemaining = 0,
                reconnecting = true,
                epoch = epoch + 1,
            )
        }
    }

    fun retryNow(): CameraStreamState =
        if (phase == CameraStreamPhase.Retrying) {
            copy(
                secondsRemaining = 0,
                reconnecting = true,
                epoch = epoch + 1,
            )
        } else {
            reload()
        }
}
