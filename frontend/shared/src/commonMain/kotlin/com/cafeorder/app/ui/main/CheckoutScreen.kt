package com.cafeorder.app.ui.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.CheckoutDraft
import com.cafeorder.app.model.MAX_ORDER_REQUEST_LENGTH
import com.cafeorder.app.model.OrderServiceType
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon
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
    Column(Modifier.fillMaxSize().imePadding()) {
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
            Text("앱 선결제 · 현장 결제 불가", color = Muted)
        }
        HorizontalDivider(color = Hairline)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!state.canOrderCart || branch == null) Text("장바구니와 매장 상태를 다시 확인해 주세요.", color = Muted)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("총 결제 금액", Modifier.weight(1f))
                Text(state.cartTotal.toWon(), style = MaterialTheme.typography.titleLarge)
            }
            Button(onClick = onPayment, enabled = ready,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(8.dp)) {
                Text("${state.cartTotal.toWon()} 결제하기")
            }
        }
    }
}

/** Deliberate integration boundary: do not create orders or simulate payment success. */
@Composable
fun PaymentScreen(state: AppState, draft: CheckoutDraft, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("결제", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("결제 연동 준비 중", style = MaterialTheme.typography.titleLarge)
            Text("아직 결제할 수 없어요. 실제 주문이나 결제는 진행되지 않으며 장바구니는 유지됩니다.", color = Muted)
            HorizontalDivider(color = Hairline)
            Text(state.checkoutBranch?.name ?: "주문 매장 확인 필요")
            Text(draft.serviceType?.label ?: "이용 방법 확인 필요")
            OrderSummary(state)
            if (draft.request.isNotBlank()) {
                Text("요청사항", style = MaterialTheme.typography.titleMedium)
                Text(draft.request)
            }
            HorizontalDivider(color = Hairline)
            Text("총 결제 금액 ${state.cartTotal.toWon()}", style = MaterialTheme.typography.titleLarge)
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 50.dp),
            shape = RoundedCornerShape(8.dp)) { Text("주문 정보로 돌아가기") }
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
