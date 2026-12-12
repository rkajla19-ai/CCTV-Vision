package com.cctvvision.player

import android.view.SurfaceView
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Renders RTSP video inside a Compose grid tile using [TextureView] so focus borders,
 * rounded clipping, and status badges composite cleanly on Android TV.
 */
@Composable
fun GridCameraSurface(
  channelNumber: Int,
  playerEngine: CameraPlayerEngine,
  modifier: Modifier = Modifier,
) {
  key(channelNumber) {
    val context = LocalContext.current
    val textureView = remember(channelNumber) { TextureView(context) }

    DisposableEffect(channelNumber, playerEngine, textureView) {
      playerEngine.attachTextureView(channelNumber, textureView)
      onDispose {
        playerEngine.detachTextureView(channelNumber, textureView)
      }
    }

    AndroidView(
      factory = { textureView },
      modifier = modifier,
    )
  }
}

/**
 * Renders full-screen 1x1 camera video using [TextureView] so MediaTek Codec2 TV
 * decoders avoid PqLink/HW-plane allocation rejections on >FHD main streams.
 */
@Composable
fun FullscreenCameraSurface(
  channelNumber: Int,
  playerEngine: CameraPlayerEngine,
  modifier: Modifier = Modifier,
) {
  key(channelNumber) {
    val context = LocalContext.current
    val textureView = remember(channelNumber) { TextureView(context) }

    DisposableEffect(channelNumber, playerEngine, textureView) {
      playerEngine.attachTextureView(channelNumber, textureView)
      onDispose {
        playerEngine.detachTextureView(channelNumber, textureView)
      }
    }

    AndroidView(
      factory = { textureView },
      modifier = modifier,
    )
  }
}
