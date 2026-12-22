package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupStoreSuggestionsTest {
    private val location = GeoPoint(37.0, 127.0)
    private fun branch(id: String, offset: Double?, open: Boolean = true) =
        Branch(id, "스마트오더 $id", "춘천시 $id", offset?.let { GeoPoint(37.0 + it, 127.0) }, open)

    @Test
    fun putsActualRecentOrderStoresFirstAndLimitsDistinctNearbyLocations() {
        val stores = (1..9).reversed().map { branch("s$it", it * .001) } +
            listOf(branch("closed", .0001, false), branch("unknown", null))
        val suggestions = groupStoreSuggestions(stores, location, listOf("closed", "s9", "s9", "s8", "missing"))
        assertEquals(listOf("s9", "s8"), suggestions.recent.map { it.branch.id })
        assertEquals((1..5).map { "s$it" }, suggestions.nearby.map { it.branch.id })
        assertTrue(suggestions.nearby.all { it.distanceLabel != null })
        assertTrue(suggestions.all.none { it.branch.id == "closed" })
        assertNull(suggestions.all.last().distanceLabel)
    }

    @Test
    fun doesNotInventDistancesWithoutLocationAndSearchesAllOpenStores() {
        val stores = (1..7).map { branch("s$it", it * .001) }
        val suggestions = groupStoreSuggestions(stores, null, emptyList())
        assertEquals(5, suggestions.nearby.size)
        assertTrue(suggestions.nearby.all { it.distanceLabel == null })
        assertEquals(listOf("s7"), suggestions.all.matchingStoreQuery("춘천시 S7").map { it.branch.id })
        assertEquals(stores.size, suggestions.all.matchingStoreQuery(" ").size)
    }

    @Test
    fun recentSectionIsCompactAndLegacyRoomResponsesRemainReadable() {
        val stores = (1..5).map { branch("s$it", null) }
        val suggestions = groupStoreSuggestions(stores, location, stores.map { it.id })
        assertEquals(listOf("s1", "s2", "s3"), suggestions.recent.map { it.branch.id })
        assertTrue(suggestions.nearby.isEmpty())
        val old = """{"group_id":"group","can_start":true,"active_session":null,"events":[]}"""
        val current = """{"group_id":"group","can_start":true,"active_session":null,"events":[],"recent_order_store_ids":["s2","s1"]}"""
        assertTrue(Json.decodeFromString<GroupRoomSnapshot>(old).recentOrderStoreIds.isEmpty())
        assertEquals(listOf("s2", "s1"), Json.decodeFromString<GroupRoomSnapshot>(current).recentOrderStoreIds)
    }
}
