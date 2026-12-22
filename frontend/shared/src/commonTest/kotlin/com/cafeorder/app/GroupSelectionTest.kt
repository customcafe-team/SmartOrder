package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupSelectionTest {
    private val menu = MenuItem("coffee", "coffee", "아메리카노", 4000, storeId = "store", stockQuantity = 3)
    private val options = defaultMenuOptions(menu)
    private val selection = GroupSelectionSnapshot("g", "s", "member", "store", 2, 9000,
        "JOINED", "revision-1", emptyList())

    @Test
    fun countAndAmountLimitsIncludeOptionsAndStockIsAggregated() {
        val first = emptyList<ConfiguredCartItem>().groupAdd(menu, options, 1)
        assertNull(groupSelectionError(first, selection))
        val second = first.groupAdd(menu, options.copy(extraShot = true), 1)
        assertEquals(2L, second.groupQuantity())
        assertEquals(8500L, second.groupAmount())
        assertNull(groupSelectionError(second, selection))
        assertNotNull(groupSelectionError(second.groupAdd(menu, options, 1), selection))
        assertNotNull(groupSelectionError(second, selection.copy(maxAmount = 8000)))
        val four = second.groupAdd(menu, options, 2)
        assertNotNull(groupSelectionError(four, selection.copy(maxItems = null, maxAmount = null)))
        assertNotNull(groupSelectionError(first, selection.copy(storeId = "other")))
    }

    @Test
    fun groupDraftJsonUsesOnlyMenuOptionsAndQuantity() {
        val lines = listOf(ConfiguredCartItem(menu, options, 2))
        val sent = lines.groupSelectionJson().single() as JsonObject
        assertEquals(setOf("menu_id", "selected_options", "quantity"), sent.keys)
        val result = selection.copy(myStatus = "MENU_CONFIRMED", revision = "revision-2",
            items = listOf(GroupSelectionItem(menu.id, options.toCartJson(), 2, 4000)))
        assertTrue(result.matchesSaved(lines))
        assertFalse(result.copy(items = result.items.map { it.copy(quantity = 1) }).matchesSaved(lines))
        assertFalse(result.copy(myStatus = "JOINED").matchesSaved(lines))
        assertEquals(2, result.resolveDraft(listOf(menu)).single().quantity)
        assertFalse(result.resolveDraft(emptyList()).single().serverDataValid)
    }

    @Test
    fun readSnapshotMustBelongToCurrentMemberAndSession() {
        assertEquals(selection, selection.checked("g", "s", "member"))
        assertFailsWith<IllegalArgumentException> { selection.checked("g", "other", "member") }
        assertFailsWith<IllegalArgumentException> { selection.checked("g", "s", "other") }
        assertFailsWith<IllegalArgumentException> { selection.copy(revision = "").checked("g", "s", "member") }
        assertFailsWith<IllegalArgumentException> { selection.copy(myStatus = "DECLINED").checked("g", "s", "member") }
    }
}
