package com.cctvvision.player

import com.cctvvision.core.model.TileStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamWatchdogTest {

  @Test
  fun computeBackoffMs_growsExponentiallyAndCapsAtFifteenSeconds() {
    assertEquals(2_000L, StreamWatchdog.computeBackoffMs(1))
    assertEquals(4_000L, StreamWatchdog.computeBackoffMs(2))
    assertEquals(8_000L, StreamWatchdog.computeBackoffMs(3))
    assertEquals(15_000L, StreamWatchdog.computeBackoffMs(4))
    assertEquals(15_000L, StreamWatchdog.computeBackoffMs(10))
  }

  @Test
  fun statusForAttempt_escalatesToOfflineAfterThreshold() {
    assertEquals(TileStatus.RECONNECTING, StreamWatchdog.statusForAttempt(1))
    assertEquals(TileStatus.RECONNECTING, StreamWatchdog.statusForAttempt(2))
    assertEquals(TileStatus.OFFLINE, StreamWatchdog.statusForAttempt(3))
    assertEquals(TileStatus.OFFLINE, StreamWatchdog.statusForAttempt(5))
  }

  @Test
  fun isAuthFailure_detectsHttp401AndUnauthorizedMessages() {
    assertTrue(StreamWatchdog.isAuthFailure("RTSP response 401 Unauthorized"))
    assertTrue(StreamWatchdog.isAuthFailure("Authentication failed"))
    assertFalse(StreamWatchdog.isAuthFailure("Socket timeout"))
    assertFalse(StreamWatchdog.isAuthFailure(null))
  }

  @Test
  fun boundedRetry_stopsAtMaxAttemptsAndUsesTighterInitialTimeout() {
    assertEquals(8_000L, StreamWatchdog.connectTimeoutMs(hasRenderedFirstFrame = false))
    assertEquals(
      8_000L,
      StreamWatchdog.connectTimeoutMs(hasRenderedFirstFrame = false, tier = com.cctvvision.core.model.StreamTier.SUB),
    )
    assertEquals(
      11_000L,
      StreamWatchdog.connectTimeoutMs(hasRenderedFirstFrame = false, tier = com.cctvvision.core.model.StreamTier.MAIN),
    )
    assertEquals(
      12_000L,
      StreamWatchdog.connectTimeoutMs(hasRenderedFirstFrame = true, tier = com.cctvvision.core.model.StreamTier.SUB),
    )
    assertEquals(
      12_000L,
      StreamWatchdog.connectTimeoutMs(hasRenderedFirstFrame = true, tier = com.cctvvision.core.model.StreamTier.MAIN),
    )
    assertTrue(StreamWatchdog.shouldContinueRetrying(1))
    assertTrue(StreamWatchdog.shouldContinueRetrying(4))
    assertFalse(StreamWatchdog.shouldContinueRetrying(StreamWatchdog.MAX_RETRY_ATTEMPTS))
    assertFalse(StreamWatchdog.shouldContinueRetrying(8))
  }

  @Test
  fun isPermanentChannelError_detectsMissingChannelResponses() {
    assertTrue(StreamWatchdog.isPermanentChannelError("RTSP response 404 Not Found"))
    assertTrue(StreamWatchdog.isPermanentChannelError("454 Session Not Found"))
    assertFalse(StreamWatchdog.isPermanentChannelError("Socket timeout"))
    assertFalse(StreamWatchdog.isPermanentChannelError(null))
  }

  @Test
  fun stabilityConfig_exposesConservativeDefaultsAndEnforcesMinimums() {
    val defaults = RtspStabilityConfig()
    assertEquals(650L, defaults.bufferingDebounceMs)
    assertEquals(4_500L, defaults.frameStallThresholdMs)
    assertEquals(1_000L, defaults.frameFreshnessCheckIntervalMs)
    assertEquals(StreamWatchdog.DEFAULT_BUFFERING_DEBOUNCE_MS, defaults.bufferingDebounceMs)
    assertEquals(StreamWatchdog.DEFAULT_FRAME_STALL_THRESHOLD_MS, defaults.frameStallThresholdMs)
    assertEquals(
      StreamWatchdog.DEFAULT_FRAME_FRESHNESS_CHECK_INTERVAL_MS,
      defaults.frameFreshnessCheckIntervalMs,
    )
  }
}
