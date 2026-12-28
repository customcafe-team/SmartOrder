package com.cafeorder.app

import com.cafeorder.app.model.PreparedPersonalOrder
import com.cafeorder.app.model.TossPaymentAuthorization
import com.cafeorder.app.model.positiveTossConfirmBody
import com.cafeorder.app.model.tossConfirmBody
import com.cafeorder.app.model.ConfirmedPersonalPayment
import com.cafeorder.app.model.PersonalPaymentOrderStatus
import com.cafeorder.app.model.PersonalPaymentResolution
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith

class PersonalPaymentContractTest {
    private val prepared = PreparedPersonalOrder("ord-example", 4000, "2026-12-28T07:10:00Z")
    private val authorization = TossPaymentAuthorization("ord-example", "test-payment-key", 4000)

    @Test fun reservationDecodesExactContract() {
        val result = Json.decodeFromString<PreparedPersonalOrder>(
            """{"order_id":"ord-example","total_amount":4000,"payment_expires_at":"2026-12-28T07:10:00Z"}"""
        )
        assertEquals(prepared, result)
        result.validate()
    }

    @Test fun positiveConfirmUsesServerAmountAndMatchingAuthorization() {
        val body = positiveTossConfirmBody(prepared, authorization)
        assertEquals(setOf("orderId", "paymentKey", "amount"), body.keys)
        assertEquals(JsonPrimitive(prepared.orderId), body["orderId"])
        assertEquals(JsonPrimitive(authorization.paymentKey), body["paymentKey"])
        assertEquals(JsonPrimitive(prepared.totalAmount), body["amount"])
    }

    @Test fun mismatchedAuthorizationCannotBeSubmitted() {
        assertFailsWith<IllegalArgumentException> {
            positiveTossConfirmBody(prepared, authorization.copy(amount = 4500))
        }
        assertFailsWith<IllegalArgumentException> {
            positiveTossConfirmBody(prepared, authorization.copy(orderId = "other-order"))
        }
        assertFailsWith<IllegalArgumentException> {
            positiveTossConfirmBody(prepared, authorization.copy(paymentKey = ""))
        }
    }

    @Test fun zeroAmountDoesNotInventPaymentKey() {
        assertFailsWith<IllegalArgumentException> {
            positiveTossConfirmBody(prepared.copy(totalAmount = 0), authorization.copy(amount = 0))
        }
    }

    @Test fun zeroConfirmSendsNullAndNoWidgetAuthorization() {
        val zero = prepared.copy(totalAmount = 0)
        val body = tossConfirmBody(zero, null)
        assertEquals(JsonPrimitive(zero.orderId), body["orderId"])
        assertEquals(JsonNull, body["paymentKey"])
        assertEquals(JsonPrimitive(0), body["amount"])
        assertFails { tossConfirmBody(zero, authorization) }
        assertFails { tossConfirmBody(prepared, null) }
    }

    @Test fun confirmationMustMatchReservation() {
        val result = Json.decodeFromString<ConfirmedPersonalPayment>(
            """{"order_id":"ord-example","total_amount":4000,"discount_amount":1000,"status":"RECEIVED","duplicate":false}"""
        )
        result.validate(prepared)
        result.copy(duplicate = true).validate(prepared)
        assertFails { result.copy(orderId = "other").validate(prepared) }
        assertFails { result.copy(totalAmount = 1000).validate(prepared) }
        assertFails { result.copy(status = "PENDING_PAYMENT").validate(prepared) }
        assertFails { result.copy(discountAmount = -1).validate(prepared) }
    }

    @Test fun recoveryNeverTreatsPendingOrAmbiguousPaymentAsPaid() {
        val pending = PersonalPaymentOrderStatus("ord-example", 4000, "PENDING_PAYMENT", "PENDING")
        assertEquals(PersonalPaymentResolution.PENDING, pending.resolve(prepared))
        assertEquals(PersonalPaymentResolution.PAID, pending.copy(status = "RECEIVED", paymentStatus = "PAID").resolve(prepared))
        assertEquals(PersonalPaymentResolution.PAID, pending.copy(status = "READY", paymentStatus = "PAID").resolve(prepared))
        assertEquals(PersonalPaymentResolution.TERMINAL, pending.copy(status = "EXPIRED").resolve(prepared))
        assertEquals(PersonalPaymentResolution.TERMINAL, pending.copy(status = "CANCELLED", paymentStatus = "CANCELLED").resolve(prepared))
        assertEquals(PersonalPaymentResolution.UNKNOWN, pending.copy(status = "CANCELLED", paymentStatus = "PAID").resolve(prepared))
        assertEquals(PersonalPaymentResolution.UNKNOWN, pending.copy(status = "RECEIVED").resolve(prepared))
        assertEquals(PersonalPaymentResolution.UNKNOWN, pending.copy(totalAmount = 5000).resolve(prepared))
    }

    @Test fun invalidReservationDeadlineCannotProceed() {
        assertFails { prepared.copy(paymentExpiresAt = "unknown").validate() }
    }
}
