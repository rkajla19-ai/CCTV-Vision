package com.cctvvision.player

import android.view.SurfaceView
import android.view.TextureView
import com.cctvvision.core.model.CameraTileState
import com.cctvvision.core.model.StreamTier
import kotlinx.coroutines.flow.StateFlow

/**
 * Desired active RTSP stream binding for a single camera slot.
 */
data class StreamRequest(
  val channelNumber: Int,
  val rtspUrl: String,
  val tier: StreamTier,
  val audioEnabled: Boolean = false,
  val audioMuted: Boolean = !audioEnabled,
)

/**
 * Abstracts multi-stream video playback and surface lifecycle for Android TV camera views.
 */
interface CameraPlayerEngine {
  val tileStates: StateFlow<Map<Int, CameraTileState>>

  fun syncStreams(requests: List<StreamRequest>, forceRtpTcp: Boolean)
  fun setAudioMuted(channelNumber: Int, muted: Boolean)
  fun reconnectChannel(channelNumber: Int)
  fun reconnectAll()
  fun attachTextureView(channelNumber: Int, textureView: TextureView)
  fun detachTextureView(channelNumber: Int, textureView: TextureView)
  fun attachSurfaceView(channelNumber: Int, surfaceView: SurfaceView)
  fun detachSurfaceView(channelNumber: Int, surfaceView: SurfaceView)
  fun releaseAll()
}
