package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class GroupOrderHistoryTest {
    private val sample = """
        {
          "user_id":"member-a",
          "items":[{
            "order_id":"ord-group",
            "created_at":"2026-12-21T01:30:00Z",
            "store_name":"siso 한림캠퍼스점",
            "group_name":"스터디",
            "pickup_mode":"PICKUP",
            "payment_mode":"LEADER_PAY",
            "payment_status":"PAID",
            "status":"READY",
            "total_amount":9500,
            "my_items_amount":4500,
            "is_order_payer":false,
            "my_items":[{
              "id":"line-a","user_id":"member-a","menu_name":"아메리카노",
              "selected_options":{"temperature":"ICE","size":"REGULAR"},
              "quantity":1,"line_amount":4500
            }]
          }]
        }
    """.trimIndent()
    private val page = Json.decodeFromString<GroupOrderHistoryPage>(sample)
    private val row = page.items.single()

    @Test fun decodesOwnGroupOrderAndSeparatesMenuAmountFromTotal() {
        val order = page.checked("member-a", 100).single().toHistoryOrder()
        assertEquals("GROUP", order.orderType)
        assertEquals("스터디", order.groupName)
        assertEquals("아메리카노", order.menuSummary)
        assertEquals("2026.12.21", order.dateLabel)
        assertEquals("10:30", order.clockLabel)
        assertEquals(4500, order.myItemsAmount)
        assertEquals(9500, order.totalAmount)
        assertEquals("준비 완료", order.statusLabel)
        assertNull(order.requestNote)
    }

    @Test fun rejectsWrongAccountOrOtherParticipantLine() {
        assertFailsWith<IllegalArgumentException> { page.checked("member-b", 100) }
        val foreign = row.copy(myItems = listOf(row.myItems.single().copy(userId = "member-b")))
        assertFailsWith<IllegalArgumentException> { page.copy(items = listOf(foreign)).checked("member-a", 100) }
    }

    @Test fun validatesHistoricalTotalsAndRejectsDuplicateOrderOrLine() {
        assertFailsWith<IllegalArgumentException> {
            page.copy(items = listOf(row.copy(myItemsAmount = 9500))).checked("member-a", 100)
        }
        assertFailsWith<IllegalArgumentException> { page.copy(items = listOf(row, row)).checked("member-a", 100) }
        assertFailsWith<IllegalArgumentException> {
            page.copy(items = listOf(row.copy(myItems = row.myItems + row.myItems, myItemsAmount = 9000)))
                .checked("member-a", 100)
        }
    }

    @Test fun acceptsActualPayerWithNoOwnSelectionButNotAnUnrelatedMember() {
        val noItems = row.copy(myItems = emptyList(), myItemsAmount = 0)
        assertFailsWith<IllegalArgumentException> { page.copy(items = listOf(noItems)).checked("member-a", 100) }
        val payer = page.copy(items = listOf(noItems.copy(isOrderPayer = true))).checked("member-a", 100)
            .single().toHistoryOrder()
        assertEquals("내가 선택한 메뉴 없음", payer.menuSummary)
        assertEquals(0, payer.myItemsAmount)
        assertEquals(9500, payer.totalAmount)
    }

    @Test fun combinesBothTypesByInstantNotRawTimeZoneText() {
        val group = row.toHistoryOrder()
        val earlier = group.copy(id = "old", orderType = "PERSONAL", createdAt = "2026-12-21T10:29:59+09:00")
        val later = group.copy(id = "new", orderType = "PERSONAL", createdAt = "2026-12-20T20:30:01-05:00")
        assertEquals(listOf(later, group, earlier), newestHistoryOrders(listOf(earlier, group, later)))
    }

    @Test fun incompleteGroupHistoryDoesNotDiscardPersonalRows() {
        val personal = row.toHistoryOrder().copy(orderType = "PERSONAL")
        val history = OrderHistory.Ready("member-a", listOf(personal), GroupHistoryStatus.NOT_CONNECTED)
        assertEquals(listOf(personal), history.filtered("member-a", OrderHistoryFilter.ALL))
        assertEquals(listOf(personal), history.filtered("member-a", OrderHistoryFilter.PERSONAL))
        assertEquals(emptyList(), history.filtered("member-a", OrderHistoryFilter.GROUP))
        assertNull(history.find("member-b", personal.id))
    }
}
