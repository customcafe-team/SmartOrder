package com.cafeorder.app

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.model.*
import com.cafeorder.app.repository.CreatedOrderResult
import com.cafeorder.app.repository.LocalCafeRepository
import com.cafeorder.app.repository.OrderRepository
import com.cafeorder.app.repository.CouponMasterInfo
import com.cafeorder.app.repository.UserCouponRow
import kotlinx.serialization.json.*
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.*
import kotlin.time.Instant

class SelectedPersonalOrderTest {
    private val owner = "account-a"
    private val store = Branch("store-a", "A", "address")
    private val source = MenuItem("menu-b", "coffee", "아메리카노", 4500,
        storeId = "store-b", catalogId = "americano")
    private val target = source.copy(id = "menu-a", storeId = store.id, price = 5000, stockQuantity = 3)
    private val soldOut = MenuItem("sold", "coffee", "품절 메뉴", 3500, storeId = store.id,
        stockQuantity = 0, saleStatus = MenuSaleStatus.SOLD_OUT)
    private val options = defaultMenuOptions(source)
    private val row = ServerCartItem("ci-one", owner, source.id, options.toCartJson(), 1, 4500, "2026-12-28T00:00:00Z")
    private val other = ServerCartItem("ci-two", owner, soldOut.id, defaultMenuOptions(soldOut).toCartJson(), 1, 3500, "2026-12-28T00:01:00Z")
    private val draft = CheckoutDraft(OrderServiceType.TAKEOUT, " 요청 ")

    @Test fun retryUsesOnlyOriginalRowsAndRejectsChangedOrMissingRows() {
        val retry = PersonalPaymentRetryCheckout(store.id, listOf(row), draft, "coupon-one")
        val current = listOf(row, other)
        val projected = resolvePersonalServerCart(current, listOf(source, target, soldOut), store.id)
        val restored = assertNotNull(retry.selection(projected, current, store.id))
        assertEquals(listOf(row.id), restored.lines.map { it.serverId })
        assertEquals(5000, restored.amount)
        assertEquals("coupon-one", retry.userCouponId)
        assertNull(retry.selection(projected, listOf(row.copy(quantity = 2), other), store.id))
        assertNull(retry.selection(projected, listOf(other), store.id))
        assertNull(retry.selection(projected, current, "wrong-store"))
        assertNull(retry.selection(projected.filter { it.serverId != row.id }, current, store.id))
    }

    @Test fun parametersUseOnlySelectedRawServerFields() {
        val payload = selectedPersonalOrderParameters(owner, store.id, "PICKUP", " 요청 ", "test-one", listOf(row))
        assertEquals(setOf("p_user_id", "p_store_id", "p_pickup_mode", "p_request_note", "p_idempotency_key",
            "p_cart_item_ids", "p_expected_cart_items", "p_user_coupon_id"), payload.keys)
        assertEquals(JsonNull, payload["p_user_coupon_id"])
        val withCoupon = selectedPersonalOrderParameters(owner, store.id, "PICKUP", null, "test-coupon", listOf(row), "uc-one")
        assertEquals(JsonPrimitive("uc-one"), withCoupon["p_user_coupon_id"])
        assertEquals(payload["p_expected_cart_items"], withCoupon["p_expected_cart_items"])
        assertEquals(JsonArray(listOf(JsonPrimitive(row.id))), payload["p_cart_item_ids"])
        val expected = payload.getValue("p_expected_cart_items").jsonArray.single().jsonObject
        assertEquals(setOf("id", "menu_id", "quantity", "selected_options", "unit_price"), expected.keys)
        assertEquals(JsonPrimitive(source.id), expected["menu_id"])
        assertEquals(JsonPrimitive(4500), expected["unit_price"])
        assertEquals(row.selectedOptions, expected["selected_options"])
        assertEquals(JsonPrimitive("요청"), payload["p_request_note"])
        assertFailsWith<IllegalArgumentException> {
            selectedPersonalOrderParameters(owner, store.id, "PICKUP", null, "test-one", listOf(row, row))
        }
        assertFailsWith<IllegalArgumentException> {
            selectedPersonalOrderParameters(owner, store.id, "PICKUP", null, "test-one", listOf(other.copy(userId = "another")))
        }
    }

