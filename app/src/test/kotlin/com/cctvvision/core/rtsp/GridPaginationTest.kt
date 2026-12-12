package com.cctvvision.core.rtsp

import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.GridLayoutMode
import com.cctvvision.core.model.NvrConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class GridPaginationTest {

  @Test
  fun totalPages_calculatesAcrossFourSixEightLayouts() {
    assertEquals(2, GridPagination.totalPages(8, GridLayoutMode.GRID_2X2))
    assertEquals(2, GridPagination.totalPages(8, GridLayoutMode.GRID_3X2))
    assertEquals(1, GridPagination.totalPages(8, GridLayoutMode.GRID_4X2))
    assertEquals(2, GridPagination.totalPages(16, GridLayoutMode.GRID_4X2))
  }

  @Test
  fun channelsForPage_skipsDisabledAndSlicesCorrectly() {
    val channels = NvrConfig.defaultChannels(8).map { ch ->
      if (ch.channelNumber == 2) ch.copy(enabled = false) else ch
    }

    val page0 = GridPagination.channelsForPage(channels, GridLayoutMode.GRID_2X2, page = 0)
    assertEquals(listOf(1, 3, 4, 5), page0.map { it.channelNumber })

    val page1 = GridPagination.channelsForPage(channels, GridLayoutMode.GRID_2X2, page = 1)
    assertEquals(listOf(6, 7, 8), page1.map { it.channelNumber })
  }

  @Test
  fun channelsForPage_promotesFeaturedChannelToSlotZeroInOnePlusFive() {
    val channels = NvrConfig.defaultChannels(8)
    val visible = GridPagination.channelsForPage(
      allChannels = channels,
      layout = GridLayoutMode.FEATURED_1_PLUS_5,
      page = 0,
      featuredChannelNumber = 5,
    )
    assertEquals(listOf(5, 1, 2, 3, 4, 6), visible.map { it.channelNumber })
  }
}
