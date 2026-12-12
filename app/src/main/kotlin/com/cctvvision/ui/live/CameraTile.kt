package com.cctvvision.ui.live

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.CameraTileState
import com.cctvvision.core.model.TileStatus
import com.cctvvision.player.CameraPlayerEngine
import com.cctvvision.player.GridCameraSurface
import com.cctvvision.ui.theme.CctvColors

/**
 * Single focusable camera viewport in the Android TV monitoring grid.
 */
@Composable
fun CameraTile(
  channel: CameraChannel,
  tileState: CameraTileState,
  playerEngine: CameraPlayerEngine,
  isFeatured: Boolean = false,
  onSelectFullscreen: () -> Unit,
  onOpenControls: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isFocused by remember { mutableStateOf(false) }

  val borderColor by animateColorAsState(
    targetValue = if (isFocused) CctvColors.FocusAccent else CctvColors.BorderSubtle,
    label = "tileBorderColor",
  )
  val borderWidth = if (isFocused) 3.dp else 1.dp
  val shape = RoundedCornerShape(8.dp)

  Box(
    modifier = modifier
      .clip(shape)
      .background(CctvColors.TileBackground)
      .border(BorderStroke(borderWidth, borderColor), shape)
      .onFocusChanged { isFocused = it.isFocused }
      .onKeyEvent { event ->
        if (event.type == KeyEventType.KeyUp) {
          when (event.key) {
            Key.Menu, Key.Info -> {
              onOpenControls()
              true
            }
            else -> false
          }
        } else {
          false
        }
      }
      .clickable(onClick = onSelectFullscreen),
  ) {
    GridCameraSurface(
      channelNumber = channel.channelNumber,
      playerEngine = playerEngine,
      modifier = Modifier.fillMaxSize(),
    )

    // Subtle top gradient scrim for readable telemetry badges.
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            colors = listOf(Color(0xAA000000), Color.Transparent),
          ),
        )
        .padding(horizontal = 10.dp, vertical = 8.dp)
        .align(Alignment.TopCenter),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f, fill = false),
        ) {
          Text(
            text = channel.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = CctvColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isFeatured) "FEATURED · ${tileState.activeTier.label}" else tileState.activeTier.label,
            style = MaterialTheme.typography.labelSmall,
            color = CctvColors.TextMuted,
            modifier = Modifier
              .background(Color(0x88101622), RoundedCornerShape(4.dp))
              .padding(horizontal = 5.dp, vertical = 2.dp),
          )
          if (tileState.resolutionLabel.isNotEmpty()) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = tileState.resolutionLabel,
              style = MaterialTheme.typography.labelSmall,
              color = CctvColors.TextMuted,
            )
          }
        }

        Spacer(modifier = Modifier.width(8.dp))
        TileStatusPill(status = tileState.status)
      }
    }

    if (tileState.status != TileStatus.LIVE) {
      TileOverlayMessage(
        channel = channel,
        tileState = tileState,
        modifier = Modifier.align(Alignment.Center),
      )
    }

    if (isFocused) {
      Text(
        text = "OK: Fullscreen",
        style = MaterialTheme.typography.labelSmall,
        color = CctvColors.OnPrimary,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(8.dp)
          .background(CctvColors.FocusAccent, RoundedCornerShape(4.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }
  }
}

@Composable
private fun TileStatusPill(status: TileStatus) {
  val dotColor = when (status) {
    TileStatus.LIVE -> CctvColors.StatusLive
    TileStatus.CONNECTING, TileStatus.BUFFERING -> CctvColors.StatusConnecting
    TileStatus.STALLED, TileStatus.RECONNECTING -> CctvColors.StatusWarning
    TileStatus.OFFLINE, TileStatus.AUTH_ERROR -> CctvColors.StatusError
    TileStatus.IDLE -> CctvColors.TextMuted
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .background(Color(0xAA070A0F), RoundedCornerShape(12.dp))
      .padding(horizontal = 7.dp, vertical = 3.dp),
  ) {
    Box(
      modifier = Modifier
        .size(7.dp)
        .clip(CircleShape)
        .background(dotColor),
    )
    Spacer(modifier = Modifier.width(5.dp))
    Text(
      text = status.badgeText,
      style = MaterialTheme.typography.labelSmall,
      color = CctvColors.TextPrimary,
    )
  }
}

@Composable
private fun TileOverlayMessage(
  channel: CameraChannel,
  tileState: CameraTileState,
  modifier: Modifier = Modifier,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .background(Color(0xB3070A0F), RoundedCornerShape(8.dp))
      .padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    if (tileState.status == TileStatus.CONNECTING ||
      tileState.status == TileStatus.BUFFERING ||
      tileState.status == TileStatus.STALLED ||
      tileState.status == TileStatus.RECONNECTING
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(22.dp),
        strokeWidth = 2.dp,
        color = CctvColors.FocusAccent,
      )
    }

    val message = when (tileState.status) {
      TileStatus.CONNECTING -> "Connecting ${channel.label}..."
      TileStatus.BUFFERING -> "Buffering stream..."
      TileStatus.STALLED -> "Stream stalled — recovering..."
      TileStatus.RECONNECTING -> "Reconnecting (attempt #${tileState.retryAttempt})"
      TileStatus.AUTH_ERROR -> "Authentication failed"
      TileStatus.OFFLINE -> tileState.errorMessage ?: "Camera offline"
      TileStatus.IDLE -> "Standby"
      TileStatus.LIVE -> ""
    }

    if (message.isNotEmpty()) {
      Text(
        text = message,
        style = MaterialTheme.typography.labelMedium,
        color = CctvColors.TextPrimary,
      )
    }
  }
}