    @Test fun selectionAndCheckoutIgnoreUncheckedInvalidRowsAndNewRows() = immediate {
        val remote = FakeOrders(listOf(row, other))
        val state = app(remote)
        assertEquals(2, state.selectedCartItems.size)
        assertFalse(state.canOrderCart)
        state.setAllCartSelected(false)
        assertEquals(0, state.selectedCartTotal)
        assertFalse(state.beginTestCheckout())
        state.setCartItemSelected("server:${row.id}", true)
        assertEquals(5000, state.selectedCartTotal)
        assertTrue(state.beginTestCheckout())
        assertEquals(listOf(row.id), state.checkoutItems.map { it.serverId })
        assertEquals(target.id, state.checkoutItems.single().menu.id)
        // A cart addition from another device must not join a checkout in progress.
        val added = row.copy(id = "ci-new", quantity = 2)
        remote.rows = remote.rows + added
        state.submitTestOrder(draft)
        assertEquals(listOf(row), remote.selectedRequests.single())
        assertEquals(0, remote.legacyCalls)
        assertEquals(setOf(other.id, added.id), state.cart.mapNotNull { it.serverId }.toSet())
        assertEquals(5000, state.testOrderReceipt?.amount)
        assertFalse(state.hasUnresolvedTestOrder)
    }

    @Test fun checkoutRejectsChangedSelectedRowBeforeDispatch() = immediate {
        val remote = FakeOrders(listOf(row, other))
        val state = app(remote)
        state.setCartItemSelected("server:${other.id}", false)
        assertTrue(state.beginTestCheckout())
        remote.rows = listOf(row.copy(quantity = 2), other)
        state.submitTestOrder(draft)
        assertTrue(remote.selectedRequests.isEmpty())
        assertFalse(state.canOrderCheckout)
        assertNotNull(state.testOrderError)
        assertFalse(state.hasUnresolvedTestOrder)
    }

    @Test fun ambiguousSelectedOrderResumesSameKeyAfterAppRestart() = immediate {
        val storage = MemoryStore()
        val remote = FakeOrders(listOf(row, other)).apply { loseResponse = true }
        val first = app(remote, storage)
        first.setCartItemSelected("server:${other.id}", false)
        assertTrue(first.beginTestCheckout())
        first.submitTestOrder(draft)
        val pending = assertNotNull(first.pendingTestOrder)
        assertTrue(pending.selectedOnly)
        assertEquals(listOf(row), pending.cartRows)
        assertEquals(listOf(other), remote.rows)
        val restarted = app(remote, storage)
        assertEquals(pending, restarted.pendingTestOrder)
        restarted.submitTestOrder(CheckoutDraft())
        assertEquals(listOf(pending.idempotencyKey), remote.keys)
        assertEquals(1, remote.selectedRequests.size)
        assertTrue(restarted.testOrderReceipt?.duplicate == true)
        assertFalse(restarted.hasUnresolvedTestOrder)
        assertEquals(listOf(other.id), restarted.cart.mapNotNull { it.serverId })
    }

    @Test fun legacyPendingAttemptStillUsesAllCartRpc() = immediate {
        val storage = MemoryStore()
        val legacy = PendingTestOrder("test-legacy", store.id, "PICKUP", "", 5000, listOf(row))
        val encoded = Json.encodeToString(PendingTestOrder.serializer(), legacy)
        assertFalse("selectedOnly" in encoded)
        LocalCafeRepository.forAccount(storage, owner).savePendingTestOrder(legacy)
        val remote = FakeOrders(listOf(row))
        val state = app(remote, storage)
        assertFalse(assertNotNull(state.pendingTestOrder).selectedOnly)
        state.submitTestOrder(CheckoutDraft())
        assertEquals(1, remote.legacyCalls)
        assertTrue(remote.selectedRequests.isEmpty())
        assertEquals("test-legacy", remote.keys.single())
        assertFalse(state.hasUnresolvedTestOrder)
    }

    @Test fun unavailableAndSelectedDeletionDoNotDeleteOtherRows() = immediate {
        val third = row.copy(id = "ci-three")
        val remote = FakeOrders(listOf(row, other, third))
        val state = app(remote)
        assertEquals(listOf(other.id), state.unavailableCartItems.map { it.serverId })
        assertTrue(state.deleteCartItemsSynced(state.unavailableCartItems, unavailableOnly = true))
        assertEquals(listOf(row, third), remote.rows)
        state.setAllCartSelected(false)
        state.setCartItemSelected("server:${third.id}", true)
        assertTrue(state.deleteCartItemsSynced(state.selectedCartItems, unavailableOnly = false))
        assertEquals(listOf(row), remote.rows)
        assertEquals(listOf(other.id, third.id), remote.deleted)
    }

