package com.cctvvision.core.rtsp

import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.NvrConfig
import com.cctvvision.core.model.NvrPreset
import com.cctvvision.core.model.StreamQualityMode
import com.cctvvision.core.model.StreamTier
import org.junit.Assert.assertEquals
import org.junit.Test

class RtspUrlBuilderTest {

  @Test
  fun resolveTier_autoSwitchesBasedOnFullscreen() {
    assertEquals(StreamTier.SUB, RtspUrlBuilder.resolveTier(StreamQualityMode.AUTO, isFullscreen = false))
    assertEquals(StreamTier.MAIN, RtspUrlBuilder.resolveTier(StreamQualityMode.AUTO, isFullscreen = true))
    assertEquals(StreamTier.SUB, RtspUrlBuilder.resolveTier(StreamQualityMode.FORCE_SUB, isFullscreen = true))
    assertEquals(StreamTier.MAIN, RtspUrlBuilder.resolveTier(StreamQualityMode.FORCE_MAIN, isFullscreen = false))
  }

  @Test
  fun buildUrl_dahuaPresetFormatsMainAndSub() {
    val nvr = NvrConfig(
      host = "192.168.1.50",
      rtspPort = 554,
      username = "admin",
      preset = NvrPreset.A1_PLUS_DAHUA,
    )
    val channel = CameraChannel(channelNumber = 3, label = "Driveway")

    val mainUrl = RtspUrlBuilder.buildUrl(nvr, "Pass@123", channel, StreamTier.MAIN)
    val subUrl = RtspUrlBuilder.buildUrl(nvr, "Pass@123", channel, StreamTier.SUB)

    assertEquals(
      "rtsp://admin:Pass%40123@192.168.1.50:554/cam/realmonitor?channel=3&subtype=0",
      mainUrl,
    )
    assertEquals(
      "rtsp://admin:Pass%40123@192.168.1.50:554/cam/realmonitor?channel=3&subtype=1",
      subUrl,
    )
  }

  @Test
  fun buildUrl_hikvisionPresetFormatsChannelNumbers() {
    val nvr = NvrConfig(
      host = "10.0.0.10",
      rtspPort = 554,
      username = "viewer",
      preset = NvrPreset.A1_PLUS_HIKVISION,
    )
    val channel = CameraChannel(channelNumber = 4, label = "Gate")

    assertEquals(
      "rtsp://viewer:secret@10.0.0.10:554/Streaming/Channels/401",
      RtspUrlBuilder.buildUrl(nvr, "secret", channel, StreamTier.MAIN),
    )
    assertEquals(
      "rtsp://viewer:secret@10.0.0.10:554/Streaming/Channels/402",
      RtspUrlBuilder.buildUrl(nvr, "secret", channel, StreamTier.SUB),
    )
  }

  @Test
  fun buildUrl_customTemplateReplacesPaddedChannel() {
    val nvr = NvrConfig(
      host = "192.168.1.200",
      rtspPort = 8554,
      username = "admin",
      preset = NvrPreset.CUSTOM_TEMPLATE,
      customMainTemplate = "rtsp://{user}:{pass}@{host}:{port}/stream/ch{ch2}/main",
      customSubTemplate = "rtsp://{user}:{pass}@{host}:{port}/stream/ch{ch2}/sub",
    )
    val channel = CameraChannel(channelNumber = 2, label = "Lobby")

    assertEquals(
      "rtsp://admin:pw@192.168.1.200:8554/stream/ch02/sub",
      RtspUrlBuilder.buildUrl(nvr, "pw", channel, StreamTier.SUB),
    )
  }

  @Test
  fun buildUrl_channelOverrideInjectsCredentialsWhenMissing() {
    val nvr = NvrConfig(host = "192.168.1.50", username = "admin")
    val channel = CameraChannel(
      channelNumber = 1,
      label = "Custom",
      customSubUrl = "rtsp://192.168.1.99:554/h264Preview_01_sub",
    )

    assertEquals(
      "rtsp://admin:abc@192.168.1.99:554/h264Preview_01_sub",
      RtspUrlBuilder.buildUrl(nvr, "abc", channel, StreamTier.SUB),
    )
  }

