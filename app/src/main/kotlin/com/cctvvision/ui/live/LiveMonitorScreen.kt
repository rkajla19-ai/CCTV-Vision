package com.cctvvision.ui.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cctvvision.core.model.GridLayoutMode
import com.cctvvision.ui.theme.CctvColors
import kotlinx.coroutines.delay

@Composable
fun LiveMonitorScreen(
  viewModel: LiveMonitorViewModel,
  onOpenFullscreen: (Int) -> Unit,
  onOpenSetup: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  var showControls by remember { mutableStateOf(true) }
  var lastInteractionToken by remember { mutableLongStateOf(0L) }
  val controlsFocusRequester = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    viewModel.setFullscreenChannel(null)
  }

  // Auto-hide the TV control HUD after 7 seconds when NVR is actively streaming.
  LaunchedEffect(showControls, lastInteractionToken, uiState.nvrConfig.isConfigured) {
    if (showControls && uiState.nvrConfig.isConfigured) {
      delay(7_000)
      showControls = false
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(CctvColors.Background)
      .onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyUp) {
          lastInteractionToken++
          when (event.key) {
            Key.Menu, Key.Info -> {
              showControls = !showControls
              true
            }
            Key.PageUp, Key.ChannelUp -> {
              viewModel.nextPage()
              true
            }
            Key.PageDown, Key.ChannelDown -> {
              viewModel.previousPage()
              true
            }
            else -> false
          }
        } else {
          false
        }
      },
  ) {
    if (!uiState.isLoaded) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = "Loading CCTV Vision...",
          style = MaterialTheme.typography.titleMedium,
          color = CctvColors.TextMuted,
        )
      }
    } else if (!uiState.nvrConfig.isConfigured) {
      UnconfiguredNvrWelcome(
        onOpenSetup = onOpenSetup,
        modifier = Modifier.align(Alignment.Center),
      )
    } else {
      CameraGridContent(
        layoutMode = uiState.layoutMode,
        channels = uiState.visibleChannels,
        tileStates = uiState.tileStates,
        playerEngine = viewModel.playerEngine,
        onSelectFullscreen = onOpenFullscreen,
        onOpenControls = {
          showControls = true
          lastInteractionToken++
        },
        modifier = Modifier
          .fillMaxSize()
          .padding(10.dp),
      )

      // Compact floating trigger when HUD is hidden so users can always open controls with D-pad/click.
      if (!showControls) {
        TvPillButton(
          label = "Controls (Menu)",
          selected = false,
          onClick = {
            showControls = true
            lastInteractionToken++
          },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 8.dp),
        )
      }

      AnimatedVisibility(
        visible = showControls,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(12.dp),
      ) {
        LiveControlBar(
          uiState = uiState,
          focusRequester = controlsFocusRequester,
          onInteraction = { lastInteractionToken++ },
          onSelectLayout = { mode ->
            viewModel.selectLayout(mode)
            lastInteractionToken++
          },
          onPreviousPage = {
            viewModel.previousPage()
            lastInteractionToken++
          },
          onNextPage = {
            viewModel.nextPage()
            lastInteractionToken++
          },
          onCycleQuality = {
            viewModel.cycleQualityMode()
            lastInteractionToken++
          },
          onReconnectAll = {
            viewModel.reconnectAll()
            lastInteractionToken++
          },
          onOpenSetup = onOpenSetup,
          onHideBar = { showControls = false },
        )
      }
    }
  }
}