    @Test fun aggregateStockCountsOnlySelectedOptionRows() {
        val a = ConfiguredCartItem(target, options, 2, serverId = "a")
        val b = a.copy(serverId = "b", options = options.copy(extraShot = true))
        assertNull(selectedQuantityProblem(a, target, listOf(a)))
        assertNotNull(selectedQuantityProblem(a, target, listOf(a, b)))
        assertEquals(10000, personalCartAmount(listOf(a)))
        assertNull(personalCartAmount(listOf(a.copy(menu = target.copy(price = Int.MAX_VALUE), quantity = 2))))
    }

    @Test fun legacyRetryRequiresWholeCartWhileSelectedRetryIgnoresUnrelatedRows() {
        val legacy = PendingTestOrder("test-key", store.id, "PICKUP", "", 5000, listOf(row))
        assertFalse(legacy.matches(listOf(row, other), 5000, store.id))
        val selected = legacy.copy(selectedOnly = true)
        assertTrue(selected.matches(listOf(row, other.copy(quantity = 2)), 5000, store.id))
        assertFalse(selected.matches(listOf(row.copy(unitPrice = 0), other), 5000, store.id))
        assertFalse(selected.matches(listOf(other), 5000, store.id))
    }

    private fun coupon(discount: Int = 1000, minimum: Int = 4000) =
        UserCouponRow("uc-one", "coupon-one", "2026-12-28", coupons = CouponMasterInfo(
            "coupon-one", "Morning", discount, minimum, 8, 12, true,
        ))

    @Test fun couponThresholdAndPaymentUseOnlySelectedSubtotal() = immediate {
        val unchecked = row.copy(id = "ci-valid-unchecked")
        val remote = FakeOrders(listOf(row, unchecked))
        val state = app(remote)
        assertEquals(10000, state.selectedCartTotal)
        state.setCartItemSelected("server:${unchecked.id}", false)
        assertTrue(state.beginTestCheckout())
        assertEquals(5000, state.checkoutTotal)
        assertFalse(state.canApplyCheckoutCoupon(coupon(minimum = 7000)))
        state.toggleCheckoutCoupon(coupon(minimum = 7000))
        assertNull(state.selectedCoupon)
        assertFalse(state.canApplyCheckoutCoupon(coupon().copy(usedAt = "used")))
        assertFalse(state.canApplyCheckoutCoupon(coupon().copy(usedOrderId = "used-order")))
        assertFalse(state.canApplyCheckoutCoupon(coupon().copy(coupons = null)))
        state.toggleCheckoutCoupon(coupon())
        assertEquals(1000, state.selectedCouponDiscount)
        assertEquals(4000, state.payableCheckoutTotal)
        state.submitTestOrder(draft)
        assertEquals(listOf(row), remote.selectedRequests.single())
        assertEquals("uc-one", remote.couponIds.single())
        assertEquals(listOf(unchecked), remote.rows)
        assertEquals(4000, state.testOrderReceipt?.amount)
        assertTrue(state.testOrderReceipt?.amountMatches == true)
        assertNull(state.selectedCoupon)
    }

    @Test fun couponRetryRetainsOriginalCouponAndNetAmountAfterRestart() = immediate {
        val storage = MemoryStore()
        val remote = FakeOrders(listOf(row, other)).apply { failBeforeCommitOnce = true }
        val first = app(remote, storage)
        first.setCartItemSelected("server:${other.id}", false)
        assertTrue(first.beginTestCheckout())
        first.toggleCheckoutCoupon(coupon())
        first.submitTestOrder(draft)
        val pending = assertNotNull(first.pendingTestOrder)
        assertEquals("uc-one", pending.userCouponId)
        assertEquals(4000, pending.expectedAmount)
        assertEquals(1000, pending.expectedDiscountAmount)
        assertTrue(pending.matches(remote.rows, 5000, store.id))
        assertFalse(pending.matches(remote.rows, 4000, store.id))
        val restarted = app(remote, storage)
        assertEquals(pending, restarted.pendingTestOrder)
        assertNull(restarted.selectedCoupon)
        restarted.submitTestOrder(CheckoutDraft())
        assertEquals(listOf(pending.idempotencyKey, pending.idempotencyKey), remote.keys)
        assertEquals(listOf("uc-one", "uc-one"), remote.couponIds)
        assertEquals(listOf(other), remote.rows)
        assertTrue(restarted.testOrderReceipt?.amountMatches == true)
        assertFalse(restarted.hasUnresolvedTestOrder)
    }

