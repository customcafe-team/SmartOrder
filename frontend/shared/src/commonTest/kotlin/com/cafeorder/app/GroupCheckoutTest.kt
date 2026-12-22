package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.*

class GroupCheckoutTest {
    private val line = GroupCheckoutLine("menu-a", "아메리카노",
        buildJsonObject { put("size", "LARGE"); put("extraShot", true) }, 2, 5000)
    private val self = GroupCheckoutMember("leader", "팀장", "MENU_CONFIRMED", listOf(line))
    private val other = GroupCheckoutMember("member", "팀원", "MENU_CONFIRMED",
        listOf(line.copy(quantity = 1)))
    private val review = GroupCheckoutSnapshot("grp", "gos", "leader", "store", "rev-a",
        true, false, false, 15000, listOf(self, other))

    @Test fun validatesServerTotalAndOwnership() {
        assertEquals(review, review.checked("grp", "gos", "leader"))
        assertFails { review.checked("grp", "gos", "member") }
        assertFails { review.copy(totalAmount = 14000).checked("grp", "gos", "leader") }
        assertFails { review.copy(revision = "").checked("grp", "gos", "leader") }
    }

    @Test fun allDeclinedOnlyAllowsPersonalConversion() {
        val declined = review.copy(canConfirm = false, allOthersDeclined = true, canConvert = true,
            totalAmount = 10000, participants = listOf(self, other.copy(status = "DECLINED", items = emptyList())))
        assertEquals(declined, declined.checked("grp", "gos", "leader"))
        assertFails { declined.copy(canConfirm = true).checked("grp", "gos", "leader") }
        assertFails { declined.copy(participants = listOf(self, other)).checked("grp", "gos", "leader") }
        assertFails { review.copy(canConvert = true).checked("grp", "gos", "leader") }
    }

    @Test fun rejectsDuplicateRowsAndDeclinedItems() {
        assertFails { review.copy(participants = listOf(self, other.copy(status = "DECLINED")))
            .checked("grp", "gos", "leader") }
        assertFails { review.copy(totalAmount = 25000, participants = listOf(self.copy(items = listOf(line, line)), other))
            .checked("grp", "gos", "leader") }
    }

    @Test fun validatesReceiptAgainstReviewedPriceAndStore() {
        val result = GroupConfirmedOrder("ord-a", "store", 15000, "RECEIVED")
        assertTrue(result.matchesReview(review))
        assertFalse(result.copy(totalAmount = 14000).matchesReview(review))
        assertFalse(result.copy(status = "PAID").matchesReview(review))
        assertFalse(result.copy(storeId = "other").matchesReview(review))
    }

    @Test fun verifiesConversionEndedExpectedSession() {
        val result = GroupConvertedCart("gos", 1, "CANCELLED")
        assertTrue(result.matchesReview(review))
        assertFalse(result.copy(sessionId = "other").matchesReview(review))
        assertFalse(result.copy(movedItems = 0).matchesReview(review))
    }
}
