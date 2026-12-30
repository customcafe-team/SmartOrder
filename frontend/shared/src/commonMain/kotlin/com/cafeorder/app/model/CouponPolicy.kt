package com.cafeorder.app.model

import com.cafeorder.app.repository.CouponMasterInfo
import com.cafeorder.app.repository.UserCouponRow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

internal const val COUPON_TIME_UNAVAILABLE = "시간이 지나 쿠폰 적용이 불가합니다."

/** Current Asia/Seoul civil time (KST, UTC+09:00; no modern daylight saving). */
internal data class CouponSeoulTime(val date: String, val hour: Int, val isWeekday: Boolean)

internal fun couponSeoulTime(now: Instant = Clock.System.now()): CouponSeoulTime {
    val local = now + 9.hours
    val seconds = local.epochSeconds
    val remainder = ((seconds % 86400L) + 86400L) % 86400L
    val daysSinceEpoch = (seconds - remainder) / 86400L
    // 1970-01-01 was Thursday. Monday = 0, Sunday = 6.
    val weekday = ((daysSinceEpoch + 3L) % 7L + 7L) % 7L
    return CouponSeoulTime(local.toString().substringBefore('T'), (remainder / 3600L).toInt(), weekday < 5L)
}

internal fun CouponMasterInfo.hasValidCouponHours(): Boolean =
    validStartHour in 0..23 && validEndHour in 1..24 && validStartHour < validEndHour

internal fun UserCouponRow.isIssuedToday(time: CouponSeoulTime): Boolean = issuedDate == time.date

/** The configured start is inclusive, the configured end is exclusive. */
internal fun UserCouponRow.isWithinCouponWindow(time: CouponSeoulTime): Boolean {
    val info = coupons ?: return false
    return isIssuedToday(time) && info.hasValidCouponHours() &&
        (!info.weekdaysOnly || time.isWeekday) &&
        time.hour >= info.validStartHour && time.hour < info.validEndHour
}

internal fun UserCouponRow.hasBeenRedeemed(): Boolean = usedAt != null || usedOrderId != null

internal fun UserCouponRow.checkoutCouponUnavailableReason(subtotal: Int, time: CouponSeoulTime): String? {
    val info = coupons ?: return "쿠폰 정보를 확인할 수 없어요."
    return when {
        id.isBlank() || !info.hasValidCouponHours() || info.discountAmount <= 0 || info.minOrderAmount < 0 ->
            "쿠폰 정보를 확인할 수 없어요."
        hasBeenRedeemed() -> "이미 사용한 쿠폰입니다."
        !isWithinCouponWindow(time) -> COUPON_TIME_UNAVAILABLE
        subtotal <= 0 || subtotal < info.minOrderAmount -> "최소 주문 금액이 부족합니다."
        else -> null
    }
}

/** The coupon lists retain today's issued rows until the next KST midnight.
 * This display deadline is independent of the configured redemption hours.
 */
internal fun UserCouponRow.couponExpiryLabel(): String? {
    val nextDate = runCatching {
        // Treat the ISO date as a civil calendar date; adding one day here
        // computes the next date label, not a UTC expiration timestamp.
        (Instant.parse("${issuedDate}T00:00:00Z") + 24.hours).toString().substringBefore('T')
    }.getOrNull() ?: return null
    return "${nextDate.replace('-', '.')} 00:00까지"
}

internal fun CouponMasterInfo.couponHoursLabel(): String {
    val days = if (weekdaysOnly) "평일 " else "매일 "
    val start = validStartHour.toString().padStart(2, '0')
    val end = validEndHour.toString().padStart(2, '0')
    return "${days}${start}:00 ~ ${end}:00 사용 가능"
}

/** Only map a schedule rejection for a coupon attempt (or explicitly named coupon error). */
internal fun isCouponTimeRejection(message: String?, appliedCoupon: Boolean): Boolean {
    val text = message.orEmpty()
    return (appliedCoupon || text.contains("쿠폰")) &&
        listOf("오전", "평일", "당일", "사용 시간", "사용시간", "시간 외", "시간이 지나", "유효 시간", "요일").any { text.contains(it) }
}
