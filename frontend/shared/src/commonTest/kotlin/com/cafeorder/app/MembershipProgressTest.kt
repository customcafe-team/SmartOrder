package com.cafeorder.app

import com.cafeorder.app.model.MembershipProgress
import com.cafeorder.app.model.MembershipTier
import com.cafeorder.app.model.checked
import com.cafeorder.app.model.membershipGuideTiers
import com.cafeorder.app.model.membershipWon
import kotlinx.serialization.json.Json
import kotlin.test.*

class MembershipProgressTest {
    @Test fun agreedCriteriaRemainUnchanged() {
        assertEquals(listOf("BASIC", "SILVER", "GOLD", "DIAMOND"), membershipGuideTiers.map { it.grade })
        assertEquals(listOf(0L, 100_000L, 500_000L, 1_000_000L), membershipGuideTiers.map { it.minimumAmount })
    }

    @Test fun nextGradeUsesActualGradeAndEligibleAmount() {
        val basic = MembershipProgress("a", "BASIC", 21_500L, membershipGuideTiers).checked("a")
        assertEquals("SILVER", basic.nextTier?.grade)
        assertEquals(78_500L, basic.amountToNext)
        val silver = basic.copy(currentGrade = "SILVER", eligibleAmount = 275_000L).checked("a")
        assertEquals("GOLD", silver.nextTier?.grade)
        assertEquals(225_000L, silver.amountToNext)
        assertEquals(0L, basic.copy(eligibleAmount = 100_000L).amountToNext)
        assertNull(basic.copy(currentGrade = "DIAMOND", eligibleAmount = 1_000_000L).amountToNext)
        assertEquals("1,000,000원", 1_000_000L.membershipWon())
    }

    @Test fun onlyValidatedOwnAccountProgressIsDisplayed() {
        val snapshot = MembershipProgress("a", "BASIC", 0L, membershipGuideTiers)
        assertFailsWith<IllegalArgumentException> { snapshot.checked("b") }
        assertFailsWith<IllegalArgumentException> { snapshot.copy(eligibleAmount = -1L).checked("a") }
        assertFailsWith<IllegalArgumentException> { snapshot.copy(tiers = membershipGuideTiers.reversed()).checked("a") }
        assertFailsWith<IllegalArgumentException> {
            snapshot.copy(tiers = listOf(MembershipTier("BASIC", 0L), MembershipTier("BASIC", 1L))).checked("a")
        }
        assertFailsWith<IllegalArgumentException> { snapshot.copy(currentGrade = "UNKNOWN").checked("a") }
    }

    @Test fun decodesReadOnlyProgressContract() {
        val json = """{"user_id":"a","current_grade":"SILVER","eligible_amount":120000,"tiers":[{"grade":"BASIC","minimum_amount":0},{"grade":"SILVER","minimum_amount":100000},{"grade":"GOLD","minimum_amount":500000},{"grade":"DIAMOND","minimum_amount":1000000}]}"""
        val snapshot = Json.decodeFromString<MembershipProgress>(json).checked("a")
        assertEquals("SILVER", snapshot.currentGrade)
        assertEquals(380_000L, snapshot.amountToNext)
    }
}
