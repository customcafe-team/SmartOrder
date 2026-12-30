package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.cafeorder.app.payment.PersonalPaymentCoordinator
import com.cafeorder.app.repository.LocalCafeRepository
import kotlinx.coroutines.delay
import com.cafeorder.app.data.branchesByDistance
import com.cafeorder.app.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.cafeorder.app.repository.FavoriteRepository
import com.cafeorder.app.repository.FavoriteSnapshot
import com.cafeorder.app.repository.FavoriteTarget
import com.cafeorder.app.repository.OrderRepository
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.repository.CreatedOrderResult
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlin.uuid.ExperimentalUuidApi

enum class MainTab(val symbol: String, val label: String) {
    MENU("M", "메뉴"),
    STORE("♡", "찜"),
    NOTIFICATIONS("N", "알림"),
    GROUP("G", "그룹"),
    MY("👤", "내 정보"),
}

enum class FavoriteTab(val label: String) { MENU("메뉴"), STORE("매장") }

/** Account-scoped, transient UI feedback (never persisted). */
data class CafeFeedback(val id: Long, val message: String)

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
    private val remoteOrders: OrderRepository? = null,
    val testOrdersEnabled: Boolean = false,
    private val couponNow: () -> Instant = { Clock.System.now() },
    val tossPaymentsEnabled: Boolean = false,
    tossClientKey: String = "",
) {
    val canUseMemberFeatures: Boolean get() = repository.canUseMemberFeatures

    private var feedbackSequence = 0L
    var feedback by mutableStateOf<CafeFeedback?>(null)
        private set
    fun showFeedback(message: String) {
        feedback = CafeFeedback(++feedbackSequence, message)
    }
    fun dismissFeedback(id: Long) {
        if (feedback?.id == id) feedback = null
    }

    // ---- 화면 상태 ----
    var pinnedGroupIds by mutableStateOf(repository.loadPinnedGroupIds())
        private set

    fun togglePinnedGroup(groupId: String): Boolean {
        if (!canUseMemberFeatures || groupId.isBlank()) return false
        val next = if (groupId in pinnedGroupIds) pinnedGroupIds - groupId else pinnedGroupIds + groupId
        return runCatching {
            repository.savePinnedGroupIds(next)
            pinnedGroupIds = next
            showFeedback(if (groupId in next) "그룹이 상단에 고정되었습니다." else "그룹 고정이 해제되었습니다.")
            true
        }.getOrDefault(false)
    }

    var currentTab by mutableStateOf(MainTab.MENU)
    var tabSelectionVersion by mutableStateOf(0L)
        private set

    /** Explicit bottom-tab selection, including tapping the already selected tab. */
    fun selectMainTab(tab: MainTab) {
        if (tab == MainTab.MENU) {
            selectedCategoryId = categories.firstOrNull { it.id == "coffee" }?.id ?: categories.first().id
            menuQuery = ""
            menuBannerCollapseFraction = 0f
            menuDetail = null
        }
        currentTab = tab
        tabSelectionVersion++
    }

    var menuQuery by mutableStateOf("")
    // Preserve a collapsed banner when returning from menu details or cart.
    var menuBannerCollapseFraction by mutableStateOf(0f)
    var selectedCoupon by mutableStateOf<UserCouponRow?>(null)
        private set

    private var retryCouponId by mutableStateOf<String?>(null)
    val restoringCheckoutCoupon: Boolean get() = retryCouponId != null

    var couponPriceReviewRequired by mutableStateOf(false)
        private set

    // Frozen selected-order subtotal and the same DB-driven policy for rendering and submission.
    fun couponUnavailableReason(coupon: UserCouponRow, now: Instant = couponNow()): String? =
        coupon.checkoutCouponUnavailableReason(checkoutTotal, couponSeoulTime(now))

    fun canApplyCheckoutCoupon(coupon: UserCouponRow, now: Instant = couponNow()): Boolean =
        couponUnavailableReason(coupon, now) == null

    val selectedCouponDiscount: Int get() = selectedCoupon
        ?.takeIf { canApplyCheckoutCoupon(it) }?.coupons?.discountAmount?.coerceAtMost(checkoutTotal) ?: 0
    val payableCheckoutTotal: Int get() = checkoutTotal - selectedCouponDiscount

    fun toggleCheckoutCoupon(coupon: UserCouponRow) {
        if (!canOrderCheckout) return
        retryCouponId = null
        if (selectedCoupon?.id == coupon.id) selectedCoupon = null
        else if (canApplyCheckoutCoupon(coupon)) selectedCoupon = coupon
    }

    // Do not mutate an immutable in-flight/persisted attempt, even after its coupon expires.
    fun expireCheckoutCoupon(now: Instant = couponNow(), requireReview: Boolean = false): Boolean {
        if (testOrderBusy || hasUnresolvedOrder) return false
        val coupon = selectedCoupon ?: return false
        if (coupon.isWithinCouponWindow(couponSeoulTime(now))) return false
        selectedCoupon = null
        if (requireReview) {
            couponPriceReviewRequired = true
            testOrderError = COUPON_TIME_UNAVAILABLE
        }
        showFeedback(COUPON_TIME_UNAVAILABLE)
        return true
    }

    /** A changed price must be reviewed on checkout, never silently submitted from payment. */
    fun acknowledgeCheckoutCouponPrice(): Boolean {
        if (expireCheckoutCoupon()) return false
        if (couponPriceReviewRequired) {
            couponPriceReviewRequired = false
            testOrderError = null
        }
        return selectedCoupon?.let { canApplyCheckoutCoupon(it) } != false
    }

    // Returning from payment or refreshing must not retain a used or changed coupon.
    fun reconcileCheckoutCoupons(coupons: List<UserCouponRow>) {
        if (testOrderBusy || hasUnresolvedOrder) return
        retryCouponId?.let { id ->
            retryCouponId = null
            selectedCoupon = coupons.firstOrNull { it.id == id && canApplyCheckoutCoupon(it) }
            if (selectedCoupon == null) showFeedback("기존 쿠폰을 사용할 수 없어요. 쿠폰을 다시 확인해 주세요.")
            return
        }
        if (expireCheckoutCoupon()) return
        val previous = selectedCoupon ?: return
        val latest = coupons.firstOrNull { it.id == previous.id }
        if (latest == null || !canApplyCheckoutCoupon(latest) || latest.coupons != previous.coupons) {
            selectedCoupon = null
            showFeedback("쿠폰 정보가 변경되었어요. 다시 선택해 주세요.")
        } else selectedCoupon = latest
    }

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
                nearbyBranches.firstOrNull { it.isOpen && it.location != null }
                    ?: nearbyBranches.firstOrNull { it.location != null }
            } else null) ?: fetched.firstOrNull { it.isOpen } ?: fetched.firstOrNull()
            // Do not erase the saved selection on a failed or empty response.
            branchSelection?.let { repository.saveSelectedBranch(it) }
            reprojectPersonalCart()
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
            if (remoteOrders != null) {
                applyServerCart(serverCartRows)
            } else {
                val restoredCart = if (menuCatalogLoaded) cart.toList() else repository.loadCart(fetched)
                cart.clear()
                cart.addAll(restoredCart.map { projectPersonalCartLine(it, fetched, selectedBranch?.id) })
            }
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
        reprojectPersonalCart()
    }

    fun retainSelectedBranch() { if (branchSelection != null) manuallySelectedBranch = true }

    var storeSearchHistory by mutableStateOf(repository.loadSearchHistory())
        private set
    fun rememberStoreSearch(query: String) {
        val term = query.trim().take(100)
        if (term.isBlank()) return
        storeSearchHistory = (listOf(term) + storeSearchHistory.filterNot { it.equals(term, ignoreCase = true) }).take(10)
        repository.saveSearchHistory(storeSearchHistory)
    }
    fun removeStoreSearch(query: String) {
        storeSearchHistory = storeSearchHistory.filterNot { it == query }
        repository.saveSearchHistory(storeSearchHistory)
    }
    fun clearStoreSearchHistory() {
        storeSearchHistory = emptyList()
        repository.saveSearchHistory(emptyList())
        showFeedback("최근 검색어가 삭제되었습니다.")
    }
    var locationEnabled by mutableStateOf(repository.loadLocationEnabled())
        private set
    var locationRefreshRequest by mutableStateOf(0)
        private set
    fun updateLocationEnabled(value: Boolean) {
        repository.saveLocationEnabled(value)
        locationEnabled = value
        if (!value) currentLocation = null
    }
    fun retryLocation() {
        if (locationEnabled) locationRefreshRequest++
    }
    var unreadNotificationsOnly by mutableStateOf(repository.loadUnreadOnly())
        private set
    fun updateUnreadNotificationsOnly(value: Boolean) {
        repository.saveUnreadOnly(value)
        unreadNotificationsOnly = value
    }

    // Preference only. Push subscriptions/OS permissions are not wired yet.
    var pushNotificationsEnabled by mutableStateOf(repository.loadPushNotificationsEnabled())
        private set
    fun updatePushNotificationsEnabled(value: Boolean) {
        repository.savePushNotificationsEnabled(value)
        pushNotificationsEnabled = value
        showFeedback("푸시 알림 설정이 저장되었습니다.")
    }

    // 위치는 이번 앱 실행 중에만 사용하며 저장하거나 서버로 전송하지 않는다.
    var currentLocation by mutableStateOf<GeoPoint?>(null)
        private set
    val nearbyBranches: List<Branch>
        get() = branchesByDistance(branches, currentLocation)

    fun applyCurrentLocation(location: GeoPoint) {
        if (!locationEnabled || !location.latitude.isFinite() || !location.longitude.isFinite() ||
            location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return
        currentLocation = location
        // 늦게 도착한 위치 결과가 사용자가 선택한 매장 또는 기존 장바구니를 바꾸지 않게 한다.
        if (!manuallySelectedBranch && cartReady && cart.isEmpty() && menuDetail == null && !isLoadingBranches) {
            (nearbyBranches.firstOrNull { it.isOpen && it.location != null }
                ?: nearbyBranches.firstOrNull { it.location != null })?.let {
                saveBranch(it)
                manuallySelectedBranch = true
            }
        }
    }

    fun searchBranches(query: String, favoritesOnly: Boolean): List<Branch> =
        nearbyBranches.filter { branch ->
            (!favoritesOnly || isBranchFavorite(branch.id)) &&
                branch.matchesStoreSearch(query)
        }
    var profile by mutableStateOf(repository.loadProfile())
    val cart = mutableStateListOf<ConfiguredCartItem>()
    // Default: all rows selected. Explicit deselections survive refresh and navigation.
    private var uncheckedCartKeys by mutableStateOf(emptySet<String>())
    val selectedCartItems: List<ConfiguredCartItem> get() = cart.filter { it.key !in uncheckedCartKeys }
    val selectedCartTotal: Int get() = personalCartAmount(selectedCartItems.filter { it.serverDataValid }) ?: 0

    fun setCartItemSelected(key: String, selected: Boolean) {
        if (!canEditCart || cart.none { it.key == key }) return
        uncheckedCartKeys = if (selected) uncheckedCartKeys - key else uncheckedCartKeys + key
    }

    fun setAllCartSelected(selected: Boolean) {
        if (!canEditCart) return
        uncheckedCartKeys = if (selected) emptySet() else cart.map { it.key }.toSet()
    }

    private fun pruneCartSelection() {
        uncheckedCartKeys = uncheckedCartKeys.intersect(cart.map { it.key }.toSet())
    }

    private var checkoutSelection by mutableStateOf<SelectedPersonalCheckout?>(null)
    private var carryCouponAfterCartEdit = false
    val checkoutItems: List<ConfiguredCartItem> get() = checkoutSelection?.lines.orEmpty()
    val checkoutTotal: Int get() = checkoutSelection?.amount ?: 0
    val checkoutCount: Int get() = checkoutSelection?.count ?: 0
    val checkoutBranch: Branch? get() = checkoutSelection?.let { selection -> branches.firstOrNull { it.id == selection.storeId } }
    private fun checkoutStillMatches(): Boolean {
        val selection = checkoutSelection ?: return false
        val live = cart.filter { it.key in selection.keys }
        return selection.matches(live, serverCartRows, selectedBranch?.id) && cartItemsOrderEligible(live)
    }
    val canOrderCheckout: Boolean get() = !hasUnresolvedOrder && !cartBusy && checkoutStillMatches()
    private fun retryPaymentSelection(): SelectedPersonalCheckout? {
        if (!personalPayment.canRetry || hasUnresolvedOrder || cartBusy || !cartReady ||
            !menuCatalogLoaded || isLoadingMenus || isLoadingBranches ||
            menuLoadError != null || branchLoadError != null) return null
        val retry = personalPayment.retryCheckout ?: return null
        return retry.selection(cart, serverCartRows, selectedBranch?.id)
            ?.takeIf { cartItemsOrderEligible(it.lines) }
    }

    val canRestorePaymentCheckout: Boolean get() = retryPaymentSelection() != null

    /** Restore the original selected rows, not whatever happens to be checked in the cart. */
    fun restorePaymentCheckout(): CheckoutDraft? {
        val retry = personalPayment.retryCheckout ?: return null
        val selection = retryPaymentSelection() ?: return null
        checkoutSelection = selection
        carryCouponAfterCartEdit = false
        uncheckedCartKeys = cart.map { it.key }.toSet() - selection.keys
        selectedCoupon = null
        // Refresh coupons before reapplying; a used or expired coupon is never reused.
        retryCouponId = retry.userCouponId
        couponPriceReviewRequired = true
        testOrderError = null
        return retry.draft
    }

    val hasRemoteCart: Boolean get() = remoteOrders != null
    val cartEditEligible: Boolean get() = !hasUnresolvedOrder && cartReady && (remoteOrders == null || (menuCatalogLoaded && !isLoadingMenus && menuLoadError == null))
    val canEditCart: Boolean get() = cartEditEligible && !cartBusy
    var cartReady by mutableStateOf(remoteOrders == null)
        private set
    var cartBusy by mutableStateOf(false)
        private set
    var cartMutating by mutableStateOf(false)
        private set
    var cartError by mutableStateOf<String?>(null)
        private set
    private var serverCartRows by mutableStateOf<List<ServerCartItem>>(emptyList())

    // Persisted attempt is independent of navigation and cart refresh. A broken local record
    // is treated as unresolved rather than silently allowing a second order.
    private val restoredTestOrder = runCatching { if (remoteOrders != null) repository.loadPendingTestOrder() else null }
    var pendingTestOrder by mutableStateOf(restoredTestOrder.getOrNull())
        private set
    val hasUnresolvedTestOrder: Boolean get() = pendingTestOrder != null || restoredTestOrder.isFailure
    var testOrderReceipt by mutableStateOf<TestOrderReceipt?>(null)
        private set
    var testOrderError by mutableStateOf<String?>(if (restoredTestOrder.isFailure)
        "이전 주문 시도 기록을 확인할 수 없어요. 주문 내역과 DB를 먼저 확인해 주세요." else null)
        private set
    var testOrderBusy by mutableStateOf(false)
        private set

    val personalPayment = PersonalPaymentCoordinator(
        repository, remoteOrders, tossPaymentsEnabled, tossClientKey,
        onSettled = { paid ->
            if (paid) checkoutSelection = null
            selectedCoupon = null
            retryCouponId = null
            couponPriceReviewRequired = !paid
            // The server is authoritative. Do not remove cart rows locally.
            while (cartBusy) delay(50)
            refreshCart()
            // Startup can already be loading the catalog. Wait and then refresh after
            // the release so stock and availability include the released reservation.
            while (branchRequestRunning || menuRequestRunning) delay(50)
            loadMenus()
        },
    )
    val hasUnresolvedOrder: Boolean get() = hasUnresolvedTestOrder || personalPayment.unresolved

    @OptIn(ExperimentalUuidApi::class)
    suspend fun startPersonalPayment(draft: CheckoutDraft) {
        if (!tossPaymentsEnabled || testOrdersEnabled || hasUnresolvedOrder || restoringCheckoutCoupon) return
        if (expireCheckoutCoupon(requireReview = true) || couponPriceReviewRequired) {
            personalPayment.report("쿠폰 또는 주문 금액을 다시 확인해 주세요.")
            return
        }
        val selection = checkoutSelection
        val branch = checkoutBranch
        val service = draft.serviceType
        if (!canOrderCheckout || selection == null || branch == null || service == null ||
            selection.amount <= 0 || selection.serverRows.size != selection.lines.size ||
            draft.request.length > MAX_ORDER_REQUEST_LENGTH) {
            personalPayment.report("장바구니, 매장 및 주문 정보를 다시 확인해 주세요.")
            return
        }
        val coupon = selectedCoupon
        val reason = coupon?.let { couponUnavailableReason(it) }
        if (reason != null) {
            personalPayment.report(reason)
            return
        }
        val discount = coupon?.coupons?.discountAmount?.coerceAtMost(selection.amount) ?: 0
        val customerKey = try { repository.tossCustomerKey() } catch (_: Exception) {
            personalPayment.report("결제 정보를 저장할 수 없어요. 다시 시도해 주세요.")
            return
        }
        val orderName = selection.lines.first().menu.name.take(75) +
            if (selection.lines.size > 1) " 외 ${selection.lines.size - 1}건" else ""
        personalPayment.begin(PendingPersonalPayment(
            idempotencyKey = "pay-" + Uuid.random().toString(),
            storeId = branch.id,
            pickupMode = service.rpcPickupMode,
            requestNote = draft.request.trim(),
            expectedAmount = selection.amount - discount,
            expectedDiscount = discount,
            cartRows = selection.serverRows.toList(),
            userCouponId = coupon?.id,
            orderName = orderName,
            customerKey = customerKey,
        ))
    }

    fun beginTestCheckout(): Boolean {
        if (hasUnresolvedOrder || testOrderBusy || !canOrderCart) return false
        val store = cartCheckoutBranch ?: return false
        val lines = selectedCartItems.toList()
        val ids = lines.mapNotNull { it.serverId }.toSet()
        val rows = serverCartRows.filter { it.id in ids }
        if (hasRemoteCart && (ids.size != lines.size || rows.size != lines.size)) return false
        checkoutSelection = SelectedPersonalCheckout(store.id, lines, rows)
        // After an option edit, revalidate the previously selected coupon against the new subtotal
        // and refresh its ownership/expiry from the server before allowing payment.
        retryCouponId = selectedCoupon?.takeIf { carryCouponAfterCartEdit && canApplyCheckoutCoupon(it) }?.id
        carryCouponAfterCartEdit = false
        selectedCoupon = null
        couponPriceReviewRequired = false
        testOrderReceipt = null
        testOrderError = null
        personalPayment.resetForCheckout()
        return true
    }

    private fun clearPendingTestOrder() {
        repository.savePendingTestOrder(null)
        pendingTestOrder = null
    }

    private fun confirmTestOrder(attempt: PendingTestOrder, result: CreatedOrderResult) {
        testOrderReceipt = TestOrderReceipt(result.orderId, result.totalAmount, attempt.expectedAmount, result.status, result.duplicate)
        clearPendingTestOrder()
        checkoutSelection = null
        selectedCoupon = null
        couponPriceReviewRequired = false
        testOrderError = null
    }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun submitTestOrder(draft: CheckoutDraft) {
        val remote = remoteOrders ?: return
        if (testOrderBusy || cartBusy || personalPayment.unresolved || !testOrdersEnabled || restoredTestOrder.isFailure || testOrderReceipt != null) return

        // On an ambiguous response, use the original attempt. Never replace its key with a new one.
        val existing = pendingTestOrder
        val branch = checkoutBranch
        val service = draft.serviceType
        val attempt = existing ?: run {
            if (expireCheckoutCoupon(requireReview = true) || couponPriceReviewRequired) return
            val selection = checkoutSelection ?: return
            if (!canOrderCheckout || branch == null || service == null || selection.amount <= 0 ||
                selection.serverRows.size != selection.lines.size || draft.request.length > MAX_ORDER_REQUEST_LENGTH) return
            val coupon = selectedCoupon
            val now = couponNow()
            val reason = coupon?.let { couponUnavailableReason(it, now) }
            if (reason != null) {
                if (reason == COUPON_TIME_UNAVAILABLE) expireCheckoutCoupon(now, requireReview = true)
                else testOrderError = reason
                return
            }
            val discount = coupon?.coupons?.discountAmount?.coerceAtMost(selection.amount) ?: 0
            PendingTestOrder(TEST_ORDER_KEY_PREFIX + Uuid.random().toString(), branch.id, service.rpcPickupMode,
                draft.request.trim(), selection.amount - discount, selection.serverRows.toList(), selectedOnly = true,
                userCouponId = coupon?.id, expectedDiscountAmount = discount)
        }

        testOrderBusy = true
        cartBusy = true
        testOrderError = null
        var reloadAfter = false
        try {
            // Recover a lost response before inspecting the cart (the server may already have emptied it).
            if (existing != null) {
                val found = remote.findPersonalOrder(attempt.storeId, attempt.idempotencyKey)
                if (found != null) {
                    confirmTestOrder(attempt, found)
                    reloadAfter = true
                    return
                }
            }

            applyServerCart(remote.loadCart())
            cartReady = true
            loadMenus()
            loadBranches()
            // A selected attempt ignores unrelated cart rows, but a legacy pending attempt
            // must still match the entire cart exactly and use the old RPC.
            val ids = attempt.cartRows.map { it.id }.toSet()
            val orderLines = if (attempt.selectedOnly) cart.filter { it.serverId in ids } else cart.toList()
            val orderBranch = resolveCheckoutBranch(orderLines, branches, selectedBranch)
            val orderAmount = personalCartAmount(orderLines.filter { it.serverDataValid }) ?: 0
            if (!attempt.matches(serverCartRows, orderAmount, orderBranch?.id) ||
                !cartItemsOrderEligible(orderLines) || (existing == null && !checkoutStillMatches())) {
                testOrderError = if (existing != null)
                    "이전 주문 결과를 확인하지 못했고 장바구니가 변경됐어요. 중복 방지를 위해 주문 내역과 DB를 확인해 주세요."
                else "장바구니, 재고 또는 가격이 변경됐어요. 주문 정보를 다시 확인해 주세요."
                return
            }
            if (existing == null) {
                repository.savePendingTestOrder(attempt)
                pendingTestOrder = attempt
            }
            val result = try {
                if (attempt.selectedOnly) remote.createSelectedPersonalOrder(attempt.storeId, attempt.pickupMode,
                    attempt.requestNote, attempt.idempotencyKey, attempt.cartRows, attempt.userCouponId)
                else remote.createPersonalOrder(attempt.storeId, attempt.pickupMode,
                    attempt.requestNote, attempt.idempotencyKey)
            } catch (e: PostgrestRestException) {
                if (e.code == "P0001") {
                    // A PL/pgSQL RAISE EXCEPTION is an explicit transaction rejection.
                    clearPendingTestOrder()
                    testOrderError = when {
                        e.message.orEmpty().contains("재고가 부족") -> "재고가 부족해 주문할 수 없어요. 장바구니 수량을 확인해 주세요."
                        e.message.orEmpty().contains("주문할 수 없는 상태") -> "품절 또는 판매 중지된 메뉴가 있어요."
                        isCouponTimeRejection(e.message, attempt.userCouponId != null) -> {
                            selectedCoupon = null
                            couponPriceReviewRequired = true
                            COUPON_TIME_UNAVAILABLE
                        }
                        e.message.orEmpty().contains("쿠폰") -> {
                            selectedCoupon = null
                            couponPriceReviewRequired = true
                            e.message ?: "쿠폰을 사용할 수 없어요."
                        }
                        e.message.orEmpty().contains("장바구니") -> "장바구니 정보가 변경되었거나 주문할 수 없어요. 다시 확인해 주세요."
                        else -> "서버에서 주문을 거절했어요. 계정과 주문 정보를 다시 확인해 주세요."
                    }
                    reloadAfter = true
                    return
                }
                throw e
            }
            confirmTestOrder(attempt, result)
            reloadAfter = true
        } catch (e: CancellationException) {
            cartReady = false
            throw e
        } catch (_: Exception) {
            testOrderError = if (hasUnresolvedTestOrder)
                "주문 결과를 아직 확인하지 못했어요. 같은 주문으로 다시 확인해 주세요."
            else "주문 정보를 확인하지 못했어요. 다시 시도해 주세요."
            cartReady = false
            cartError = "장바구니를 다시 조회해 주세요."
        } finally {
            try {
                if (reloadAfter) {
                    // The RPC owns cart deletion and stock changes. Never delete based on local assumptions.
                    try {
                        applyServerCart(remote.loadCart())
                        cartReady = true
                        cartError = null
                    } catch (e: CancellationException) {
                        cartReady = false
                        throw e
                    } catch (_: Exception) {
                        cartReady = false
                        cartError = "장바구니를 다시 조회해 주세요."
                    }
                    loadMenus()
                }
            } finally {
                cartBusy = false
                testOrderBusy = false
            }
        }
    }


    private fun applyServerCart(rows: List<ServerCartItem>) {
        val resolved = resolvePersonalServerCart(rows, menus, selectedBranch?.id)
        // Track raw changes even when projected prices look the same.
        // Apply row/selection changes atomically so the cart never renders briefly empty.
        Snapshot.withMutableSnapshot {
            serverCartRows = rows
            if (cart.toList() != resolved) {
                cart.clear()
                cart.addAll(resolved)
            }
            pruneCartSelection()
        }
    }

    /** A store change re-projects the same cart, without moving/deleting server rows. */
    private fun reprojectPersonalCart() {
        if (remoteOrders != null) {
            applyServerCart(serverCartRows)
        } else {
            val resolved = cart.map { projectPersonalCartLine(it, menus, selectedBranch?.id) }
            if (resolved != cart.toList()) Snapshot.withMutableSnapshot {
                cart.clear()
                cart.addAll(resolved)
            }
        }
    }

    suspend fun refreshCart() {
        val remote = remoteOrders ?: return
        if (cartBusy) return
        cartBusy = true
        cartError = null
        try {
            applyServerCart(remote.loadCart())
            cartReady = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cartReady = false
            cartError = "장바구니를 불러오지 못했어요. 다시 시도해 주세요."
        } finally {
            cartBusy = false
        }
    }

    private suspend fun mutateServerCart(action: suspend (OrderRepository) -> Boolean): Boolean {
        val remote = remoteOrders ?: return false
        if (!cartReady || cartBusy || hasUnresolvedOrder) return false
        cartBusy = true
        cartMutating = true
        cartError = null
        try {
            applyServerCart(remote.loadCart())
            if (!action(remote)) {
                cartError = "장바구니 수량, 재고 및 옵션을 확인해 주세요."
                return false
            }
            applyServerCart(remote.loadCart())
            cartReady = true
            return true
        } catch (e: CancellationException) {
            cartReady = false
            cartError = "장바구니 변경 결과를 다시 확인해 주세요."
            throw e
        } catch (_: Exception) {
            cartReady = false
            cartError = "장바구니 변경 결과를 확인하지 못했어요. 다시 조회해 주세요."
            return false
        } finally {
            cartMutating = false
            cartBusy = false
        }
    }

    suspend fun addConfiguredToCartSynced(
        menu: MenuItem, options: MenuOptions, quantity: Int, preferredServerId: String? = null,
    ): Boolean {
        val added = if (remoteOrders == null) addConfiguredToCart(menu, options, quantity)
        else mutateServerCart { remote ->
            val current = menus.firstOrNull { it.id == menu.id } ?: return@mutateServerCart false
            if (quantity !in 1..MAX_CART_QUANTITY || !validMenuOptions(current, options) ||
                quantity > remainingStock(current)) return@mutateServerCart false
            val matching = cart.filter {
                it.menu.id == current.id && it.options == options && it.serverDataValid && it.cartStoreBlock == null
            }
            if (matching.sumOf { it.quantity.toLong() } + quantity > MAX_CART_QUANTITY) return@mutateServerCart false
            val line = if (preferredServerId != null) {
                matching.firstOrNull { it.serverId == preferredServerId } ?: return@mutateServerCart false
            } else matching.firstOrNull()
            val price = current.price + options.extraPrice
            if (line == null) remote.insertCartItem(current.id, options, quantity, price)
            else {
                val previous = serverCartRows.first { it.id == line.serverId }
                remote.updateCartItem(previous, line.quantity + quantity, price)
            }
            true
        }
        // Quantity changes on an existing row are already visible; announce a new add only.
        if (added && preferredServerId == null) showFeedback("장바구니에 추가되었습니다.")
        return added
    }

    /** Editing is allowed at full stock: the original row will be replaced, not added again. */
    fun cartOptionEditEligible(item: ConfiguredCartItem): Boolean =
        cartEditEligible && !testOrderBusy && item.serverDataValid && item.cartStoreBlock == null &&
            (remoteOrders == null || item.serverId != null) && canOrderMenu(item.menu) &&
            validMenuOptions(item.menu, item.options)

    private fun currentCartEditLine(original: ConfiguredCartItem): ConfiguredCartItem? =
        cart.firstOrNull { sameCartEditLine(original, it) }?.takeIf { cartOptionEditEligible(it) }

    fun cartOptionEditMenu(original: ConfiguredCartItem): MenuItem? = currentCartEditLine(original)?.menu

    fun cartOptionEditQuantityLimit(original: ConfiguredCartItem, options: MenuOptions): Int {
        val current = currentCartEditLine(original) ?: return 0
        val source = menus.firstOrNull { it.id == current.sourceMenuId } ?: return 0
        if (!validMenuOptions(source, options)) return 0
        return cartOptionEditLimit(current, cart, options)
    }

    suspend fun editConfiguredCartItem(
        original: ConfiguredCartItem, options: MenuOptions, quantity: Int,
    ): Boolean {
        if (!canEditCart || testOrderBusy) return false
        var finalKey: String? = null
        var keepSelected = false
        fun plan(): CartOptionEditPlan? {
            val current = currentCartEditLine(original) ?: return null
            if (quantity !in 1..cartOptionEditQuantityLimit(original, options)) return null
            return planCartOptionEdit(current, cart, options, quantity)
        }
        fun recordSelection(plan: CartOptionEditPlan) {
            finalKey = plan.result.key
            keepSelected = plan.original.key !in uncheckedCartKeys ||
                (plan.target != null && plan.target.key !in uncheckedCartKeys)
        }
        val saved = if (remoteOrders == null) {
            val plan = plan() ?: return false
            recordSelection(plan)
            val index = cart.indexOfFirst { it.key == plan.original.key }
            if (plan.target == null) cart[index] = plan.result
            else {
                val targetIndex = cart.indexOfFirst { it.key == plan.target.key }
                cart[targetIndex] = plan.result
                cart.removeAt(index)
            }
            saveCart()
            true
        } else mutateServerCart { remote ->
            val plan = plan() ?: return@mutateServerCart false
            val source = serverCartRows.singleOrNull { it.id == plan.original.serverId }
                ?: return@mutateServerCart false
            recordSelection(plan)
            if (plan.target == null) {
                remote.updateCartItem(source, plan.quantity, plan.unitPrice, plan.options)
            } else {
                val target = serverCartRows.singleOrNull { it.id == plan.target.serverId }
                    ?: return@mutateServerCart false
                // Merge needs two writes without a server transaction. Only remove the source
                // after the destination update is confirmed. Reconcile ambiguous delete results.
                val updated = remote.updateCartItem(target, plan.savedQuantity, plan.unitPrice)
                try {
                    remote.removeCartItem(source)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val latest = remote.loadCart()
                    val currentSource = latest.singleOrNull { it.id == source.id }
                    val currentTarget = latest.singleOrNull { it.id == target.id }
                    if (currentSource == null && currentTarget == updated) {
                        // The delete succeeded on the server but its response was lost.
                    } else {
                        // Compensate only if both exact rows still match our observations.
                        if (currentSource == source && currentTarget == updated) {
                            remote.updateCartItem(updated, target.quantity, target.unitPrice)
                        }
                        throw e
                    }
                }
            }
            true
        }
        if (saved) {
            finalKey?.let { key ->
                uncheckedCartKeys = if (keepSelected) uncheckedCartKeys - key else uncheckedCartKeys + key
                pruneCartSelection()
            }
            val couponRemoved = refreshCheckoutAfterCartEdit()
            showFeedback(if (couponRemoved) "옵션 변경이 완료되었습니다. 주문 금액 또는 조건이 변경되어 쿠폰이 해제되었어요."
                else "옵션 변경이 완료되었습니다.")
        }
        return saved
    }

    private fun refreshCheckoutAfterCartEdit(): Boolean {
        val previousCoupon = selectedCoupon
        // A new review is required; never mutate or reuse an in-flight payment attempt.
        val store = cartCheckoutBranch
        val lines = selectedCartItems.toList()
        val ids = lines.mapNotNull { it.serverId }.toSet()
        val rows = serverCartRows.filter { it.id in ids }
        checkoutSelection = if (store != null && cartOrderEligible &&
            (!hasRemoteCart || (ids.size == lines.size && rows.size == lines.size)))
            SelectedPersonalCheckout(store.id, lines, rows) else null
        retryCouponId = null
        selectedCoupon = previousCoupon?.takeIf { checkoutSelection != null && canApplyCheckoutCoupon(it) }
        carryCouponAfterCartEdit = selectedCoupon != null
        couponPriceReviewRequired = false
        return previousCoupon != null && selectedCoupon == null
    }

    /** Reorder always reviews current catalog, current store and the complete current cart. */
    internal val canPreparePersonalReorder: Boolean get() =
        canUseMemberFeatures && remoteOrders != null && !hasUnresolvedOrder && !cartBusy

    private suspend fun refreshPersonalReorderPlan(remote: OrderRepository, order: HistoryOrder): PersonalReorderPlan? {
        loadBranches()
        loadMenus()
        applyServerCart(remote.loadCart())
        cartReady = true
        cartError = null
        val branch = selectedBranch ?: return null
        if (!menuCatalogLoaded || isLoadingMenus || isLoadingBranches ||
            menuLoadError != null || branchLoadError != null) return null
        return planPersonalReorder(order, menus, branch, cart.toList())
    }

    internal suspend fun preparePersonalReorder(order: HistoryOrder): PersonalReorderPlan? {
        val remote = remoteOrders ?: return null
        if (!canPreparePersonalReorder || !order.canReorderPersonal) return null
        cartBusy = true
        try {
            return refreshPersonalReorderPlan(remote, order)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cartReady = false
            cartError = "장바구니를 다시 조회해 주세요."
            return null
        } finally {
            cartBusy = false
        }
    }

    internal suspend fun confirmPersonalReorder(order: HistoryOrder, reviewed: PersonalReorderPlan): PersonalReorderResult {
        val remote = remoteOrders ?: return PersonalReorderResult.Failed("장바구니를 이용할 수 없어요.")
        if (!canPreparePersonalReorder || !order.canReorderPersonal || reviewed.orderId != order.id ||
            reviewed.availableLines.isEmpty()) return PersonalReorderResult.Failed("현재 장바구니 상태를 다시 확인해 주세요.")
        cartBusy = true
        cartMutating = true
        var writeStarted = false
        try {
            val fresh = refreshPersonalReorderPlan(remote, order)
                ?: return PersonalReorderResult.Failed("매장과 메뉴 정보를 다시 확인해 주세요.")
            // A changed store, price, option or availability must be reviewed again first.
            if (fresh != reviewed) return PersonalReorderResult.Changed(fresh)
            val groups = fresh.availableLines.groupBy { it.targetMenuId to it.options }
            // Each variant is written only once. Use the same projected-row matching and
            // optimistic server-row checks as adding from menu detail.
            for ((variant, lines) in groups) {
                val menuId = requireNotNull(variant.first)
                val options = requireNotNull(variant.second)
                val quantity = lines.sumOf { it.quantity }
                val unitPrice = requireNotNull(lines.first().unitPrice)
                val existing = cart.firstOrNull {
                    it.menu.id == menuId && it.options == options && it.serverDataValid && it.cartStoreBlock == null
                }
                writeStarted = true
                if (existing == null) remote.insertCartItem(menuId, options, quantity, unitPrice)
                else {
                    val previous = serverCartRows.first { it.id == existing.serverId }
                    remote.updateCartItem(previous, existing.quantity + quantity, unitPrice)
                }
            }
            applyServerCart(remote.loadCart())
            cartReady = true
            cartError = null
            return PersonalReorderResult.Added(fresh.quantity, fresh.unavailableLines.size)
        } catch (e: CancellationException) {
            if (writeStarted) {
                cartReady = false
                cartError = "장바구니 변경 결과를 다시 확인해 주세요."
            }
            throw e
        } catch (_: Exception) {
            // The existing cart API is per-row, not a batch transaction. Never retry
            // an ambiguous multi-row add automatically or claim it completely succeeded.
            cartReady = false
            cartError = "장바구니 변경 결과를 다시 확인해 주세요."
            if (writeStarted) {
                try {
                    applyServerCart(remote.loadCart())
                    cartReady = true
                    cartError = null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep the refresh-required state.
                }
            }
            return PersonalReorderResult.Failed(
                if (writeStarted) "일부 메뉴가 담겼을 수 있어요. 장바구니를 확인해 주세요."
                else "매장과 메뉴 정보를 확인하지 못했어요. 다시 시도해 주세요.",
                mayHaveChangedCart = writeStarted,
            )
        } finally {
            cartMutating = false
            cartBusy = false
        }
    }

    /** Decrement only. A transition to zero always requires explicit deletion confirmation. */
    suspend fun removeConfiguredFromCartSynced(item: ConfiguredCartItem): Boolean {
        if (!canEditCart) return false
        if (remoteOrders == null) {
            val current = cart.firstOrNull { it.key == item.key } ?: return false
            if (current.quantity <= 1) return false
            removeConfiguredFromCart(current)
            return true
        }
        val id = item.serverId ?: return false
        return mutateServerCart { remote ->
            val previous = serverCartRows.firstOrNull { it.id == id } ?: return@mutateServerCart false
            val line = cart.firstOrNull { it.serverId == id } ?: return@mutateServerCart false
            if (!item.serverDataValid || !line.serverDataValid || item.sourceMenuId != line.sourceMenuId ||
                item.options != line.options || previous.quantity <= 1) return@mutateServerCart false
            // A different device may have reduced the quantity to one since the UI was drawn.
            // In that case never delete silently; render the latest cart for confirmation.
            remote.updateCartItem(previous, previous.quantity - 1, line.unitPrice)
            true
        }
    }

    /** Delete the confirmed option row, not every row for the same menu. */
    suspend fun deleteConfiguredFromCartSynced(item: ConfiguredCartItem): Boolean {
        if (!canEditCart) return false
        if (remoteOrders == null) {
            val index = cart.indexOfFirst { it.key == item.key }
            if (index >= 0) {
                cart.removeAt(index)
                saveCart()
            }
            return true
        }
        val id = item.serverId ?: return false
        return mutateServerCart { remote ->
            val previous = serverCartRows.firstOrNull { it.id == id } ?: return@mutateServerCart true
            val line = cart.firstOrNull { it.serverId == id } ?: return@mutateServerCart false
            if (previous.menuId != item.sourceMenuId || item.serverDataValid != line.serverDataValid ||
                (line.serverDataValid && item.options != line.options)) return@mutateServerCart false
            remote.removeCartItem(previous)
            true
        }
    }
    /** Bulk deletion uses existing per-row DELETE, never clears or updates unconfirmed rows. */
    suspend fun deleteCartItemsSynced(items: List<ConfiguredCartItem>, unavailableOnly: Boolean): Boolean {
        if (!canEditCart || items.isEmpty() || items.map { it.key }.distinct().size != items.size) return false
        val requested = items.associateBy { it.key }
        fun currentTargets(): List<ConfiguredCartItem>? {
            val current = cart.filter { it.key in requested }
            if (current.size != requested.size || current.any { line ->
                val before = requested.getValue(line.key)
                before.sourceMenuId != line.sourceMenuId || before.options != line.options ||
                    before.quantity != line.quantity || before.unitPrice != line.unitPrice ||
                    before.serverDataValid != line.serverDataValid
            }) return null
            if (unavailableOnly) {
                val unavailableKeys = unavailableCartItems.map { it.key }.toSet()
                if (current.any { it.key !in unavailableKeys }) return null
            }
            return current
        }
        val current = currentTargets() ?: run {
            cartError = "삭제할 메뉴 정보가 변경되었어요. 다시 선택해 주세요."
            return false
        }
        if (remoteOrders == null) {
            cart.removeAll { it.key in requested }
            saveCart()
            return true
        }
        val ids = current.mapNotNull { it.serverId }.toSet()
        val expected = serverCartRows.filter { it.id in ids }
        if (ids.size != items.size || expected.size != items.size) return false
        val expectedStoreId = selectedBranch?.id
        val success = mutateServerCart { remote ->
            if (selectedBranch?.id != expectedStoreId || currentTargets() == null ||
                !sameSelectedServerRows(expected, serverCartRows)) return@mutateServerCart false
            // Preflight every target before deleting any. A network failure can still
            // interrupt the multi-request list; the existing mutation guard forces a refresh.
            for (row in expected) remote.removeCartItem(row)
            true
        }
        if (!success) {
            if (cartReady) cartError = "삭제할 메뉴 정보가 변경되었어요. 다시 선택해 주세요."
            else {
                refreshCart()
                if (cartReady) cartError = "일부 메뉴가 삭제되었을 수 있어요. 남은 항목을 확인해 주세요."
            }
        }
        return success
    }

    var menuDetail by mutableStateOf<MenuItem?>(null)
    val groups = mutableStateListOf<Group>().apply { addAll(repository.loadGroups(menus)) }

    val filteredMenus: List<MenuItem>
        get() = menus.filter {
            it.visibleInCatalog && (it.storeId == null || it.storeId == selectedBranch?.id) &&
                it.categoryId == selectedCategoryId
        }

    fun searchMenus(query: String): List<MenuItem> {
        val term = query.trim()
        if (term.isEmpty()) return emptyList()
        return menus.filter {
            it.visibleInCatalog && (it.storeId == null || it.storeId == selectedBranch?.id) &&
                it.name.contains(term, ignoreCase = true)
        }
    }

    // ---- 찜 목록 (실계정은 서버 데이터만 사용) ----
    var favoriteTab by mutableStateOf(FavoriteTab.MENU)
    private val favoriteMenuIds = mutableStateListOf<String>()
    private val favoriteCatalogMenus = mutableStateListOf<MenuItem>()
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
        if (remoteOrders == null) cart.addAll(repository.loadCart(menus).map { projectPersonalCartLine(it, menus, selectedBranch?.id) })
    }

    val favoriteMenus: List<MenuItem>
        get() = (if (remoteFavorites != null) favoriteCatalogMenus.toList()
            else menus.filter { it.favoriteCatalogKey in favoriteMenuIds }.distinctBy { it.favoriteCatalogKey })
            .map { common ->
                // Only use the selected branch's actual sellable/stock row for ordering.
                menus.firstOrNull { it.favoriteCatalogKey == common.favoriteCatalogKey &&
                    it.storeId == selectedBranch?.id } ?: common
            }

    fun favoriteMenuAtSelectedStore(menu: MenuItem): Boolean =
        menus.any { it.id == menu.id && (it.storeId == selectedBranch?.id ||
            (remoteFavorites == null && it.storeId == null)) }

    val favoriteBranches: List<Branch> get() = branches.filter { isBranchFavorite(it.id) }

    private fun favoriteKeyForMenu(id: String): String? =
        (menus.firstOrNull { it.id == id } ?: favoriteCatalogMenus.firstOrNull { it.id == id })?.favoriteCatalogKey

    fun isMenuFavorite(id: String): Boolean = favoriteKeyForMenu(id)?.let { it in favoriteMenuIds } == true
    fun isBranchFavorite(id: String) = id in favoriteBranchIds

    fun toggleMenuFavorite(id: String) {
        if (!canUseMemberFeatures || !menuCatalogLoaded || isLoadingMenus) return
        val catalogKey = favoriteKeyForMenu(id) ?: return
        if (remoteFavorites != null) {
            if (menus.any { it.id == id && it.catalogId == catalogKey } ||
                favoriteCatalogMenus.any { it.id == id }) changeRemoteFavorite(FavoriteTarget.MENU, catalogKey)
            return
        }
        if (!favoriteMenuIds.remove(catalogKey)) favoriteMenuIds.add(catalogKey)
        repository.saveFavoriteMenuIds(favoriteMenuIds)
        showFavoriteFeedback(catalogKey in favoriteMenuIds)
    }

    fun toggleBranchFavorite(id: String) {
        if (!canUseMemberFeatures || isLoadingBranches || branchLoadError != null) return
        if (remoteFavorites != null) {
            if (branches.any { it.id == id }) changeRemoteFavorite(FavoriteTarget.STORE, id)
            return
        }
        if (branches.none { it.id == id } && id !in favoriteBranchIds) return
        if (!favoriteBranchIds.remove(id)) favoriteBranchIds.add(id)
        repository.saveFavoriteBranchIds(favoriteBranchIds)
        showFavoriteFeedback(id in favoriteBranchIds)
    }

    private fun showFavoriteFeedback(selected: Boolean) {
        showFeedback(if (selected) "찜 목록에 추가되었습니다." else "찜 목록에서 삭제되었습니다.")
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
        favoriteCatalogMenus.clear()
        favoriteCatalogMenus.addAll(snapshot.catalogMenus)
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
                    val selected = if (target == FavoriteTarget.MENU) id in favoriteMenuIds else isBranchFavorite(id)
                    remote.setFavorite(target, id, !selected)
                    val confirmed = remote.load()
                    check(confirmed.contains(target, id) == !selected)
                    applyFavorites(confirmed)
                    showFavoriteFeedback(!selected)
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
    fun isMenuInCart(menuId: String): Boolean = cartReady && cart.any { it.menu.id == menuId && it.cartStoreBlock == null && it.serverDataValid && it.quantity > 0 }

    val cartCount: Int get() = cart.sumOf { it.quantity.coerceIn(0, MAX_CART_QUANTITY) }
    val cartTotal: Int get() = cart.filter { it.serverDataValid }.sumOf { it.lineTotal }

    fun addToCart(menu: MenuItem) {
        addConfiguredToCart(menu, defaultMenuOptions(menu), 1)
    }

    /** Catalog status is a UI guard only. The future order API must validate again. */
    fun canOrderMenu(menu: MenuItem): Boolean {
        if (!menuCatalogLoaded || isLoadingMenus || menuLoadError != null ||
            isLoadingBranches || branchLoadError != null) return false
        val current = menus.firstOrNull { it.id == menu.id } ?: return false
        val store = selectedBranch ?: return false
        if (current.storeId != null && current.storeId != store.id ||
            current.exclusiveStoreId != null && current.exclusiveStoreId != store.id) return false
        return current.canSupply(1) && store.isOpen
    }

    fun remainingStock(menu: MenuItem): Int {
        if (!canOrderMenu(menu)) return 0
        val current = menus.firstOrNull { it.id == menu.id } ?: return 0
        val stock = current.stockQuantity ?: return MAX_CART_QUANTITY
        val alreadyInCart = cart.filter { it.menu.id == current.id && it.cartStoreBlock == null }.sumOf { it.quantity.coerceAtLeast(0).toLong() }
        return (stock - alreadyInCart).coerceIn(0L, MAX_CART_QUANTITY.toLong()).toInt()
    }

    fun cartAddEligible(menu: MenuItem): Boolean = !hasUnresolvedOrder && cartReady && remainingStock(menu) > 0
    fun canAddMenu(menu: MenuItem): Boolean = !cartBusy && cartAddEligible(menu)

    fun cartExclusiveNotice(item: ConfiguredCartItem): String? = item.menu.exclusiveStoreId?.let { id ->
        val name = branches.firstOrNull { it.id == id }?.name ?: "지정 지점"
        "${name} 전용 메뉴로 타 지점 이용 시 주문 불가합니다."
    }

    fun cartItemOrderProblem(item: ConfiguredCartItem, orderItems: List<ConfiguredCartItem> = listOf(item)): String? {
        if (!item.serverDataValid || item.quantity !in 1..MAX_CART_QUANTITY)
            return "메뉴 또는 옵션 정보를 확인해 주세요."
        when (item.cartStoreBlock) {
            CartStoreBlock.NO_STORE -> return "주문 지점을 선택해 주세요."
            CartStoreBlock.EXCLUSIVE_OTHER_STORE -> return cartExclusiveNotice(item) ?: "현재 지점에서 주문할 수 없는 전용 메뉴입니다."
            CartStoreBlock.NOT_SOLD_AT_STORE -> return "현재 선택한 지점에서는 판매하지 않는 메뉴입니다."
            CartStoreBlock.INVALID_MAPPING -> return "현재 지점의 메뉴 정보를 확인할 수 없습니다."
            CartStoreBlock.INVALID_OPTIONS -> return "현재 지점에서 선택한 옵션을 이용할 수 없습니다."
            null -> Unit
        }
        if (isLoadingMenus || isLoadingBranches || menuLoadError != null || branchLoadError != null)
            return "최신 메뉴와 매장 정보를 확인해 주세요."
        val current = menus.firstOrNull { it.id == item.menu.id } ?: return "메뉴 정보를 확인할 수 없습니다."
        if (selectedBranch?.isOpen != true) return "현재 선택한 지점에서 주문할 수 없습니다."
        if (!canOrderMenu(current)) return when (current.availabilityLabel) {
            "품절" -> "현재 지점에서 품절된 메뉴입니다."
            "판매 중지" -> "현재 지점에서 판매 중지된 메뉴입니다."
            else -> "현재 지점에서 주문할 수 없는 메뉴입니다."
        }
        if (!validMenuOptions(current, item.options)) return "현재 지점에서 선택한 옵션을 이용할 수 없습니다."
        return selectedQuantityProblem(item, current, orderItems)
    }

    // Bulk unavailable removal excludes transient failures, a closed store, and aggregate
    // stock conflicts between otherwise valid rows. Those can be corrected without deletion.
    val unavailableCartItems: List<ConfiguredCartItem> get() {
        if (!cartReady || !menuCatalogLoaded || isLoadingMenus || isLoadingBranches ||
            menuLoadError != null || branchLoadError != null || selectedBranch == null) return emptyList()
        return cart.filter { item ->
            if (!item.serverDataValid || item.quantity !in 1..MAX_CART_QUANTITY) return@filter true
            if (item.cartStoreBlock != null) return@filter item.cartStoreBlock != CartStoreBlock.NO_STORE
            val current = menus.firstOrNull { it.id == item.menu.id } ?: return@filter false
            !validMenuOptions(current, item.options) ||
                current.availabilityLabel in setOf("품절", "판매 중지", "주문 불가")
        }
    }

    private fun cartItemsOrderEligible(items: List<ConfiguredCartItem>): Boolean =
        cartReady && items.isNotEmpty() && resolveCheckoutBranch(items, branches, selectedBranch) != null &&
            (personalCartAmount(items) ?: 0) > 0 &&
            items.all { cartItemOrderProblem(it, items) == null }

    val cartOrderEligible: Boolean get() = cartItemsOrderEligible(selectedCartItems)
    val canOrderCart: Boolean get() = !hasUnresolvedOrder && !cartBusy && cartOrderEligible
    val cartCheckoutBranch: Branch? get() = resolveCheckoutBranch(selectedCartItems, branches, selectedBranch)

    fun addConfiguredToCart(menu: MenuItem, options: MenuOptions, quantity: Int): Boolean {
        if (remoteOrders != null) return false
        if (!canOrderMenu(menu) || quantity > remainingStock(menu)) return false
        val current = menus.firstOrNull { it.id == menu.id } ?: return false
        if (!validMenuOptions(current, options) || quantity !in 1..MAX_CART_QUANTITY) return false
        val line = ConfiguredCartItem(current, options, quantity)
        val i = cart.indexOfFirst { it.menu.id == current.id && it.options == options && it.serverDataValid && it.cartStoreBlock == null }
        val newQuantity = (if (i >= 0) cart[i].quantity else 0) + quantity
        if (newQuantity > MAX_CART_QUANTITY) return false
        if (i >= 0) cart[i] = cart[i].copy(quantity = newQuantity)
        else cart.add(line)
        saveCart()
        return true
    }

    fun removeConfiguredFromCart(item: ConfiguredCartItem) {
        if (remoteOrders != null) return
        val i = cart.indexOfFirst { it.key == item.key }
        if (i < 0) return
        if (cart[i].quantity > 1) cart[i] = cart[i].copy(quantity = cart[i].quantity - 1)
        else cart.removeAt(i)
        saveCart()
    }

    fun removeFromCart(menu: MenuItem) {
        if (remoteOrders != null) return
        val i = cart.indexOfFirst { it.menu.id == menu.id }
        if (i < 0) return
        if (cart[i].quantity > 1) cart[i] = cart[i].copy(quantity = cart[i].quantity - 1)
        else cart.removeAt(i)
        saveCart()
    }

    fun clearCart() {
        if (remoteOrders != null) return
        cart.clear()
        saveCart()
    }

    private fun saveCart() {
        pruneCartSelection()
        if (remoteOrders == null && menuCatalogLoaded) repository.saveCart(cart)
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
