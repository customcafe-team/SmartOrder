package com.cafeorder.app.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.CheckoutCouponChoice
import com.cafeorder.app.model.COUPON_TIME_UNAVAILABLE
import com.cafeorder.app.model.CouponSeoulTime
import com.cafeorder.app.model.checkoutCouponChoices
import com.cafeorder.app.model.couponHoursLabel
import com.cafeorder.app.model.couponSeoulTime
import com.cafeorder.app.model.isIssuedToday
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.rememberCouponNow
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class CheckoutCouponSnapshot(
    val coupons: List<UserCouponRow>,
    val loading: Boolean,
    val failed: Boolean,
    val retry: () -> Unit,
)

/** Both screens refresh on entry/day change; a cancelled screen cannot alter the live selection. */
@Composable
internal fun rememberCheckoutCouponSnapshot(
    state: AppState,
    onLoadCoupons: (suspend () -> Result<List<UserCouponRow>>)?,
    time: CouponSeoulTime,
): CheckoutCouponSnapshot {
    var rows by remember(state) { mutableStateOf<List<UserCouponRow>>(emptyList()) }
    var loading by remember(state, onLoadCoupons != null) { mutableStateOf(onLoadCoupons != null) }
    var failed by remember(state) { mutableStateOf(false) }
    var revision by remember(state) { mutableStateOf(0) }
    LaunchedEffect(state, onLoadCoupons != null, revision, time.date) {
        loading = onLoadCoupons != null
        failed = false
        if (onLoadCoupons == null) {
            rows = emptyList()
            state.reconcileCheckoutCoupons(rows)
        } else {
            val result = onLoadCoupons()
            currentCoroutineContext().ensureActive()
            result.onSuccess { list ->
                // Keep redeemed rows too: the picker explains why these cannot be selected.
                val current = couponSeoulTime()
                rows = list.filter { it.isIssuedToday(current) }
                state.reconcileCheckoutCoupons(rows)
            }.onFailure {
                rows = emptyList()
                failed = true
                state.reconcileCheckoutCoupons(emptyList())
            }
        }
        loading = false
    }
    return CheckoutCouponSnapshot(rows.filter { it.isIssuedToday(time) }, loading, failed, { revision++ })
}

