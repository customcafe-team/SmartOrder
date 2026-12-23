package com.cafeorder.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MainTabSelectionTest {
    @Test
    fun selectingMenuAgainRestoresInitialCatalogWithoutDiscardingCartOrBranch() {
        val state = AppState()
        val branch = state.selectedBranch
        val menu = state.menus.first()
        assertTrue(state.addConfiguredToCart(menu, com.cafeorder.app.model.defaultMenuOptions(menu), 1))
        val cart = state.cart.toList()
        state.selectedCategoryId = "bakery"
        state.menuBannerCollapseFraction = 1f
        state.menuQuery = "검색"
        state.menuDetail = menu

        state.selectMainTab(MainTab.MENU)

        assertEquals(MainTab.MENU, state.currentTab)
        assertEquals("coffee", state.selectedCategoryId)
        assertEquals(0f, state.menuBannerCollapseFraction)
        assertEquals("", state.menuQuery)
        assertNull(state.menuDetail)
        assertEquals(1L, state.tabSelectionVersion)
        assertEquals(branch, state.selectedBranch)
        assertEquals(cart, state.cart.toList())
    }

    @Test
    fun allTabPressesRequestAResetEvenWhenAlreadySelected() {
        val state = AppState()
        MainTab.entries.forEachIndexed { index, tab ->
            state.selectMainTab(tab)
            state.selectMainTab(tab)
            assertEquals(tab, state.currentTab)
            assertEquals((index + 1) * 2L, state.tabSelectionVersion)
        }
    }
}
