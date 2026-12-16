package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.data.FakeData
import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.data.branchesByDistance
import com.cafeorder.app.model.*

enum class MainTab(val symbol: String, val label: String) {
    MENU("M", "메뉴"),
    STORE("♡", "찜"),
    GROUP("G", "그룹"),
    MY("👤", "내 정보"),
}

enum class FavoriteTab(val label: String) { MENU("메뉴"), STORE("매장") }

/**
 * 앱 전체 상태. 더미 데이터와 기기 내 저장소를 사용한다.
 * TODO: 백엔드 연동 시 ViewModel + Repository(Ktor)로 분리.
 */
class AppState(private val storage: CafeLocalStore? = null) {
    // ---- 화면 상태 ----
    var currentTab by mutableStateOf(MainTab.MENU)
    var menuQuery by mutableStateOf("")
    var selectedCategoryId by mutableStateOf(FakeData.categories.first { it.id != "all" }.id)

    // ---- 데이터 ----
    val branches = FakeData.branches
    val categories = FakeData.categories.filterNot { it.id == "all" }
    val menus = FakeData.menus
    private var branchSelection by mutableStateOf(
        branches.firstOrNull { it.id == storage?.read("branch") } ?: branches.firstOrNull(),
    )
    private var manuallySelectedBranch = false
    var selectedBranch: Branch?
        get() = branchSelection
        set(value) {
            manuallySelectedBranch = true
            saveBranch(value)
        }
    private fun saveBranch(value: Branch?) {
        branchSelection = value
        storage?.write("branch", value?.id.orEmpty())
    }

    // 위치는 이번 앱 실행 중에만 사용하며 저장하거나 서버로 전송하지 않는다.
    var currentLocation by mutableStateOf<GeoPoint?>(null)
        private set
    val nearbyBranches: List<Branch>
        get() = branchesByDistance(branches, currentLocation)

    fun applyCurrentLocation(location: GeoPoint) {
        currentLocation = location
        // 늦게 도착한 위치 결과가 사용자가 선택한 매장 또는 기존 장바구니를 바꾸지 않게 한다.
        if (!manuallySelectedBranch && cart.isEmpty()) {
            nearbyBranches.firstOrNull { it.location != null }?.let { saveBranch(it) }
        }
    }

    fun searchBranches(query: String, favoritesOnly: Boolean): List<Branch> =
        nearbyBranches.filter { branch ->
            (!favoritesOnly || isBranchFavorite(branch.id)) &&
                (branch.name.contains(query.trim(), ignoreCase = true) ||
                    branch.address.contains(query.trim(), ignoreCase = true))
        }
    var profile by mutableStateOf(FakeData.me.copy(
        showBarcodeOnLaunch = storage?.read("barcode_on_launch") == "true",
    ))
    val cart = mutableStateListOf<CartItem>()
    val groups = mutableStateListOf<Group>().apply { addAll(FakeData.groups) }

    val filteredMenus: List<MenuItem>
        get() = menus.filter {
            it.categoryId == selectedCategoryId &&
                it.name.contains(menuQuery.trim(), ignoreCase = true)
        }

    // ---- 찜 목록 (서버 연동 전 기기 내 저장) ----
    var favoriteTab by mutableStateOf(FavoriteTab.MENU)
    private val favoriteMenuIds = mutableStateListOf<String>()
    private val favoriteBranchIds = mutableStateListOf<String>()

    init {
        val savedMenus = storage?.read("favorite_menus").orEmpty().split(',').toSet()
        val savedBranches = storage?.read("favorite_branches").orEmpty().split(',').toSet()
        favoriteMenuIds.addAll(menus.filter { it.id in savedMenus }.map { it.id })
        favoriteBranchIds.addAll(branches.filter { it.id in savedBranches }.map { it.id })
        // ID만 저장하고 현재 메뉴 데이터로 복원하여 삭제된 메뉴는 제외한다.
        storage?.read("cart").orEmpty().split(',').forEach { entry ->
            val pair = entry.split(':', limit = 2)
            val menu = menus.firstOrNull { it.id == pair.firstOrNull() }
            val quantity = pair.getOrNull(1)?.toIntOrNull()
            if (menu != null && quantity != null && quantity > 0 && cart.none { it.menu.id == menu.id }) {
                cart.add(CartItem(menu, quantity))
            }
        }
        groups.indices.forEach { i ->
            val group = groups[i]
            val saved = storage?.read("group.${group.id}") ?: return@forEach
            val parts = saved.split('|', limit = 2)
            val status = GroupOrderStatus.entries.firstOrNull { it.name == parts.firstOrNull() }
                ?: return@forEach
            val selections = parts.getOrNull(1).orEmpty().split(',').mapNotNull { entry ->
                val pair = entry.split(':', limit = 2)
                val member = group.members.firstOrNull { it.id == pair.firstOrNull() }
                val menu = menus.firstOrNull { it.id == pair.getOrNull(1) }
                if (member != null && menu != null) member.id to menu else null
            }.toMap()
            groups[i] = group.copy(status = status, selections = selections)
        }
    }

