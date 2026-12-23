package com.cafeorder.app.ui.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.CheckoutDraft
import com.cafeorder.app.model.MAX_ORDER_REQUEST_LENGTH
import com.cafeorder.app.model.OrderServiceType
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.theme.*

@Composable
fun CheckoutScreen(
    state: AppState,
    draft: CheckoutDraft,
    onDraftChange: (CheckoutDraft) -> Unit,
    onBack: () -> Unit,
    onPayment: () -> Unit,
) {
    val branch = state.checkoutBranch
    val ready = state.canOrderCart && branch != null && draft.serviceType != null
    Box(Modifier.fillMaxSize().imePadding()) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("주문하기", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("주문 매장", style = MaterialTheme.typography.titleMedium)
            Text(branch?.name ?: "주문 매장을 확인해 주세요.")
            branch?.let { Text(it.address, color = Muted, style = MaterialTheme.typography.bodySmall) }
            HorizontalDivider(color = Hairline)
            Text("이용 방법", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrderServiceType.entries.forEach { type ->
                    FilterChip(selected = draft.serviceType == type,
                        onClick = { onDraftChange(draft.copy(serviceType = type)) },
                        label = { Text(type.label) }, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Espresso, selectedLabelColor = Paper))
                }
            }
            HorizontalDivider(color = Hairline)
            Text("주문 메뉴", style = MaterialTheme.typography.titleMedium)
            OrderSummary(state)
            HorizontalDivider(color = Hairline)
            Text("요청사항", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(value = draft.request,
                onValueChange = { if (it.length <= MAX_ORDER_REQUEST_LENGTH) onDraftChange(draft.copy(request = it)) },
                modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
                placeholder = { Text("매장에 전달할 요청사항 (선택)") },
                supportingText = { Text("${draft.request.length}/$MAX_ORDER_REQUEST_LENGTH") },
                shape = RoundedCornerShape(8.dp))
            HorizontalDivider(color = Hairline)
            Text("결제 방식", style = MaterialTheme.typography.titleMedium)
            Text(if (state.testOrdersEnabled) "개발용 테스트 주문 · 실제 결제 없음"
                else "앱 선결제 · 현장 결제 불가 (연동 준비 중)", color = Muted)
        }
        HorizontalDivider(color = Hairline)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!state.canOrderCart || branch == null) Text("장바구니와 매장 상태를 다시 확인해 주세요.", color = Muted)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (state.testOrdersEnabled) "테스트 주문 금액" else "총 결제 금액", Modifier.weight(1f))
                Text(state.cartTotal.toWon(), style = MaterialTheme.typography.titleLarge)
            }
            Button(onClick = onPayment, enabled = ready,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(8.dp)) {
                Text(if (state.testOrdersEnabled) "${state.cartTotal.toWon()} 테스트 주문" else "${state.cartTotal.toWon()} 결제하기")
            }
        }
    }
        LoadingRingOverlay(state.hasRemoteCart && !state.cartReady && state.cartError == null, Modifier.matchParentSize())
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
    val amount = attempt?.expectedAmount ?: state.cartTotal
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
                    Text("동일한 주문 키로만 다시 확인해요. 새로운 주문을 만들지 않아요.", color = Muted)
                } else if (!state.hasUnresolvedTestOrder) {
                    Text(state.checkoutBranch?.name ?: "주문 매장 확인 필요")
                    Text(draft.serviceType?.label ?: "이용 방법 확인 필요")
                    OrderSummary(state)
                    if (draft.request.isNotBlank()) {
                        Text("요청사항", style = MaterialTheme.typography.titleMedium)
                        Text(draft.request)
                    }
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
                        (attempt != null || (!state.hasUnresolvedTestOrder && state.canOrderCart && state.checkoutBranch != null && draft.serviceType != null)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(8.dp)) {
                    Text(if (busy) "주문 확인 중…" else if (attempt != null) "이전 주문 결과 다시 확인" else "테스트 주문 확정")
                }
                if (state.testOrderError != null && !state.hasUnresolvedTestOrder) {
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
    state.cart.forEach { item ->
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