@Composable
internal fun CheckoutCouponSummary(
    discount: Int,
    availableCount: Int,
    loading: Boolean,
    failed: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape)
            .background(Paper).border(1.dp, Hairline, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("쿠폰 적용", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        val label = when {
            discount > 0 -> "${discount.toWon()} 적용됨"
            loading -> "확인 중"
            failed -> "다시 확인"
            else -> "사용 가능 ${availableCount}개"
        }
        Text(label, color = if (discount > 0) Walnut else Muted,
            fontWeight = if (discount > 0) FontWeight.SemiBold else FontWeight.Normal,
            style = MaterialTheme.typography.bodyMedium)
        Canvas(Modifier.size(16.dp)) {
            val path = Path().apply {
                moveTo(size.width * .35f, size.height * .22f)
                lineTo(size.width * .64f, size.height * .5f)
                lineTo(size.width * .35f, size.height * .78f)
            }
            drawPath(path, Walnut, style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Separate from the profile coupon wallet: this page applies a coupon to the current checkout. */
@Composable
fun CheckoutCouponScreen(
    state: AppState,
    onBack: () -> Unit,
    onLoadCoupons: suspend () -> Result<List<UserCouponRow>>,
) {
    val now = rememberCouponNow()
    val time = couponSeoulTime(now)
    LaunchedEffect(state, now) { state.expireCheckoutCoupon(now) }
    val snapshot = rememberCheckoutCouponSnapshot(state, onLoadCoupons, time)
    val choices = checkoutCouponChoices(snapshot.coupons, state.checkoutTotal, time)
    val canSelect = state.canOrderCheckout && !snapshot.loading && !snapshot.failed
    Box(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("쿠폰 선택", onBack)
            if (!state.canOrderCheckout) {
                Text("선택한 메뉴 또는 매장 정보가 변경되었어요. 장바구니에서 다시 확인해 주세요.",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = CardListGutter, vertical = 10.dp))
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().selectableGroup(),
                contentPadding = PaddingValues(horizontal = CardListGutter, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("주문 메뉴 합계", style = MaterialTheme.typography.bodyMedium, color = Muted,
                            modifier = Modifier.weight(1f))
                        Text(state.checkoutTotal.toWon(), style = MaterialTheme.typography.titleMedium)
                    }
                }
                item {
                    NoCouponRow(state.selectedCoupon == null, enabled = state.canOrderCheckout) {
                        state.selectedCoupon?.let { state.toggleCheckoutCoupon(it) }
                        if (state.selectedCoupon == null) onBack()
                    }
                }
                if (snapshot.failed) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("쿠폰을 불러오지 못했어요.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = snapshot.retry) { Text("다시 시도") }
                        }
                    }
                } else if (!snapshot.loading && choices.isEmpty()) {
                    item {
                        Text("보유한 쿠폰이 없어요.", modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            color = Muted, style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                } else if (!snapshot.loading) {
                    items(choices, key = { it.coupon.id }) { choice ->
                        val selected = state.selectedCoupon?.id == choice.coupon.id && choice.eligible
                        CheckoutCouponCard(choice, selected, canSelect && choice.eligible) {
                            // Revalidate at the actual tap, not the previous UI timer tick.
                            if (!state.canApplyCheckoutCoupon(choice.coupon)) {
                                state.expireCheckoutCoupon()
                                state.showFeedback(state.couponUnavailableReason(choice.coupon) ?: COUPON_TIME_UNAVAILABLE)
                            } else {
                                if (state.selectedCoupon?.id != choice.coupon.id) {
                                    state.toggleCheckoutCoupon(choice.coupon)
                                }
                                if (state.selectedCoupon?.id == choice.coupon.id &&
                                    state.canApplyCheckoutCoupon(choice.coupon)) onBack()
                            }
                        }
                    }
                }
            }
        }
        LoadingRingOverlay(snapshot.loading, Modifier.matchParentSize())
    }
}

@Composable
private fun NoCouponRow(selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(shape)
            .background(if (selected) Cream else Paper)
            .border(if (selected) 1.25.dp else 1.dp, if (selected) Walnut else Hairline, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("쿠폰 사용 안 함", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        RadioButton(selected = selected, onClick = null, enabled = enabled)
    }
}

@Composable
private fun CheckoutCouponCard(
    choice: CheckoutCouponChoice,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val info = choice.coupon.coupons
    val eligible = choice.eligible
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (!eligible) Cream else if (selected) Cream else Paper)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) Walnut else Hairline, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (choice.recommended) {
                Box(Modifier.clip(RoundedCornerShape(5.dp)).background(Walnut)
                    .padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text("추천", style = MaterialTheme.typography.labelSmall, color = Paper)
                }
            }
            Text(info?.title ?: "쿠폰 정보 확인 필요",
                style = MaterialTheme.typography.titleMedium, color = if (eligible) Walnut else Muted)
            if (info != null) {
                Text("${(if (eligible) choice.applicableDiscount else info.discountAmount).toWon()} 할인",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (eligible) Walnut else Muted)
                if (eligible && choice.applicableDiscount != info.discountAmount) {
                    Text("최대 ${info.discountAmount.toWon()} 할인", color = Muted,
                        style = MaterialTheme.typography.bodySmall)
                }
                Text("최소 ${info.minOrderAmount.toWon()} 주문", color = Muted,
                    style = MaterialTheme.typography.bodySmall)
                Text(info.couponHoursLabel(), color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            choice.unavailableReason?.let { reason ->
                Text(reason, color = if (reason == COUPON_TIME_UNAVAILABLE) Danger else Muted,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        if (eligible) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
        } else {
            Text("사용 불가", color = Muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}
