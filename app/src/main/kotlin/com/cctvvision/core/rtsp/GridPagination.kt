package com.cctvvision.core.rtsp

import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.GridLayoutMode

/**
 * Pure pagination and featured-slot ordering helper for 4-8 camera Android TV layouts.
 */
object GridPagination {

  fun totalPages(enabledChannelCount: Int, layout: GridLayoutMode): Int {
    if (enabledChannelCount <= 0) return 1
    val pageSize = layout.visibleCount.coerceAtLeast(1)
    return (enabledChannelCount + pageSize - 1) / pageSize
  }

  fun clampPage(page: Int, enabledChannelCount: Int, layout: GridLayoutMode): Int {
    val maxIndex = (totalPages(enabledChannelCount, layout) - 1).coerceAtLeast(0)
    return page.coerceIn(0, maxIndex)
  }

  /**
   * Returns the ordered slice of channels to render for the active page and layout.
   * For [GridLayoutMode.FEATURED_1_PLUS_5], if [featuredChannelNumber] is among the enabled
   * channels on the current page (or globally), it is placed in index 0 (the large primary tile).
   */
  fun channelsForPage(
    allChannels: List<CameraChannel>,
    layout: GridLayoutMode,
    page: Int,
    featuredChannelNumber: Int? = null,
  ): List<CameraChannel> {
    val enabled = allChannels.filter { it.enabled }.sortedBy { it.channelNumber }
    if (enabled.isEmpty()) return emptyList()

    val pageSize = layout.visibleCount
    val clampedPage = clampPage(page, enabled.size, layout)
    val startIndex = clampedPage * pageSize
    val slice = enabled.drop(startIndex).take(pageSize)

    if (layout == GridLayoutMode.FEATURED_1_PLUS_5 && featuredChannelNumber != null) {
      val featuredInSlice = slice.firstOrNull { it.channelNumber == featuredChannelNumber }
      if (featuredInSlice != null && slice.first().channelNumber != featuredChannelNumber) {
        return listOf(featuredInSlice) + slice.filterNot { it.channelNumber == featuredChannelNumber }
      }
      val featuredGlobal = enabled.firstOrNull { it.channelNumber == featuredChannelNumber }
      if (featuredGlobal != null && slice.none { it.channelNumber == featuredChannelNumber }) {
        return listOf(featuredGlobal) + slice.take((pageSize - 1).coerceAtLeast(0))
      }
    }

    return slice
  }
}
