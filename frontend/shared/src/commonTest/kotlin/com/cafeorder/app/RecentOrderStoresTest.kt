package com.cafeorder.app

import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.RecentOrderStoreIds
import com.cafeorder.app.model.recentOrderBranches
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RecentOrderStoresTest {
    @Test fun decodesServerOrderAndLooksUpByStableId() {
        val response = Json.decodeFromString<RecentOrderStoreIds>(
            """{"user_id":"member-a","store_ids":["b","a","removed"]}"""
        )
        val a = Branch("a", "시소커피 같은 이름", "주소 A")
        val b = Branch("b", "시소커피 같은 이름", "주소 B")
        val notOrdered = Branch("c", "선택만 한 매장", "")
        assertEquals(listOf(b, a), recentOrderBranches(response.checked("member-a"), listOf(a, notOrdered, b)))
    }

    @Test fun rejectsOtherAccountDuplicateBlankOrOversizedResults() {
        val response = RecentOrderStoreIds("member-a", listOf("a"))
        assertFailsWith<IllegalArgumentException> { response.checked("member-b") }
        assertFailsWith<IllegalArgumentException> { response.copy(storeIds = listOf("a", "a")).checked("member-a") }
        assertFailsWith<IllegalArgumentException> { response.copy(storeIds = listOf(" ")).checked("member-a") }
        assertFailsWith<IllegalArgumentException> { response.copy(storeIds = (1..21).map(Int::toString)).checked("member-a") }
        assertEquals(emptyList(), response.copy(storeIds = emptyList()).checked("member-a"))
    }
}
