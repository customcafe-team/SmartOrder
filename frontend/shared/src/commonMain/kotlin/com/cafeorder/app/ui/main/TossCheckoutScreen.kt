package com.cafeorder.app.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.BackNavigationButton
import com.cafeorder.app.ui.components.rememberCouponNow
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

/** Receipt, explicit retry and recovery. The normal widget keeps Checkout underneath. */
@Composable
fun TossCheckoutScreen(
    state: AppState,
    presenter: TossPaymentPresenter?,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onDone: () -> Unit,
    canReviewCheckout: Boolean,
    onRetryCheckout: () -> Unit,
) {
    val payment = state.personalPayment
    val scope = rememberCoroutineScope()
    val attempt = payment.pending
    val receipt = payment.receipt
    val busy = payment.busy || payment.widgetOpen
    val retryOutcome = payment.retryOutcome.takeIf { payment.canRetry }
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
            payment.unresolved || payment.retryOutcome != null -> Unit
            presenter == null -> payment.report("이 환경에서는 결제창을 열 수 없어요.")
            else -> payment.report("주문하기 화면에서 결제를 다시 진행해 주세요.")
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // The result already has a clear heading and fixed actions. Retain only
            // the existing safe back affordance, with no header title or divider.
            if (!busy && receipt == null && !payment.unresolved) {
                BackNavigationButton(onClick = onBack)
            }
            // Center every result above the fixed actions, with scroll support for
            // small screens and large accessibility text.
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (receipt != null) {
                        PaymentReceiptSummary(receipt)
                    } else if (retryOutcome != null) {
                        PaymentRetrySummary(retryOutcome, payment.message, canReviewCheckout)
                    } else {
                        val incomplete = !busy && payment.pendingStatusVerified
                        val expired = incomplete && reservationExpired && attempt?.phase == PersonalPaymentPhase.RESERVED
                        val storeName = state.branches.firstOrNull { it.id == attempt?.storeId }?.name
                            ?: state.checkoutBranch?.name
                        val amount = attempt?.expectedAmount
                            ?: state.payableCheckoutTotal.takeIf { state.checkoutCount > 0 }
                        val heading = when {
                            payment.widgetOpen -> "결제창에서 결제해 주세요"
                            payment.busy -> "결제 정보를 확인하고 있어요"
                            expired -> "결제 시간이 지났어요"
                            incomplete -> "결제가 완료되지 않았어요"
                            attempt?.phase == PersonalPaymentPhase.AUTHORIZED -> "결제 승인 확인이 필요해요"
                            attempt != null || payment.unresolved -> "결제 상태를 확인해 주세요"
                            else -> "결제 정보를 확인해 주세요"
                        }
                        val help = when {
                            busy -> null
                            expired -> "취소 후 다시 결제해 주세요."
                            else -> payment.message
                        }
                        PaymentRecoverySummary(heading, help, amount, storeName, attention = !busy)
                    }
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
                    if (payment.pendingStatusVerified && payment.canOpenWidget && !reservationExpired && presenter != null) {
                        Button(onClick = ::openWidget, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)) { Text("결제 계속하기") }
                        if (payment.canCancel) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    payment.cancel()
                                    if (payment.canRetry) onRetryCheckout()
                                }
                            }, modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)) { Text("취소 후 다시 결제") }
                        }
                    } else if (payment.pendingStatusVerified && payment.canCancel) {
                        // This action only releases the old reservation after server verification.
                        // A fresh payment is never launched directly from an unresolved attempt.
                        Button(onClick = {
                            scope.launch {
                                payment.cancel()
                                if (payment.canRetry) onRetryCheckout()
                            }
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                            Text("취소 후 다시 결제")
                        }
                    } else if (!busy && attempt == null) {
                        // A corrupt local record has no order ID to query. Keep the history
                        // escape hatch for this exceptional case only.
                        Button(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)) { Text("주문 내역 확인") }
                    } else {
                        Button(onClick = { scope.launch { payment.recover() } }, enabled = !busy && attempt != null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                            Text(if (busy) "확인 중…" else "결제 상태 다시 확인")
                        }
                    }
                } else if (retryOutcome != null) {
                    Button(onClick = onRetryCheckout, enabled = !busy && payment.canRetry,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                        Text(if (canReviewCheckout) "다시 결제하기" else "장바구니에서 다시 결제")
                    }
                } else {
                    Button(onClick = onRetryCheckout, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                        Text(if (canReviewCheckout) "주문 정보 다시 확인" else "장바구니로 돌아가기")
                    }
                }
            }
        }
        LoadingRingOverlay(payment.busy, Modifier.matchParentSize())
    }
}

@Composable
private fun PaymentReceiptSummary(receipt: PersonalPaymentReceipt) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(52.dp).background(Success.copy(alpha = .13f), CircleShape),
            contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(27.dp)) {
                val stroke = 2.7.dp.toPx()
                val start = Offset(size.width * .17f, size.height * .50f)
                val joint = Offset(size.width * .40f, size.height * .72f)
                val end = Offset(size.width * .84f, size.height * .28f)
                drawLine(Success, start, joint, stroke, StrokeCap.Round)
                drawLine(Success, joint, end, stroke, StrokeCap.Round)
            }
        }
        Text("주문이 접수되었어요", style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold, color = Walnut, textAlign = TextAlign.Center)
        Text("주문 상세에서 진행 상태를 확인해 주세요.",
            color = Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("결제 금액", color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(receipt.amount.toWon(), color = Walnut, style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("주문 번호", color = Muted, style = MaterialTheme.typography.labelSmall)
            Text(receipt.orderId, color = Muted, style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center)
        }
        Text("테스트 결제입니다. 실제 금액은 청구되지 않아요.",
            color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PaymentRetrySummary(outcome: PersonalPaymentRetryOutcome, notice: String?, canReviewCheckout: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PaymentAttentionMark()
        Text(when (outcome) {
            PersonalPaymentRetryOutcome.FAILED -> "결제를 완료하지 못했어요"
            PersonalPaymentRetryOutcome.CANCELLED -> "결제가 취소되었어요"
            PersonalPaymentRetryOutcome.EXPIRED -> "결제 시간이 만료되었어요"
            PersonalPaymentRetryOutcome.REVIEW_REQUIRED -> "주문 정보를 다시 확인해 주세요"
        }, style = MaterialTheme.typography.titleLarge, color = Walnut, textAlign = TextAlign.Center)
        if (outcome == PersonalPaymentRetryOutcome.FAILED) {
            Text(notice ?: "다른 결제수단을 선택하거나 다시 시도해 주세요.",
                color = Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
        Text(if (canReviewCheckout) "주문 금액과 쿠폰을 확인한 후 다시 결제해 주세요."
            else "장바구니에서 주문 정보를 다시 확인해 주세요.",
            color = Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PaymentAttentionMark() {
    Box(Modifier.size(52.dp).background(DangerSurface, CircleShape), contentAlignment = Alignment.Center) {
        Text("!", color = Danger, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun PaymentRecoverySummary(
    heading: String, help: String?, amount: Int?, storeName: String?, attention: Boolean,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (attention) PaymentAttentionMark()
        Text(heading, color = if (attention) Danger else Walnut, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (storeName != null || amount != null) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                storeName?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
                amount?.let {
                    Text(it.toWon(), color = Walnut, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
        help?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = if (attention) Danger else Muted, style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center)
        }
        Text("테스트 환경입니다. 실제 금액은 청구되지 않아요.", color = Muted,
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
