package com.cafeorder.app

import com.cafeorder.app.model.isVisiblePersonalHistoryOrder
import com.cafeorder.app.model.personalOrderHistoryPaymentStatuses
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PersonalOrderHistoryPolicyTest {
    @Test fun pendingFailedAndReleasedReservationsAreNotOrderHistory() {
        listOf("PENDING", "FAILED", "CANCELLED", "UNKNOWN", "").forEach { payment ->
            assertFalse(isVisiblePersonalHistoryOrder("PERSONAL", payment), payment)
        }
    }

    @Test fun confirmedOrdersAndActualOrderCancellationsRemainVisible() {
        // Server confirmation writes PAID, admin cancellation preserves it, refund writes REFUNDED.
        assertTrue(isVisiblePersonalHistoryOrder("PERSONAL", "PAID"))
        assertTrue(isVisiblePersonalHistoryOrder("PERSONAL", "REFUNDED"))
        assertEquals(listOf("PAID", "REFUNDED"), personalOrderHistoryPaymentStatuses)
    }

    @Test fun personalHistoryPolicyDoesNotIncludeGroupOrders() {
        assertFalse(isVisiblePersonalHistoryOrder("GROUP", "PAID"))
        assertFalse(isVisiblePersonalHistoryOrder("GROUP", "REFUNDED"))
    }
}
