package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OrderHistoryTest {
    private val personal = HistoryOrder("o1", "PERSONAL", "2026.12.17 10:00", "매장", "PICKUP", null,
        "PAID", "READY", 4500, null, listOf(HistoryOrderLine("i1", "커피", "ICE", 1, 4500)))
    private val group = personal.copy(id = "o2", orderType = "GROUP", paymentMode = "DUTCH_PAY", totalAmount = 9000)
    private val history = OrderHistory.Ready("user-a", listOf(personal, group))

    @Test fun filtersByOrderType() {
        assertEquals(listOf(personal, group), history.filtered("user-a", OrderHistoryFilter.ALL))
        assertEquals(listOf(personal), history.filtered("user-a", OrderHistoryFilter.PERSONAL))
        assertEquals(listOf(group), history.filtered("user-a", OrderHistoryFilter.GROUP))
    }

    @Test fun doesNotExposeAnotherAccountsOrders() {
        assertEquals(OrderHistory.NotConnected, history.forAccount("user-b"))
        assertEquals(emptyList(), history.filtered(null, OrderHistoryFilter.ALL))
        assertNull(history.find("user-b", "o1"))
        assertEquals(personal, history.find("user-a", "o1"))
        assertNull(history.find("user-a", "missing"))
    }

    @Test fun mapsConfirmedBackendValuesWithoutInventingUnknownStates() {
        assertEquals("준비 완료", personal.statusLabel)
        assertEquals("결제 완료", personal.paymentStatusLabel)
        assertEquals("포장", personal.pickupLabel)
        assertEquals("더치페이", group.paymentModeLabel)
        assertEquals("주문 상태 확인 필요", personal.copy(status = "UNKNOWN").statusLabel)
        assertEquals("결제 상태 확인 필요", personal.copy(paymentStatus = "UNKNOWN").paymentStatusLabel)
    }

    @Test fun noOrdersAreFabricatedBeforeConnection() {
        assertEquals(emptyList(), OrderHistory.NotConnected.filtered("user-a", OrderHistoryFilter.ALL))
        assertNull(OrderHistory.NotConnected.find("user-a", "o1"))
    }
}
