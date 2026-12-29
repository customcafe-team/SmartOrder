package com.cafeorder.app

import com.cafeorder.app.repository.ClaimCouponResult
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.ui.menu.ALREADY_DOWNLOADED_COUPON
import com.cafeorder.app.ui.menu.hasMorningCouponToday
import com.cafeorder.app.ui.menu.morningCouponFeedback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SeasonalPosterCouponTest {
    private val today = "2026-12-28"
    private val issued = ClaimCouponResult("uc-1", "MORNING_1000", 1000, today,
        alreadyClaimed = false, used = false)

    @Test fun newIssueReportsSuccess() {
        assertEquals("1,000원 할인 쿠폰이 발급되었어요.", morningCouponFeedback(issued, today))
    }

    @Test fun duplicateAndUsedCouponsUseSameToast() {
        assertEquals(ALREADY_DOWNLOADED_COUPON,
            morningCouponFeedback(issued.copy(alreadyClaimed = true), today))
        assertEquals(ALREADY_DOWNLOADED_COUPON,
            morningCouponFeedback(issued.copy(used = true), today))
    }

    @Test fun staleOrDifferentCouponIsNotReportedAsSuccessful() {
        assertEquals("쿠폰 발급 정보를 다시 확인해 주세요.",
            morningCouponFeedback(issued.copy(issuedDate = "2026-12-27"), today))
        assertEquals("쿠폰 발급 정보를 다시 확인해 주세요.",
            morningCouponFeedback(issued.copy(couponId = "OTHER"), today))
    }

    @Test fun onlyTodaysMorningCouponCountsEvenIfUsed() {
        val row = UserCouponRow("uc-1", "MORNING_1000", today, usedAt = "2026-12-28T01:00:00Z")
        assertTrue(hasMorningCouponToday(listOf(row), today))
        assertFalse(hasMorningCouponToday(listOf(row.copy(issuedDate = "2026-12-27")), today))
        assertFalse(hasMorningCouponToday(listOf(row.copy(couponId = "OTHER")), today))
        assertFalse(hasMorningCouponToday(emptyList(), today))
    }
}