    val favoriteMenus: List<MenuItem> get() = menus.filter { isMenuFavorite(it.id) }
    val favoriteBranches: List<Branch> get() = branches.filter { isBranchFavorite(it.id) }

    fun isMenuFavorite(id: String) = id in favoriteMenuIds
    fun isBranchFavorite(id: String) = id in favoriteBranchIds

    fun toggleMenuFavorite(id: String) {
        if (!favoriteMenuIds.remove(id) && menus.any { it.id == id }) favoriteMenuIds.add(id)
        storage?.write("favorite_menus", favoriteMenuIds.joinToString(","))
    }

    fun toggleBranchFavorite(id: String) {
        if (!favoriteBranchIds.remove(id) && branches.any { it.id == id }) favoriteBranchIds.add(id)
        storage?.write("favorite_branches", favoriteBranchIds.joinToString(","))
    }

    // ---- 장바구니 ----
    val cartCount: Int get() = cart.sumOf { it.quantity }
    val cartTotal: Int get() = cart.sumOf { it.menu.price * it.quantity }

    fun addToCart(menu: MenuItem) {
        val i = cart.indexOfFirst { it.menu.id == menu.id }
        if (i >= 0) cart[i] = cart[i].copy(quantity = cart[i].quantity + 1)
        else cart.add(CartItem(menu))
        saveCart()
    }

    fun removeFromCart(menu: MenuItem) {
        val i = cart.indexOfFirst { it.menu.id == menu.id }
        if (i < 0) return
        if (cart[i].quantity > 1) cart[i] = cart[i].copy(quantity = cart[i].quantity - 1)
        else cart.removeAt(i)
        saveCart()
    }

    fun clearCart() {
        cart.clear()
        saveCart()
    }

    private fun saveCart() {
        storage?.write("cart", cart.joinToString(",") { "${it.menu.id}:${it.quantity}" })
    }

    // ---- 그룹별 닉네임 (현재는 기기 저장, Supabase 연동 시 group_members.nickname) ----
    private var groupNicknames by mutableStateOf(groups.mapNotNull { group ->
        val member = group.members.firstOrNull { it.id == profile.id } ?: return@mapNotNull null
        val key = groupNicknameKey(group.id, member.id)
        val saved = storage?.read(key)?.takeIf { groupNicknameError(it) == null }
        if (saved == null) null else key to saved
    }.toMap())

    fun groupNickname(groupId: String): String? {
        val member = groups.firstOrNull { it.id == groupId }
            ?.members?.firstOrNull { it.id == profile.id } ?: return null
        return groupNicknames[groupNicknameKey(groupId, member.id)] ?: member.name
    }

    fun setGroupNickname(groupId: String, nickname: String): Boolean {
        if (groupNicknameError(nickname) != null) return false
        val member = groups.firstOrNull { it.id == groupId }
            ?.members?.firstOrNull { it.id == profile.id } ?: return false
        val key = groupNicknameKey(groupId, member.id)
        val trimmed = nickname.trim()
        storage?.write(key, trimmed)
        groupNicknames = groupNicknames + (key to trimmed)
        return true
    }

    // ---- 프로필 ----
    fun setShowBarcodeOnLaunch(value: Boolean) {
        profile = profile.copy(showBarcodeOnLaunch = value)
        storage?.write("barcode_on_launch", value.toString())
    }

    // ---- 그룹 주문 (핵심 기능) ----
    fun isLeader(group: Group) = group.leaderId == profile.id

    private fun updateGroup(id: String, transform: (Group) -> Group) {
        val i = groups.indexOfFirst { it.id == id }
        if (i >= 0) {
            val updated = transform(groups[i])
            groups[i] = updated
            val picks = updated.selections.entries.joinToString(",") { "${it.key}:${it.value.id}" }
            storage?.write("group.$id", "${updated.status.name}|$picks")
        }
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
