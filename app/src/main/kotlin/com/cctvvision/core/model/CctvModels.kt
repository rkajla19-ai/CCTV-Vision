package com.cctvvision.core.model

import kotlinx.serialization.Serializable

/**
 * Supported Android TV multi-camera grid layouts (4 to 8 simultaneous cameras).
 */
@Serializable
enum class GridLayoutMode(
  val visibleCount: Int,
  val displayName: String,
  val shortLabel: String,
) {
  GRID_2X2(visibleCount = 4, displayName = "4 Cameras (2×2)", shortLabel = "4 CAM"),
  GRID_3X2(visibleCount = 6, displayName = "6 Cameras (3×2)", shortLabel = "6 CAM"),
  FEATURED_1_PLUS_5(visibleCount = 6, displayName = "6 Cameras (1+5)", shortLabel = "1+5"),
  GRID_4X2(visibleCount = 8, displayName = "8 Cameras (4×2)", shortLabel = "8 CAM"),
}

/**
 * Controls how Main vs Sub RTSP streams are chosen across grid and full-screen views.
 */
@Serializable
enum class StreamQualityMode(val label: String) {
  AUTO("Auto (Sub Grid / Main Full)"),
  FORCE_SUB("Sub Stream (Low Bandwidth)"),
  FORCE_MAIN("Main Stream (Full HD)"),
}

/**
 * Physical stream tier requested from the A1+ NVR.
 */
enum class StreamTier(val label: String) {
  MAIN("MAIN"),
  SUB("SUB"),
}

/**
 * Known RTSP URL conventions used by A1+ NVR firmware variants and compatible NVRs.
 */
@Serializable
enum class NvrPreset(
  val displayName: String,
  val mainPathTemplate: String,
  val subPathTemplate: String,
) {
  A1_PLUS_3110(
    displayName = "A1+ 3110 NVR 4K (/live/{ch}/MAIN)",
    mainPathTemplate = "/live/{ch}/MAIN",
    subPathTemplate = "/live/{ch}/SUB",
  ),
  A1_PLUS_DAHUA(
    displayName = "A1+ / Dahua (/cam/realmonitor)",
    mainPathTemplate = "/cam/realmonitor?channel={ch}&subtype=0",
    subPathTemplate = "/cam/realmonitor?channel={ch}&subtype=1",
  ),
  A1_PLUS_HIKVISION(
    displayName = "A1+ / Hikvision (/Streaming/Channels)",
    mainPathTemplate = "/Streaming/Channels/{ch}01",
    subPathTemplate = "/Streaming/Channels/{ch}02",
  ),
  A1_PLUS_CH(
    displayName = "A1+ Standard (/ch01/0)",
    mainPathTemplate = "/ch{ch2}/0",
    subPathTemplate = "/ch{ch2}/1",
  ),
  A1_PLUS_LIVE(
    displayName = "A1+ Live (/live/ch01_0)",
    mainPathTemplate = "/live/ch{ch2}_0",
    subPathTemplate = "/live/ch{ch2}_1",
  ),
  CUSTOM_TEMPLATE(
    displayName = "Custom RTSP Template",
    mainPathTemplate = "/cam/realmonitor?channel={ch}&subtype=0",
    subPathTemplate = "/cam/realmonitor?channel={ch}&subtype=1",
  ),
}

/**
 * Persistent configuration for a single A1+ NVR unit. Password is stored separately in [com.cctvvision.core.security.CredentialStore].
 */
@Serializable
data class NvrConfig(
  val id: String = DEFAULT_NVR_ID,
  val name: String = "A1+ NVR",
  val host: String = "",
  val rtspPort: Int = DEFAULT_RTSP_PORT,
  val username: String = "admin",
  val preset: NvrPreset = NvrPreset.A1_PLUS_DAHUA,
  val customMainTemplate: String = "rtsp://{user}:{pass}@{host}:{port}/cam/realmonitor?channel={ch}&subtype=0",
  val customSubTemplate: String = "rtsp://{user}:{pass}@{host}:{port}/cam/realmonitor?channel={ch}&subtype=1",
  val channelCount: Int = DEFAULT_CHANNEL_COUNT,
  val forceRtpTcp: Boolean = true,
) {
  val isConfigured: Boolean
    get() = host.isNotBlank() && rtspPort in 1..65535

  companion object {
    const val DEFAULT_NVR_ID = "primary_a1_nvr"
    const val DEFAULT_RTSP_PORT = 554
    const val DEFAULT_CHANNEL_COUNT = 4

    fun defaultChannels(count: Int): List<CameraChannel> {
      val clamped = count.coerceIn(1, 16)
      return (1..clamped).map { num ->
        CameraChannel(
          channelNumber = num,
          label = "CAM ${num.toString().padStart(2, '0')}",
        )
      }
    }
  }
}

/**
 * Per-channel configuration on the NVR.
 */
@Serializable
data class CameraChannel(
  val channelNumber: Int,
  val label: String,
  val enabled: Boolean = true,
  val customMainUrl: String = "",
  val customSubUrl: String = "",
  val audioEnabled: Boolean = false,
)

/**
 * Live playback health state of an individual camera tile.
 */
enum class TileStatus(val badgeText: String) {
  IDLE("IDLE"),
  CONNECTING("CONNECTING"),
  LIVE("LIVE"),
  BUFFERING("BUFFERING"),
  STALLED("STALLED"),
  RECONNECTING("RETRYING"),
  OFFLINE("OFFLINE"),
  AUTH_ERROR("AUTH ERROR"),
}

/**
 * UI-ready state for a camera stream managed by the player pool.
 */
data class CameraTileState(
  val channelNumber: Int,
  val status: TileStatus = TileStatus.IDLE,
  val activeTier: StreamTier = StreamTier.SUB,
  val retryAttempt: Int = 0,
  val errorMessage: String? = null,
  val videoWidth: Int = 0,
  val videoHeight: Int = 0,
  val isMuted: Boolean = true,
  val lastRenderedFrameMs: Long = 0L,
) {
  val resolutionLabel: String
    get() = if (videoWidth > 0 && videoHeight > 0) "${videoWidth}×${videoHeight}" else ""
}

/**
 * Root persisted monitor preferences.
 */
@Serializable
data class MonitorPreferences(
  val layoutMode: GridLayoutMode = GridLayoutMode.GRID_2X2,
  val qualityMode: StreamQualityMode = StreamQualityMode.AUTO,
  val currentPage: Int = 0,
  val featuredChannelNumber: Int? = null,
)
