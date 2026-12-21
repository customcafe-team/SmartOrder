package com.cafeorder.app

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.model.*
import com.cafeorder.app.repository.LocalCafeRepository
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestOrderTest {
    @Test fun receiptDisplaysServerOrderStatus() {
        val receipt = TestOrderReceipt("order", 12000, 12000, "RECEIVED", false)
        assertTrue(receipt.isPreparing)
        assertEquals("준비 중", receipt.statusLabel)
        assertEquals("준비 완료", receipt.copy(status = "READY").statusLabel)
        assertFalse(receipt.copy(status = "CANCELLED").isPreparing)
        assertEquals("주문 취소", receipt.copy(status = "CANCELLED").statusLabel)
        assertEquals("환불 완료", receipt.copy(status = "REFUNDED").statusLabel)
    }

    private val row = ServerCartItem("row-1", "account-a", "menu-1",
        Json.parseToJsonElement("""{"temperature":"ICE","size":"LARGE","extraShot":true,"vanillaSyrup":true}"""),
        2, 6000, "2026-12-21T00:00:00Z")
    private val pending = PendingTestOrder("test-example", "store-a", "PICKUP", "", 12000, listOf(row))

    @Test fun mapsPickupToExactServerValues() {
        assertEquals("STORE", OrderServiceType.DINE_IN.rpcPickupMode)
        assertEquals("PICKUP", OrderServiceType.TAKEOUT.rpcPickupMode)
    }

    @Test fun retryRejectsChangedCartAndPrice() {
        assertTrue(pending.matches(listOf(row), 12000, "store-a"))
        assertFalse(pending.matches(listOf(row.copy(quantity = 1)), 6000, "store-a"))
        assertFalse(pending.matches(listOf(row), 12500, "store-a"))
        assertFalse(pending.matches(listOf(row), 12000, "store-b"))
        assertFalse(pending.matches(emptyList(), 0, null))
    }

    @Test fun attemptSurvivesRepositoryRecreationWithoutLeakingToOtherAccount() {
        val values = mutableMapOf<String, String>()
        val storage = object : CafeLocalStore {
            override fun read(key: String): String? = values[key]
            override fun write(key: String, value: String) { values[key] = value }
        }
        LocalCafeRepository.forAccount(storage, "account-a").savePendingTestOrder(pending)
        assertEquals(pending, LocalCafeRepository.forAccount(storage, "account-a").loadPendingTestOrder())
        assertNull(LocalCafeRepository.forAccount(storage, "account-b").loadPendingTestOrder())
        LocalCafeRepository.forAccount(storage, "account-a").savePendingTestOrder(null)
        assertNull(LocalCafeRepository.forAccount(storage, "account-a").loadPendingTestOrder())
    }

    @Test fun serverAmountMismatchIsNotHidden() {
        assertTrue(TestOrderReceipt("order", 12000, 12000, "CONFIRMED", false).amountMatches)
        assertFalse(TestOrderReceipt("order", 10000, 12000, "CONFIRMED", false).amountMatches)
    }

    @Test fun testRecordDoesNotClaimRealPayment() {
        val order = HistoryOrder("order", "PERSONAL", "", "매장", "PICKUP", null,
            "PAID", "CONFIRMED", 12000, null, emptyList(), isTestOrder = true)
        assertEquals("테스트 주문", order.typeLabel)
        assertEquals("테스트 결제 기록", order.paymentStatusLabel)
    }
}
