package com.cafeorder.app

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.GeoPoint
import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.displayBranchName
import com.cafeorder.app.model.distanceLabelFrom
import com.cafeorder.app.model.matchesStoreSearch
import com.cafeorder.app.model.relativeTimeLabel
import com.cafeorder.app.repository.LocalCafeRepository
import kotlin.test.*
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

class StoreDiscoveryTest {
    private class MemoryStore : CafeLocalStore {
        private val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }

    @Test fun searchSupportsNameAddressAndBrandTerms() {
        val branch = Branch("store", "스마트오더 한림캠퍼스점", "강원 춘천시 한림대학길")
        assertEquals("스마트오더 한림캠퍼스점", branch.displayBranchName)
        assertTrue(branch.matchesStoreSearch("춘천 한림"))
        assertTrue(branch.matchesStoreSearch("siso 한림"))
        assertTrue(branch.matchesStoreSearch("시소커피"))
        assertFalse(branch.matchesStoreSearch("서울 한림"))
        assertNull(branch.distanceLabelFrom(GeoPoint(37.0, 127.0)))
        val atPoint = branch.copy(location = GeoPoint(37.0, 127.0))
        assertEquals("0m", atPoint.distanceLabelFrom(atPoint.location))
        assertNull(atPoint.distanceLabelFrom(null))
    }

    @Test fun storeCardDisplaysServerNameWithoutBrandRewriting() {
        listOf("명동역점", "스마트오더 명동역점", "스마트 오더 명동역점",
            "시소커피 명동역점", "시소커피명동역점", "SISO Coffee 명동역점").forEach { raw ->
            val branch = Branch("stable-id", raw, "서울")
            assertEquals(raw, branch.displayBranchName)
            assertEquals(raw, branch.name)
            assertEquals("stable-id", branch.id)
        }
        assertEquals("시소커피", Branch("id", "시소커피", "").displayBranchName)
        assertEquals("매장 정보 확인 필요", Branch("id", " ", "").displayBranchName)
    }

    @Test fun searchHistoryIsBoundedAndPerAccountAndSelectedBranchPersists() {
        val store = MemoryStore()
        val a = AppState(LocalCafeRepository.forAccount(store, "a"))
        a.rememberStoreSearch("  한림  ")
        a.rememberStoreSearch("춘천")
        a.rememberStoreSearch("한림")
        assertEquals(listOf("한림", "춘천"), a.storeSearchHistory)
        val chosen = a.branches.last()
        a.selectedBranch = chosen
        a.selectedBranch = chosen
        a.updateLocationEnabled(false)
        a.applyCurrentLocation(GeoPoint(37.0, 127.0))
        assertNull(a.currentLocation)
        a.updateUnreadNotificationsOnly(true)

        val restored = AppState(LocalCafeRepository.forAccount(store, "a"))
        assertEquals(a.storeSearchHistory, restored.storeSearchHistory)
        assertEquals(chosen.id, restored.selectedBranch?.id)
        assertFalse(restored.locationEnabled)
        assertTrue(restored.unreadNotificationsOnly)
        val b = AppState(LocalCafeRepository.forAccount(store, "b"))
        assertTrue(b.storeSearchHistory.isEmpty())
        assertTrue(b.locationEnabled)
        assertFalse(b.unreadNotificationsOnly)
        restored.removeStoreSearch("한림")
        assertEquals(listOf("춘천"), restored.storeSearchHistory)
        restored.clearStoreSearchHistory()
        val cleared = AppState(LocalCafeRepository.forAccount(store, "a"))
        assertTrue(cleared.storeSearchHistory.isEmpty())
        assertEquals(chosen.id, cleared.selectedBranch?.id)
        repeat(15) { cleared.rememberStoreSearch("검색$it") }
        assertEquals(10, cleared.storeSearchHistory.size)
    }

    @OptIn(ExperimentalTime::class)
    @Test fun relativeNotificationTimeDoesNotInventUnknownDates() {
        val row = InboxNotification("n", "준비 완료", "픽업", "원래 시각", false,
            createdAt = "2026-12-22T01:00:00Z")
        assertEquals("방금 전", row.relativeTimeLabel(Instant.parse("2026-12-22T01:00:45Z")))
        assertEquals("30분 전", row.relativeTimeLabel(Instant.parse("2026-12-22T01:30:00Z")))
        assertEquals("2시간 전", row.relativeTimeLabel(Instant.parse("2026-12-22T03:00:00Z")))
        assertEquals("2일 전", row.relativeTimeLabel(Instant.parse("2026-12-24T01:00:00Z")))
        assertEquals("원래 시각", row.relativeTimeLabel(Instant.parse("2026-12-30T01:00:00Z")))
        assertEquals("원래 시각", row.copy(createdAt = null).relativeTimeLabel(Instant.parse("2026-12-22T01:00:00Z")))
    }
}
