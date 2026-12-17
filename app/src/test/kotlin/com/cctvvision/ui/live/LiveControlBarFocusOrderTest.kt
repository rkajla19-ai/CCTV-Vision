package com.cctvvision.ui.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveControlBarFocusOrderTest {

  @Test
  fun neighborsFor_eightControlButtonsBridgesLeftGroupToRightGroupAcrossSpacer() {
    // Left group (0..3): 4 CAM, 6 CAM, 1+5, 8 CAM
    // Right group (4..7): Stream, Reconnect, NVR Setup, Hide
    val first = ControlBarFocusOrder.neighborsFor(index = 0, totalCount = 8)
    assertNull(first.leftIndex)
    assertEquals(1, first.rightIndex)

    // Pressing RIGHT from last left-group button (8 CAM at index 3) must move to Stream (index 4).
    val lastLeft = ControlBarFocusOrder.neighborsFor(index = 3, totalCount = 8)
    assertEquals(2, lastLeft.leftIndex)
    assertEquals(4, lastLeft.rightIndex)

    // Pressing LEFT from first right-group button (Stream at index 4) must return to 8 CAM (index 3).
    val firstRight = ControlBarFocusOrder.neighborsFor(index = 4, totalCount = 8)
    assertEquals(3, firstRight.leftIndex)
    assertEquals(5, firstRight.rightIndex)

    // NVR Setup (index 6) sits between Reconnect (5) and Hide (7).
    val nvrSetup = ControlBarFocusOrder.neighborsFor(index = 6, totalCount = 8)
    assertEquals(5, nvrSetup.leftIndex)
    assertEquals(7, nvrSetup.rightIndex)

    val last = ControlBarFocusOrder.neighborsFor(index = 7, totalCount = 8)
    assertEquals(6, last.leftIndex)
    assertNull(last.rightIndex)
  }

  @Test
  fun neighborsFor_tenButtonsWithPaginationKeepsAllItemsReachable() {
    // Uneven left+pagination group (0..5) -> right group (6..9)
    val nextPage = ControlBarFocusOrder.neighborsFor(index = 5, totalCount = 10)
    assertEquals(4, nextPage.leftIndex)
    assertEquals(6, nextPage.rightIndex)

    val stream = ControlBarFocusOrder.neighborsFor(index = 6, totalCount = 10)
    assertEquals(5, stream.leftIndex)
    assertEquals(7, stream.rightIndex)

    val nvrSetup = ControlBarFocusOrder.neighborsFor(index = 8, totalCount = 10)
    assertEquals(7, nvrSetup.leftIndex)
    assertEquals(9, nvrSetup.rightIndex)
  }

  @Test
  fun neighborsFor_handlesSingleAndOutOfRangeCountsSafely() {
    val single = ControlBarFocusOrder.neighborsFor(index = 0, totalCount = 1)
    assertNull(single.leftIndex)
    assertNull(single.rightIndex)

    val empty = ControlBarFocusOrder.neighborsFor(index = 0, totalCount = 0)
    assertNull(empty.leftIndex)
    assertNull(empty.rightIndex)

    val outOfRange = ControlBarFocusOrder.neighborsFor(index = 8, totalCount = 8)
    assertNull(outOfRange.leftIndex)
    assertNull(outOfRange.rightIndex)
  }
}
