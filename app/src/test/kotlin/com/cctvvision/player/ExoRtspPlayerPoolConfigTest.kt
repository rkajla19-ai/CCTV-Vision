package com.cctvvision.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

@OptIn(UnstableApi::class)
class ExoRtspPlayerPoolConfigTest {

  @Test
  fun defaultConfig_satisfiesLowLatencyInvariantsAndBuildsLoadControl() {
    val config = RtspLoadControlConfig()
    assertEquals(500, config.minBufferMs)
    assertEquals(1_500, config.maxBufferMs)
    assertEquals(150, config.bufferForPlaybackMs)
    assertEquals(300, config.bufferForPlaybackAfterRebufferMs)

    val loadControl = buildRtspLoadControl(config)
    assertNotNull(loadControl)
  }

  @Test(expected = IllegalArgumentException::class)
  fun config_rejectsMinBufferLessThanRebufferBuffer() {
    RtspLoadControlConfig(
      minBufferMs = 250,
      maxBufferMs = 1_000,
      bufferForPlaybackMs = 150,
      bufferForPlaybackAfterRebufferMs = 300,
    )
  }

  @Test(expected = IllegalArgumentException::class)
  fun config_rejectsMaxBufferLessThanMinBuffer() {
    RtspLoadControlConfig(
      minBufferMs = 500,
      maxBufferMs = 400,
      bufferForPlaybackMs = 150,
      bufferForPlaybackAfterRebufferMs = 300,
    )
  }
}
