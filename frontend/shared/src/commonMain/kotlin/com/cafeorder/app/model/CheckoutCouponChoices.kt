package com.cafeorder.app.model

import com.cafeorder.app.repository.UserCouponRow

internal data class CheckoutCouponChoice(
    val coupon: UserCouponRow,
    val unavailableReason: String?,
    val applicableDiscount: Int,
    val recommended: Boolean = false,
) {
    val eligible: Boolean get() = unavailableReason == null
}

/** One source of truth for checkout's available count, picker order, and best recommendation. */
internal fun checkoutCouponChoices(
    coupons: List<UserCouponRow>,
    subtotal: Int,
    time: CouponSeoulTime,
): List<CheckoutCouponChoice> {
    val choices = coupons.filter { it.isIssuedToday(time) }.distinctBy { it.id }.map { coupon ->
        val reason = coupon.checkoutCouponUnavailableReason(subtotal, time)
        CheckoutCouponChoice(coupon, reason,
            if (reason == null) (coupon.coupons?.discountAmount ?: 0).coerceAtMost(subtotal) else 0)
    }.sortedWith(compareByDescending<CheckoutCouponChoice> { it.eligible }
        .thenByDescending { it.applicableDiscount }
        .thenBy { it.coupon.coupons?.validEndHour ?: Int.MAX_VALUE }
        .thenBy { it.coupon.id })
    val recommendedId = choices.firstOrNull { it.eligible && it.applicableDiscount > 0 }?.coupon?.id
    return choices.map { it.copy(recommended = it.coupon.id == recommendedId) }
}
