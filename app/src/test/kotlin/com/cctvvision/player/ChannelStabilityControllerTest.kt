package com.cctvvision.player

import com.cctvvision.core.model.TileStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChannelStabilityControllerTest {

  private class Harness(
    val scope: kotlinx.coroutines.CoroutineScope,
    val clockMs: () -> Long,
    config: RtspStabilityConfig = RtspStabilityConfig(),
    var mainTier: Boolean = false,
  ) {
    var buffering = false
    var readyAndPlaying = true
    var watchdogTimeouts = 0
    var freezeDetections = 0
    val statusHistory = mutableListOf<TileStatus>()

    val controller = ChannelStabilityController(
      scope = scope,
      clockMs = clockMs,
      config = config,
      isPlayerBuffering = { buffering },
      isPlayerReadyAndPlaying = { readyAndPlaying },
      isMainTier = { mainTier },
      onStateUpdated = { status, _, _, _ -> statusHistory += status },
      onStallWatchdogTimeout = { watchdogTimeouts++ },
      onVideoFreezeDetected = { freezeDetections++ },
    )
  }

  @Test
  fun transientBufferingBelowDebounce_suppressesOverlayAndRemainsLive() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime })
    harness.controller.beginPrepare(resetAttempt = true, delayPending = false)
    harness.controller.onPrepareStarted()
    harness.controller.onPlaybackReady()
    harness.controller.onRenderedFirstFrame()
    assertEquals(TileStatus.LIVE, harness.controller.status)
    harness.statusHistory.clear()

    // 150 ms micro-stall recovers before 650 ms debounce threshold
    harness.buffering = true
    harness.controller.onPlaybackBuffering()
    advanceTimeBy(150)
    runCurrent()
    assertEquals(TileStatus.LIVE, harness.controller.status)

    harness.buffering = false
    harness.controller.onPlaybackReady()
    advanceTimeBy(1_000)
    runCurrent()

    assertEquals(TileStatus.LIVE, harness.controller.status)
    assertFalse(TileStatus.BUFFERING in harness.statusHistory)
  }

  @Test
  fun persistentBufferingBeyondDebounce_showsBufferingAndClearsImmediatelyOnRecovery() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime })
    harness.controller.beginPrepare(resetAttempt = true, delayPending = false)
    harness.controller.onPrepareStarted()
    harness.controller.onPlaybackReady()
    harness.controller.onRenderedFirstFrame()

    harness.buffering = true
    harness.controller.onPlaybackBuffering()

    // Still suppressed just before 650 ms
    advanceTimeBy(649)
    runCurrent()
    assertEquals(TileStatus.LIVE, harness.controller.status)

    // Crosses 650 ms threshold -> BUFFERING visible
    advanceTimeBy(1)
    runCurrent()
    assertEquals(TileStatus.BUFFERING, harness.controller.status)

    // Playback recovery clears BUFFERING immediately without extra delay
    harness.buffering = false
    harness.controller.onPlaybackReady()
    assertEquals(TileStatus.LIVE, harness.controller.status)
  }

  @Test
  fun independentControllers_isolateBufferingPerChannel() = runTest {
    val controllers = (1..4).map { Harness(backgroundScope, { testScheduler.currentTime }) }
    controllers.forEach {
      it.controller.beginPrepare(resetAttempt = true, delayPending = false)
      it.controller.onPrepareStarted()
      it.controller.onPlaybackReady()
      it.controller.onRenderedFirstFrame()
    }

    // Only CAM04 experiences sustained buffering
    controllers[3].buffering = true
    controllers[3].controller.onPlaybackBuffering()
    advanceTimeBy(800)
    runCurrent()

    assertEquals(TileStatus.LIVE, controllers[0].controller.status)
    assertEquals(TileStatus.LIVE, controllers[1].controller.status)
    assertEquals(TileStatus.LIVE, controllers[2].controller.status)
    assertEquals(TileStatus.BUFFERING, controllers[3].controller.status)
  }

  @Test
  fun freshRenderedFrames_maintainLiveIndefinitely() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime })
    harness.controller.beginPrepare(resetAttempt = true, delayPending = false)
    harness.controller.onPrepareStarted()
    harness.controller.onPlaybackReady()
    harness.controller.onRenderedFirstFrame()

    repeat(30) {
      advanceTimeBy(500)
      runCurrent()
      harness.controller.onVideoFrameTimestamp()
    }

    assertEquals(TileStatus.LIVE, harness.controller.status)
    assertEquals(0, harness.freezeDetections)
    assertTrue(harness.controller.lastRenderedFrameMs > 0L)
  }

  @Test
  fun stateReadyWithStoppedVideoFrames_transitionsToStalledAfterThreshold() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime })
    harness.controller.beginPrepare(resetAttempt = true, delayPending = false)
    harness.controller.onPrepareStarted()
    harness.controller.onPlaybackReady()
    harness.controller.onRenderedFirstFrame()

    // Player remains STATE_READY & playWhenReady=true (e.g., audio continuing) while video stops
    harness.readyAndPlaying = true
    advanceTimeBy(4_000)
    runCurrent()
    assertEquals(TileStatus.LIVE, harness.controller.status)
    assertEquals(0, harness.freezeDetections)

    // Next 1,000 ms freshness tick at 5,000 ms sees (now - lastFrame) >= 4,500 ms -> STALLED
    advanceTimeBy(1_000)
    runCurrent()
    assertEquals(TileStatus.STALLED, harness.controller.status)
    assertEquals("Video frame stalled", harness.controller.errorMessage)
    assertEquals(1, harness.freezeDetections)
  }

  @Test
  fun initialConnectionAndTransitionDelay_doNotFalseTriggerStalled() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime })
    harness.controller.beginPrepare(resetAttempt = true, delayPending = true)

    // During layout settle delay, no STALLED and no freshness/watchdog false fire
    advanceTimeBy(5_000)
    runCurrent()
    assertEquals(TileStatus.CONNECTING, harness.controller.status)
    assertEquals(0, harness.freezeDetections)
    assertEquals(0, harness.watchdogTimeouts)

    // Once prepare actually starts, initial connect timeout (8,000 ms) applies, not STALLED
    harness.controller.onPrepareStarted()
    advanceTimeBy(5_000)
    runCurrent()
    assertEquals(0, harness.freezeDetections)

    advanceTimeBy(3_000)
    runCurrent()
    assertEquals(1, harness.watchdogTimeouts)
  }

  @Test
  fun stalledCam04_recoversInIsolationAndRequiresRenderedFrameToReturnLive() = runTest {
    val channels = (1..4).map { Harness(backgroundScope, { testScheduler.currentTime }) }
    channels.forEach {
      it.controller.beginPrepare(resetAttempt = true, delayPending = false)
      it.controller.onPrepareStarted()
      it.controller.onPlaybackReady()
      it.controller.onRenderedFirstFrame()
    }

    // CAM01-CAM03 keep rendering video frames; CAM04 decoder freezes
    repeat(5) {
      advanceTimeBy(1_000)
      channels.take(3).forEach { it.controller.onVideoFrameTimestamp() }
      runCurrent()
    }

    assertEquals(TileStatus.LIVE, channels[0].controller.status)
    assertEquals(TileStatus.LIVE, channels[1].controller.status)
    assertEquals(TileStatus.LIVE, channels[2].controller.status)
    assertEquals(TileStatus.STALLED, channels[3].controller.status)
    assertEquals(1, channels[3].freezeDetections)

    // Repeated buffering/ready callbacks while stalled must not double-trigger freeze or mark LIVE
    channels[3].controller.onPlaybackReady()
    assertEquals(TileStatus.STALLED, channels[3].controller.status)
    assertEquals(1, channels[3].freezeDetections)

    // Simulated recovery cycle on CAM04 only
    channels[3].controller.markTransitioningToReconnecting(1, "Recovering frozen decoder")
    assertEquals(TileStatus.RECONNECTING, channels[3].controller.status)
    channels[3].controller.beginPrepare(resetAttempt = false, delayPending = false)
    channels[3].controller.onPrepareStarted()

    // STATE_READY before first rendered frame must NOT prematurely mark LIVE
    channels[3].controller.onPlaybackReady()
    assertEquals(TileStatus.RECONNECTING, channels[3].controller.status)

    // Only a newly rendered frame restores LIVE and resets retry attempts
    channels[3].controller.onRenderedFirstFrame()
    assertEquals(TileStatus.LIVE, channels[3].controller.status)
    assertEquals(0, channels[3].controller.retryAttempt)
    assertEquals(0, channels[0].freezeDetections + channels[1].freezeDetections + channels[2].freezeDetections)
  }

  @Test
  fun failedRecovery_respectsMaxRetryLimitsAndTransitionsOffline() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime })
    harness.controller.beginPrepare(resetAttempt = true, delayPending = false)
    harness.controller.onPrepareStarted()
    harness.controller.onPlaybackReady()
    harness.controller.onRenderedFirstFrame()

    // Trigger video freeze -> attempt 1 recovery starts
    advanceTimeBy(5_000)
    runCurrent()
    assertEquals(TileStatus.STALLED, harness.controller.status)

    // Attempts 1..4 time out after INITIAL_CONNECT_TIMEOUT_MS (8,000 ms) each without rendering a frame
    for (attempt in 1 until StreamWatchdog.MAX_RETRY_ATTEMPTS) {
      harness.controller.markTransitioningToReconnecting(attempt, "Recovering frozen decoder")
      harness.controller.beginPrepare(resetAttempt = false, delayPending = false)
      harness.controller.onPrepareStarted()
      advanceTimeBy(StreamWatchdog.INITIAL_CONNECT_TIMEOUT_MS)
      runCurrent()
      assertEquals(attempt, harness.watchdogTimeouts)
      harness.controller.onReconnectScheduled(
        nextAttempt = attempt,
        reason = "Stream timed out",
        permanentError = false,
        exhausted = false,
      )
      assertEquals(
        StreamWatchdog.statusForAttempt(attempt),
        harness.controller.status,
      )
    }

    // Attempt 5 exhausts MAX_RETRY_ATTEMPTS -> OFFLINE
    harness.controller.onReconnectScheduled(
      nextAttempt = StreamWatchdog.MAX_RETRY_ATTEMPTS,
      reason = "Stream timed out",
      permanentError = false,
      exhausted = true,
    )
    assertEquals(TileStatus.OFFLINE, harness.controller.status)
    assertEquals("Channel offline (press Reconnect)", harness.controller.errorMessage)
  }

  @Test
  fun markReleased_cancelsAllPendingTimersAndIgnoresLateEvents() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime })
    harness.controller.beginPrepare(resetAttempt = true, delayPending = false)
    harness.controller.onPrepareStarted()
    harness.controller.onPlaybackReady()
    harness.controller.onRenderedFirstFrame()

    harness.buffering = true
    harness.controller.onPlaybackBuffering()
    val countAtRelease = harness.statusHistory.size

    harness.controller.markReleased()
    advanceTimeBy(15_000)
    runCurrent()

    assertEquals(countAtRelease, harness.statusHistory.size)
    assertEquals(0, harness.freezeDetections)
    assertEquals(0, harness.watchdogTimeouts)
  }

  @Test
  fun mainTierInitialConnect_usesExtendedGraceBeforeTimingOut() = runTest {
    val harness = Harness(backgroundScope, { testScheduler.currentTime }, mainTier = true)
    harness.controller.beginPrepare(resetAttempt = true, delayPending = false)
    harness.controller.onPrepareStarted()

    // 9,000 ms exceeds SUB's 8,000 ms timeout but MAIN waits 11,000 ms for first IDR frame
    advanceTimeBy(9_000)
    runCurrent()
    assertEquals(0, harness.watchdogTimeouts)

    advanceTimeBy(2_000)
    runCurrent()
    assertEquals(1, harness.watchdogTimeouts)
  }
}
