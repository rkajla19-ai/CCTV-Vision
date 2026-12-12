package com.cctvvision.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.CameraTileState
import com.cctvvision.core.model.GridLayoutMode
import com.cctvvision.player.CameraPlayerEngine
import com.cctvvision.ui.theme.CctvColors

/**
 * Renders 4, 6, or 8 camera tiles using TV-optimized 16:9 grid geometries.
 */
@Composable
fun CameraGridContent(
  layoutMode: GridLayoutMode,
  channels: List<CameraChannel>,
  tileStates: Map<Int, CameraTileState>,
  playerEngine: CameraPlayerEngine,
  onSelectFullscreen: (Int) -> Unit,
  onOpenControls: () -> Unit,
  modifier: Modifier = Modifier,
) {
  when (layoutMode) {
    GridLayoutMode.GRID_2X2 -> UniformMatrixGrid(
      columns = 2,
      rows = 2,
      channels = channels,
      tileStates = tileStates,
      playerEngine = playerEngine,
      onSelectFullscreen = onSelectFullscreen,
      onOpenControls = onOpenControls,
      modifier = modifier,
    )
    GridLayoutMode.GRID_3X2 -> UniformMatrixGrid(
      columns = 3,
      rows = 2,
      channels = channels,
      tileStates = tileStates,
      playerEngine = playerEngine,
      onSelectFullscreen = onSelectFullscreen,
      onOpenControls = onOpenControls,
      modifier = modifier,
    )
    GridLayoutMode.GRID_4X2 -> UniformMatrixGrid(
      columns = 4,
      rows = 2,
      channels = channels,
      tileStates = tileStates,
      playerEngine = playerEngine,
      onSelectFullscreen = onSelectFullscreen,
      onOpenControls = onOpenControls,
      modifier = modifier,
    )
    GridLayoutMode.FEATURED_1_PLUS_5 -> FeaturedOnePlusFiveGrid(
      channels = channels,
      tileStates = tileStates,
      playerEngine = playerEngine,
      onSelectFullscreen = onSelectFullscreen,
      onOpenControls = onOpenControls,
      modifier = modifier,
    )
  }
}

@Composable
private fun UniformMatrixGrid(
  columns: Int,
  rows: Int,
  channels: List<CameraChannel>,
  tileStates: Map<Int, CameraTileState>,
  playerEngine: CameraPlayerEngine,
  onSelectFullscreen: (Int) -> Unit,
  onOpenControls: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = 6.dp
  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(spacing),
  ) {
    for (r in 0 until rows) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(spacing),
      ) {
        for (c in 0 until columns) {
          val index = r * columns + c
          val channel = channels.getOrNull(index)
          if (channel != null) {
            key(channel.channelNumber) {
              CameraTile(
                channel = channel,
                tileState = tileStates[channel.channelNumber]
                  ?: CameraTileState(channelNumber = channel.channelNumber),
                playerEngine = playerEngine,
                onSelectFullscreen = { onSelectFullscreen(channel.channelNumber) },
                onOpenControls = onOpenControls,
                modifier = Modifier
                  .fillMaxHeight()
                  .weight(1f),
              )
            }
          } else {
            EmptySlotPlaceholder(
              slotNumber = index + 1,
              modifier = Modifier
                .fillMaxHeight()
                .weight(1f),
            )
          }
        }
      }
    }
  }
}

/**
 * 1+5 layout: top-left 2/3 width x 2/3 height primary camera, 2 stacked right-column tiles,
 * and 3 bottom-row tiles.
 */
@Composable
private fun FeaturedOnePlusFiveGrid(
  channels: List<CameraChannel>,
  tileStates: Map<Int, CameraTileState>,
  playerEngine: CameraPlayerEngine,
  onSelectFullscreen: (Int) -> Unit,
  onOpenControls: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = 6.dp
  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(spacing),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .weight(2f),
      horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
      val featured = channels.getOrNull(0)
      if (featured != null) {
        key(featured.channelNumber) {
          CameraTile(
            channel = featured,
            tileState = tileStates[featured.channelNumber]
              ?: CameraTileState(channelNumber = featured.channelNumber),
            playerEngine = playerEngine,
            isFeatured = true,
            onSelectFullscreen = { onSelectFullscreen(featured.channelNumber) },
            onOpenControls = onOpenControls,
            modifier = Modifier
              .fillMaxHeight()
              .weight(2f),
          )
        }
      } else {
        EmptySlotPlaceholder(
          slotNumber = 1,
          modifier = Modifier
            .fillMaxHeight()
            .weight(2f),
        )
      }

      Column(
        modifier = Modifier
          .fillMaxHeight()
          .weight(1f),
        verticalArrangement = Arrangement.spacedBy(spacing),
      ) {
        for (idx in 1..2) {
          val ch = channels.getOrNull(idx)
          if (ch != null) {
            key(ch.channelNumber) {
              CameraTile(
                channel = ch,
                tileState = tileStates[ch.channelNumber]
                  ?: CameraTileState(channelNumber = ch.channelNumber),
                playerEngine = playerEngine,
                onSelectFullscreen = { onSelectFullscreen(ch.channelNumber) },
                onOpenControls = onOpenControls,
                modifier = Modifier
                  .fillMaxWidth()
                  .weight(1f),
              )
            }
          } else {
            EmptySlotPlaceholder(
              slotNumber = idx + 1,
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f),
      horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
      for (idx in 3..5) {
        val ch = channels.getOrNull(idx)
        if (ch != null) {
          key(ch.channelNumber) {
            CameraTile(
              channel = ch,
              tileState = tileStates[ch.channelNumber]
                ?: CameraTileState(channelNumber = ch.channelNumber),
              playerEngine = playerEngine,
              onSelectFullscreen = { onSelectFullscreen(ch.channelNumber) },
              onOpenControls = onOpenControls,
              modifier = Modifier
                .fillMaxHeight()
                .weight(1f),
            )
          }
        } else {
          EmptySlotPlaceholder(
            slotNumber = idx + 1,
            modifier = Modifier
              .fillMaxHeight()
              .weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun EmptySlotPlaceholder(
  slotNumber: Int,
  modifier: Modifier = Modifier,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .background(CctvColors.TileBackground, RoundedCornerShape(8.dp))
      .border(1.dp, CctvColors.BorderSubtle, RoundedCornerShape(8.dp)),
  ) {
    Text(
      text = "NO CAM ($slotNumber)",
      style = MaterialTheme.typography.labelMedium,
      color = CctvColors.TextMuted,
    )
  }
}
