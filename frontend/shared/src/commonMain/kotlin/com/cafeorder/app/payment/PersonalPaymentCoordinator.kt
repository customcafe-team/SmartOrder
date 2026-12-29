package com.cafeorder.app.payment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.model.*
import com.cafeorder.app.repository.LocalCafeRepository
import com.cafeorder.app.repository.OrderRepository
import com.cafeorder.app.repository.PersonalPaymentRepository
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * One immutable account-scoped attempt at a time. Only a verified server response
 * may complete the order. The cart is never edited by this coordinator.
 */
class PersonalPaymentCoordinator(
    private val store: LocalCafeRepository,
    private val orders: OrderRepository?,
    private val enabled: Boolean,
    private val clientKey: String,
    private val now: () -> Instant = { Clock.System.now() },
    private val onSettled: suspend (paid: Boolean) -> Unit = {},
) {
    private val transport get() = orders as? PersonalPaymentRepository
    private val restored = runCatching { if (transport != null) store.loadPendingPersonalPayment() else null }
    var pending by mutableStateOf(restored.getOrNull())
        private set
    var busy by mutableStateOf(false)
        private set
    var widgetOpen by mutableStateOf(false)
        private set
    var receipt by mutableStateOf<PersonalPaymentReceipt?>(null)
        private set
    var retryOutcome by mutableStateOf<PersonalPaymentRetryOutcome?>(null)
        private set
    internal var retryCheckout by mutableStateOf<PersonalPaymentRetryCheckout?>(null)
        private set
    // UI may say the payment is incomplete only after a matching PENDING row was read.
    var pendingStatusVerified by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(if (restored.isFailure)
        "결제 기록을 확인할 수 없어요. 새 주문 전에 주문 내역을 확인해 주세요." else null)
        private set

    val unresolved: Boolean get() = pending != null || restored.isFailure || busy || widgetOpen
    val canRetry: Boolean get() = enabled && !unresolved && receipt == null && retryOutcome != null
    val canOpenWidget: Boolean get() = enabled && !busy && !widgetOpen &&
        pending?.let { it.phase == PersonalPaymentPhase.RESERVED && it.prepared?.expiresAt?.let { end -> now() < end } == true } == true
    val canCancel: Boolean get() = enabled && !busy && !widgetOpen &&
        pending?.let { it.orderId != null && it.authorization == null &&
            it.phase in setOf(PersonalPaymentPhase.RESERVED, PersonalPaymentPhase.WIDGET_OPEN, PersonalPaymentPhase.CANCELLING) } == true

    fun resetForCheckout() {
        check(!unresolved)
        receipt = null
        retryOutcome = null
        retryCheckout = null
        message = null
    }

    fun report(message: String) { this.message = message }

    private fun save(attempt: PendingPersonalPayment?) {
        store.savePendingPersonalPayment(attempt)
        pending = attempt
        pendingStatusVerified = false
    }

    private suspend fun finish(
        result: PersonalPaymentReceipt?, notice: String?, outcome: PersonalPaymentRetryOutcome? = null,
    ) {
        // Keep only a checkout draft for a verified terminal, unpaid attempt. A restart
        // may have lost the old screen, but its persisted attempt still has the selected rows.
        val retry = if (result == null && outcome != null)
            pending?.let { PersonalPaymentRetryCheckout.from(it) } else null
        // A failed local clear must retain the persisted attempt, not unlock a second order.
        save(null)
        receipt = result
        // A positive receipt always wins, even if recovery started as a cancellation.
        retryCheckout = retry
        retryOutcome = if (result == null) outcome else null
        message = notice
        onSettled(result != null)
    }

    private suspend fun operation(block: suspend (PersonalPaymentRepository) -> Unit) {
        val api = transport ?: return
        if (busy || widgetOpen || restored.isFailure) return
        if (!enabled) {
            message = "테스트 결제 설정을 확인한 뒤 결제 상태를 다시 확인해 주세요."
            return
        }
        busy = true
        pendingStatusVerified = false
        try {
            block(api)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = if (pending != null)
                "결제 결과를 확인하지 못했어요. 같은 주문의 상태를 다시 확인해 주세요."
            else "결제 정보를 확인하지 못했어요. 다시 시도해 주세요."
        } finally {
            busy = false
        }
    }

    suspend fun begin(attempt: PendingPersonalPayment) = operation { api ->
        if (pending != null || receipt != null) return@operation
        retryOutcome = null
        retryCheckout = null
        message = null
        attempt.validate()
        save(attempt)
        val prepared = try {
            api.preparePersonalOrder(attempt.storeId, attempt.pickupMode, attempt.requestNote,
                attempt.idempotencyKey, attempt.cartRows, attempt.userCouponId)
        } catch (e: PostgrestRestException) {
            if (e.code != "P0001") throw e
            // An explicit SQL transaction rejection is not an ambiguous success.
            finish(null, when {
                isCouponTimeRejection(e.message, attempt.userCouponId != null) -> COUPON_TIME_UNAVAILABLE
                e.message.orEmpty().contains("쿠폰") -> "쿠폰을 사용할 수 없어요. 다시 선택해 주세요."
                e.message.orEmpty().contains("재고") -> "재고가 부족해요. 장바구니를 다시 확인해 주세요."
                else -> "주문 정보를 다시 확인해 주세요."
            })
            return@operation
        }
        prepared.validate()
        // Save the server's exact reservation, even if its price differs. Release it rather than charge.
        if (prepared.totalAmount != attempt.expectedAmount || prepared.expiresAt <= now() ||
            (prepared.totalAmount > 0 && !Regex("[A-Za-z0-9_=-]{10,64}").matches(prepared.orderId))) {
            val cancelling = attempt.copy(prepared = prepared, phase = PersonalPaymentPhase.CANCELLING)
            save(cancelling)
            cancelKnown(api, cancelling, "주문 금액 또는 결제 정보가 변경되었어요. 다시 확인해 주세요.",
                PersonalPaymentRetryOutcome.REVIEW_REQUIRED)
        } else if (prepared.totalAmount == 0) {
            val authorized = attempt.copy(prepared = prepared, phase = PersonalPaymentPhase.AUTHORIZED)
            save(authorized)
            confirmKnown(api, authorized)
        } else {
            save(attempt.copy(prepared = prepared, phase = PersonalPaymentPhase.RESERVED))
        }
    }

    /** Mark the launch before handing off to native UI. Recomposition cannot reopen the same widget. */
    fun claimWidget(): TossWidgetRequest? {
        if (!canOpenWidget || !clientKey.startsWith("test_gck_")) return null
        val attempt = checkNotNull(pending)
        val prepared = checkNotNull(attempt.prepared)
        return try {
            save(attempt.copy(phase = PersonalPaymentPhase.WIDGET_OPEN))
            widgetOpen = true
            message = null
            TossWidgetRequest(clientKey, attempt.customerKey, prepared.orderId, prepared.totalAmount,
                attempt.orderName, prepared.expiresAt.toEpochMilliseconds())
        } catch (_: Exception) {
            message = "결제 정보를 저장하지 못했어요. 결제를 진행하지 않았어요."
            null
        }
    }

    suspend fun widgetAuthorized(requestOrderId: String, authorization: TossPaymentAuthorization) {
        val attempt = pending ?: return
        if (!widgetOpen || attempt.phase != PersonalPaymentPhase.WIDGET_OPEN || requestOrderId != attempt.orderId) return
        widgetOpen = false
        operation { api ->
            val prepared = checkNotNull(attempt.prepared)
            // An unexpected callback is ambiguous. Never submit mismatched data or automatically cancel it.
            try { tossConfirmBody(prepared, authorization) }
            catch (_: Exception) {
                message = "결제 정보가 일치하지 않아요. 주문 상태를 먼저 확인해 주세요."
                return@operation
            }
            val authorized = attempt.copy(phase = PersonalPaymentPhase.AUTHORIZED, authorization = authorization)
            save(authorized)
            confirmKnown(api, authorized)
        }
    }

    suspend fun widgetClosed(requestOrderId: String, failed: Boolean) {
        val attempt = pending ?: return
        if (!widgetOpen || attempt.phase != PersonalPaymentPhase.WIDGET_OPEN || requestOrderId != attempt.orderId) return
        widgetOpen = false
        operation { api ->
            val cancelling = attempt.copy(phase = PersonalPaymentPhase.CANCELLING)
            save(cancelling)
            cancelKnown(api, cancelling,
                if (failed) "다른 결제수단을 선택하거나 다시 시도해 주세요." else "결제가 취소되었어요.",
                if (failed) PersonalPaymentRetryOutcome.FAILED else PersonalPaymentRetryOutcome.CANCELLED)
        }
    }

    fun widgetUnknown(requestOrderId: String) {
        if (!widgetOpen || pending?.orderId != requestOrderId) return
        widgetOpen = false
        pendingStatusVerified = false
        message = "결제창의 결과를 확인하지 못했어요. 결제 상태를 확인해 주세요."
    }

    /** A recovery check never sends a second prepare request. */
    suspend fun recover() = operation { api ->
        val attempt = pending ?: return@operation
        message = null
        if (attempt.phase == PersonalPaymentPhase.PREPARING) {
            val found = orders?.findPersonalOrder(attempt.storeId, attempt.idempotencyKey)
            if (found == null) {
                message = "결제 상태를 아직 확인하지 못했어요. 잠시 후 다시 확인해 주세요."
                return@operation
            }
            // We do not have the authoritative expiry from prepare. Never open a widget from a recovered partial row.
            val recovered = attempt.copy(phase = PersonalPaymentPhase.CANCELLING,
                locatedOrderId = found.orderId, locatedAmount = found.totalAmount)
            save(recovered)
            cancelKnown(api, recovered, "결제가 취소되었어요. 다시 시도해 주세요.",
                PersonalPaymentRetryOutcome.CANCELLED)
            return@operation
        }
        val status = readStatus(api, attempt) ?: return@operation
        when (status.resolve(checkNotNull(attempt.orderId), checkNotNull(attempt.reservedAmount))) {
            PersonalPaymentResolution.PAID -> completeFromStatus(attempt, status)
            PersonalPaymentResolution.TERMINAL -> finishTerminal(status, PersonalPaymentRetryOutcome.CANCELLED,
                "결제가 취소되었어요.")
            PersonalPaymentResolution.PENDING -> when (attempt.phase) {
                PersonalPaymentPhase.AUTHORIZED -> confirmKnown(api, attempt)
                PersonalPaymentPhase.CANCELLING -> cancelKnown(api, attempt, "결제가 취소되었어요.",
                    PersonalPaymentRetryOutcome.CANCELLED)
                PersonalPaymentPhase.RESERVED -> {
                    if (checkNotNull(attempt.prepared).expiresAt <= now()) {
                        val cancelling = attempt.copy(phase = PersonalPaymentPhase.CANCELLING)
                        save(cancelling)
                        cancelKnown(api, cancelling, "결제 시간이 만료되었어요.", PersonalPaymentRetryOutcome.EXPIRED)
                    } else {
                        pendingStatusVerified = true
                        message = "결제를 계속 진행하거나 취소해 주세요."
                    }
                }
                PersonalPaymentPhase.WIDGET_OPEN -> {
                    pendingStatusVerified = true
                    message = "취소 후 다시 결제해 주세요."
                }
                PersonalPaymentPhase.PREPARING -> Unit
            }
            PersonalPaymentResolution.UNKNOWN -> message = "결제 상태를 확정할 수 없어요. 잠시 후 다시 확인해 주세요."
        }
    }

    suspend fun cancel() = operation { api ->
        val attempt = pending ?: return@operation
        // Never cancel an authorization/approval that may already have succeeded.
        if (attempt.authorization != null || attempt.phase !in
            setOf(PersonalPaymentPhase.RESERVED, PersonalPaymentPhase.WIDGET_OPEN, PersonalPaymentPhase.CANCELLING)) return@operation
        val cancelling = attempt.copy(phase = PersonalPaymentPhase.CANCELLING)
        save(cancelling)
        cancelKnown(api, cancelling, "결제가 취소되었어요.", PersonalPaymentRetryOutcome.CANCELLED)
    }

    private suspend fun readStatus(api: PersonalPaymentRepository, attempt: PendingPersonalPayment): PersonalPaymentOrderStatus? {
        val result = api.findPaymentOrder(checkNotNull(attempt.orderId))
        if (result == null) message = "서버에서 주문 상태를 아직 확인할 수 없어요. 다시 확인해 주세요."
        return result
    }

    private suspend fun completeFromStatus(attempt: PendingPersonalPayment, status: PersonalPaymentOrderStatus) {
        if (status.totalAmount != attempt.expectedAmount) {
            message = "서버 결제 금액이 주문 금액과 달라요. 추가 결제하지 말고 매장에 문의해 주세요."
            return
        }
        finish(PersonalPaymentReceipt(status.orderId, status.totalAmount, status.status), null)
    }

    private suspend fun confirmKnown(api: PersonalPaymentRepository, attempt: PendingPersonalPayment) {
        val prepared = checkNotNull(attempt.prepared)
        val result = try { api.confirmTossPayment(prepared, attempt.authorization) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            // A lost response is not a failed payment. Read the authoritative row first.
            val status = readStatus(api, attempt) ?: return
            when (status.resolve(prepared)) {
                PersonalPaymentResolution.PAID -> completeFromStatus(attempt, status)
                PersonalPaymentResolution.TERMINAL -> finishTerminal(status, PersonalPaymentRetryOutcome.FAILED,
                    "다른 결제수단을 선택하거나 다시 시도해 주세요.")
                else -> message = "결제 승인을 아직 확인하지 못했어요. 같은 주문으로 다시 확인해 주세요."
            }
            return
        }
        result.validate(prepared)
        finish(PersonalPaymentReceipt(result.orderId, result.totalAmount, result.status), null)
    }

    private suspend fun finishTerminal(status: PersonalPaymentOrderStatus, outcome: PersonalPaymentRetryOutcome, notice: String) {
        // Only call after resolve(...) returned TERMINAL for this exact reservation.
        if (status.status == "EXPIRED") finish(null, "결제 시간이 만료되었어요.", PersonalPaymentRetryOutcome.EXPIRED)
        else finish(null, notice, outcome)
    }

    private suspend fun cancelKnown(
        api: PersonalPaymentRepository, attempt: PendingPersonalPayment, notice: String, outcome: PersonalPaymentRetryOutcome,
    ) {
        val id = checkNotNull(attempt.orderId)
        val amount = checkNotNull(attempt.reservedAmount)
        val before = readStatus(api, attempt) ?: return
        when (before.resolve(id, amount)) {
            PersonalPaymentResolution.PAID -> { completeFromStatus(attempt, before); return }
            PersonalPaymentResolution.TERMINAL -> { finishTerminal(before, outcome, notice); return }
            PersonalPaymentResolution.UNKNOWN -> {
                message = "결제 상태를 확인하지 못했어요. 잠시 후 다시 확인해 주세요."
                return
            }
            PersonalPaymentResolution.PENDING -> Unit
        }
        try { api.cancelPendingOrder(id) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* It may already have been released. Query the exact order. */ }
        val after = readStatus(api, attempt) ?: return
        when (after.resolve(id, amount)) {
            PersonalPaymentResolution.PAID -> completeFromStatus(attempt, after)
            PersonalPaymentResolution.TERMINAL -> finishTerminal(after, outcome, notice)
            else -> message = "결제 취소 여부를 아직 확인하지 못했어요. 다시 확인해 주세요."
        }
    }
}
