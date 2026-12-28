package com.cafeorder.app

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.model.*
import com.cafeorder.app.payment.PersonalPaymentCoordinator
import com.cafeorder.app.repository.*
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.*
import kotlin.time.Instant

class PersonalPaymentCoordinatorTest {
    private val now = Instant.parse("2026-12-28T06:00:00Z")
    private val customer = "test-account"
    private val row = ServerCartItem("ci-one", customer, "menu-one", buildJsonObject {}, 1, 4000, "2026-12-28T05:55:00Z")
    private val attempt = PendingPersonalPayment(
        "pay-fixed-attempt", "store-one", "PICKUP", "", 4000, 0, listOf(row), null,
        "아메리카노", "random-customer-key-for-test-000000",
    )

    @Test fun paymentMustBeConfirmedBeforeReceiptAndOnlyOneWidgetMayOpen() = immediate {
        val remote = FakePayment()
        val storage = MemoryStore()
        val flow = newFlow(remote, storage)
        flow.begin(attempt)
        assertEquals(PersonalPaymentPhase.RESERVED, flow.pending?.phase)
        assertNull(flow.receipt)
        val req = assertNotNull(flow.claimWidget())
        assertNull(flow.claimWidget())
        assertEquals(4000, req.amount)
        flow.widgetAuthorized(req.orderId, TossPaymentAuthorization(req.orderId, "test-key", 4000))
        assertEquals(1, remote.confirmCalls)
        assertEquals(req.orderId, flow.receipt?.orderId)
        assertFalse(flow.unresolved)
        assertNull(LocalCafeRepository.forAccount(storage, customer).loadPendingPersonalPayment())
    }

    @Test fun zeroWonPaymentDoesNotLaunchWidgetAndSendsNullAuthorization() = immediate {
        val remote = FakePayment()
        val flow = newFlow(remote)
        flow.begin(attempt.copy(expectedAmount = 0, expectedDiscount = 4000, userCouponId = "coupon"))
        assertNull(flow.claimWidget())
        assertEquals(1, remote.confirmCalls)
        assertNull(remote.lastAuthorization)
        assertEquals(0, flow.receipt?.amount)
    }

    @Test fun lostApprovalResponseQueriesServerAndDoesNotConfirmTwice() = immediate {
        val remote = FakePayment().apply { loseConfirmResponse = true }
        val flow = newFlow(remote)
        flow.begin(attempt)
        val req = assertNotNull(flow.claimWidget())
        flow.widgetAuthorized(req.orderId, TossPaymentAuthorization(req.orderId, "test-key", req.amount))
        assertEquals(1, remote.confirmCalls)
        assertNotNull(flow.receipt)
        assertFalse(flow.unresolved)
    }

    @Test fun retryAfterNetworkFailureReusesPersistedAuthorizationAndOrder() = immediate {
        val storage = MemoryStore()
        val remote = FakePayment().apply { failConfirmBeforeCommit = true }
        val flow = newFlow(remote, storage)
        flow.begin(attempt)
        val request = assertNotNull(flow.claimWidget())
        val auth = TossPaymentAuthorization(request.orderId, "test-key", request.amount)
        flow.widgetAuthorized(request.orderId, auth)
        assertNull(flow.receipt)
        assertEquals(PersonalPaymentPhase.AUTHORIZED, flow.pending?.phase)
        assertFalse(flow.canCancel)
        val recovered = newFlow(remote, storage)
        recovered.recover()
        assertEquals(1, remote.prepareCalls)
        assertEquals(2, remote.confirmCalls)
        assertEquals(auth, remote.lastAuthorization)
        assertNotNull(recovered.receipt)
        assertFalse(recovered.unresolved)
    }

    @Test fun cancellationReleasesReservationAndDoesNotConfirm() = immediate {
        val remote = FakePayment()
        val flow = newFlow(remote)
        flow.begin(attempt)
        val req = assertNotNull(flow.claimWidget())
        flow.widgetClosed(req.orderId, failed = false)
        assertEquals(1, remote.cancelCalls)
        assertEquals(0, remote.confirmCalls)
        assertFalse(flow.unresolved)
        assertNull(flow.receipt)
    }

    @Test fun amountMismatchMustReleaseWithoutOpeningPaymentWidget() = immediate {
        val remote = FakePayment().apply { priceAdjustment = 100 }
        val flow = newFlow(remote)
        flow.begin(attempt)
        assertEquals(1, remote.cancelCalls)
        assertNull(flow.claimWidget())
        assertEquals(0, remote.confirmCalls)
        assertFalse(flow.unresolved)
    }

