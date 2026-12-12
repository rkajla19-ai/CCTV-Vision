package com.cctvvision.player

import com.cctvvision.core.model.TileStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExoRtspPlayerPoolLifecycleTest {

  private class FakeTextureView(val id: String)
  private class FakeSurfaceView(val id: String)

  @Test
  fun registry_retainsTextureViewAcrossSlotRecreationAndReleaseAll() {
    val registry = SurfaceBindingRegistry<FakeTextureView, FakeSurfaceView>()
    val tv1 = FakeTextureView("tv-ch1")

    // Scenario: GridCameraSurface mounts BEFORE slot creation (cold-start race)
    registry.registerTexture(1, tv1)
    val initialBinding = registry.getBinding(1) as BoundVideoView.Texture
    assertSame(tv1, initialBinding.view)

    // Scenario: ON_STOP -> releaseAll() destroys ExoPlayer slots, but Compose stays mounted.
    // Re-creating the slot on ON_START still finds tv1 registered.
    val reboundBinding = registry.getBinding(1) as BoundVideoView.Texture
    assertSame(tv1, reboundBinding.view)
    assertEquals(1, registry.activeBindingCount())
  }

  @Test
  fun registry_ignoresStaleUnregisterFromPreviousViewOrOppositeType() {
    val registry = SurfaceBindingRegistry<FakeTextureView, FakeSurfaceView>()
    val tvOld = FakeTextureView("tv-old")
    val tvNew = FakeTextureView("tv-new")
    val svFullscreen = FakeSurfaceView("sv-fullscreen")

    registry.registerTexture(1, tvOld)
    val evictedOnSurface = registry.registerSurface(1, svFullscreen)
    assertTrue(evictedOnSurface.isEmpty())

    // Old GridCameraSurface disposes after Fullscreen mounted: must not clobber svFullscreen
    assertFalse(registry.unregisterTexture(1, tvOld))
    assertSame(svFullscreen, (registry.getBinding(1) as BoundVideoView.Surface).view)

    // Returning from Fullscreen: new GridCameraSurface mounts before Fullscreen disposes
    val evictedOnTexture = registry.registerTexture(1, tvNew)
    assertTrue(evictedOnTexture.isEmpty())
    assertFalse(registry.unregisterSurface(1, svFullscreen))
    assertSame(tvNew, (registry.getBinding(1) as BoundVideoView.Texture).view)

    // Proper dispose of tvNew clears binding
    assertTrue(registry.unregisterTexture(1, tvNew))
    assertNull(registry.getBinding(1))
  }

  @Test
  fun registry_supportsFullscreenTextureViewTransitionsWithoutDuplicateOwnershipOrOrphans() {
    val registry = SurfaceBindingRegistry<FakeTextureView, FakeSurfaceView>()
    val gridTv1 = FakeTextureView("grid-ch1-a")
    val fsTv1 = FakeTextureView("fs-ch1")
    val gridTv1Return = FakeTextureView("grid-ch1-b")
    val fsTv1Reopen = FakeTextureView("fs-ch1-b")

    // Grid CH1 binds gridTv1 -> Fullscreen CH1 mounts fsTv1 before Grid disposes
    assertTrue(registry.registerTexture(1, gridTv1).isEmpty())
    assertTrue(registry.registerTexture(1, fsTv1).isEmpty())
    assertFalse(registry.unregisterTexture(1, gridTv1))
    assertSame(fsTv1, (registry.getBinding(1) as BoundVideoView.Texture).view)

    // Fullscreen -> Grid -> Fullscreen cycle retains only latest TextureView binding
    assertTrue(registry.registerTexture(1, gridTv1Return).isEmpty())
    assertFalse(registry.unregisterTexture(1, fsTv1))
    assertSame(gridTv1Return, (registry.getBinding(1) as BoundVideoView.Texture).view)

    assertTrue(registry.registerTexture(1, fsTv1Reopen).isEmpty())
    assertFalse(registry.unregisterTexture(1, gridTv1Return))
    assertSame(fsTv1Reopen, (registry.getBinding(1) as BoundVideoView.Texture).view)
    assertEquals(1, registry.activeBindingCount())

    // Duplicate surface protection: binding the same TextureView instance to CH2 evicts CH1
    val evicted = registry.registerTexture(2, fsTv1Reopen)
    assertEquals(listOf(1), evicted)
    assertNull(registry.getBinding(1))
    assertSame(fsTv1Reopen, (registry.getBinding(2) as BoundVideoView.Texture).view)
    assertEquals(1, registry.activeBindingCount())
  }

  @Test
  fun playbackStatusPolicy_requiresFirstRenderedFrameForLiveStatus() {
    // STATE_READY without a rendered frame stays BUFFERING (never prematurely LIVE)
    assertEquals(TileStatus.BUFFERING, PlaybackStatusPolicy.statusOnReady(hasRenderedFirstFrame = false))

    // Once onRenderedFirstFrame() sets hasRenderedFirstFrame=true, READY maps to LIVE
    assertEquals(TileStatus.LIVE, PlaybackStatusPolicy.statusOnReady(hasRenderedFirstFrame = true))
  }

  @Test
  fun playbackStatusPolicy_resetsBufferingAfterStreamReplacement() {
    // Before first frame on a new/replaced stream, buffering reports CONNECTING
    assertEquals(TileStatus.CONNECTING, PlaybackStatusPolicy.statusOnBuffering(hasRenderedFirstFrame = false))

    // After first frame has already rendered, transient rebuffering reports BUFFERING
    assertEquals(TileStatus.BUFFERING, PlaybackStatusPolicy.statusOnBuffering(hasRenderedFirstFrame = true))
  }

  @Test
  fun playbackStatusPolicy_preservesOfflineAndReconnectingAcrossRetryProbes() {
    assertEquals(
      TileStatus.OFFLINE,
      PlaybackStatusPolicy.statusOnBuffering(hasRenderedFirstFrame = false, currentStatus = TileStatus.OFFLINE),
    )
    assertEquals(
      TileStatus.OFFLINE,
      PlaybackStatusPolicy.statusOnReady(hasRenderedFirstFrame = false, currentStatus = TileStatus.OFFLINE),
    )
    assertEquals(
      TileStatus.RECONNECTING,
      PlaybackStatusPolicy.statusOnBuffering(hasRenderedFirstFrame = false, currentStatus = TileStatus.RECONNECTING),
    )
    assertEquals(
      TileStatus.STALLED,
      PlaybackStatusPolicy.statusOnBuffering(hasRenderedFirstFrame = false, currentStatus = TileStatus.STALLED),
    )
    assertEquals(
      TileStatus.STALLED,
      PlaybackStatusPolicy.statusOnReady(hasRenderedFirstFrame = false, currentStatus = TileStatus.STALLED),
    )
    assertEquals(
      TileStatus.LIVE,
      PlaybackStatusPolicy.statusOnReady(hasRenderedFirstFrame = true, currentStatus = TileStatus.OFFLINE),
    )
    assertEquals(
      TileStatus.LIVE,
      PlaybackStatusPolicy.statusOnReady(hasRenderedFirstFrame = true, currentStatus = TileStatus.STALLED),
    )
  }

  @Test
  fun cameraTileState_defaultsAndStalledBadgeTextAreIndependent() {
    val defaultTile = com.cctvvision.core.model.CameraTileState(channelNumber = 4)
    assertEquals(0L, defaultTile.lastRenderedFrameMs)
    assertEquals(true, defaultTile.isMuted)
    assertEquals("STALLED", TileStatus.STALLED.badgeText)
  }

  @Test
  fun streamSyncScheduler_staggersGridAndSettlesAfterTeardown() {
    assertEquals(0L, StreamSyncScheduler.computePrepareDelayMs(0, totalCount = 1, hadReleasedSlots = false))
    assertEquals(100L, StreamSyncScheduler.computePrepareDelayMs(0, totalCount = 1, hadReleasedSlots = true))
    assertEquals(0L, StreamSyncScheduler.computePrepareDelayMs(0, totalCount = 4, hadReleasedSlots = false))
    assertEquals(180L, StreamSyncScheduler.computePrepareDelayMs(3, totalCount = 4, hadReleasedSlots = false))
    assertEquals(180L, StreamSyncScheduler.computePrepareDelayMs(0, totalCount = 8, hadReleasedSlots = true))
    assertEquals(1_020L, StreamSyncScheduler.computePrepareDelayMs(7, totalCount = 8, hadReleasedSlots = true))

    // MAIN -> SUB return from fullscreen has no removed slots (toRemove empty),
    // yet hadTierOrUrlChanges=true must still enforce controlled 180ms teardown settle delay.
    assertEquals(
      180L,
      StreamSyncScheduler.computePrepareDelayMs(
        slotIndex = 0,
        totalCount = 4,
        hadReleasedSlots = false,
        hadTierOrUrlChanges = true,
      ),
    )
    assertEquals(
      360L,
      StreamSyncScheduler.computePrepareDelayMs(
        slotIndex = 3,
        totalCount = 4,
        hadReleasedSlots = false,
        hadTierOrUrlChanges = true,
      ),
    )
    assertEquals(
      100L,
      StreamSyncScheduler.computePrepareDelayMs(
        slotIndex = 0,
        totalCount = 1,
        hadReleasedSlots = false,
        hadTierOrUrlChanges = true,
      ),
    )
  }

  @Test
  fun rtspAudioPolicy_separatesTrackPreparationFromAudibleMuteVolume() {
    // Grid mode: audio track disabled AND volume zeroed
    val gridPolicy = RtspAudioPolicy.resolve(audioTrackEnabled = false, audioMuted = true)
    assertTrue(gridPolicy.trackTypeAudioDisabled)
    assertEquals(0f, gridPolicy.volume)

    // Fullscreen initial muted: TRACK_TYPE_AUDIO stays enabled for RTSP SETUP, volume=0f
    val fullscreenMuted = RtspAudioPolicy.resolve(audioTrackEnabled = true, audioMuted = true)
    assertFalse(fullscreenMuted.trackTypeAudioDisabled)
    assertEquals(0f, fullscreenMuted.volume)

    // Fullscreen unmuted: TRACK_TYPE_AUDIO stays enabled, volume=1f
    val fullscreenUnmuted = RtspAudioPolicy.resolve(audioTrackEnabled = true, audioMuted = false)
    assertFalse(fullscreenUnmuted.trackTypeAudioDisabled)
    assertEquals(1f, fullscreenUnmuted.volume)

    // Repeated mute/unmute transitions only alter volume without disabling TRACK_TYPE_AUDIO
    val reMuted = RtspAudioPolicy.resolve(audioTrackEnabled = true, audioMuted = true)
    assertFalse(reMuted.trackTypeAudioDisabled)
    assertEquals(0f, reMuted.volume)

    // Defensive check: volume remains 0f if audio track itself is disabled
    val disabledTrackOverride = RtspAudioPolicy.resolve(audioTrackEnabled = false, audioMuted = false)
    assertTrue(disabledTrackOverride.trackTypeAudioDisabled)
    assertEquals(0f, disabledTrackOverride.volume)
  }

  @Test
  fun rtspAudioPolicy_repreparesSlotOnlyWhenTrackCapabilityOrStreamChanges() {
    // Mute/unmute in fullscreen keeps same URL, tier, TCP, and audio track capability -> no re-prepare
    assertFalse(
      RtspAudioPolicy.shouldReprepareExistingSlot(
        urlChanged = false,
        tcpChanged = false,
        tierChanged = false,
        audioTrackChanged = false,
      ),
    )

    // Entering or exiting fullscreen when FORCE_MAIN / FORCE_SUB keeps same URL/tier
    // still requires re-preparing when audio track capability flips (false <-> true).
    assertTrue(
      RtspAudioPolicy.shouldReprepareExistingSlot(
        urlChanged = false,
        tcpChanged = false,
        tierChanged = false,
        audioTrackChanged = true,
      ),
    )
  }
}
