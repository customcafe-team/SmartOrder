package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.repository.LocalCafeRepository
import com.cafeorder.app.data.branchesByDistance
import com.cafeorder.app.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.cafeorder.app.repository.FavoriteRepository
import com.cafeorder.app.repository.FavoriteSnapshot
import com.cafeorder.app.repository.FavoriteTarget

enum class MainTab(val symbol: String, val label: String) {
    MENU("M", "메뉴"),
    STORE("♡", "찜"),
    NOTIFICATIONS("N", "알림"),
    GROUP("G", "그룹"),
    MY("👤", "내 정보"),
}

enum class FavoriteTab(val label: String) { MENU("메뉴"), STORE("매장") }

/**
 * 화면에서 사용하는 Compose 상태와 사용자 동작을 관리한다.
 * 데이터 조회 및 기기 저장은 LocalCafeRepository에 위임한다.
 * 실제 서버 연동 시 비동기 로딩/오류 상태와 서버 검증을 추가해야 한다.
 */
class AppState(
    private val repository: LocalCafeRepository = LocalCafeRepository(),
    private val fetchRemoteMenus: (suspend () -> List<MenuItem>)? = null,
    private val fetchRemoteBranches: (suspend () -> List<Branch>)? = null,
    private val remoteFavorites: FavoriteRepository? = null,
    private val favoriteScope: CoroutineScope? = null,
) {
    val canUseMemberFeatures: Boolean get() = repository.canUseMemberFeatures

    // ---- 화면 상태 ----
    var currentTab by mutableStateOf(MainTab.MENU)
    var menuQuery by mutableStateOf("")

    // ---- 데이터 ----
    var branches by mutableStateOf(if (fetchRemoteBranches == null) repository.loadBranches() else emptyList())
        private set
    var isLoadingBranches by mutableStateOf(fetchRemoteBranches != null)
        private set
    var branchLoadError by mutableStateOf<String?>(null)
        private set
    private var branchRequestRunning = false

    suspend fun loadBranches() {
        val fetch = fetchRemoteBranches ?: return
        if (branchRequestRunning) return
        branchRequestRunning = true
        isLoadingBranches = true
        branchLoadError = null
        try {
            val fetched = fetch()
            val previousId = branchSelection?.id
            branches = fetched
            if (remoteFavorites == null) {
                favoriteBranchIds.clear()
                favoriteBranchIds.addAll(repository.loadFavoriteBranchIds(fetched))
            }
            val restored = fetched.firstOrNull { it.id == previousId } ?: repository.loadSavedBranch(fetched)
            if (previousId == null && restored != null) manuallySelectedBranch = true
            branchSelection = restored ?: (if (currentLocation != null) {
                nearbyBranches.firstOrNull { it.location != null }
            } else null) ?: fetched.firstOrNull()
            // Do not erase the saved selection on a failed or empty response.
            branchSelection?.let { repository.saveSelectedBranch(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            branchLoadError = "매장을 불러오지 못했어요. 다시 시도해 주세요."
        } finally {
            branchRequestRunning = false
            isLoadingBranches = false
        }
    }

    val categories = repository.loadCategories()
    var menus by mutableStateOf(if (fetchRemoteMenus == null) repository.loadMenus() else emptyList())
        private set
    var isLoadingMenus by mutableStateOf(fetchRemoteMenus != null)
        private set
    var menuLoadError by mutableStateOf<String?>(null)
        private set
    private var menuCatalogLoaded = fetchRemoteMenus == null
    private var menuRequestRunning = false

    suspend fun loadMenus() {
        val fetch = fetchRemoteMenus ?: return
        if (menuRequestRunning) return
        menuRequestRunning = true
        isLoadingMenus = true
        menuLoadError = null
        try {
            val fetched = fetch()
            menus = fetched
            if (remoteFavorites == null) {
                favoriteMenuIds.clear()
                favoriteMenuIds.addAll(repository.loadFavoriteMenuIds(fetched))
            }
            val restoredCart = if (menuCatalogLoaded) {
                cart.map { line ->
                    val latest = fetched.firstOrNull { it.id == line.menu.id }
                    if (latest == null) line else line.copy(menu = latest)
                }
            } else repository.loadCart(fetched)
            cart.clear()
            cart.addAll(restoredCart)
            menuDetail = menuDetail?.let { old -> fetched.firstOrNull { it.id == old.id } }
            menuCatalogLoaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            menuLoadError = "메뉴를 불러오지 못했어요. 다시 시도해 주세요."
        } finally {
            menuRequestRunning = false
            isLoadingMenus = false
        }
    }
    var selectedCategoryId by mutableStateOf(categories.first().id)
    private var branchSelection by mutableStateOf(repository.loadSelectedBranch(branches))
    private var manuallySelectedBranch = false
    var selectedBranch: Branch?
        get() = branchSelection
        set(value) {
            manuallySelectedBranch = true
            saveBranch(value)
        }
    private fun saveBranch(value: Branch?) {
        branchSelection = value
        repository.saveSelectedBranch(value)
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
    var profile by mutableStateOf(repository.loadProfile())
    val cart = mutableStateListOf<ConfiguredCartItem>()
    var menuDetail by mutableStateOf<MenuItem?>(null)
    val groups = mutableStateListOf<Group>().apply { addAll(repository.loadGroups(menus)) }

    val filteredMenus: List<MenuItem>
        get() = menus.filter {
            it.visibleInCatalog && (it.storeId == null || it.storeId == selectedBranch?.id) &&
                it.categoryId == selectedCategoryId &&
                it.name.contains(menuQuery.trim(), ignoreCase = true)
        }

    // ---- 찜 목록 (실계정은 서버 데이터만 사용) ----
    var favoriteTab by mutableStateOf(FavoriteTab.MENU)
    private val favoriteMenuIds = mutableStateListOf<String>()
    private val favoriteBranchIds = mutableStateListOf<String>()

    var favoritesReady by mutableStateOf(remoteFavorites == null)
        private set
    var favoritesBusy by mutableStateOf(false)
        private set
    var favoritesError by mutableStateOf<String?>(null)
        private set
    private var favoriteJob: Job? = null

    init {
        require(remoteFavorites == null || favoriteScope != null)
        if (remoteFavorites == null) {
            favoriteMenuIds.addAll(repository.loadFavoriteMenuIds(menus))
            favoriteBranchIds.addAll(repository.loadFavoriteBranchIds(branches))
        }
        cart.addAll(repository.loadCart(menus))
    }

    val favoriteMenus: List<MenuItem> get() = menus.filter { isMenuFavorite(it.id) }
    val favoriteBranches: List<Branch> get() = branches.filter { isBranchFavorite(it.id) }

    fun isMenuFavorite(id: String) = id in favoriteMenuIds
    fun isBranchFavorite(id: String) = id in favoriteBranchIds

    fun toggleMenuFavorite(id: String) {
        if (!canUseMemberFeatures || !menuCatalogLoaded || isLoadingMenus) return
        if (remoteFavorites != null) {
            if (menus.any { it.id == id }) changeRemoteFavorite(FavoriteTarget.MENU, id)
            return
        }
        if (!favoriteMenuIds.remove(id) && menus.any { it.id == id }) favoriteMenuIds.add(id)
        repository.saveFavoriteMenuIds(favoriteMenuIds)
    }

    fun toggleBranchFavorite(id: String) {
        if (!canUseMemberFeatures || isLoadingBranches || branchLoadError != null) return
        if (remoteFavorites != null) {
            if (branches.any { it.id == id }) changeRemoteFavorite(FavoriteTarget.STORE, id)
            return
        }
        if (!favoriteBranchIds.remove(id) && branches.any { it.id == id }) favoriteBranchIds.add(id)
        repository.saveFavoriteBranchIds(favoriteBranchIds)
    }

    /** Call on sign-in, entering the favorites tab, or an explicit retry. */
    fun refreshFavorites() = runFavoriteRequest(null, null)

    private fun changeRemoteFavorite(target: FavoriteTarget, id: String) {
        // After a failed read/write, refresh before allowing another mutation.
        if (!favoritesReady) {
            refreshFavorites()
            return
        }
        runFavoriteRequest(target, id)
    }

    private fun applyFavorites(snapshot: FavoriteSnapshot) {
        favoriteMenuIds.clear()
        favoriteMenuIds.addAll(snapshot.menuIds)
        favoriteBranchIds.clear()
        favoriteBranchIds.addAll(snapshot.storeIds)
        favoritesReady = true
    }

    private fun runFavoriteRequest(target: FavoriteTarget?, id: String?) {
        val remote = remoteFavorites ?: return
        val scope = favoriteScope ?: return
        if (!canUseMemberFeatures || favoritesBusy) return
        favoritesBusy = true
        favoritesError = null
        favoriteJob = scope.launch {
            try {
                if (target != null && id != null) {
                    val selected = if (target == FavoriteTarget.MENU) isMenuFavorite(id) else isBranchFavorite(id)
                    remote.setFavorite(target, id, !selected)
                    val confirmed = remote.load()
                    check(confirmed.contains(target, id) == !selected)
                    applyFavorites(confirmed)
                } else {
                    applyFavorites(remote.load())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A failed response may have followed a successful server write.
                // Never retry the mutation blindly; reload authoritative state first.
                favoritesReady = false
                favoritesError = "찜 정보를 동기화하지 못했어요. 다시 조회해 주세요."
            } finally {
                favoritesBusy = false
            }
        }
    }

    fun cancelFavoriteRequests() {
        favoriteJob?.cancel()
    }

    // ---- 장바구니 ----
    val cartCount: Int get() = cart.sumOf { it.quantity }
    val cartTotal: Int get() = cart.sumOf { it.lineTotal }

    fun addToCart(menu: MenuItem) {
        addConfiguredToCart(menu, defaultMenuOptions(menu), 1)
    }

    /** Catalog status is a UI guard only. The future order API must validate again. */
    fun canOrderMenu(menu: MenuItem): Boolean {
        if (!menuCatalogLoaded || isLoadingMenus || menuLoadError != null ||
            isLoadingBranches || branchLoadError != null) return false
        val current = menus.firstOrNull { it.id == menu.id } ?: return false
        val store = if (current.storeId == null) selectedBranch else branches.firstOrNull { it.id == current.storeId }
        return current.canSupply(1) && store?.isOpen == true
    }

    fun remainingStock(menu: MenuItem): Int {
        if (!canOrderMenu(menu)) return 0
        val current = menus.firstOrNull { it.id == menu.id } ?: return 0
        val stock = current.stockQuantity ?: return MAX_CART_QUANTITY
        val alreadyInCart = cart.filter { it.menu.id == current.id }.sumOf { it.quantity }
        return (stock - alreadyInCart).coerceIn(0, MAX_CART_QUANTITY)
    }

    fun canAddMenu(menu: MenuItem): Boolean = remainingStock(menu) > 0

    val canOrderCart: Boolean get() = cart.isNotEmpty() && cart.groupBy { it.menu.id }.values.all { lines ->
        val current = menus.firstOrNull { it.id == lines.first().menu.id } ?: return@all false
        canOrderMenu(current) && current.canSupply(lines.sumOf { it.quantity }) &&
            lines.all { validMenuOptions(current, it.options) }
    }

    val checkoutBranch: Branch? get() = resolveCheckoutBranch(cart, branches, selectedBranch)

    fun addConfiguredToCart(menu: MenuItem, options: MenuOptions, quantity: Int): Boolean {
        if (!canOrderMenu(menu) || quantity > remainingStock(menu)) return false
        val current = menus.firstOrNull { it.id == menu.id } ?: return false
        if (!validMenuOptions(current, options) || quantity !in 1..MAX_CART_QUANTITY) return false
        val line = ConfiguredCartItem(current, options, quantity)
        val i = cart.indexOfFirst { it.key == line.key }
        val newQuantity = (if (i >= 0) cart[i].quantity else 0) + quantity
        if (newQuantity > MAX_CART_QUANTITY) return false
        if (i >= 0) cart[i] = cart[i].copy(quantity = newQuantity)
        else cart.add(line)
        saveCart()
        return true
    }

    fun removeConfiguredFromCart(item: ConfiguredCartItem) {
        val i = cart.indexOfFirst { it.key == item.key }
        if (i < 0) return
        if (cart[i].quantity > 1) cart[i] = cart[i].copy(quantity = cart[i].quantity - 1)
        else cart.removeAt(i)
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
        if (menuCatalogLoaded) repository.saveCart(cart)
    }

    // ---- 그룹별 닉네임 (현재는 로컬 Repository 사용) ----
    private var groupNicknames by mutableStateOf(groups.mapNotNull { group ->
        val member = group.members.firstOrNull { it.id == profile.id } ?: return@mapNotNull null
        val key = group.id to member.id
        val saved = repository.loadGroupNickname(group.id, member.id)
        if (saved == null) null else key to saved
    }.toMap())

    fun groupNickname(groupId: String): String? {
        val member = groups.firstOrNull { it.id == groupId }
            ?.members?.firstOrNull { it.id == profile.id } ?: return null
        return groupNicknames[groupId to member.id] ?: member.name
    }

    fun setGroupNickname(groupId: String, nickname: String): Boolean {
        if (groupNicknameError(nickname) != null) return false
        val member = groups.firstOrNull { it.id == groupId }
            ?.members?.firstOrNull { it.id == profile.id } ?: return false
        val key = groupId to member.id
        val trimmed = nickname.trim()
        repository.saveGroupNickname(groupId, member.id, trimmed)
        groupNicknames = groupNicknames + (key to trimmed)
        return true
    }

    // ---- 프로필 ----
    fun setShowBarcodeOnLaunch(value: Boolean) {
        profile = profile.copy(showBarcodeOnLaunch = value)
        repository.saveShowBarcodeOnLaunch(value)
    }

    // ---- 그룹 주문 (핵심 기능) ----
    fun isLeader(group: Group) = group.leaderId == profile.id

    private fun updateGroup(id: String, transform: (Group) -> Group) {
        val i = groups.indexOfFirst { it.id == id }
        if (i >= 0) {
            val updated = transform(groups[i])
            groups[i] = updated
            repository.saveGroup(updated)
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
        if (g.status != GroupOrderStatus.COLLECTING || menus.isEmpty()) g
        else g.copy(
            selections = g.selections + g.members.filter { it.id != profile.id }
                .mapIndexed { idx, m -> m.id to menus[idx % menus.size] }
        )
    }
}
