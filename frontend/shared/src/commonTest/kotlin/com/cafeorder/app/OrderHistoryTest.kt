package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.time.Instant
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

    @Test fun reservationHistoryUsesConfirmedServerStatus() {
        val pending = personal.copy(status = "PENDING_PAYMENT", paymentStatus = "PENDING")
        val expired = pending.copy(status = "EXPIRED")
        val cancelled = pending.copy(status = "CANCELLED")
        assertEquals("결제 대기", pending.statusLabel)
        assertEquals("결제 대기", pending.paymentStatusLabel)
        assertEquals("결제 시간 만료", expired.statusLabel)
        assertEquals("결제 시간 만료", expired.paymentStatusLabel)
        assertEquals("주문 취소", cancelled.statusLabel)
        assertEquals("결제 취소", cancelled.paymentStatusLabel)
        listOf(pending, expired, cancelled).forEach { assertNull(it.progressStage) }
        assertEquals("결제 확인 필요", expired.copy(paymentStatus = "PAID").statusLabel)
        assertEquals("결제 완료", expired.copy(paymentStatus = "PAID").paymentStatusLabel)
        assertEquals("결제 확인 필요", pending.copy(paymentStatus = "PAID").statusLabel)
        assertEquals("결제 실패", expired.copy(paymentStatus = "FAILED").paymentStatusLabel)
        assertEquals("환불 완료", cancelled.copy(paymentStatus = "REFUNDED").paymentStatusLabel)
        assertEquals("결제 대기", group.copy(status = "CANCELLED", paymentStatus = "PENDING").paymentStatusLabel)
    }

    @Test fun historyUsesRecordedOptionsOnly() {
        assertEquals("ICE · Large · 샷 추가", historyOptionsLabel(Json.parseToJsonElement(
            """{"size":"LARGE","extraShot":true,"temperature":"ICE","vanillaSyrup":false}"""
        )))
        assertEquals("포크 불필요", historyOptionsLabel(Json.parseToJsonElement("""{"fork":false}""")))
        assertEquals("옵션 기록 없음", historyOptionsLabel(Json.parseToJsonElement("{}")))
        assertEquals("옵션 기록 없음", historyOptionsLabel(null))
        assertEquals("옵션 정보 확인 필요", historyOptionsLabel(Json.parseToJsonElement("""{"extraShot":"true"}""")))
        assertEquals("옵션 정보 확인 필요", historyOptionsLabel(Json.parseToJsonElement("""{"size":"UNKNOWN"}""")))
    }

    @Test fun timestampsUseKoreanLocalTime() {
        assertEquals("2026.12.18 01:30 (KST)", historyTimeLabel("2026-12-17T16:30:45.518075+00:00"))
        assertEquals("2026.12.17 10:00 (KST)", historyTimeLabel("2026-12-17T10:00:00+09:00"))
        assertEquals("invalid", historyTimeLabel("invalid"))
    }

    @Test fun doesNotInferPaymentMethodOrPaymentFromOrderStatus() {
        assertEquals("결제수단 미기록", personal.paymentModeLabel)
        assertEquals("결제 대기", personal.copy(status = "PAID", paymentStatus = "PENDING").paymentStatusLabel)
        assertEquals("주문 상태 확인 필요", personal.copy(status = "PAID").statusLabel)
    }

    @Test fun paidOrdersStartPreparingWithoutManualReception() {
        listOf("CONFIRMED", "RECEIVED", "PREPARING").forEach {
            assertEquals("준비 중", personal.copy(status = it, paymentStatus = "PAID").statusLabel)
        }
        assertEquals("주문 확정", personal.copy(status = "CONFIRMED", paymentStatus = "PENDING").statusLabel)
        assertEquals("결제 확인 필요", personal.copy(status = "RECEIVED", paymentStatus = "PENDING").statusLabel)
    }

    @Test fun statusTimelineUsesOnlyVerifiedPaidProgress() {
        listOf("CONFIRMED", "RECEIVED", "PREPARING").forEach { status ->
            assertEquals(OrderProgressStage.PREPARING, personal.copy(status = status).progressStage)
        }
        assertEquals(OrderProgressStage.READY, personal.copy(status = "READY").progressStage)
        assertEquals(OrderProgressStage.READY, personal.copy(status = "COMPLETED").progressStage)
        listOf("CANCELLED", "REFUNDED", "UNKNOWN").forEach { status ->
            assertNull(personal.copy(status = status).progressStage)
        }
        assertNull(personal.copy(status = "RECEIVED", paymentStatus = "PENDING").progressStage)
        assertNull(personal.copy(status = "READY", paymentStatus = "REFUNDED").progressStage)
    }

    @Test fun trackingBarOnlyIncludesPaidPreparingOrReadyPersonalOrders() {
        listOf("CONFIRMED", "RECEIVED", "PREPARING", "READY").forEach {
            assertEquals(true, isTrackedPersonalOrder("PERSONAL", "PAID", it))
            assertEquals(false, isTrackedPersonalOrder("GROUP", "PAID", it))
            assertEquals(false, isTrackedPersonalOrder("PERSONAL", "PENDING", it))
        }
        listOf("COMPLETED", "CANCELLED", "REFUNDED", "UNKNOWN").forEach {
            assertEquals(false, isTrackedPersonalOrder("PERSONAL", "PAID", it))
        }
    }

    @OptIn(kotlin.time.ExperimentalTime::class)
    @Test fun recentTrackingUsesCreationTimeAndExpiresAtOneHour() {
        val now = Instant.parse("2026-12-21T02:00:00Z")
        assertEquals(true, isWithinTrackingHour("2026-12-21T01:00:01Z", now))
        assertEquals(true, isWithinTrackingHour("2026-12-21 10:59:59+09:00", now))
        assertEquals(false, isWithinTrackingHour("2026-12-21T01:00:00Z", now))
        assertEquals(false, isWithinTrackingHour("2026-12-21T00:59:59Z", now))
        assertEquals(false, isWithinTrackingHour("2026-12-21T02:00:01Z", now))
        assertEquals(false, isWithinTrackingHour("invalid", now))
    }

    @OptIn(kotlin.time.ExperimentalTime::class)
    @Test fun readyTrackingUsesReadyTimeAndExpiresAtFiveMinutes() {
        val now = Instant.parse("2026-12-21T02:00:00Z")
        assertEquals(true, isWithinReadyWindow("2026-12-21 01:55:01+00", now))
        assertEquals(true, isWithinReadyWindow("2026-12-21T10:59:59+09:00", now))
        assertEquals(false, isWithinReadyWindow("2026-12-21T01:55:00Z", now))
        assertEquals(false, isWithinReadyWindow("2026-12-21T01:54:59Z", now))
        assertEquals(false, isWithinReadyWindow("2026-12-21T02:00:01Z", now))
        assertEquals(false, isWithinReadyWindow(null, now))
        assertEquals(false, isWithinReadyWindow("invalid", now))
    }

    @Test fun trackingSnapshotIsScopedToTheSignedInAccount() {
        val order = TrackedOrder("o1", "store1", true, OrderProgressStage.PREPARING)
        val ready = TrackedOrder("o2", "store2", false, OrderProgressStage.READY)
        val snapshot = TrackedOrders("user-a", listOf(ready, order))
        assertEquals(listOf(ready, order), snapshot.forAccount("user-a"))
        assertEquals(emptyList(), snapshot.forAccount("user-b"))
        assertEquals(emptyList(), snapshot.forAccount(null))
    }

    @Test fun noOrdersAreFabricatedBeforeConnection() {
        assertEquals(emptyList(), OrderHistory.NotConnected.filtered("user-a", OrderHistoryFilter.ALL))
        assertNull(OrderHistory.NotConnected.find("user-a", "o1"))
    }
}
