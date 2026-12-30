package com.cafeorder.app

import com.cafeorder.app.model.*
import com.cafeorder.app.repository.CouponMasterInfo
import com.cafeorder.app.repository.UserCouponRow
import kotlin.test.*
import kotlin.time.Instant

class CouponPolicyTest {
    private val monday = "2026-12-28"
    private val morning = CouponMasterInfo("morning", "Morning", 1000, 4000, 8, 11, true)
    private fun coupon(info: CouponMasterInfo = morning, date: String = monday) =
        UserCouponRow("issued-1", info.id, date, coupons = info)
    private fun time(value: String) = couponSeoulTime(Instant.parse(value))

    @Test fun kstDateAndWeekdayRolloverAtMidnight() {
        assertEquals(CouponSeoulTime("2026-12-27", 23, false), time("2026-12-27T14:59:59.999Z"))
        assertEquals(CouponSeoulTime(monday, 0, true), time("2026-12-27T15:00:00Z"))
        assertEquals(CouponSeoulTime("2026-12-29", 0, true), time("2026-12-28T15:00:00Z"))
        assertFalse(coupon().isIssuedToday(time("2026-12-28T15:00:00Z")))
        assertTrue(coupon().isIssuedToday(time("2026-12-28T14:59:59Z")))
    }

    @Test fun morningStartInclusiveEndExclusiveAndRequiredSubtotal() {
        assertEquals(COUPON_TIME_UNAVAILABLE, coupon().checkoutCouponUnavailableReason(5000, time("2026-12-27T22:59:59Z")))
        assertNull(coupon().checkoutCouponUnavailableReason(4000, time("2026-12-27T23:00:00Z")))
        assertNull(coupon().checkoutCouponUnavailableReason(5000, time("2026-12-28T01:59:59.999Z")))
        assertEquals(COUPON_TIME_UNAVAILABLE, coupon().checkoutCouponUnavailableReason(5000, time("2026-12-28T02:00:00Z")))
        assertEquals("최소 주문 금액이 부족합니다.", coupon().checkoutCouponUnavailableReason(3999, time("2026-12-28T00:00:00Z")))
    }

    @Test fun futureCouponsUseTheirOwnHoursWeekdayFlagAndDailyIssueDate() {
        val weekend = "2027-01-02"
        val saturdayAtNine = time("2027-01-02T00:00:00Z")
        assertFalse(saturdayAtNine.isWeekday)
        assertFalse(coupon(date = weekend).isWithinCouponWindow(saturdayAtNine))
        val afternoon = morning.copy(id = "afternoon", validStartHour = 13, validEndHour = 17, weekdaysOnly = false)
        val saturdayAtThirteen = time("2027-01-02T04:00:00Z")
        assertTrue(coupon(afternoon, weekend).isWithinCouponWindow(saturdayAtThirteen))
        assertFalse(coupon(afternoon, weekend).isWithinCouponWindow(saturdayAtNine))
        assertFalse(coupon(afternoon, monday).isWithinCouponWindow(saturdayAtThirteen))
        val allDay = morning.copy(id = "all-day", validStartHour = 0, validEndHour = 24, weekdaysOnly = false)
        assertTrue(coupon(allDay, weekend).isWithinCouponWindow(time("2027-01-02T14:59:59Z")))
        assertFalse(coupon(allDay, weekend).isWithinCouponWindow(time("2027-01-02T15:00:00Z")))
        assertEquals("매일 13:00 ~ 17:00 사용 가능", afternoon.couponHoursLabel())
    }

    @Test fun invalidConfigAndRedeemedCouponsAreNeverEligible() {
        val nine = time("2026-12-28T00:00:00Z")
        assertNotNull(coupon(morning.copy(validStartHour = 11, validEndHour = 8)).checkoutCouponUnavailableReason(5000, nine))
        assertNotNull(coupon(morning.copy(validStartHour = -1)).checkoutCouponUnavailableReason(5000, nine))
        assertNotNull(coupon(morning.copy(validEndHour = 25)).checkoutCouponUnavailableReason(5000, nine))
        assertNotNull(coupon(morning.copy(discountAmount = 0)).checkoutCouponUnavailableReason(5000, nine))
        assertNotNull(coupon().copy(coupons = null).checkoutCouponUnavailableReason(5000, nine))
        assertEquals("이미 사용한 쿠폰입니다.", coupon().copy(usedAt = "used").checkoutCouponUnavailableReason(5000, nine))
        assertEquals("이미 사용한 쿠폰입니다.", coupon().copy(usedOrderId = "order-id").checkoutCouponUnavailableReason(5000, nine))
    }

    @Test fun expiryLabelUsesNextKstMidnightNotRedemptionEndHour() {
        assertEquals("2026.12.29 00:00까지", coupon().couponExpiryLabel())
        assertEquals("2027.01.03 00:00까지",
            coupon(morning.copy(validStartHour = 13, validEndHour = 17), "2027-01-02").couponExpiryLabel())
        assertEquals("2026.12.29 00:00까지", coupon(morning.copy(validEndHour = 24)).couponExpiryLabel())
        assertEquals("2026.12.29 00:00까지", coupon().copy(coupons = null).couponExpiryLabel())
        assertEquals("2026.12.29 00:00까지", coupon(morning.copy(validEndHour = 25)).couponExpiryLabel())
        assertEquals("2027.01.01 00:00까지", coupon(date = "2026-12-31").couponExpiryLabel())
        assertEquals("2028.02.29 00:00까지", coupon(date = "2028-02-28").couponExpiryLabel())
        assertNull(coupon(date = "invalid-date").couponExpiryLabel())
    }

    @Test fun onlyCouponScheduleErrorsMapToTimeUnavailable() {
        assertTrue(isCouponTimeRejection("오전 8~11시만 사용 가능", true))
        assertTrue(isCouponTimeRejection("평일만 사용 가능", true))
        assertTrue(isCouponTimeRejection("당일 발급 쿠폰만 사용 가능합니다.", true))
        assertTrue(isCouponTimeRejection("쿠폰은 평일에만 사용 가능합니다.", false))
        assertFalse(isCouponTimeRejection("당일 재고 변경", false))
        assertFalse(isCouponTimeRejection("쿠폰 최소 주문 금액 미달", true))
        assertFalse(isCouponTimeRejection(null, true))
    }
}
