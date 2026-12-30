package com.cafeorder.app

import com.cafeorder.app.model.LoopingBannerPages
import kotlin.test.*

class LoopingBannerPagesTest {
    @Test fun adjacentPagesWrapInBothDirections() {
        val loop = LoopingBannerPages(3)
        val start = loop.initialPage
        assertEquals(listOf(0, 1, 2, 0, 1, 2, 0),
            (start..start + 6).map(loop::bannerIndex))
        assertEquals(2, loop.bannerIndex(start - 1))
    }

    @Test fun recenterPreservesTheBannerAndRestoresRoomToSwipe() {
        val loop = LoopingBannerPages(3)
        for (page in listOf(0, 1, 2, loop.pageCount - 3, loop.pageCount - 2, loop.pageCount - 1)) {
            val target = assertNotNull(loop.recenterTarget(page))
            assertEquals(loop.bannerIndex(page), loop.bannerIndex(target))
            assertNull(loop.recenterTarget(target))
        }
        assertNull(loop.recenterTarget(loop.initialPage + 2))
    }
}
