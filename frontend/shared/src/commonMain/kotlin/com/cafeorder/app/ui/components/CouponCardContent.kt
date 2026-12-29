package com.cafeorder.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.model.couponExpiryLabel
import com.cafeorder.app.model.couponHoursLabel
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.ui.theme.*

/** Shared visual hierarchy; the parent owns eligibility, selection and actions. */
@Composable
internal fun CouponCardContent(
    coupon: UserCouponRow,
    discountAmount: Int?,
    available: Boolean,
    statusText: String? = null,
    recommended: Boolean = false,
    reason: String? = null,
    highlightReason: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val info = coupon.coupons
    val ink = if (available) Walnut else Muted
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        // The date shares the amount row; never reserve an empty title row for it.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                discountAmount?.let { "${it.toWon()} 할인" } ?: "쿠폰 정보 확인 필요",
                modifier = Modifier.weight(1f),
                color = ink,
                fontSize = 22.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            if (coupon.couponExpiryLabel() != null) {
                CouponExpiryLabel(coupon, Modifier.weight(1f).padding(top = 3.dp))
            }
        }

        // The name and meaningful status/selection share the next row.
        if (info != null || statusText != null || recommended || trailing != null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (info != null) {
                    Text(info.title, modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, color = ink)
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (recommended) {
                    CouponStatusChip("추천", Paper, Walnut)
                }
                statusText?.let {
                    CouponStatusChip(it, if (available) Success else Muted,
                        if (available) Success.copy(alpha = .10f) else Hairline.copy(alpha = .75f))
                }
                trailing?.invoke()
            }
        }

        if (info != null) {
            if (available && discountAmount != null && discountAmount != info.discountAmount) {
                Text("최대 ${info.discountAmount.toWon()} 할인", color = Muted,
                    fontSize = 11.sp, lineHeight = 15.sp)
            }
            // One compact condition line; allow natural wrapping on narrow screens.
            Text(
                "조건: ${info.minOrderAmount.toWon()} 이상, ${info.couponHoursLabel().removeSuffix(" 사용 가능")}",
                modifier = Modifier.fillMaxWidth()
                    .background(if (available) Cream else Paper.copy(alpha = .65f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        reason?.let {
            Text(it, color = if (highlightReason) Danger else Muted,
                fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun CouponStatusChip(label: String, ink: Color, background: Color) {
    Text(
        label,
        color = ink,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(background, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}
