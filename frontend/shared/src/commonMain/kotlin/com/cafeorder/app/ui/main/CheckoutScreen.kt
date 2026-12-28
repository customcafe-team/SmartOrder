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
import com.cafeorder.app.model.MAX_ORDER_REQUEST_LENGTH
import com.cafeorder.app.model.OrderServiceType
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.ui.theme.*

@Composable
fun CheckoutScreen(
    state: AppState,
    draft: CheckoutDraft,
    onDraftChange: (CheckoutDraft) -> Unit,
    onBack: () -> Unit,
    onPayment: () -> Unit,
    onLoadCoupons: (suspend () -> Result<List<UserCouponRow>>)? = null,
) {
    val branch = state.checkoutBranch
    var availableCoupons by remember(state) { mutableStateOf<List<UserCouponRow>>(emptyList()) }
    var couponsLoading by remember(state, onLoadCoupons != null) { mutableStateOf(onLoadCoupons != null) }
    var couponLoadFailed by remember(state) { mutableStateOf(false) }
    var couponLoadVersion by remember(state) { mutableStateOf(0) }
    LaunchedEffect(state, onLoadCoupons != null, couponLoadVersion) {
        if (onLoadCoupons == null) {
            couponsLoading = false
            state.reconcileCheckoutCoupons(emptyList())
        } else {
            couponsLoading = true
            couponLoadFailed = false
            onLoadCoupons().onSuccess { list ->
                availableCoupons = list.filter { it.usedAt == null && it.usedOrderId == null }
                state.reconcileCheckoutCoupons(availableCoupons)
            }.onFailure {
                availableCoupons = emptyList()
                couponLoadFailed = true
                state.reconcileCheckoutCoupons(emptyList())
            }
            couponsLoading = false
        }
    }
    val ready = state.canOrderCheckout && branch != null && draft.serviceType != null &&
        (state.selectedCoupon == null || (!couponsLoading && state.canApplyCheckoutCoupon(checkNotNull(state.selectedCoupon))))
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("주문하기", onBack)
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
                                    .selectable(selected = selected, role = Role.RadioButton,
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
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("쿠폰 적용", style = MaterialTheme.typography.titleMedium)
                        if (couponsLoading) {
                            Text("쿠폰을 불러오는 중이에요.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } else if (couponLoadFailed) {
                            Text("쿠폰을 불러오지 못했어요.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { couponLoadVersion++ }) { Text("다시 시도") }
                        } else if (availableCoupons.isEmpty()) {
                            Text("사용 가능한 쿠폰이 없어요.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } else {
                            availableCoupons.forEach { coupon ->
                                val info = coupon.coupons
                                val selected = state.selectedCoupon?.id == coupon.id
                                val eligible = state.canApplyCheckoutCoupon(coupon)
                                val shape = RoundedCornerShape(10.dp)
                                Row(
                                    Modifier.fillMaxWidth().clip(shape)
                                        .background(if (selected) Cream else Paper)
                                        .border(if (selected) 1.5.dp else 1.dp, if (selected) Walnut else Hairline, shape)
                                        .clickable(enabled = eligible && state.canOrderCheckout) {
                                            state.toggleCheckoutCoupon(coupon)
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(info?.title ?: coupon.couponId,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (eligible) MaterialTheme.colorScheme.onSurface else Muted)
                                        Text("${info?.discountAmount ?: 0}원 할인 · 최소 ${info?.minOrderAmount ?: 0}원",
                                            color = Muted, style = MaterialTheme.typography.bodySmall)
                                        if (info != null) {
                                            val days = if (info.weekdaysOnly) "평일 " else ""
                                            Text("${days}${info.validStartHour}:00 ~ ${info.validEndHour}:00 사용 가능",
                                                color = Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    Text(if (selected) "적용됨" else if (eligible) "선택" else "조건 미충족",
                                        color = if (selected) Walnut else Muted,
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("요청사항", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = draft.request,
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
                if (!state.canOrderCheckout || branch == null) {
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
                    onClick = onPayment, enabled = ready,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("결제하기",
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        LoadingRingOverlay(state.hasRemoteCart && !state.cartReady && state.cartError == null, Modifier.matchParentSize())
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

/** This explicitly opt-in development screen creates test records, never real payments. */
@Composable
fun PaymentScreen(
    state: AppState,
    draft: CheckoutDraft,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onOpenCart: () -> Unit,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val receipt = state.testOrderReceipt
    val attempt = state.pendingTestOrder
    val busy = state.testOrderBusy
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
                        (attempt != null || (!state.hasUnresolvedTestOrder && state.canOrderCheckout && state.checkoutBranch != null && draft.serviceType != null)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(8.dp)) {
                    Text(if (busy) "주문 확인 중…" else if (attempt != null) "이전 주문 결과 다시 확인" else "테스트 주문 확정")
                }
                if (!state.hasUnresolvedTestOrder && (state.testOrderError != null || (!busy && !state.canOrderCheckout))) {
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
