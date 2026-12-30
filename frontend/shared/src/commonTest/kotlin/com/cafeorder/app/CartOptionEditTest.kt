package com.cafeorder.app

import com.cafeorder.app.model.*
import com.cafeorder.app.repository.CouponMasterInfo
import com.cafeorder.app.repository.UserCouponRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertFalse

class CartOptionEditTest {
    private val menu = MenuItem("coffee-1", "coffee", "아메리카노", 3500, stockQuantity = 100)
    private val ice = defaultMenuOptions(menu)
    private val hot = ice.copy(temperature = DrinkTemperature.HOT)
    private fun row(id: String, options: MenuOptions, quantity: Int, item: MenuItem = menu) =
        ConfiguredCartItem(item, options, quantity, serverId = id)

    @Test
    fun editsExistingRowAndRecalculatesPrice() {
        val original = row("a", ice, 2)
        val options = ice.copy(size = DrinkSize.LARGE, extraShot = true, vanillaSyrup = true)
        val plan = assertNotNull(planCartOptionEdit(original, listOf(original), options, 3))
        assertNull(plan.target)
        assertEquals("a", plan.result.serverId)
        assertEquals(options, plan.result.options)
        assertEquals(3, plan.result.quantity)
        assertEquals(5000, plan.unitPrice)
        assertEquals(15000, plan.result.lineTotal)
    }

    @Test
    fun optionPriceChangeRechecksCouponMinimum() {
        val original = row("a", ice.copy(size = DrinkSize.LARGE, extraShot = true), 1)
        val couponInfo = CouponMasterInfo("morning", "모닝 할인", 1000, 4000, 8, 11, true)
        val coupon = UserCouponRow("issued", couponInfo.id, "2026-12-28", coupons = couponInfo)
        val nine = CouponSeoulTime("2026-12-28", 9, true)
        assertNull(coupon.checkoutCouponUnavailableReason(original.lineTotal, nine))
        val plan = assertNotNull(planCartOptionEdit(original, listOf(original), ice, 1))
        val newSubtotal = personalCartAmount(listOf(plan.result))
        assertEquals(3500, newSubtotal)
        assertEquals("최소 주문 금액이 부족합니다.", coupon.checkoutCouponUnavailableReason(checkNotNull(newSubtotal), nine))
    }

    @Test
    fun mergesOnlyMatchingVariant() {
        val original = row("hot", hot, 2)
        val target = row("ice", ice, 3)
        val other = row("large", ice.copy(size = DrinkSize.LARGE), 1)
        val plan = assertNotNull(planCartOptionEdit(original, listOf(original, target, other), ice, 4))
        assertEquals("ice", plan.target?.serverId)
        assertEquals("ice", plan.result.serverId)
        assertEquals(7, plan.savedQuantity)
    }

    @Test
    fun neverTruncatesMergedQuantity() {
        val original = row("hot", hot, 2)
        val target = row("ice", ice, 98)
        val lines = listOf(original, target)
        assertEquals(1, cartOptionEditLimit(original, lines, ice))
        assertNull(planCartOptionEdit(original, lines, ice, 2))
        assertEquals(99, planCartOptionEdit(original, lines, ice, 1)?.savedQuantity)
    }

    @Test
    fun fullStockStillAllowsReplacingOriginalQuantity() {
        val limited = menu.copy(stockQuantity = 5)
        val original = row("hot", hot, 3, limited)
        val other = row("ice", ice, 2, limited)
        val lines = listOf(original, other)
        assertEquals(3, cartOptionEditLimit(original, lines, ice))
        assertNotNull(planCartOptionEdit(original, lines, ice, 3))
        assertNull(planCartOptionEdit(original, lines, ice, 4))
    }

    @Test
    fun invalidBlockedAndSoldOutRowsCannotBeEdited() {
        val original = row("a", hot, 1)
        for (blocked in listOf(
            original.copy(serverDataValid = false),
            original.copy(cartStoreBlock = CartStoreBlock.NOT_SOLD_AT_STORE),
            original.copy(menu = menu.copy(stockQuantity = 0)),
        )) {
            assertNull(planCartOptionEdit(blocked, listOf(blocked), ice, 1))
        }
        assertNull(planCartOptionEdit(original, listOf(original), ice.copy(fork = true), 1))
    }

    @Test
    fun doesNotGuessWhenAnotherDeviceChangedRowOrLegacyDuplicatesExist() {
        val original = row("a", hot, 1)
        assertFalse(sameCartEditLine(original, original.copy(options = ice)))
        assertFalse(sameCartEditLine(original, original.copy(quantity = 2)))
        val duplicates = listOf(original, row("b", ice, 1), row("c", ice, 1))
        assertNull(planCartOptionEdit(original, duplicates, ice, 1))
    }

    @Test
    fun keepsSourceMenuIdentityForStoreProjectedRow() {
        val projected = row("a", hot, 1).copy(sourceMenuId = "old-store-menu")
        val plan = assertNotNull(planCartOptionEdit(projected, listOf(projected), ice, 1))
        assertEquals("old-store-menu", plan.result.sourceMenuId)
        assertEquals("a", plan.result.serverId)
    }
}