    @Test fun zeroPayableOrderCanRecoverAfterResponseLoss() = immediate {
        val storage = MemoryStore()
        val remote = FakeOrders(listOf(row, other)).apply { couponValue = 6000; loseResponse = true }
        val first = app(remote, storage)
        first.setCartItemSelected("server:${other.id}", false)
        assertTrue(first.beginTestCheckout())
        first.toggleCheckoutCoupon(coupon(discount = 6000))
        assertEquals(5000, first.selectedCouponDiscount)
        assertEquals(0, first.payableCheckoutTotal)
        first.submitTestOrder(draft)
        val pending = assertNotNull(first.pendingTestOrder)
        assertEquals(0, pending.expectedAmount)
        val restarted = app(remote, storage)
        restarted.submitTestOrder(CheckoutDraft())
        assertEquals(listOf(pending.idempotencyKey), remote.keys)
        assertEquals(0, restarted.testOrderReceipt?.amount)
        assertTrue(restarted.testOrderReceipt?.amountMatches == true)
        assertTrue(restarted.testOrderReceipt?.duplicate == true)
        assertEquals(listOf(other), remote.rows)
    }

    @Test fun changedCouponClearsSelectionAndNewCheckoutStartsWithoutCoupon() = immediate {
        val state = app(FakeOrders(listOf(row, other)))
        state.setCartItemSelected("server:${other.id}", false)
        assertTrue(state.beginTestCheckout())
        state.toggleCheckoutCoupon(coupon())
        state.reconcileCheckoutCoupons(listOf(coupon(discount = 2000)))
        assertNull(state.selectedCoupon)
        assertEquals(5000, state.payableCheckoutTotal)
        state.toggleCheckoutCoupon(coupon())
        assertTrue(state.beginTestCheckout())
        assertNull(state.selectedCoupon)
    }

    @Test fun expiryOnCheckoutAutoRemovesCouponAndRestoresSelectedTotal() = immediate {
        var now = Instant.parse("2026-12-28T01:59:59Z") // 10:59:59 KST
        val state = app(FakeOrders(listOf(row, other)), couponNow = { now })
        state.setCartItemSelected("server:${other.id}", false)
        assertTrue(state.beginTestCheckout())
        state.toggleCheckoutCoupon(coupon())
        assertEquals(4000, state.payableCheckoutTotal)
        now = Instant.parse("2026-12-28T02:00:00Z")
        assertTrue(state.expireCheckoutCoupon())
        assertNull(state.selectedCoupon)
        assertEquals(5000, state.payableCheckoutTotal)
        assertEquals(COUPON_TIME_UNAVAILABLE, state.feedback?.message)
        assertFalse(state.canApplyCheckoutCoupon(coupon()))
        assertTrue(state.acknowledgeCheckoutCouponPrice())
    }

    @Test fun expiryAtPaymentRequiresReviewBeforeSubmittingFullPrice() = immediate {
        var now = Instant.parse("2026-12-28T01:59:59Z")
        val remote = FakeOrders(listOf(row, other))
        val state = app(remote, couponNow = { now })
        state.setCartItemSelected("server:${other.id}", false)
        assertTrue(state.beginTestCheckout())
        state.toggleCheckoutCoupon(coupon())
        assertTrue(state.acknowledgeCheckoutCouponPrice())
        now = Instant.parse("2026-12-28T02:00:00Z")
        state.submitTestOrder(draft)
        assertNull(state.selectedCoupon)
        assertTrue(state.couponPriceReviewRequired)
        assertEquals(COUPON_TIME_UNAVAILABLE, state.testOrderError)
        assertTrue(remote.selectedRequests.isEmpty())
        state.submitTestOrder(draft)
        assertTrue(remote.selectedRequests.isEmpty())
        assertTrue(state.acknowledgeCheckoutCouponPrice())
        state.submitTestOrder(draft)
        assertNull(remote.couponIds.single())
        assertEquals(5000, state.testOrderReceipt?.amount)
        assertEquals(listOf(other), remote.rows)
    }

