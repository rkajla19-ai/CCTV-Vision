package com.cctvvision.player

import com.cctvvision.core.model.StreamTier
import com.cctvvision.core.model.TileStatus

/**
 * Pure retry policy and RTSP error classification for per-camera stream recovery.
 */
object StreamWatchdog {

  private val BACKOFF_MS = longArrayOf(2_000L, 4_000L, 8_000L, 15_000L)
  const val INITIAL_CONNECT_TIMEOUT_MS = 8_000L
  const val MAIN_INITIAL_CONNECT_TIMEOUT_MS = 11_000L
  const val STALL_TIMEOUT_MS = 12_000L
  const val OFFLINE_THRESHOLD_ATTEMPTS = 3
  const val MAX_RETRY_ATTEMPTS = 5
  const val DEFAULT_BUFFERING_DEBOUNCE_MS = 650L
  const val DEFAULT_FRAME_STALL_THRESHOLD_MS = 4_500L
  const val DEFAULT_FRAME_FRESHNESS_CHECK_INTERVAL_MS = 1_000L

  /**
   * Computes stall watchdog deadline: tighter initial handshake timeout before the first frame
   * arrives (`8s` for SUB, `11s` for higher-resolution MAIN IDR latency), and relaxed window
   * once live playback is established.
   */
  fun connectTimeoutMs(
    hasRenderedFirstFrame: Boolean,
    tier: StreamTier = StreamTier.SUB,
  ): Long {
    if (hasRenderedFirstFrame) return STALL_TIMEOUT_MS
    return if (tier == StreamTier.MAIN) {
      MAIN_INITIAL_CONNECT_TIMEOUT_MS
    } else {
      INITIAL_CONNECT_TIMEOUT_MS
    }
  }

  /**
   * Computes reconnect delay in milliseconds for 1-based [attempt] (capped at 15 seconds).
   */
  fun computeBackoffMs(attempt: Int): Long {
    if (attempt <= 1) return BACKOFF_MS[0]
    val index = (attempt - 1).coerceAtMost(BACKOFF_MS.lastIndex)
    return BACKOFF_MS[index]
  }

  /**
   * Returns whether automatic recovery should schedule another attempt or stop in [TileStatus.OFFLINE].
   */
  fun shouldContinueRetrying(attempt: Int): Boolean = attempt < MAX_RETRY_ATTEMPTS

  /**
   * Shows [TileStatus.RECONNECTING] for initial transient attempts, escalating to [TileStatus.OFFLINE]
   * once [OFFLINE_THRESHOLD_ATTEMPTS] consecutive failures occur.
   */
  fun statusForAttempt(attempt: Int): TileStatus {
    return if (attempt >= OFFLINE_THRESHOLD_ATTEMPTS) TileStatus.OFFLINE else TileStatus.RECONNECTING
  }

  /**
   * Detects authentication rejection messages so the UI can warn the user instead of silently spinning.
   */
  fun isAuthFailure(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    val normalized = message.lowercase()
    return normalized.contains("401") ||
      normalized.contains("unauthorized") ||
      normalized.contains("authentication")
  }

  /**
   * Detects non-transient NVR rejections indicating the requested RTSP channel does not exist.
   */
  fun isPermanentChannelError(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    val normalized = message.lowercase()
    return normalized.contains("404") ||
      normalized.contains("454") ||
      normalized.contains("400") ||
      normalized.contains("403") ||
      normalized.contains("415") ||
      normalized.contains("501") ||
      normalized.contains("not found") ||
      normalized.contains("session not found")
  }
}
