package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** Exact reservation response contract supplied by the payment backend. */
@Serializable
data class PreparedPersonalOrder(
    @SerialName("order_id") val orderId: String,
    @SerialName("total_amount") val totalAmount: Int,
    @SerialName("payment_expires_at") val paymentExpiresAt: String,
) {
    val expiresAt: Instant get() = Instant.parse(paymentExpiresAt)

    fun validate() {
        require(orderId.isNotBlank() && totalAmount >= 0)
        // Require a parseable server deadline; do not invent a local 10-minute deadline.
        expiresAt
    }
}

/** A widget callback is authorization data, NOT a completed order. */
@Serializable
data class TossPaymentAuthorization(
    val orderId: String,
    val paymentKey: String,
    val amount: Int,
)

/**
 * Positive-amount request only. Zero-won orders have a separate server
 * contract and must not be given an invented payment key.
 */
internal fun positiveTossConfirmBody(
    prepared: PreparedPersonalOrder,
    authorization: TossPaymentAuthorization,
): JsonObject {
    prepared.validate()
    require(prepared.totalAmount > 0)
    require(authorization.orderId == prepared.orderId &&
        authorization.amount == prepared.totalAmount &&
        authorization.paymentKey.isNotBlank()) {
        "The payment authorization does not match the server reservation"
    }
    return buildJsonObject {
        put("orderId", prepared.orderId)
        put("paymentKey", authorization.paymentKey)
        put("amount", prepared.totalAmount)
    }
}


/** Zero-won orders intentionally send a null paymentKey; positive orders require a matching callback. */
internal fun tossConfirmBody(
    prepared: PreparedPersonalOrder,
    authorization: TossPaymentAuthorization?,
): JsonObject {
    prepared.validate()
    if (prepared.totalAmount > 0) return positiveTossConfirmBody(prepared, requireNotNull(authorization))
    require(authorization == null) { "A zero-won order must not have a Toss authorization" }
    return buildJsonObject {
        put("orderId", prepared.orderId)
        put("paymentKey", JsonNull)
        put("amount", 0)
    }
}

internal val acceptedPaymentOrderStatuses = setOf("RECEIVED", "PREPARING", "READY", "COMPLETED", "CONFIRMED")

/** Exact HTTP 200 contract. An HTTP success alone is not proof that this reservation was confirmed. */
@Serializable
data class ConfirmedPersonalPayment(
    @SerialName("order_id") val orderId: String,
    @SerialName("total_amount") val totalAmount: Int,
    @SerialName("discount_amount") val discountAmount: Int,
    val status: String,
    val duplicate: Boolean,
) {
    fun validate(prepared: PreparedPersonalOrder) {
        prepared.validate()
        check(orderId == prepared.orderId && totalAmount == prepared.totalAmount &&
            discountAmount >= 0 && status in acceptedPaymentOrderStatuses) {
            "The confirmation did not match the reserved order"
        }
    }
}

enum class PersonalPaymentResolution { PAID, PENDING, TERMINAL, UNKNOWN }

/** In-memory presentation state, set only after the prior reservation is verified terminal. */
enum class PersonalPaymentRetryOutcome { FAILED, CANCELLED, EXPIRED, REVIEW_REQUIRED }

/** Server-observed status from the authenticated customer's own orders row. */
data class PersonalPaymentOrderStatus(
    val orderId: String,
    val totalAmount: Int,
    val status: String,
    val paymentStatus: String,
) {
    fun resolve(prepared: PreparedPersonalOrder): PersonalPaymentResolution =
        resolve(prepared.orderId, prepared.totalAmount)

    fun resolve(expectedOrderId: String, expectedAmount: Int): PersonalPaymentResolution {
        if (orderId != expectedOrderId || totalAmount != expectedAmount)
            return PersonalPaymentResolution.UNKNOWN
        return when {
            paymentStatus == "PAID" && status in acceptedPaymentOrderStatuses -> PersonalPaymentResolution.PAID
            paymentStatus == "PENDING" && status == "PENDING_PAYMENT" -> PersonalPaymentResolution.PENDING
            status in setOf("EXPIRED", "CANCELLED") && paymentStatus in setOf("PENDING", "FAILED", "CANCELLED", "REFUNDED") ->
                PersonalPaymentResolution.TERMINAL
            else -> PersonalPaymentResolution.UNKNOWN
        }
    }
}