    @Test fun pendingCouponRetryKeepsOriginalCouponEvenAfterExpiry() = immediate {
        val storage = MemoryStore()
        var now = Instant.parse("2026-12-28T01:59:59Z")
        val remote = FakeOrders(listOf(row, other)).apply { loseResponse = true }
        val state = app(remote, storage, couponNow = { now })
        state.setCartItemSelected("server:${other.id}", false)
        assertTrue(state.beginTestCheckout())
        state.toggleCheckoutCoupon(coupon())
        state.submitTestOrder(draft)
        val pending = assertNotNull(state.pendingTestOrder)
        now = Instant.parse("2026-12-28T02:00:00Z")
        val restarted = app(remote, storage, couponNow = { now })
        assertFalse(restarted.expireCheckoutCoupon(requireReview = true))
        assertEquals(pending, restarted.pendingTestOrder)
        restarted.submitTestOrder(CheckoutDraft())
        assertEquals(listOf("uc-one"), remote.couponIds)
        assertEquals(4000, restarted.testOrderReceipt?.amount)
        assertTrue(restarted.testOrderReceipt?.duplicate == true)
    }

    private suspend fun app(
        remote: FakeOrders,
        storage: MemoryStore = MemoryStore(),
        couponNow: () -> Instant = { Instant.parse("2026-12-28T00:00:00Z") },
    ): AppState {
        val state = AppState(repository = LocalCafeRepository.forAccount(storage, owner),
            fetchRemoteMenus = { listOf(source, target, soldOut) },
            fetchRemoteBranches = { listOf(store) }, remoteOrders = remote, testOrdersEnabled = true, couponNow = couponNow)
        state.loadBranches()
        state.loadMenus()
        state.refreshCart()
        return state
    }

    private class MemoryStore : CafeLocalStore {
        private val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }

    private class FakeOrders(initial: List<ServerCartItem>) : OrderRepository {
        var rows = initial
        var loseResponse = false
        var failBeforeCommitOnce = false
        var couponValue = 1000
        val couponIds = mutableListOf<String?>()
        var legacyCalls = 0
        val selectedRequests = mutableListOf<List<ServerCartItem>>()
        val keys = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        private var saved: CreatedOrderResult? = null
        override suspend fun loadCart() = rows
        override suspend fun insertCartItem(menuId: String, options: MenuOptions, quantity: Int, unitPrice: Int): ServerCartItem = error("Unexpected insert")
        override suspend fun updateCartItem(previous: ServerCartItem, quantity: Int, unitPrice: Int, options: MenuOptions?): ServerCartItem = error("Unexpected update")
        override suspend fun removeCartItem(previous: ServerCartItem) {
            check(previous in rows)
            deleted += previous.id
            rows = rows.filterNot { it.id == previous.id }
        }
        override suspend fun createPersonalOrder(storeId: String, pickupMode: String, requestNote: String?, idempotencyKey: String): CreatedOrderResult {
            legacyCalls++
            keys += idempotencyKey
            rows = emptyList()
            return CreatedOrderResult("legacy", 5000, "RECEIVED")
        }
        override suspend fun createSelectedPersonalOrder(storeId: String, pickupMode: String, requestNote: String?,
            idempotencyKey: String, expectedRows: List<ServerCartItem>, userCouponId: String?): CreatedOrderResult {
            check(expectedRows.all { it in rows })
            selectedRequests += expectedRows
            keys += idempotencyKey
            couponIds += userCouponId
            if (failBeforeCommitOnce) {
                failBeforeCommitOnce = false
                error("Connection lost before commit")
            }
            rows = rows.filterNot { it.id in expectedRows.map { row -> row.id }.toSet() }
            val discount = if (userCouponId != null) couponValue.coerceAtMost(5000) else 0
            val result = CreatedOrderResult("selected", 5000 - discount, "RECEIVED", discountAmount = discount)
            saved = result
            if (loseResponse) error("Lost response")
            return result
        }
        override suspend fun findPersonalOrder(storeId: String, idempotencyKey: String): CreatedOrderResult? =
            saved?.takeIf { keys.lastOrNull() == idempotencyKey }?.copy(duplicate = true)
    }

    // These fake repositories are synchronous suspend functions; no real network or scheduler.
    private fun <T> immediate(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(value: Result<T>) { result = value }
        })
        return checkNotNull(result) { "A fake unexpectedly suspended" }.getOrThrow()
    }
}
