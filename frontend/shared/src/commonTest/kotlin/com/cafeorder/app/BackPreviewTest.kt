package com.cafeorder.app

import com.cafeorder.app.ui.components.PreviewAddress
import com.cafeorder.app.ui.components.backPreviewTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class BackPreviewTest {
    @Test fun localBackTargetsSameEntryBeforeParent() {
        assertEquals(PreviewAddress(2L, "menu-list"),
            backPreviewTarget(2L, "menu-list", PreviewAddress(1L, "home")))
    }

    @Test fun rootBackTargetsExactParentPage() {
        assertEquals(PreviewAddress(1L, "group-menu"),
            backPreviewTarget(2L, null, PreviewAddress(1L, "group-menu")))
        assertNull(backPreviewTarget(2L, null, null))
    }

    @Test fun repeatedRouteVisitsCannotShareFrames() {
        assertNotEquals(PreviewAddress(1L, "menu-list"), PreviewAddress(2L, "menu-list"))
    }
}
