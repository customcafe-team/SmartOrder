package com.cafeorder.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.repository.UserCouponRow
import androidx.compose.runtime.LaunchedEffect
import com.cafeorder.app.model.CheckoutDraft
import com.cafeorder.app.model.TossPaymentPresenter
import com.cafeorder.app.model.PersonalPaymentRetryOutcome
import com.cafeorder.app.model.couponSeoulTime
import com.cafeorder.app.model.checkoutCouponChoices
import com.cafeorder.app.model.MAX_ORDER_REQUEST_LENGTH
import com.cafeorder.app.model.OrderServiceType
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.ui.components.rememberCouponNow
import com.cafeorder.app.ui.theme.*

@Composable
fun CheckoutScreen(
    state: AppState,
    draft: CheckoutDraft,
    onDraftChange: (CheckoutDraft) -> Unit,
    onBack: () -> Unit,
    onPayment: () -> Unit,
    onOpenCoupons: () -> Unit,
    onLoadCoupons: (suspend () -> Result<List<UserCouponRow>>)? = null,
    paymentPresenter: TossPaymentPresenter? = null,
) {
    val scope = rememberCoroutineScope()
    val payment = state.personalPayment
    var submitting by remember(state) { mutableStateOf(false) }
    val paymentBusy = submitting || payment.busy || payment.widgetOpen
    val branch = state.checkoutBranch
    val now = rememberCouponNow()
    val seoulTime = couponSeoulTime(now)
    LaunchedEffect(state, now) { state.expireCheckoutCoupon(now) }
    val coupons = rememberCheckoutCouponSnapshot(state, onLoadCoupons, seoulTime)
    // A released coupon reservation may become available again when returning to Checkout.
    LaunchedEffect(state, payment.canRetry, state.restoringCheckoutCoupon) {
        if (payment.canRetry || state.restoringCheckoutCoupon) coupons.retry()
    }
    val availableCount = checkoutCouponChoices(coupons.coupons, state.checkoutTotal, seoulTime).count { it.eligible }
    val ready = !paymentBusy && !state.restoringCheckoutCoupon && state.canOrderCheckout && branch != null && draft.serviceType != null &&
        (state.selectedCoupon == null || (!coupons.loading && state.canApplyCheckoutCoupon(checkNotNull(state.selectedCoupon), now)))

    // Stay on the reviewed checkout while the reservation and native widget are active.
    // A receipt, unresolved result, or verified failure needs the separate payment screen.
    fun finishPaymentFlow() {
        if (payment.receipt != null || payment.unresolved ||
            (payment.canRetry && payment.retryOutcome == PersonalPaymentRetryOutcome.FAILED)) {
            onPayment()
        } else {
            // A normal widget close returns to this same screen. Revalidate the old
            // selection and refresh any released coupon just as recovery does.
            if (payment.canRetry) state.restorePaymentCheckout()?.let(onDraftChange)
            payment.message?.let(state::showFeedback)
            if (!payment.canRetry) coupons.retry()
        }
        submitting = false
    }

    fun startPayment() {
        if (submitting || !ready || !state.acknowledgeCheckoutCouponPrice()) return
        val presenter = paymentPresenter
        if (!state.tossPaymentsEnabled || state.testOrdersEnabled || presenter == null) {
            onPayment()
            return
        }
        submitting = true
        scope.launch {
            state.startPersonalPayment(draft)
            if (!payment.canOpenWidget ||
                !presentTossPayment(payment, presenter, scope, ::finishPaymentFlow)) {
                finishPaymentFlow()
            }
        }
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("주문하기", onBack, backEnabled = !paymentBusy)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(12.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("주문 매장", color = Walnut, style = MaterialTheme.typography.labelMedium)
                    Text(branch?.name ?: "주문 매장을 확인해 주세요.",
                        style = MaterialTheme.typography.titleMedium)
                    branch?.address?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("이용 방법", style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OrderServiceType.entries.forEach { type ->
                            val selected = draft.serviceType == type
                            val shape = RoundedCornerShape(10.dp)
                            Box(
                                Modifier.weight(1f).heightIn(min = 36.dp).clip(shape)
                                    .background(if (selected) Cream else Paper)
                                    .border(if (selected) 1.5.dp else 1.dp,
                                        if (selected) Walnut else Hairline, shape)
                                    .selectable(selected = selected, enabled = !paymentBusy, role = Role.RadioButton,
                                        onClick = { onDraftChange(draft.copy(serviceType = type)) })
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(type.label, style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) Walnut else Muted)
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("주문 메뉴", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("${state.checkoutCount}개", color = Muted, style = MaterialTheme.typography.labelMedium)
                    }
                    CheckoutMenuSummary(state)
                }
                if (onLoadCoupons != null) {
                    CheckoutCouponSummary(
                        discount = state.selectedCouponDiscount,
                        availableCount = availableCount,
                        loading = coupons.loading,
                        failed = coupons.failed,
                        onClick = onOpenCoupons,
                        enabled = !paymentBusy,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("요청사항", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = draft.request,
                        enabled = !paymentBusy,
                        onValueChange = {
                            if (it.length <= MAX_ORDER_REQUEST_LENGTH) onDraftChange(draft.copy(request = it))
                        },
                        modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        placeholder = { Text("매장에 전달할 요청사항 (선택)", style = MaterialTheme.typography.bodyMedium) },
                        supportingText = {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Text("${draft.request.length}/$MAX_ORDER_REQUEST_LENGTH")
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = Hairline, focusedBorderColor = Walnut,
                            unfocusedPlaceholderColor = Muted, focusedPlaceholderColor = Muted,
                        ),
                    )
                }

            }
            HorizontalDivider(color = Hairline)
            Column(
                Modifier.fillMaxWidth().background(Paper).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!paymentBusy && (!state.canOrderCheckout || branch == null)) {
                    Text("선택한 메뉴 또는 매장 정보가 변경되었어요. 장바구니에서 다시 확인해 주세요.", color = Muted,
                        style = MaterialTheme.typography.bodySmall)
                }
                if (state.selectedCouponDiscount > 0) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("메뉴 합계", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text(state.checkoutTotal.toWon(), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("쿠폰 할인", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text("-${state.selectedCouponDiscount.toWon()}", style = MaterialTheme.typography.bodySmall, color = Walnut)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("총 주문 금액",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text(state.payableCheckoutTotal.toWon(), style = MaterialTheme.typography.titleLarge)
                }
                Button(
                    onClick = ::startPayment, enabled = ready,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(if (paymentBusy) "결제 확인 중…" else "${state.payableCheckoutTotal.toWon()} 결제하기",
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        LoadingRingOverlay(paymentBusy || (state.hasRemoteCart && !state.cartReady && state.cartError == null),
            Modifier.matchParentSize())
    }
}

/** A read-only compact review: no cart mutations or independent price calculations. */
@Composable
private fun CheckoutMenuSummary(state: AppState) {
    var expanded by remember(state.checkoutItems.map { it.key }) { mutableStateOf(false) }
    val visibleItems = if (expanded) state.checkoutItems else state.checkoutItems.take(3)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visibleItems.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = Hairline)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MenuThumbnail(item.menu, Modifier.size(54.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(item.menu.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOf(item.options.label.takeIf { item.serverDataValid && it.isNotBlank() },
                            item.quantity.takeIf { item.serverDataValid }?.let { "${it}개" })
                            .filterNotNull().joinToString(" · ").ifBlank { "메뉴 정보 확인 필요" },
                        color = Muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(if (item.serverDataValid) item.lineTotal.toWon() else "가격 확인 필요",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        if (state.checkoutItems.size > 3) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (expanded) "△ 접기" else "▽ 전체보기",
                    color = Walnut, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Route either the legacy test-order screen or the opt-in sandbox payment screen. */
@Composable
fun PaymentScreen(
    state: AppState,
    draft: CheckoutDraft,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onOpenCart: () -> Unit,
    onDone: () -> Unit,
    paymentPresenter: TossPaymentPresenter? = null,
    canReviewCheckout: Boolean = false,
    onRetryCheckout: () -> Unit = onOpenCart,
) {
    // A pending test order must still use the test-order recovery path.
    if (state.personalPayment.unresolved || (state.tossPaymentsEnabled && !state.hasUnresolvedTestOrder)) {
        TossCheckoutScreen(state, paymentPresenter, onBack, onOpenHistory, onOpenReceipt, onDone,
            canReviewCheckout = canReviewCheckout, onRetryCheckout = onRetryCheckout)
        return
    }
    val scope = rememberCoroutineScope()
    val receipt = state.testOrderReceipt
    val attempt = state.pendingTestOrder
    val busy = state.testOrderBusy
    val now = rememberCouponNow()
    LaunchedEffect(state, now, busy, attempt?.idempotencyKey) {
        if (!busy && attempt == null) state.expireCheckoutCoupon(now, requireReview = true)
    }
    val couponInvalidNow = state.selectedCoupon?.let { !state.canApplyCheckoutCoupon(it, now) } == true
    val amount = attempt?.expectedAmount ?: state.payableCheckoutTotal
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (state.testOrdersEnabled) "테스트 주문" else "결제",
            if (busy || receipt != null) null else onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (receipt != null) {
                Text(if (receipt.isPreparing) "테스트 주문이 접수되었어요" else "테스트 주문 확인",
                    style = MaterialTheme.typography.titleLarge)
                Text(receipt.statusLabel, style = MaterialTheme.typography.titleMedium, color = Walnut)
                Text("실제 결제는 진행되지 않았어요.", color = Muted)
                HorizontalDivider(color = Hairline)
                Text("주문 번호", color = Muted)
                Text(receipt.orderId)
                Text("서버 주문 금액 ${receipt.amount.toWon()}", style = MaterialTheme.typography.titleLarge)
                if (!receipt.amountMatches) {
                    Text("화면의 금액(${receipt.expectedAmount.toWon()})과 서버의 금액이 달라요. DB 확인이 필요해요.",
                        color = MaterialTheme.colorScheme.error)
                }
                if (receipt.status !in setOf("CONFIRMED", "RECEIVED", "PREPARING", "READY", "COMPLETED")) {
                    Text("서버 주문 상태를 확인해 주세요: ${receipt.status}", color = Muted)
                }
            } else {
                Text(if (state.testOrdersEnabled) "개발용 테스트 주문" else "결제 연동 준비 중",
                    style = MaterialTheme.typography.titleLarge)
                Text(if (state.testOrdersEnabled) "실제 결제는 없으며 서버에 테스트 주문이 등록되고 재고가 차감됩니다."
                    else "실제 결제 및 주문 생성은 아직 비활성화되어 있어요.", color = Muted)
                HorizontalDivider(color = Hairline)
                if (attempt != null) {
                    Text("이전 주문 결과 확인", style = MaterialTheme.typography.titleMedium)
                    Text(state.branches.firstOrNull { it.id == attempt.storeId }?.name ?: "주문 매장 확인 필요")
                    Text(if (attempt.pickupMode == "STORE") "매장 이용" else "포장")
                    Text("주문 요청 당시 금액: ${attempt.expectedAmount.toWon()}")
                    if (attempt.expectedDiscountAmount > 0) Text("쿠폰 할인: ${attempt.expectedDiscountAmount.toWon()}", color = Walnut)
                    Text("동일한 주문 키로만 다시 확인해요. 새로운 주문을 만들지 않아요.", color = Muted)
                } else if (!state.hasUnresolvedTestOrder) {
                    Text(state.checkoutBranch?.name ?: "주문 매장 확인 필요")
                    Text(draft.serviceType?.label ?: "이용 방법 확인 필요")
                    OrderSummary(state)
                    if (state.selectedCouponDiscount > 0) {
                        Text("쿠폰 할인 -${state.selectedCouponDiscount.toWon()}", color = Walnut)
                    }
                    if (draft.request.isNotBlank()) {
                        Text("요청사항", style = MaterialTheme.typography.titleMedium)
                        Text(draft.request)
                    }
                }
                if (!busy && attempt == null && !state.hasUnresolvedTestOrder && !state.canOrderCheckout &&
                    state.testOrderError == null && state.testOrdersEnabled) {
                    Text("선택한 메뉴 또는 매장 정보가 변경되었어요. 장바구니에서 다시 확인해 주세요.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                state.testOrderError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        HorizontalDivider(color = Hairline)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (receipt != null) {
                Button(onClick = { onOpenReceipt(receipt.orderId) }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(8.dp)) { Text("주문 상세 보기") }
                OutlinedButton(onClick = onDone, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(8.dp)) { Text("메뉴로 돌아가기") }
            } else if (state.testOrdersEnabled) {
                Text("테스트 주문 금액 ${amount.toWon()}", style = MaterialTheme.typography.titleLarge)
                Button(onClick = { scope.launch { state.submitTestOrder(draft) } },
                    enabled = !busy && !state.cartBusy &&
                        (attempt != null || (!state.hasUnresolvedTestOrder && !state.couponPriceReviewRequired &&
                            !couponInvalidNow && state.canOrderCheckout && state.checkoutBranch != null && draft.serviceType != null)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(8.dp)) {
                    Text(if (busy) "주문 확인 중…" else if (attempt != null) "이전 주문 결과 다시 확인" else "테스트 주문 확정")
                }
                if (state.couponPriceReviewRequired && !state.hasUnresolvedTestOrder) {
                    OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)) { Text("주문 금액 다시 확인") }
                } else if (!state.hasUnresolvedTestOrder && (state.testOrderError != null || (!busy && !state.canOrderCheckout))) {
                    OutlinedButton(onClick = onOpenCart, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)) { Text("장바구니 다시 확인") }
                }
                if (state.hasUnresolvedTestOrder) {
                    TextButton(onClick = onOpenHistory, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("주문 내역 확인") }
                }
            } else {
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(8.dp)) { Text("돌아가기") }
            }
        }
    }
        LoadingRingOverlay(busy, Modifier.matchParentSize())
    }
}

@Composable
private fun OrderSummary(state: AppState) {
    state.checkoutItems.forEach { item ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${item.menu.name} × ${item.quantity}", style = MaterialTheme.typography.titleMedium)
                if (item.options.label.isNotBlank()) Text(item.options.label, color = Muted,
                    style = MaterialTheme.typography.bodySmall)
            }
            Text(item.lineTotal.toWon())
        }
    }
}
