package com.cctvvision.ui.fullscreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cctvvision.core.model.CameraTileState
import com.cctvvision.core.model.TileStatus
import com.cctvvision.player.FullscreenCameraSurface
import com.cctvvision.ui.live.LiveMonitorViewModel
import com.cctvvision.ui.live.TvPillButton
import com.cctvvision.ui.theme.CctvColors
import kotlinx.coroutines.delay

@Composable
fun FullscreenCameraScreen(
  initialChannelNumber: Int,
  viewModel: LiveMonitorViewModel,
  onBackToGrid: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  var activeChannel by remember(initialChannelNumber) { mutableIntStateOf(initialChannelNumber) }
  var showHud by remember { mutableStateOf(true) }
  var hudInteractionToken by remember { mutableLongStateOf(0L) }
  val surfaceFocusRequester = remember { FocusRequester() }
  val hudFocusRequester = remember { FocusRequester() }

  val enabledChannels = uiState.allEnabledChannels
  val currentChannel = enabledChannels.firstOrNull { it.channelNumber == activeChannel }
    ?: enabledChannels.firstOrNull()
  val effectiveChannelNumber = currentChannel?.channelNumber ?: activeChannel
  val tileState = uiState.tileStates[effectiveChannelNumber]
    ?: CameraTileState(channelNumber = effectiveChannelNumber)

  LaunchedEffect(effectiveChannelNumber) {
    viewModel.setFullscreenChannel(effectiveChannelNumber)
  }

  LaunchedEffect(showHud, hudInteractionToken) {
    if (showHud) {
      delay(5_000)
      showHud = false
    }
  }

  fun switchChannel(delta: Int) {
    if (enabledChannels.size <= 1) return
    val currentIndex = enabledChannels.indexOfFirst { it.channelNumber == effectiveChannelNumber }
      .coerceAtLeast(0)
    val nextIndex = (currentIndex + delta + enabledChannels.size) % enabledChannels.size
    activeChannel = enabledChannels[nextIndex].channelNumber
    showHud = true
    hudInteractionToken++
  }

  LaunchedEffect(showHud) {
    if (!showHud) {
      runCatching { surfaceFocusRequester.requestFocus() }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
        hudInteractionToken++
        when (event.key) {
          Key.DirectionLeft, Key.ChannelDown -> {
            if (!showHud) {
              switchChannel(-1)
              true
            } else {
              false
            }
          }
          Key.DirectionRight, Key.ChannelUp -> {
            if (!showHud) {
              switchChannel(1)
              true
            } else {
              false
            }
          }
          Key.DirectionUp, Key.DirectionDown, Key.Menu, Key.Info -> {
            if (!showHud) {
              showHud = true
              true
            } else {
              false
            }
          }
          Key.Back -> {
            onBackToGrid()
            true
          }
          else -> false
        }
      },
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .focusRequester(surfaceFocusRequester)
        .clickable {
          showHud = !showHud
          hudInteractionToken++
        },
    ) {
      FullscreenCameraSurface(
        channelNumber = effectiveChannelNumber,
        playerEngine = viewModel.playerEngine,
        modifier = Modifier.fillMaxSize(),
      )
    }

    if (tileState.status != TileStatus.LIVE) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .align(Alignment.Center)
          .background(CctvColors.SurfaceOverlay, RoundedCornerShape(12.dp))
          .padding(horizontal = 24.dp, vertical = 16.dp),
      ) {
        if (tileState.status == TileStatus.CONNECTING ||
          tileState.status == TileStatus.BUFFERING ||
          tileState.status == TileStatus.STALLED ||
          tileState.status == TileStatus.RECONNECTING
        ) {
          CircularProgressIndicator(color = CctvColors.FocusAccent)
        }
        Text(
          text = when (tileState.status) {
            TileStatus.CONNECTING -> "Loading ${currentChannel?.label ?: "CH $effectiveChannelNumber"} (Main Stream)..."
            TileStatus.BUFFERING -> "Buffering..."
            TileStatus.STALLED -> "Video stalled — recovering..."
            TileStatus.RECONNECTING -> "Reconnecting (attempt #${tileState.retryAttempt})..."
            TileStatus.AUTH_ERROR -> "Authentication failed — check NVR credentials"
            TileStatus.OFFLINE -> tileState.errorMessage ?: "Stream offline"
            TileStatus.IDLE, TileStatus.LIVE -> ""
          },
          style = MaterialTheme.typography.titleMedium,
          color = CctvColors.TextPrimary,
        )
      }
    }

    AnimatedVisibility(
      visible = showHud,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(18.dp),
    ) {
      LaunchedEffect(Unit) {
        runCatching { hudFocusRequester.requestFocus() }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(CctvColors.SurfaceOverlay)
          .border(1.dp, CctvColors.BorderSubtle, RoundedCornerShape(12.dp))
          .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Column {
          Text(
            text = currentChannel?.label ?: "CAM $effectiveChannelNumber",
            style = MaterialTheme.typography.titleMedium,
            color = CctvColors.TextPrimary,
          )
          val metaParts = listOfNotNull(
            tileState.activeTier.label,
            tileState.resolutionLabel.takeIf { it.isNotEmpty() },
            tileState.status.badgeText,
          )
          Text(
            text = metaParts.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = CctvColors.TextMuted,
          )
        }

        Spacer(modifier = Modifier.weight(1f))

        TvPillButton(
          label = "◀ Prev",
          selected = false,
          onClick = { switchChannel(-1) },
          modifier = Modifier.focusRequester(hudFocusRequester),
        )
        TvPillButton(
          label = "Next ▶",
          selected = false,
          onClick = { switchChannel(1) },
        )
        TvPillButton(
          label = if (tileState.isMuted) "Audio: Muted" else "Audio: On",
          selected = !tileState.isMuted,
          onClick = {
            viewModel.setAudioMuted(effectiveChannelNumber, !tileState.isMuted)
            hudInteractionToken++
          },
        )
        TvPillButton(
          label = "Stream: ${uiState.qualityMode.name}",
          selected = false,
          onClick = {
            viewModel.cycleQualityMode()
            hudInteractionToken++
          },
        )
        TvPillButton(
          label = "Reconnect",
          selected = false,
          onClick = {
            viewModel.reconnectChannel(effectiveChannelNumber)
            hudInteractionToken++
          },
        )
        TvPillButton(
          label = "Grid View",
          selected = true,
          onClick = onBackToGrid,
        )
      }
    }
  }
}
