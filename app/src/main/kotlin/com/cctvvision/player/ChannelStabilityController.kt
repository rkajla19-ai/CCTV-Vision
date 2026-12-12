package com.cctvvision.player

import com.cctvvision.core.model.StreamTier
import com.cctvvision.core.model.TileStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Tunable thresholds for per-camera buffering UI debounce and video frame freshness monitoring.
 */
data class RtspStabilityConfig(
  val bufferingDebounceMs: Long = StreamWatchdog.DEFAULT_BUFFERING_DEBOUNCE_MS,
  val frameStallThresholdMs: Long = StreamWatchdog.DEFAULT_FRAME_STALL_THRESHOLD_MS,
  val frameFreshnessCheckIntervalMs: Long = StreamWatchdog.DEFAULT_FRAME_FRESHNESS_CHECK_INTERVAL_MS,
) {
  init {
    require(bufferingDebounceMs >= 0L) { "bufferingDebounceMs must be >= 0" }
    require(frameStallThresholdMs >= 1_000L) { "frameStallThresholdMs must be >= 1000" }
    require(frameFreshnessCheckIntervalMs >= 100L) { "frameFreshnessCheckIntervalMs must be >= 100" }
  }
}

/**
 * Coordinates per-camera buffering UI debounce, video frame freshness monitoring,
 * and single-channel stall detection independently of other camera slots.
 */
