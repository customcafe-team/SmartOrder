package com.cafeorder.app

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.model.*
import com.cafeorder.app.repository.CreatedOrderResult
import com.cafeorder.app.repository.LocalCafeRepository
import com.cafeorder.app.repository.OrderRepository
import kotlinx.serialization.json.JsonNull
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.*

class PersonalReorderTest {
    private val owner = "owner"
    private val branch = Branch("current", "현재 매장", "주소")
    private val oldMenu = MenuItem("old-menu", "coffee", "클래식 아메리카노", 4500,
        storeId = "previous", catalogId = "common-coffee", stockQuantity = 0, saleStatus = MenuSaleStatus.SOLD_OUT)
    private val newMenu = oldMenu.copy(id = "current-menu", storeId = branch.id, price = 4700,
        stockQuantity = null, saleStatus = MenuSaleStatus.AVAILABLE)
    private val otherMenu = MenuItem("other-menu", "coffee", "라떼", 5000, storeId = branch.id, catalogId = "latte")
    private val options = defaultMenuOptions(oldMenu)
    private val original = HistoryOrderLine("i1", oldMenu.name, options.label, 2, 9000,
        oldMenu.id, options.toCartJson())
    private val originalOther = HistoryOrderLine("i2", otherMenu.name, defaultMenuOptions(otherMenu).label,
        1, 5000, otherMenu.id, defaultMenuOptions(otherMenu).toCartJson())
    private fun order(vararg lines: HistoryOrderLine) = HistoryOrder(
        "order-1", "PERSONAL", "", "이전 매장", "PICKUP", null, "PAID", "COMPLETED", 14000, null,
        lines.toList(), isTestOrder = true,
    )
    private fun menus() = listOf(oldMenu, newMenu, otherMenu)

    @Test fun commonMenuUsesExactCurrentStoreMappingAndCurrentPrice() {
        val plan = planPersonalReorder(order(original), menus(), branch, emptyList())
        assertEquals(branch.id, plan.storeId)
        val line = plan.availableLines.single()
        assertEquals(newMenu.id, line.targetMenuId)
        assertEquals(options, line.options)
        assertEquals(2, line.quantity)
        assertEquals(4700, line.unitPrice)
        assertEquals(9400, plan.totalAmount)
    }

    @Test fun missingMenuAndOptionsAreNotGuessedByName() {
        val missing = original.copy(id = "missing", menuId = "deleted")
        val withoutOptions = original.copy(id = "without-options", selectedOptions = JsonNull)
        val plan = planPersonalReorder(order(original, missing, withoutOptions), menus(), branch, emptyList())
        assertEquals(listOf("i1"), plan.availableLines.map { it.historyLineId })
        assertEquals(setOf("missing", "without-options"), plan.unavailableLines.map { it.historyLineId }.toSet())
    }

    @Test fun exclusiveMenuIsNeverSubstitutedAndClosedStoreCannotAdd() {
        val exclusive = oldMenu.copy(exclusiveStoreId = oldMenu.storeId, stockQuantity = null,
            saleStatus = MenuSaleStatus.AVAILABLE)
        val plan = planPersonalReorder(order(original), listOf(exclusive, newMenu), branch, emptyList())
        assertTrue(plan.availableLines.isEmpty())
        assertEquals("다른 지점 전용 메뉴예요.", plan.unavailableLines.single().unavailableReason)
        val closed = planPersonalReorder(order(original), menus(), branch.copy(isOpen = false), emptyList())
        assertTrue(closed.availableLines.isEmpty())
    }

    @Test fun stockCountsBothExistingCartAndEarlierPlannedRowsWithoutReducingQuantity() {
        val stockMenu = newMenu.copy(stockQuantity = 4)
        val existing = ConfiguredCartItem(stockMenu, options, 1)
        val later = original.copy(id = "later", quantity = 2)
        val plan = planPersonalReorder(order(original, later), listOf(oldMenu, stockMenu), branch, listOf(existing))
        assertEquals(2, plan.quantity)
        assertEquals(listOf("i1"), plan.availableLines.map { it.historyLineId })
        assertEquals(2, plan.unavailableLines.single().quantity)
        assertNotNull(plan.unavailableLines.single().unavailableReason)
        val capped = planPersonalReorder(order(original), menus(), branch,
            listOf(ConfiguredCartItem(newMenu, options, 98)))
        assertTrue(capped.availableLines.isEmpty())
    }

    @Test fun onlyPaidCompletedPersonalHistoryIsEligible() {
        val previous = order(original)
        assertTrue(previous.canReorderPersonal)
        assertFalse(previous.copy(orderType = "GROUP").canReorderPersonal)
        assertFalse(previous.copy(paymentStatus = "PENDING").canReorderPersonal)
        for (status in listOf("PENDING_PAYMENT", "CONFIRMED", "RECEIVED", "PREPARING", "READY",
            "CANCELLED", "EXPIRED", "REFUNDED", "UNKNOWN")) {
            assertFalse(previous.copy(status = status).canReorderPersonal, status)
        }
        assertFalse(previous.copy(paymentStatus = "REFUNDED").canReorderPersonal)
        assertFalse(previous.copy(items = emptyList()).canReorderPersonal)
        assertFalse(previous.copy(items = listOf(original.copy(menuId = null))).canReorderPersonal)
    }