  @Test
  fun buildUrl_a1Plus3110PresetFormatsMainAndSub() {
    val nvr = NvrConfig(
      host = "192.168.1.10",
      rtspPort = 554,
      username = "admin",
      preset = NvrPreset.A1_PLUS_3110,
      channelCount = 10,
    )
    val channel = CameraChannel(channelNumber = 1, label = "CAM 01")

    assertEquals(
      "rtsp://admin:pass123@192.168.1.10:554/live/1/MAIN",
      RtspUrlBuilder.buildUrl(nvr, "pass123", channel, StreamTier.MAIN),
    )
    assertEquals(
      "rtsp://admin:pass123@192.168.1.10:554/live/1/SUB",
      RtspUrlBuilder.buildUrl(nvr, "pass123", channel, StreamTier.SUB),
    )
  }

  @Test
  fun buildUrl_customTemplateReplacesChannelAliasAndInjectsCredentials() {
    val nvr = NvrConfig(
      host = "192.168.1.10",
      rtspPort = 554,
      username = "admin",
      preset = NvrPreset.CUSTOM_TEMPLATE,
      customMainTemplate = "rtsp://{host}:554/live/{channel}/MAIN",
      customSubTemplate = "rtsp://{host}:554/live/{channel}/SUB",
    )
    val channel = CameraChannel(channelNumber = 1, label = "CAM 01")

    val mainUrl = RtspUrlBuilder.buildUrl(nvr, "p* ss@1", channel, StreamTier.MAIN)
    val subUrl = RtspUrlBuilder.buildUrl(nvr, "p* ss@1", channel, StreamTier.SUB)

    assertEquals("rtsp://admin:p%2A%20ss%401@192.168.1.10:554/live/1/MAIN", mainUrl)
    assertEquals("rtsp://admin:p%2A%20ss%401@192.168.1.10:554/live/1/SUB", subUrl)
    assertEquals(
      "rtsp://admin:****@192.168.1.10:554/live/1/MAIN",
      RtspUrlBuilder.redactPassword(mainUrl),
    )
  }

  @Test
  fun redactPassword_masksSecretLeavingHostAndPath() {
    val redacted = RtspUrlBuilder.redactPassword(
      "rtsp://admin:MySecret%4099@192.168.1.50:554/cam/realmonitor?channel=1&subtype=1",
    )
    assertEquals(
      "rtsp://admin:****@192.168.1.50:554/cam/realmonitor?channel=1&subtype=1",
      redacted,
    )
  }

  @Test
  fun describeEndpoint_returnsOnlyHostAndPortNeverCredentials() {
    assertEquals(
      "192.168.1.10:554",
      RtspUrlBuilder.describeEndpoint("rtsp://admin:S3cr%40t@192.168.1.10:554/live/1/SUB"),
    )
    assertEquals(
      "192.168.1.10:8554",
      RtspUrlBuilder.describeEndpoint("rtsp://admin:p@ss:123@192.168.1.10:8554/live/2/MAIN"),
    )
    assertEquals(
      "192.168.1.10:554",
      RtspUrlBuilder.describeEndpoint("rtsp://192.168.1.10/live/1/SUB"),
    )
    assertEquals(
      "[fe80::1]:554",
      RtspUrlBuilder.describeEndpoint("rtsp://admin:pw@[fe80::1]/live/1/SUB"),
    )
    assertEquals("unknown-endpoint", RtspUrlBuilder.describeEndpoint(""))
  }

  @Test
  fun stripUserInfo_andSanitizeDiagnosticText_removeCredentials() {
    assertEquals(
      "rtsp://192.168.1.10:554/live/1/SUB",
      RtspUrlBuilder.stripUserInfo("rtsp://admin:Secret123@192.168.1.10:554/live/1/SUB"),
    )
    assertEquals(
      "Failed connecting to rtsp://192.168.1.10:554/live/1/SUB",
      RtspUrlBuilder.sanitizeDiagnosticText(
        "Failed connecting to rtsp://admin:Secret123@192.168.1.10:554/live/1/SUB",
      ),
    )
  }
}