    @Test fun lostPrepareResponseRecoversSameReservationInsteadOfPreparingAgain() = immediate {
        val storage = MemoryStore()
        val remote = FakePayment().apply { losePrepareResponse = true }
        val flow = newFlow(remote, storage)
        flow.begin(attempt)
        assertEquals(PersonalPaymentPhase.PREPARING, flow.pending?.phase)
        val restarted = newFlow(remote, storage)
        restarted.recover()
        assertEquals(1, remote.prepareCalls)
        assertEquals(1, remote.cancelCalls)
        assertNull(restarted.receipt)
        assertFalse(restarted.unresolved)
    }

    @Test fun mismatchedWidgetResultNeverConfirms() = immediate {
        val remote = FakePayment()
        val flow = newFlow(remote)
        flow.begin(attempt)
        val req = assertNotNull(flow.claimWidget())
        flow.widgetAuthorized(req.orderId, TossPaymentAuthorization(req.orderId, "test-key", 4500))
        assertEquals(0, remote.confirmCalls)
        assertTrue(flow.unresolved)
        assertNull(flow.receipt)
    }

    private fun newFlow(remote: FakePayment, storage: MemoryStore = MemoryStore()) =
        PersonalPaymentCoordinator(LocalCafeRepository.forAccount(storage, customer), remote, true, "test_gck_placeholder", now = { now })

    private class MemoryStore : CafeLocalStore {
        private val values = mutableMapOf<String, String>()
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }

    private class FakePayment : OrderRepository, PersonalPaymentRepository {
        var prepareCalls = 0
        var confirmCalls = 0
        var cancelCalls = 0
        var priceAdjustment = 0
        var loseConfirmResponse = false
        var failConfirmBeforeCommit = false
        var losePrepareResponse = false
        var lastAuthorization: TossPaymentAuthorization? = null
        private var status: PersonalPaymentOrderStatus? = null
        private var prepared: PreparedPersonalOrder? = null
        override suspend fun preparePersonalOrder(storeId: String, pickupMode: String, requestNote: String?, idempotencyKey: String,
            expectedRows: List<ServerCartItem>, userCouponId: String?): PreparedPersonalOrder {
            prepareCalls++
            val amount = if (userCouponId != null) 0 else 4000 + priceAdjustment
            val result = PreparedPersonalOrder("ord-test-payment-0001", amount, "2026-12-28T06:10:00Z")
            prepared = result
            status = PersonalPaymentOrderStatus(result.orderId, amount, "PENDING_PAYMENT", "PENDING")
            if (losePrepareResponse) error("Lost response")
            return result
        }
        override suspend fun cancelPendingOrder(orderId: String): JsonElement {
            cancelCalls++
            status = checkNotNull(status).copy(status = "CANCELLED", paymentStatus = "CANCELLED")
            return JsonNull
        }
        override suspend fun confirmTossPayment(prepared: PreparedPersonalOrder, authorization: TossPaymentAuthorization?): ConfirmedPersonalPayment {
            confirmCalls++
            assertEquals(this.prepared, prepared)
            tossConfirmBody(prepared, authorization)
            lastAuthorization = authorization
            if (failConfirmBeforeCommit) { failConfirmBeforeCommit = false; error("No response") }
            status = checkNotNull(status).copy(status = "RECEIVED", paymentStatus = "PAID")
            if (loseConfirmResponse) error("Lost response")
            return ConfirmedPersonalPayment(prepared.orderId, prepared.totalAmount, 4000 - prepared.totalAmount, "RECEIVED", false)
        }
        override suspend fun findPaymentOrder(orderId: String) = status?.takeIf { it.orderId == orderId }
        override suspend fun findPersonalOrder(storeId: String, idempotencyKey: String) =
            status?.let { CreatedOrderResult(it.orderId, it.totalAmount, it.status, true) }
        override suspend fun loadCart(): List<ServerCartItem> = error("Payment coordinator must not alter the cart")
        override suspend fun insertCartItem(menuId: String, options: MenuOptions, quantity: Int, unitPrice: Int): ServerCartItem = error("Unexpected insert")
        override suspend fun updateCartItem(previous: ServerCartItem, quantity: Int, unitPrice: Int): ServerCartItem = error("Unexpected update")
        override suspend fun removeCartItem(previous: ServerCartItem) = error("Unexpected remove")
        override suspend fun createPersonalOrder(storeId: String, pickupMode: String, requestNote: String?, idempotencyKey: String): CreatedOrderResult = error("Test order not expected")
        override suspend fun createSelectedPersonalOrder(storeId: String, pickupMode: String, requestNote: String?, idempotencyKey: String,
            expectedRows: List<ServerCartItem>, userCouponId: String?): CreatedOrderResult = error("Test order not expected")
    }

    private fun <T> immediate(block: suspend () -> T): T {
        var output: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<T>) { output = result }
        })
        return checkNotNull(output).getOrThrow()
    }
}
