package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.data.FakeData
import com.cafeorder.app.model.*

enum class MainTab(val symbol: String, val label: String) {
    MENU("M", "메뉴"),
    STORE("♡", "매장"),
    GROUP("G", "그룹"),
    MY("👤", "내 정보"),
}

/**
 * 앱 전체 상태. 지금은 메모리 + 더미 데이터.
 * TODO: 백엔드 연동 시 ViewModel + Repository(Ktor)로 분리.
 */
class AppState {
    // ---- 화면 상태 ----
    var currentTab by mutableStateOf(MainTab.MENU)
    var menuQuery by mutableStateOf("")
    var selectedCategoryId by mutableStateOf("all")

    // ---- 데이터 ----
    val branches = FakeData.branches
    val categories = FakeData.categories
    val menus = FakeData.menus
    var selectedBranch by mutableStateOf<Branch?>(null)
    var profile by mutableStateOf(FakeData.me)
    val cart = mutableStateListOf<CartItem>()
    val groups = mutableStateListOf<Group>().apply { addAll(FakeData.groups) }

    val filteredMenus: List<MenuItem>
        get() = menus.filter {
            (selectedCategoryId == "all" || it.categoryId == selectedCategoryId) &&
                it.name.contains(menuQuery.trim(), ignoreCase = true)
        }

    // ---- 장바구니 ----
    val cartCount: Int get() = cart.sumOf { it.quantity }
    val cartTotal: Int get() = cart.sumOf { it.menu.price * it.quantity }

    fun addToCart(menu: MenuItem) {
        val i = cart.indexOfFirst { it.menu.id == menu.id }
        if (i >= 0) cart[i] = cart[i].copy(quantity = cart[i].quantity + 1)
        else cart.add(CartItem(menu))
    }

    fun removeFromCart(menu: MenuItem) {
        val i = cart.indexOfFirst { it.menu.id == menu.id }
        if (i < 0) return
        if (cart[i].quantity > 1) cart[i] = cart[i].copy(quantity = cart[i].quantity - 1)
        else cart.removeAt(i)
    }

    fun clearCart() = cart.clear()

    // ---- 프로필 ----
    fun setShowBarcodeOnLaunch(value: Boolean) {
        profile = profile.copy(showBarcodeOnLaunch = value)
    }

    // ---- 그룹 주문 (핵심 기능) ----
    fun isLeader(group: Group) = group.leaderId == profile.id

    private fun updateGroup(id: String, transform: (Group) -> Group) {
        val i = groups.indexOfFirst { it.id == id }
        if (i >= 0) groups[i] = transform(groups[i])
    }

    /** 팀장: 주문 시작 → 팀원들이 메뉴를 고를 수 있게 됨 */
    fun startGroupOrder(groupId: String) = updateGroup(groupId) {
        if (isLeader(it)) it.copy(status = GroupOrderStatus.COLLECTING, selections = emptyMap()) else it
    }

    /** 팀원/팀장 공통: 내 메뉴 선택 (다시 고르면 교체) */
    fun selectMenuInGroup(groupId: String, menu: MenuItem) = updateGroup(groupId) {
        if (it.status == GroupOrderStatus.COLLECTING) it.copy(selections = it.selections + (profile.id to menu)) else it
    }

    /** 팀장: 모인 메뉴를 한 번에 주문 */
    fun submitGroupOrder(groupId: String) = updateGroup(groupId) {
        if (isLeader(it) && it.status == GroupOrderStatus.COLLECTING) it.copy(status = GroupOrderStatus.ORDERED) else it
    }

    /** 개발 중 혼자 테스트용: 다른 팀원 메뉴를 임의로 채움 */
    fun debugFillOthers(groupId: String) = updateGroup(groupId) { g ->
        if (g.status != GroupOrderStatus.COLLECTING) g
        else g.copy(
            selections = g.selections + g.members.filter { it.id != profile.id }
                .mapIndexed { idx, m -> m.id to menus[idx % menus.size] }
        )
    }
}