    @Test fun reviewDoesNotWriteAndConfirmationMergesWithExistingCart() = immediate {
        val existing = ServerCartItem("existing", owner, oldMenu.id, options.toCartJson(), 1, 4500, "2026-12-28")
        val remote = FakeOrders(listOf(existing))
        val state = app(remote) { menus() }
        val history = order(original, originalOther)
        val plan = assertNotNull(state.preparePersonalReorder(history))
        assertEquals(0, remote.writes)
        assertEquals(14400, plan.totalAmount)
        val result = assertIs<PersonalReorderResult.Added>(state.confirmPersonalReorder(history, plan))
        assertEquals(3, result.quantity)
        assertEquals(2, remote.writes)
        assertEquals(3, remote.rows.first { it.id == existing.id }.quantity)
        assertEquals(oldMenu.id, remote.rows.first { it.id == existing.id }.menuId)
        assertEquals(4700, remote.rows.first { it.id == existing.id }.unitPrice)
        assertEquals(otherMenu.id, remote.rows.first { it.id != existing.id }.menuId)
        assertEquals(19100, state.cartTotal)
    }

    @Test fun changedPriceRequiresNewReviewBeforeAnyWrite() = immediate {
        val remote = FakeOrders(emptyList())
        var catalog = menus()
        val state = app(remote) { catalog }
        val history = order(original)
        val oldReview = assertNotNull(state.preparePersonalReorder(history))
        catalog = listOf(oldMenu, newMenu.copy(price = 4900), otherMenu)
        val changed = assertIs<PersonalReorderResult.Changed>(state.confirmPersonalReorder(history, oldReview))
        assertEquals(0, remote.writes)
        assertEquals(9800, changed.plan.totalAmount)
        assertIs<PersonalReorderResult.Added>(state.confirmPersonalReorder(history, changed.plan))
        assertEquals(1, remote.writes)
        assertEquals(4900, remote.rows.single().unitPrice)
    }

    @Test fun failedMultiRowAddNeverAutomaticallyRepeatsConfirmedRows() = immediate {
        val remote = FakeOrders(emptyList()).apply { failOnWrite = 2 }
        val state = app(remote) { menus() }
        val history = order(original, originalOther)
        val plan = assertNotNull(state.preparePersonalReorder(history))
        val result = assertIs<PersonalReorderResult.Failed>(state.confirmPersonalReorder(history, plan))
        assertTrue(result.mayHaveChangedCart)
        assertEquals(2, remote.attemptedWrites)
        assertEquals(1, remote.writes)
        assertEquals(1, state.cart.size)
        assertEquals(newMenu.id, state.cart.single().menu.id)
    }

    private suspend fun app(remote: FakeOrders, catalog: () -> List<MenuItem>): AppState {
        val storage = object : CafeLocalStore {
            private val values = mutableMapOf<String, String>()
            override fun read(key: String) = values[key]
            override fun write(key: String, value: String) { values[key] = value }
        }
        val state = AppState(repository = LocalCafeRepository.forAccount(storage, owner),
            fetchRemoteMenus = { catalog() }, fetchRemoteBranches = { listOf(branch) }, remoteOrders = remote)
        state.loadBranches()
        state.loadMenus()
        state.refreshCart()
        return state
    }

    private class FakeOrders(initial: List<ServerCartItem>) : OrderRepository {
        var rows = initial
        var writes = 0
        var attemptedWrites = 0
        var failOnWrite: Int? = null
        private fun writeGuard() {
            attemptedWrites++
            if (attemptedWrites == failOnWrite) error("Simulated network failure")
            writes++
        }
        override suspend fun loadCart() = rows
        override suspend fun insertCartItem(menuId: String, options: MenuOptions, quantity: Int, unitPrice: Int): ServerCartItem {
            writeGuard()
            return ServerCartItem("new-${writes}", "owner", menuId, options.toCartJson(), quantity, unitPrice, "2026-12-28")
                .also { rows = rows + it }
        }
        override suspend fun updateCartItem(previous: ServerCartItem, quantity: Int, unitPrice: Int, options: MenuOptions?): ServerCartItem {
            check(previous in rows)
            writeGuard()
            return previous.copy(quantity = quantity, unitPrice = unitPrice, selectedOptions = options?.toCartJson() ?: previous.selectedOptions).also { next ->
                rows = rows.map { if (it.id == previous.id) next else it }
            }
        }
        override suspend fun removeCartItem(previous: ServerCartItem): Unit = error("Reorder must not delete")
        override suspend fun createPersonalOrder(storeId: String, pickupMode: String, requestNote: String?, idempotencyKey: String): CreatedOrderResult =
            error("Reorder must not order or charge")
        override suspend fun createSelectedPersonalOrder(storeId: String, pickupMode: String, requestNote: String?,
            idempotencyKey: String, expectedRows: List<ServerCartItem>, userCouponId: String?): CreatedOrderResult = error("Reorder must not order or charge")
        override suspend fun findPersonalOrder(storeId: String, idempotencyKey: String): CreatedOrderResult? = null
    }

    // All fake suspend methods finish immediately; these tests need neither a server nor a scheduler.
    private fun <T> immediate(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(value: Result<T>) { result = value }
        })
        return checkNotNull(result) { "Fake unexpectedly suspended" }.getOrThrow()
    }
}
