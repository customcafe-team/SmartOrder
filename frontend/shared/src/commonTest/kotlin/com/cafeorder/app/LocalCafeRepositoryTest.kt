package com.cafeorder.app

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.model.*
import com.cafeorder.app.repository.LocalCafeRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalCafeRepositoryTest {
    private class MemoryStore(initial: Map<String, String> = emptyMap()) : CafeLocalStore {
        val values = initial.toMutableMap()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }

    @Test
    fun existingStorageIsStillReadable() {
        val store = MemoryStore(mapOf(
            "branch" to "store-myeongdong",
            "favorite_menus" to "m3,missing,m1",
            "favorite_branches" to "store-chuncheon",
            "cart" to "m1:2,m3:1:ICE:LARGE:1",
            "barcode_on_launch" to "true",
            "group.g1" to "COLLECTING|me:m1,u2:m3,missing:m2",
            "group_nickname.2:g1.me" to "개발팀 닉네임",
            "group_nickname.2:g2.me" to "동아리 닉네임",
        ))
        val state = AppState(LocalCafeRepository(store))
        assertEquals("store-myeongdong", state.selectedBranch?.id)
        assertEquals(listOf("m1", "m3"), state.favoriteMenus.map { it.id })
        assertEquals(listOf("store-chuncheon"), state.favoriteBranches.map { it.id })
        assertEquals(3, state.cartCount)
        assertEquals(15000, state.cartTotal)
        assertTrue(state.profile.showBarcodeOnLaunch)
        val group = state.groups.first { it.id == "g1" }
        assertEquals(GroupOrderStatus.COLLECTING, group.status)
        assertEquals(mapOf("me" to "m1", "u2" to "m3"), group.selections.mapValues { it.value.id })
        assertEquals("개발팀 닉네임", state.groupNickname("g1"))
        assertEquals("동아리 닉네임", state.groupNickname("g2"))
    }

    @Test
    fun changesSurviveStateRecreation() {
        val store = MemoryStore()
        val state = AppState(LocalCafeRepository(store))
        val menu = state.menus.first()
        state.selectedBranch = state.branches.last()
        state.toggleMenuFavorite(menu.id)
        state.toggleBranchFavorite(state.branches.last().id)
        val options = MenuOptions(DrinkTemperature.ICE, DrinkSize.LARGE, true, false)
        assertTrue(state.addConfiguredToCart(menu, options, 2))
        assertTrue(state.setGroupNickname("g1", "  새로운 별명  "))
        assertTrue(state.setGroupNickname("g2", "다른 별명"))
        state.setShowBarcodeOnLaunch(true)
        state.startGroupOrder("g1")
        state.selectMenuInGroup("g1", menu)
        state.submitGroupOrder("g1")
        val restored = AppState(LocalCafeRepository(store))
        assertEquals(state.selectedBranch, restored.selectedBranch)
        assertEquals(state.favoriteMenus, restored.favoriteMenus)
        assertEquals(state.favoriteBranches, restored.favoriteBranches)
        assertEquals(state.cart.toList(), restored.cart.toList())
        assertEquals(state.cartTotal, restored.cartTotal)
        assertEquals("새로운 별명", restored.groupNickname("g1"))
        assertEquals("다른 별명", restored.groupNickname("g2"))
        assertTrue(restored.profile.showBarcodeOnLaunch)
        assertEquals(GroupOrderStatus.ORDERED, restored.groups.first { it.id == "g1" }.status)
        assertEquals(menu, restored.groups.first { it.id == "g1" }.selections["me"])
        restored.clearCart()
        restored.toggleMenuFavorite(menu.id)
        restored.toggleBranchFavorite(state.branches.last().id)
        val cleared = AppState(LocalCafeRepository(store))
        assertTrue(cleared.cart.isEmpty())
        assertTrue(cleared.favoriteMenus.isEmpty())
        assertTrue(cleared.favoriteBranches.isEmpty())
    }

    @Test
    fun invalidDemoDataAndInputsRemainSafe() {
        val store = MemoryStore(mapOf(
            "branch" to "missing",
            "cart" to "missing:4,m1:abc,m7:1:HOT:LARGE:3",
            "group.g1" to "INVALID|me:m1",
            "group_nickname.2:g1.me" to "x",
        ))
        val state = AppState(LocalCafeRepository(store))
        assertEquals(state.branches.first(), state.selectedBranch)
        assertTrue(state.cart.isEmpty())
        assertEquals(GroupOrderStatus.WAITING, state.groups.first { it.id == "g1" }.status)
        assertEquals(state.profile.name, state.groupNickname("g1"))
        assertFalse(state.setGroupNickname("g1", "x"))
        assertFalse(state.addConfiguredToCart(state.menus.first(), MenuOptions(), 1))
        state.startGroupOrder("g2")
        assertEquals(GroupOrderStatus.WAITING, state.groups.first { it.id == "g2" }.status)
    }
    @Test
    fun realAccountsDoNotSharePersonalLocalData() {
        val store = MemoryStore(mapOf("favorite_branches" to "store-hallym", "favorite_menus" to "m1"))
        val a = AppState(LocalCafeRepository.forAccount(store, "user-a"))
        val b = AppState(LocalCafeRepository.forAccount(store, "user-b"))
        val guest = AppState(LocalCafeRepository.forAccount(store, null))
        assertTrue(a.canUseMemberFeatures)
        assertFalse(guest.canUseMemberFeatures)
        assertTrue(a.favoriteBranches.isEmpty())
        assertTrue(a.favoriteMenus.isEmpty())
        assertTrue(a.groups.isEmpty())
        assertEquals("user-a", a.profile.id)
        assertEquals("", a.profile.name)
        val menu = a.menus.first()
        val branch = a.branches.first()
        a.toggleMenuFavorite(menu.id)
        a.toggleBranchFavorite(branch.id)
        a.setShowBarcodeOnLaunch(true)
        a.addToCart(menu)
        guest.toggleMenuFavorite(menu.id)
        guest.toggleBranchFavorite(branch.id)
        assertTrue(guest.favoriteMenus.isEmpty())
        assertTrue(guest.favoriteBranches.isEmpty())
        assertTrue(guest.groups.isEmpty())
        assertTrue(b.favoriteMenus.isEmpty())
        assertTrue(b.favoriteBranches.isEmpty())
        assertTrue(b.cart.isEmpty())
        assertFalse(b.profile.showBarcodeOnLaunch)
        val restored = AppState(LocalCafeRepository.forAccount(store, "user-a"))
        assertEquals(listOf(menu), restored.favoriteMenus)
        assertEquals(listOf(branch), restored.favoriteBranches)
        assertEquals(1, restored.cartCount)
        assertTrue(restored.profile.showBarcodeOnLaunch)
        assertTrue(AppState(LocalCafeRepository.forAccount(store, null)).favoriteBranches.isEmpty())
        assertEquals("store-hallym", store.values["favorite_branches"])
    }
    @Test
    fun pinnedGroupsAreDeviceLocalAndAccountScoped() {
        val store = MemoryStore()
        val a = AppState(LocalCafeRepository.forAccount(store, "a"))
        assertTrue(a.togglePinnedGroup("group-1"))
        assertEquals(setOf("group-1"), AppState(LocalCafeRepository.forAccount(store, "a")).pinnedGroupIds)
        assertTrue(AppState(LocalCafeRepository.forAccount(store, "b")).pinnedGroupIds.isEmpty())
        val guest = AppState(LocalCafeRepository.forAccount(store, null))
        assertFalse(guest.togglePinnedGroup("group-1"))
        assertTrue(a.togglePinnedGroup("group-1"))
        assertTrue(AppState(LocalCafeRepository.forAccount(store, "a")).pinnedGroupIds.isEmpty())
    }

}