@Composable
private fun LiveControlBar(
  uiState: LiveMonitorUiState,
  focusRequester: FocusRequester,
  onInteraction: () -> Unit,
  onSelectLayout: (GridLayoutMode) -> Unit,
  onPreviousPage: () -> Unit,
  onNextPage: () -> Unit,
  onCycleQuality: () -> Unit,
  onReconnectAll: () -> Unit,
  onOpenSetup: () -> Unit,
  onHideBar: () -> Unit,
) {
  LaunchedEffect(Unit) {
    runCatching { focusRequester.requestFocus() }
  }
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(CctvColors.SurfaceOverlay)
      .border(1.dp, CctvColors.BorderSubtle, RoundedCornerShape(12.dp))
      .padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Column(modifier = Modifier.padding(end = 6.dp)) {
      Text(
        text = uiState.nvrConfig.name,
        style = MaterialTheme.typography.titleMedium,
        color = CctvColors.TextPrimary,
      )
      Text(
        text = "${uiState.nvrConfig.host}:${uiState.nvrConfig.rtspPort}",
        style = MaterialTheme.typography.labelSmall,
        color = CctvColors.TextMuted,
      )
    }

    GridLayoutMode.entries.forEachIndexed { index, mode ->
      TvPillButton(
        label = mode.shortLabel,
        selected = uiState.layoutMode == mode,
        onClick = { onSelectLayout(mode) },
        modifier = if (index == 0) Modifier.focusRequester(focusRequester) else Modifier,
      )
    }

    if (uiState.totalPages > 1) {
      TvPillButton(
        label = "◀ Pg ${uiState.currentPage + 1}/${uiState.totalPages}",
        selected = false,
        onClick = onPreviousPage,
      )
      TvPillButton(
        label = "▶",
        selected = false,
        onClick = onNextPage,
      )
    }

    Spacer(modifier = Modifier.weight(1f))

    TvPillButton(
      label = when (uiState.qualityMode) {
        com.cctvvision.core.model.StreamQualityMode.AUTO -> "Stream: Auto"
        com.cctvvision.core.model.StreamQualityMode.FORCE_SUB -> "Stream: Sub"
        com.cctvvision.core.model.StreamQualityMode.FORCE_MAIN -> "Stream: Main"
      },
      selected = false,
      onClick = onCycleQuality,
    )

    TvPillButton(
      label = "Reconnect",
      selected = false,
      onClick = onReconnectAll,
    )

    TvPillButton(
      label = "NVR Setup",
      selected = false,
      onClick = {
        onInteraction()
        onOpenSetup()
      },
    )

    TvPillButton(
      label = "Hide",
      selected = false,
      onClick = onHideBar,
    )
  }
}

@Composable
private fun UnconfiguredNvrWelcome(
  onOpenSetup: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val setupFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    setupFocus.requestFocus()
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = modifier
      .clip(RoundedCornerShape(16.dp))
      .background(CctvColors.Surface)
      .border(1.dp, CctvColors.BorderSubtle, RoundedCornerShape(16.dp))
      .padding(horizontal = 40.dp, vertical = 32.dp),
  ) {
    Text(
      text = "CCTV Vision",
      style = MaterialTheme.typography.headlineMedium,
      color = CctvColors.TextPrimary,
    )
    Text(
      text = "Connect your A1+ NVR to monitor 4–8 live RTSP camera feeds on Android TV.",
      style = MaterialTheme.typography.bodyLarge,
      color = CctvColors.TextMuted,
    )
    Spacer(modifier = Modifier.height(6.dp))
    TvPillButton(
      label = "Configure A1+ NVR",
      selected = true,
      onClick = onOpenSetup,
      modifier = Modifier.focusRequester(setupFocus),
    )
  }
}

@Composable
fun TvPillButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isFocused by remember { mutableStateOf(false) }
  val bg = when {
    isFocused -> CctvColors.FocusAccent
    selected -> CctvColors.FocusContainer
    else -> CctvColors.SurfaceElevated
  }
  val textColor = if (isFocused) CctvColors.OnPrimary else CctvColors.TextPrimary
  val borderColor = if (isFocused) CctvColors.TextPrimary else CctvColors.BorderSubtle

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(bg)
      .border(BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor), RoundedCornerShape(8.dp))
      .onFocusChanged { isFocused = it.isFocused }
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = textColor,
    )
  }
}