/** Everything needed to identify a reservation without ever generating a second order on retry. */
@Serializable
enum class PersonalPaymentPhase { PREPARING, RESERVED, WIDGET_OPEN, AUTHORIZED, CANCELLING }

@Serializable
data class PendingPersonalPayment(
    val idempotencyKey: String,
    val storeId: String,
    val pickupMode: String,
    val requestNote: String,
    val expectedAmount: Int,
    val expectedDiscount: Int,
    val cartRows: List<ServerCartItem>,
    val userCouponId: String?,
    val orderName: String,
    val customerKey: String,
    val phase: PersonalPaymentPhase = PersonalPaymentPhase.PREPARING,
    val prepared: PreparedPersonalOrder? = null,
    val authorization: TossPaymentAuthorization? = null,
    // Used only to safely release a reservation found after a lost prepare response.
    val locatedOrderId: String? = null,
    val locatedAmount: Int? = null,
) {
    val orderId: String? get() = prepared?.orderId ?: locatedOrderId
    val reservedAmount: Int? get() = prepared?.totalAmount ?: locatedAmount

    fun validate() {
        require(idempotencyKey.startsWith("pay-") && storeId.isNotBlank() &&
            pickupMode in setOf("STORE", "PICKUP") && expectedAmount >= 0 &&
            expectedDiscount >= 0 && (expectedAmount.toLong() + expectedDiscount > 0) &&
            cartRows.isNotEmpty() && cartRows.map { it.id }.distinct().size == cartRows.size &&
            customerKey.length in 22..255 && orderName.isNotBlank())
        require((locatedOrderId == null) == (locatedAmount == null))
        require(locatedAmount == null || locatedAmount >= 0)
        prepared?.validate()
        when (phase) {
            PersonalPaymentPhase.PREPARING -> require(prepared == null && locatedOrderId == null && authorization == null)
            PersonalPaymentPhase.RESERVED, PersonalPaymentPhase.WIDGET_OPEN ->
                require(prepared != null && prepared.totalAmount == expectedAmount &&
                    prepared.totalAmount > 0 && authorization == null)
            PersonalPaymentPhase.AUTHORIZED -> {
                require(prepared != null && prepared.totalAmount == expectedAmount)
                tossConfirmBody(prepared, authorization)
            }
            PersonalPaymentPhase.CANCELLING -> require(orderId != null && reservedAmount != null && authorization == null)
        }
    }
}

/** Only checkout data, never an old order ID, authorization or idempotency key. */
internal data class PersonalPaymentRetryCheckout(
    val storeId: String,
    val cartRows: List<ServerCartItem>,
    val draft: CheckoutDraft,
    val userCouponId: String?,
) {
    fun selection(
        cart: List<ConfiguredCartItem>, rows: List<ServerCartItem>, currentStoreId: String?,
    ): SelectedPersonalCheckout? {
        if (storeId != currentStoreId || cartRows.isEmpty() ||
            !sameSelectedServerRows(cartRows, rows)) return null
        val ids = cartRows.map { it.id }.toSet()
        val lines = cart.filter { it.serverId in ids }
        if (lines.size != ids.size || lines.map { it.serverId }.toSet() != ids ||
            lines.any { !it.serverDataValid || it.cartStoreBlock != null }) return null
        return SelectedPersonalCheckout(storeId, lines, cartRows)
    }

    companion object {
        fun from(attempt: PendingPersonalPayment) = PersonalPaymentRetryCheckout(
            attempt.storeId, attempt.cartRows.toList(),
            CheckoutDraft(
                OrderServiceType.entries.single { it.rpcPickupMode == attempt.pickupMode },
                attempt.requestNote,
            ),
            attempt.userCouponId,
        )
    }
}

/** The OS payment UI can return authorization; only the server can confirm an order. */
data class TossWidgetRequest(
    val clientKey: String,
    val customerKey: String,
    val orderId: String,
    val amount: Int,
    val orderName: String,
    val expiresAtEpochMillis: Long,
)

interface TossWidgetCallback {
    fun onAuthorized(orderId: String, paymentKey: String, amount: Int)
    fun onCancelled()
    fun onFailed()
    fun onUnknown()
}

interface TossPaymentPresenter {
    fun present(request: TossWidgetRequest, callback: TossWidgetCallback)
}

data class PersonalPaymentReceipt(val orderId: String, val amount: Int, val status: String)