internal class ChannelStabilityController(
  private val scope: CoroutineScope,
  private val clockMs: () -> Long,
  private val config: RtspStabilityConfig = RtspStabilityConfig(),
  private val isPlayerBuffering: () -> Boolean,
  private val isPlayerReadyAndPlaying: () -> Boolean,
  private val isMainTier: () -> Boolean = { false },
  private val onStateUpdated: (
    status: TileStatus,
    retryAttempt: Int,
    errorMessage: String?,
    lastRenderedFrameMs: Long,
  ) -> Unit,
  private val onStallWatchdogTimeout: (reason: String) -> Unit,
  private val onVideoFreezeDetected: () -> Unit,
) {
  var status: TileStatus = TileStatus.CONNECTING
    private set
  var retryAttempt: Int = 0
    private set
  var errorMessage: String? = null
    private set
  var hasRenderedFirstFrame: Boolean = false
    private set

  @Volatile
  var lastRenderedFrameMs: Long = 0L
    private set

  @Volatile
  private var isTransitioning: Boolean = false

  @Volatile
  private var isReleased: Boolean = false

  var isRecovering: Boolean = false
    private set

  private var bufferingDebounceJob: Job? = null
  private var stallWatchdogJob: Job? = null
  private var freshnessMonitorJob: Job? = null

  fun beginPrepare(resetAttempt: Boolean, delayPending: Boolean) {
    if (isReleased) return
    cancelTimers()
    hasRenderedFirstFrame = false
    lastRenderedFrameMs = 0L
    isTransitioning = delayPending
    isRecovering = false

    if (resetAttempt) {
      retryAttempt = 0
      errorMessage = null
      status = TileStatus.CONNECTING
    }
    emitState()
  }

  fun onPrepareStarted() {
    if (isReleased) return
    isTransitioning = false
    armStallWatchdog()
  }

  fun onInvalidUrl() {
    if (isReleased) return
    cancelTimers()
    hasRenderedFirstFrame = false
    lastRenderedFrameMs = 0L
    isTransitioning = false
    isRecovering = false
    status = TileStatus.OFFLINE
    errorMessage = "Invalid RTSP URL"
    emitState()
  }

  fun onPlaybackReady() {
    if (isReleased || isTransitioning) return
    bufferingDebounceJob?.cancel()
    bufferingDebounceJob = null

    if (hasRenderedFirstFrame) {
      stallWatchdogJob?.cancel()
      stallWatchdogJob = null
      isRecovering = false
      retryAttempt = 0
      errorMessage = null
      status = TileStatus.LIVE
      ensureFreshnessMonitorRunning()
    } else {
      armStallWatchdog()
      status = PlaybackStatusPolicy.statusOnReady(
        hasRenderedFirstFrame = false,
        currentStatus = status,
      )
    }
    emitState()
  }

  fun onPlaybackBuffering() {
    if (isReleased || isTransitioning) return
    armStallWatchdog()

    if (!hasRenderedFirstFrame) {
      bufferingDebounceJob?.cancel()
      bufferingDebounceJob = null
      status = PlaybackStatusPolicy.statusOnBuffering(
        hasRenderedFirstFrame = false,
        currentStatus = status,
      )
      emitState()
      return
    }

    if (status == TileStatus.BUFFERING || status == TileStatus.STALLED || isRecovering) {
      return
    }

    if (config.bufferingDebounceMs == 0L) {
      status = PlaybackStatusPolicy.statusOnBuffering(
        hasRenderedFirstFrame = true,
        currentStatus = status,
      )
      emitState()
      return
    }

    bufferingDebounceJob?.cancel()
    bufferingDebounceJob = scope.launch {
      delay(config.bufferingDebounceMs)
      if (isReleased || isTransitioning || !hasRenderedFirstFrame || isRecovering) return@launch
      if (isPlayerBuffering()) {
        status = PlaybackStatusPolicy.statusOnBuffering(
          hasRenderedFirstFrame = true,
          currentStatus = status,
        )
        emitState()
      }
    }
  }

  /**
   * Thread-safe timestamp update invoked whenever Media3 is about to render a decoded video frame.
   * Audio progress must never invoke this method.
   */
  fun onVideoFrameTimestamp() {
    if (isReleased || isTransitioning) return
    lastRenderedFrameMs = clockMs()
  }

  fun onRenderedFirstFrame() {
    if (isReleased) return
    isTransitioning = false
    hasRenderedFirstFrame = true
    lastRenderedFrameMs = clockMs()
    bufferingDebounceJob?.cancel()
    bufferingDebounceJob = null
    stallWatchdogJob?.cancel()
    stallWatchdogJob = null
    isRecovering = false
    retryAttempt = 0
    errorMessage = null
    status = TileStatus.LIVE
    ensureFreshnessMonitorRunning()
    emitState()
  }

  fun onStreamEnded() {
    if (isReleased) return
    hasRenderedFirstFrame = false
    cancelTimers()
  }

  fun onAuthFailure() {
    if (isReleased) return
    hasRenderedFirstFrame = false
    isRecovering = false
    cancelTimers()
    status = TileStatus.AUTH_ERROR
    errorMessage = "Check NVR username/password"
    emitState()
  }

  fun onReconnectScheduled(
    nextAttempt: Int,
    reason: String,
    permanentError: Boolean,
    exhausted: Boolean,
  ) {
    if (isReleased) return
    hasRenderedFirstFrame = false
    cancelTimers()
    retryAttempt = nextAttempt
    if (permanentError || exhausted) {
      isRecovering = false
      status = TileStatus.OFFLINE
      errorMessage = if (permanentError) {
        "Channel unavailable on NVR"
      } else {
        "Channel offline (press Reconnect)"
      }
    } else {
      status = StreamWatchdog.statusForAttempt(nextAttempt)
      errorMessage = reason
    }
    emitState()
  }

  fun markTransitioningToReconnecting(nextAttempt: Int, reason: String) {
    if (isReleased) return
    retryAttempt = nextAttempt
    status = StreamWatchdog.statusForAttempt(nextAttempt)
    errorMessage = reason
    emitState()
  }

  fun markReleased() {
    isReleased = true
    isTransitioning = false
    isRecovering = false
    hasRenderedFirstFrame = false
    cancelTimers()
  }

  private fun armStallWatchdog() {
    stallWatchdogJob?.cancel()
    val timeoutMs = StreamWatchdog.connectTimeoutMs(
      hasRenderedFirstFrame = hasRenderedFirstFrame,
      tier = if (isMainTier()) StreamTier.MAIN else StreamTier.SUB,
    )
    stallWatchdogJob = scope.launch {
      delay(timeoutMs)
      if (isReleased || isTransitioning || isRecovering) return@launch
      val shouldRetryFromStall = status == TileStatus.CONNECTING ||
        status == TileStatus.BUFFERING ||
        status == TileStatus.RECONNECTING ||
        (status == TileStatus.OFFLINE && !hasRenderedFirstFrame) ||
        (!hasRenderedFirstFrame && isPlayerBuffering())
      if (shouldRetryFromStall) {
        onStallWatchdogTimeout("Stream timed out")
      }
    }
  }

  private fun ensureFreshnessMonitorRunning() {
    if (freshnessMonitorJob?.isActive == true || isReleased) return
    freshnessMonitorJob = scope.launch {
      while (isActive && !isReleased) {
        delay(config.frameFreshnessCheckIntervalMs)
        if (isReleased || isTransitioning || isRecovering || !hasRenderedFirstFrame) continue
        if (isPlayerReadyAndPlaying()) {
          val lastFrame = lastRenderedFrameMs
          if ((clockMs() - lastFrame) >= config.frameStallThresholdMs) {
            isRecovering = true
            hasRenderedFirstFrame = false
            bufferingDebounceJob?.cancel()
            bufferingDebounceJob = null
            stallWatchdogJob?.cancel()
            stallWatchdogJob = null
            status = TileStatus.STALLED
            errorMessage = "Video frame stalled"
            emitState()
            onVideoFreezeDetected()
            break
          }
        }
      }
    }
  }

  private fun cancelTimers() {
    bufferingDebounceJob?.cancel()
    bufferingDebounceJob = null
    stallWatchdogJob?.cancel()
    stallWatchdogJob = null
    freshnessMonitorJob?.cancel()
    freshnessMonitorJob = null
  }

  private fun emitState() {
    onStateUpdated(status, retryAttempt, errorMessage, lastRenderedFrameMs)
  }
}
