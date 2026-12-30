package com.cafeorder.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.cafeorder.app.model.couponExpiryLabel
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.ui.theme.Muted

/** Shared, low-emphasis coupon retention deadline (next KST midnight). */
@Composable
internal fun CouponExpiryLabel(coupon: UserCouponRow, modifier: Modifier = Modifier) {
    val expiry = coupon.couponExpiryLabel() ?: return
    Text(
        text = expiry,
        modifier = modifier,
        color = Muted,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.End,
    )
}
