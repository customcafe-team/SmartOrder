package com.cafeorder.app

import com.cafeorder.app.model.*
import com.cafeorder.app.repository.CouponMasterInfo
import com.cafeorder.app.repository.UserCouponRow
import kotlin.test.*
import kotlin.time.Instant

class CheckoutCouponChoicesTest {
    private val time = couponSeoulTime(Instant.parse("2026-12-28T00:00:00Z")) // Mon 09:00 KST
    private fun coupon(
        id: String,
        discount: Int,
        min: Int = 0,
        start: Int = 8,
        end: Int = 11,
        date: String = time.date,
        used: Boolean = false,
    ) = UserCouponRow(id, "master-$id", date, usedAt = if (used) "used" else null,
        coupons = CouponMasterInfo("master-$id", id, discount, min, start, end, true))

    @Test fun usableCountAndRecommendationIgnoreUnavailableAndPriorDayCoupons() {
        val rows = listOf(
            coupon("expired", 9000, end = 9),
            coupon("small", 1000),
            coupon("best", 2000),
            coupon("minimum", 5000, min = 8000),
            coupon("old", 9000, date = "2026-12-27"),
            coupon("used", 9000, used = true),
        )
        val choices = checkoutCouponChoices(rows, 4500, time)
        assertEquals(5, choices.size)
        assertEquals(2, choices.count { it.eligible })
        assertEquals(listOf("best", "small"), choices.take(2).map { it.coupon.id })
        assertEquals("best", choices.single { it.recommended }.coupon.id)
        assertEquals(2000, choices.single { it.recommended }.applicableDiscount)
        assertTrue(choices.filterNot { it.eligible }.all { it.applicableDiscount == 0 && it.unavailableReason != null })
    }

    @Test fun actualDiscountIsCappedAndTieUsesEarlierEndingCoupon() {
        val rows = listOf(coupon("face-value-higher", 9000, end = 12),
            coupon("early", 5000, end = 10), coupon("regular", 2500))
        val choices = checkoutCouponChoices(rows, 4000, time)
        assertEquals("early", choices.single { it.recommended }.coupon.id)
        assertEquals(4000, choices[0].applicableDiscount)
        assertEquals(4000, choices[1].applicableDiscount)
    }

    @Test fun noEligibleCouponsMeansNoRecommendation() {
        val choices = checkoutCouponChoices(listOf(coupon("expired", 1000, end = 9),
            coupon("minimum", 1000, min = 6000)), 4500, time)
        assertTrue(choices.none { it.eligible || it.recommended })
        assertTrue(checkoutCouponChoices(emptyList(), 4500, time).isEmpty())
    }

    @Test fun whenTimePassesCountAndRecommendationUpdateTogether() {
        val rows = listOf(coupon("morning", 2000, end = 11),
            coupon("daytime", 1000, start = 8, end = 17))
        assertEquals("morning", checkoutCouponChoices(rows, 4500, time).single { it.recommended }.coupon.id)
        val later = couponSeoulTime(Instant.parse("2026-12-28T02:00:00Z"))
        val choices = checkoutCouponChoices(rows, 4500, later)
        assertEquals(1, choices.count { it.eligible })
        assertEquals("daytime", choices.single { it.recommended }.coupon.id)
    }
}
