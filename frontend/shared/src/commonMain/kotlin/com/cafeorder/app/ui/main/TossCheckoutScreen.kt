package com.cafeorder.app.ui.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.rememberCouponNow
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

/** Receipt and recovery only. Normal payment keeps the Checkout screen underneath the native widget. */
@Composable
fun TossCheckoutScreen(
    state: AppState,
    presenter: TossPaymentPresenter?,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onOpenCart: () -> Unit,
    onDone: () -> Unit,
) {
    val payment = state.personalPayment
    val scope = rememberCoroutineScope()
    val attempt = payment.pending
    val receipt = payment.receipt
    val busy = payment.busy || payment.widgetOpen
    // Clock updates refresh the expiry-dependent controls.
    val now = rememberCouponNow()
    val reservationExpired = attempt?.prepared?.expiresAt?.let { it <= now } == true

    fun openWidget() {
        val native = presenter ?: return
        presentTossPayment(payment, native, scope)
    }

    // A normal checkout now starts before navigating here. Recovery never creates
    // another reservation merely because this route was composed.
    LaunchedEffect(state, presenter) {
        when {
            payment.receipt != null -> Unit
            payment.pending != null -> payment.recover()
            payment.unresolved -> Unit
            presenter == null -> payment.report("이 환경에서는 결제창을 열 수 없어요.")
            else -> payment.report("주문하기 화면에서 결제를 다시 진행해 주세요.")
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("결제", if (busy || receipt != null || payment.unresolved) null else onBack)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (receipt != null) {
                    Text("주문이 접수되었어요", style = MaterialTheme.typography.titleLarge, color = Walnut)
                    Text("테스트 결제가 서버에서 확인되었습니다.", color = Muted)
                    HorizontalDivider(color = Hairline)
                    Text("주문 번호", style = MaterialTheme.typography.labelMedium, color = Muted)
                    Text(receipt.orderId)
                    Text("결제 금액 ${receipt.amount.toWon()}", style = MaterialTheme.typography.titleLarge)
                } else {
                    Text(when {
                        payment.widgetOpen -> "결제창에서 결제해주세요"
                        payment.busy -> "결제 정보를 확인하고 있어요"
                        attempt?.phase == PersonalPaymentPhase.AUTHORIZED -> "결제 승인 확인"
                        attempt != null -> "이전 결제 확인"
                        else -> "테스트 결제"
                    }, style = MaterialTheme.typography.titleLarge)
                    Text("테스트 환경입니다. 실제 금액은 청구되지 않아요.", color = Muted,
                        style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(color = Hairline)
                    Text(state.branches.firstOrNull { it.id == attempt?.storeId }?.name
                        ?: state.checkoutBranch?.name ?: "주문 매장 확인", color = Muted)
                    Text((attempt?.expectedAmount ?: state.payableCheckoutTotal).toWon(),
                        style = MaterialTheme.typography.headlineSmall)
                    if (reservationExpired && attempt?.phase == PersonalPaymentPhase.RESERVED)
                        Text("결제 시간이 지났어요. 예약을 취소하고 다시 주문해 주세요.", color = Danger)
                    payment.message?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            HorizontalDivider(color = Hairline)
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (receipt != null) {
                    Button(onClick = { onOpenReceipt(receipt.orderId) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                        Text("주문 상세 보기")
                    }
                    OutlinedButton(onClick = onDone, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)) { Text("메뉴로 돌아가기") }
                } else if (payment.unresolved) {
                    if (payment.canOpenWidget && !reservationExpired && presenter != null) {
                        Button(onClick = ::openWidget, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)) { Text("결제창 열기") }
                    } else {
                        Button(onClick = { scope.launch { payment.recover() } }, enabled = !busy && attempt != null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                            Text(if (busy) "확인 중…" else "결제 상태 다시 확인")
                        }
                    }
                    if (payment.canCancel) {
                        OutlinedButton(onClick = { scope.launch { payment.cancel() } }, modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)) { Text("결제 예약 취소") }
                    }
                    TextButton(onClick = onOpenHistory, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("주문 내역 확인") }
                } else {
                    Button(onClick = if (state.canOrderCheckout) onBack else onOpenCart, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                        Text(if (state.canOrderCheckout) "주문 정보 다시 확인" else "장바구니로 돌아가기")
                    }
                }
            }
        }
        LoadingRingOverlay(payment.busy, Modifier.matchParentSize())
    }
}
