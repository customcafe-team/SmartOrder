package com.cafeorder.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.cafeorder.app.shared.generated.resources.Res
import com.cafeorder.app.shared.generated.resources.siso_splash_logo
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Column
import com.cafeorder.app.ui.store.FavoriteSyncStatus
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.auth.AuthScreen
import com.cafeorder.app.ui.profile.SettingsScreen
import com.cafeorder.app.ui.profile.MembershipGradeScreen
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CancellationException
import com.cafeorder.app.data.rememberCafeLocalStore
import com.cafeorder.app.data.remote.CafeSupabaseConfig
import com.cafeorder.app.repository.LocalCafeRepository
import com.cafeorder.app.repository.CafeAuthRepository
import com.cafeorder.app.data.ObserveBranchLocation
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.cafeorder.app.navigation.Route
import com.cafeorder.app.ui.branch.BranchSelectScreen
import com.cafeorder.app.ui.group.GroupDetailScreen
import com.cafeorder.app.ui.group.GroupSettingsScreen
import com.cafeorder.app.ui.group.GroupMembershipFormScreen
import com.cafeorder.app.ui.main.CartScreen
import com.cafeorder.app.ui.main.CartSyncStatus
import com.cafeorder.app.ui.main.CheckoutScreen
import com.cafeorder.app.ui.main.CheckoutCouponScreen
import com.cafeorder.app.ui.main.PaymentScreen
import com.cafeorder.app.model.TossPaymentPresenter
import com.cafeorder.app.model.CheckoutDraft
import com.cafeorder.app.model.OrderHistory
import com.cafeorder.app.model.OrderHistoryFilter
import com.cafeorder.app.model.TrackedOrders
import com.cafeorder.app.model.NotificationKind
import com.cafeorder.app.model.kind
import com.cafeorder.app.ui.profile.OrderHistoryScreen
import com.cafeorder.app.ui.profile.OrderDetailScreen
import com.cafeorder.app.ui.profile.MemberAccessScreen
import com.cafeorder.app.ui.main.MainScreen
import com.cafeorder.app.ui.menu.MenuSearchScreen
import com.cafeorder.app.ui.menu.SeasonalBannerDetailScreen
import com.cafeorder.app.ui.profile.CouponsScreen
import com.cafeorder.app.ui.menu.MenuDetailScreen
import com.cafeorder.app.ui.menu.MenuDetailWindowState
import com.cafeorder.app.ui.menu.LocalMenuDetailWindow
import com.cafeorder.app.ui.menu.LocalMenuDetailHost
import com.cafeorder.app.ui.menu.LocalMenuDetailTopInset
import com.cafeorder.app.ui.main.CustomerBottomBar
import com.cafeorder.app.ui.theme.AppTheme
import com.cafeorder.app.ui.theme.SplashPaper
import com.cafeorder.app.ui.components.PageMotion
import com.cafeorder.app.ui.components.CafeInteractionHost
import com.cafeorder.app.ui.components.PageMotionDirection
import com.cafeorder.app.ui.staff.StaffDashboard
import com.cafeorder.app.ui.staff.AccountVerificationScreen
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.groupSessionTarget
import com.cafeorder.app.model.NotificationInbox
import kotlinx.coroutines.launch

@Composable
fun App(paymentPresenter: TossPaymentPresenter? = null) {
    AppTheme {
        var showSplash by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(1500L)
            showSplash = false
        }
        val storage = rememberCafeLocalStore()
        val auth = remember { CafeAuthRepository.instance }
        val sessionStatus = auth?.sessionStatus?.collectAsState()?.value
        val user = (sessionStatus as? SessionStatus.Authenticated)?.session?.user
        val userId = user?.id
        val favoriteScope = rememberCoroutineScope()
        val state = remember(storage, userId) {
            AppState(LocalCafeRepository.forAccount(storage, userId), fetchRemoteMenus = {
                checkNotNull(auth) { "Supabase configuration missing" }.loadMenus()
            }, fetchRemoteBranches = {
                checkNotNull(auth) { "Supabase configuration missing" }.loadStores()
            }, remoteFavorites = userId?.let { checkNotNull(auth).favoritesFor(it) },
                favoriteScope = favoriteScope,
                remoteOrders = userId?.let { checkNotNull(auth).ordersFor(it) },
                testOrdersEnabled = CafeSupabaseConfig.testOrdersEnabled,
                tossPaymentsEnabled = CafeSupabaseConfig.tossPaymentsEnabled,
                tossClientKey = CafeSupabaseConfig.tossClientKey)
        }
        DisposableEffect(state) {
            onDispose { state.cancelFavoriteRequests() }
        }
        var profile by remember(userId) { mutableStateOf<AccountProfile?>(null) }
        var profileAvatar by remember(userId) { mutableStateOf<ByteArray?>(null) }
        var avatarLoading by remember(userId) { mutableStateOf(false) }
        var profileLoading by remember(userId) { mutableStateOf(userId != null) }
        var profileError by remember(userId) { mutableStateOf(false) }
        var profileRetry by remember(userId) { mutableStateOf(0) }
        LaunchedEffect(userId, profileRetry) {
            if (userId != null && auth != null) {
                profileLoading = true
                profileError = false
                try {
                    profile = auth.loadOwnProfile(userId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    profile = null
                    profileError = true
                } finally {
                    profileLoading = false
                }
            }
        }
        val staffProfile = profile?.takeIf { it.id == userId && it.isActiveStaff }
        val customerReady = userId == null || (profile?.id == userId && profile?.isActiveCustomer == true && !profileLoading)
        val notificationController = remember(userId, customerReady, auth) {
            if (userId != null && customerReady && auth != null)
                NotificationController(auth.notificationsFor(userId), userId,
                    onReadAllConfirmed = { state.showFeedback("모든 알림을 읽음 처리했습니다.") })
            else null
        }
        val groupDirectory = remember(userId, customerReady, auth) {
            if (userId != null && customerReady && auth != null)
                GroupDirectoryController(auth.groupsFor(userId), userId)
            else null
        }
        val groupActivity = remember(userId, customerReady, auth, storage) {
            if (userId != null && customerReady && auth != null)
                GroupActivityController(auth.groupRoomFor(userId), LocalCafeRepository.forAccount(storage, userId), userId)
            else null
        }
        var groupNotificationError by remember(userId) { mutableStateOf<String?>(null) }
        var groupNotificationOpening by remember(userId) { mutableStateOf(false) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(notificationController, lifecycle) {
            if (notificationController != null) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    notificationController.run()
                }
            }
        }
        LaunchedEffect(state, state.currentTab, state.tabSelectionVersion, customerReady) {
            if (customerReady && userId != null && (!state.favoritesReady || state.currentTab == MainTab.STORE ||
                    (state.currentTab == MainTab.MENU && state.tabSelectionVersion > 0))) {
                state.refreshFavorites()
            }
        }
        LaunchedEffect(state, sessionStatus == SessionStatus.Initializing, customerReady) {
            if (customerReady && sessionStatus != SessionStatus.Initializing) {
                state.loadBranches()
            }
        }
        val backStack = remember { mutableStateListOf<Route>(Route.Main) }
        val entryIds = remember { mutableStateListOf(0L) }
        var nextEntryId by remember { mutableStateOf(0L) }
        var pageDirection by remember { mutableStateOf(PageMotionDirection.FORWARD) }
        LaunchedEffect(notificationController, backStack.last(), state.currentTab, state.tabSelectionVersion) {
            if (backStack.last() == Route.Main && state.currentTab == MainTab.NOTIFICATIONS)
                notificationController?.requestRefresh()
        }
        // Keep the tracking bar account scoped and refresh only while the main tabs are visible.
        // Order notifications wake it immediately; a lightweight poll covers missed realtime events.
        var trackedOrders by remember(userId, customerReady) { mutableStateOf<TrackedOrders?>(null) }
        val trackingVisible = backStack.last() == Route.Main && state.menuDetail == null
        val latestOrderEvent = (notificationController?.inbox as? NotificationInbox.Ready)
            ?.takeIf { it.ownerId == userId }?.items?.firstOrNull {
                it.kind == NotificationKind.ORDER_RECEIVED ||
                    it.kind == NotificationKind.ORDER_READY ||
                    it.kind == NotificationKind.ORDER_CANCELLED ||
                    it.kind == NotificationKind.PAYMENT_REFUNDED
            }?.id
        LaunchedEffect(userId, customerReady, auth, lifecycle, trackingVisible, latestOrderEvent) {
            if (userId == null || !customerReady || auth == null || !trackingVisible) {
                trackedOrders = null
                return@LaunchedEffect
            }
            val ordersRepository = auth.orderHistoryFor(userId)
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Do not show a previous foreground snapshot as if it were current.
                trackedOrders = null
                while (true) {
                    try {
                        trackedOrders = ordersRepository.loadTrackedOrders()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        trackedOrders = null
                    }
                    delay(15_000L)
                }
            }
        }
        // Refresh on customer catalog/cart entry and store changes. Realtime is a later integration.
        LaunchedEffect(state, sessionStatus == SessionStatus.Initializing, backStack.last(), state.currentTab, state.tabSelectionVersion, state.selectedBranch?.id, customerReady) {
            val route = backStack.last()
            if (customerReady && sessionStatus != SessionStatus.Initializing &&
                (route == Route.BranchSelect || route == Route.MenuSearch || route == Route.Cart || route == Route.Checkout ||
                    (route == Route.Main && (state.currentTab == MainTab.MENU || state.currentTab == MainTab.STORE)))) {
                state.loadMenus()
            }
        }
        // A tab press refreshes the visible catalog/store data without touching cart mutations.
        LaunchedEffect(state, state.tabSelectionVersion, customerReady, sessionStatus == SessionStatus.Initializing) {
            if (state.tabSelectionVersion > 0 && customerReady && sessionStatus != SessionStatus.Initializing &&
                backStack.last() == Route.Main && state.currentTab in setOf(MainTab.MENU, MainTab.STORE)) {
                state.loadBranches()
                if (userId != null) state.refreshCart()
            }
        }
        // Refresh the verified profile on an explicit My tab press, without replacing the
        // customer screen with account verification while a normal read is in progress.
        var profileTabRefreshing by remember(userId) { mutableStateOf(false) }
        LaunchedEffect(state, state.tabSelectionVersion, userId) {
            if (state.tabSelectionVersion > 0 && state.currentTab == MainTab.MY &&
                backStack.last() == Route.Main && userId != null && auth != null &&
                customerReady && !profileLoading) {
                profileTabRefreshing = true
                try {
                    try {
                        auth.loadOwnMembershipProgress(userId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Keep the account available even if membership refresh is unavailable.
                    }
                    profile = auth.loadOwnProfile(userId)
                    profileError = false
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    profile = null
                    profileError = true
                } finally {
                    profileTabRefreshing = false
                }
            }
        }
        val profileAreaVisible = state.currentTab == MainTab.MY || backStack.last() == Route.Settings
        LaunchedEffect(userId, customerReady, auth, if (profileAreaVisible) state.tabSelectionVersion else null) {
            if (userId != null && customerReady && auth != null && profileAreaVisible) {
                avatarLoading = true
                try {
                    profileAvatar = auth.loadOwnAvatar(userId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A photo failure must not sign out the customer or clear a known image.
                } finally {
                    avatarLoading = false
                }
            }
        }
        // Load only the verified customer's cart; staff/guest never use this API.
        LaunchedEffect(state, customerReady, sessionStatus == SessionStatus.Initializing) {
            if (customerReady && sessionStatus != SessionStatus.Initializing && userId != null) state.refreshCart()
        }
        LaunchedEffect(state, customerReady, backStack.last()) {
            if (customerReady && userId != null && backStack.last() == Route.Cart && state.cartReady) state.refreshCart()
        }
        var checkoutDraft by remember(state) { mutableStateOf(CheckoutDraft()) }
        var orderHistory by remember(userId) { mutableStateOf<OrderHistory>(OrderHistory.Loading) }
        var historyFilter by remember(userId) { mutableStateOf(OrderHistoryFilter.ALL) }
        var historyRetry by remember(userId) { mutableStateOf(0) }
        var historyRefreshing by remember(userId) { mutableStateOf(false) }
        val historyRoute = backStack.last()
        val historyVisible = historyRoute == Route.OrderHistory ||
            (historyRoute is Route.OrderDetail && historyRoute.ownerId == userId)
        val latestGroupHistoryEvent = (notificationController?.inbox as? NotificationInbox.Ready)
            ?.takeIf { it.ownerId == userId }?.items?.firstOrNull {
                it.kind == NotificationKind.GROUP_ORDER_CONFIRMED
            }?.id
        LaunchedEffect(userId, customerReady, historyRoute, historyRetry, latestOrderEvent, latestGroupHistoryEvent) {
            if (userId == null || !customerReady || !historyVisible || auth == null) {
                orderHistory = OrderHistory.Loading
                historyRefreshing = false
                return@LaunchedEffect
            }
            historyRefreshing = true
            if (orderHistory !is OrderHistory.Ready) orderHistory = OrderHistory.Loading
            try {
                orderHistory = auth.orderHistoryFor(userId).load()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                orderHistory = OrderHistory.Error
            } finally {
                historyRefreshing = false
            }
        }
        // Recover a pending attempt even when the cart was already cleared by the server.
        LaunchedEffect(state, customerReady) {
            if (userId != null && customerReady && state.hasUnresolvedOrder && backStack.last() != Route.Payment) {
                pageDirection = PageMotionDirection.FORWARD
                backStack.clear()
                entryIds.clear()
                backStack.add(Route.Main)
                entryIds.add(++nextEntryId)
                backStack.add(Route.Payment)
                entryIds.add(++nextEntryId)
            }
        }
        fun push(r: Route) {
            pageDirection = if (r is Route.GroupSettings) PageMotionDirection.SLIDE_FORWARD else PageMotionDirection.FORWARD
            backStack.add(r)
            entryIds.add(++nextEntryId)
        }
        fun pop() {
            if (backStack.size > 1) {
                pageDirection = if (backStack.last() is Route.GroupSettings) PageMotionDirection.SLIDE_BACK else PageMotionDirection.BACK
                backStack.removeAt(backStack.lastIndex)
                entryIds.removeAt(entryIds.lastIndex)
            }
        }
        fun reset(r: Route) {
            pageDirection = PageMotionDirection.TAB
            backStack.clear()
            entryIds.clear()
            backStack.add(r)
            entryIds.add(++nextEntryId)
        }

        fun openAuth() {
            if (auth != null && sessionStatus != SessionStatus.Initializing && userId == null && backStack.last() != Route.Auth) push(Route.Auth)
        }
        fun openSignUp() {
            if (auth != null && sessionStatus != SessionStatus.Initializing && userId == null &&
                backStack.last() != Route.SignUp && backStack.last() != Route.Auth) push(Route.SignUp)
        }
        // Finish auth navigation even when the role gate removes the auth composable.
        LaunchedEffect(userId, staffProfile?.id) {
            if (staffProfile != null) reset(Route.Main)
            else if (userId != null && (backStack.last() == Route.Auth || backStack.last() == Route.SignUp)) pop()
        }
        val accountScope = rememberCoroutineScope()
        var accountSigningOut by remember(userId) { mutableStateOf(false) }
        var accountNotice by remember(userId) { mutableStateOf<String?>(null) }
        fun signOutAccount() {
            if (auth == null || accountSigningOut) return
            accountSigningOut = true
            accountNotice = null
            accountScope.launch {
                try { auth.signOut(); reset(Route.Main) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { accountNotice = "로그아웃하지 못했어요. 다시 시도해 주세요." }
                finally { accountSigningOut = false }
            }
        }
        // Start session/profile initialization while the existing branded splash is shown,
        // rather than displaying a separate permission-check screen on normal startup.
        val waitingForAccount = sessionStatus == SessionStatus.Initializing || (userId != null && profileLoading)
        var slowAccountCheck by remember(waitingForAccount) { mutableStateOf(false) }
        LaunchedEffect(waitingForAccount) {
            if (waitingForAccount) {
                delay(6_000L)
                slowAccountCheck = true
            }
        }
        if (showSplash || (waitingForAccount && !slowAccountCheck)) {
            Surface(Modifier.fillMaxSize(), color = SplashPaper) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(Res.drawable.siso_splash_logo),
                        contentDescription = "siso coffee",
                        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(0.74f),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
            return@AppTheme
        }
        // For a slow/failed profile check keep the original account gate and its
        // sign-out/retry actions. Never expose customer or staff features without verification.
        // Keep staff screens separate from customer navigation and local cart/group state.
        if (userId != null && !customerReady) {
            Surface(Modifier.fillMaxSize()) {
                CafeInteractionHost(state, Modifier.fillMaxSize().safeDrawingPadding(),
                    contentTopInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()) {
                    if (staffProfile != null && !profileLoading && auth != null) {
                        key(userId, staffProfile.staffStoreId) {
                            val staff = remember(staffProfile, auth) { auth.staffFor(staffProfile) }
                            StaffDashboard(staffProfile, user?.email, staff,
                                accountSigningOut, accountNotice, ::signOutAccount)
                        }
                    } else {
                        AccountVerificationScreen(profileLoading, accountSigningOut, accountNotice,
                            onRetry = { profileLoading = true; profileRetry++ }, onSignOut = ::signOutAccount)
                    }
                }
            }
            return@AppTheme
        }
        val roomRoute = backStack.last() as? Route.GroupDetail
        val activeGroupRoom = remember(auth, userId, customerReady, roomRoute) {
            if (auth != null && userId != null && customerReady && roomRoute != null && roomRoute.ownerId == userId)
                GroupRoomController(auth.groupRoomFor(userId), userId, roomRoute.groupId)
            else null
        }
        val recentOrderStoresLoader = remember(auth, userId, customerReady) {
            if (auth != null && userId != null && customerReady) {
                val historyRepository = auth.orderHistoryFor(userId)
                suspend { historyRepository.loadRecentOrderStoreIds() }
            } else null
        }
        // Do not display the demo membership barcode as a real user's barcode.
        if (state.locationEnabled) {
            key(state, state.locationRefreshRequest) { ObserveBranchLocation(state::applyCurrentLocation) }
        }
        val currentRoute = backStack.last()
        val detailWindow = remember { MenuDetailWindowState() }
        val showFavoriteStatus = userId != null && (currentRoute == Route.BranchSelect || currentRoute == Route.MenuSearch ||
            (currentRoute == Route.Main && (state.currentTab == MainTab.MENU ||
                state.currentTab == MainTab.STORE || state.menuDetail != null)))
        val showCartStatus = (currentRoute == Route.Main && (state.currentTab == MainTab.MENU || state.menuDetail != null)) ||
            currentRoute == Route.Checkout || currentRoute == Route.MenuSearch || currentRoute is Route.CartEdit
        val hasTopBanner = (showFavoriteStatus && !state.favoritesBusy && state.favoritesError != null) ||
            (showCartStatus && state.hasRemoteCart && !state.cartBusy && state.cartError != null)
        val isDetailHost = (currentRoute == Route.Main && state.menuDetail != null) ||
            currentRoute == Route.MenuSearch || currentRoute is Route.GroupDetail || currentRoute is Route.SeasonalDetail || currentRoute is Route.CartEdit
        val drawBehindStatus = isDetailHost && detailWindow.isActive(currentRoute) && !hasTopBanner
        val safeInsets = WindowInsets.safeDrawing
        val detailTop = if (drawBehindStatus) safeInsets.asPaddingValues().calculateTopPadding() else 0.dp
        // Only seasonal posters extend behind the bottom system gesture area.
        val posterBottomInset = if (drawBehindStatus && currentRoute is Route.SeasonalDetail)
            safeInsets.asPaddingValues().calculateBottomPadding() else 0.dp
        val rootInsets = if (drawBehindStatus) {
            if (currentRoute is Route.SeasonalDetail) safeInsets.only(WindowInsetsSides.Horizontal)
            else safeInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        } else safeInsets
        CompositionLocalProvider(
            LocalMenuDetailWindow provides detailWindow,
            LocalMenuDetailHost provides currentRoute,
            LocalMenuDetailTopInset provides detailTop,
        ) {
        Surface(Modifier.fillMaxSize()) {
            CafeInteractionHost(
                state, Modifier.fillMaxSize().windowInsetsPadding(rootInsets),
                entryId = entryIds.last(),
                parentEntryId = entryIds.getOrNull(entryIds.lastIndex - 1),
                activeEntryIds = entryIds.toList(),
                contentTopInset = if (drawBehindStatus) 0.dp else safeInsets.asPaddingValues().calculateTopPadding(),
                capturePreview = currentRoute != Route.Auth && currentRoute != Route.SignUp && currentRoute != Route.Payment,
                interceptSystemBack = backStack.size > 1 || (currentRoute == Route.Main && state.menuDetail != null),
            ) {
            Column(Modifier.fillMaxSize()) {
                if (showFavoriteStatus) FavoriteSyncStatus(state)
                if (showCartStatus) CartSyncStatus(state)
                PageMotion(entryIds.last(), pageDirection, Modifier.weight(1f).fillMaxSize(),
                    retainPageState = true, stateOwner = state) {
                    when (val route = backStack.last()) {
                        Route.BranchSelect -> BranchSelectScreen(
                            state,
                            loadRecentOrderStoreIds = recentOrderStoresLoader,
                            onSelected = { state.selectMainTab(MainTab.MENU); reset(Route.Main) },
                            onBack = if (backStack.size > 1) ::pop else null,
                            onOpenFavorites = {
                                if (userId == null) openAuth() else {
                                    state.favoriteTab = FavoriteTab.STORE
                                    state.currentTab = MainTab.STORE
                                    reset(Route.Main)
                                }
                            },
                            onLoginRequired = ::openAuth,
                        )
                        Route.Coupons -> if (auth != null && userId != null && customerReady) {
                            CouponsScreen(
                                ownerId = userId,
                                onBack = ::pop,
                                onLoadCoupons = { auth.loadMyCoupons() },
                                onOpenPastCoupons = { push(Route.PastCoupons(userId)) },
                            )
                        } else {
                            MemberAccessScreen("쿠폰함", userId == null, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        is Route.PastCoupons -> if (auth != null && userId == route.ownerId && customerReady) {
                            CouponsScreen(
                                ownerId = route.ownerId,
                                past = true,
                                onBack = ::pop,
                                onLoadCoupons = { auth.loadPastCoupons(route.ownerId) },
                            )
                        } else {
                            MemberAccessScreen("지난 쿠폰", userId == null, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        is Route.SeasonalDetail -> SeasonalBannerDetailScreen(
                            bannerId = route.bannerId, state = state, onBack = ::pop,
                            onGoOrder = { state.selectMainTab(MainTab.MENU); reset(Route.Main) },
                            bottomInset = posterBottomInset,
                            accountId = userId, accountReady = userId != null && customerReady,
                            authLoading = sessionStatus == SessionStatus.Initializing,
                            onLoginRequired = { if (auth == null) state.showFeedback("로그인 연결을 확인해 주세요.") else openAuth() },
                            onLoadCoupons = { auth?.loadMyCoupons() ?: Result.failure(IllegalStateException("로그인이 필요합니다.")) },
                            onClaimCoupon = { couponId -> auth?.claimCoupon(couponId) ?: Result.failure(IllegalStateException("로그인이 필요합니다.")) },
                        )
                        Route.MenuSearch -> MenuSearchScreen(state,
                            onBack = ::pop, onOpenCart = { push(if (state.hasUnresolvedOrder) Route.Payment else Route.Cart) },
                            onLoginRequired = ::openAuth)
                        Route.Main -> MainScreen(
                            state,
                            auth = auth,
                            sessionStatus = sessionStatus,
                            onOpenCart = { push(if (state.hasUnresolvedOrder) Route.Payment else Route.Cart) },
                            onOpenGroup = { id -> groupDirectory?.let { push(Route.GroupDetail(it.ownerId, id)) } },
                            groupDirectory = groupDirectory,
                            groupActivity = groupActivity,
                            onCreateGroup = { groupDirectory?.let { push(Route.GroupCreate(it.ownerId)) } },
                            onJoinGroup = { groupDirectory?.let { push(Route.GroupJoin(it.ownerId)) } },
                            onChangeBranch = { push(Route.BranchSelect) },
                            onOpenMenuSearch = { state.menuQuery = ""; state.retainSelectedBranch(); push(Route.MenuSearch) },
                            onOpenSeasonalBanner = { bannerId -> push(Route.SeasonalDetail(bannerId)) },
                            onOpenCoupons = { push(Route.Coupons) },
                            accountProfile = profile,
                            profileAvatar = profileAvatar,
                            profileLoading = profileLoading,
                            profileError = profileError,
                            profileRefreshing = profileTabRefreshing,
                            onLoginRequired = ::openAuth,
                            onOpenSettings = { push(Route.Settings) },
                            onOpenNotificationSettings = { push(Route.NotificationSettings) },
                            onOpenMembershipGrade = { if (userId != null && customerReady) push(Route.MembershipGrade(userId)) },
                            onOpenOrderHistory = { if (userId != null) push(Route.OrderHistory) else openAuth() },
                            onSignUpRequired = ::openSignUp,
                            notificationInbox = notificationController?.inbox ?: NotificationInbox.NotConnected,
                            notificationRefreshing = notificationController?.refreshing == true,
                            notificationWriting = notificationController?.writing == true || groupNotificationOpening,
                            notificationNotice = groupNotificationError ?: notificationController?.writeError ?: notificationController?.refreshError,
                            onNotificationRead = notificationController?.let { it::read },
                            onAllNotificationsRead = notificationController?.let { it::readAll },
                            onRetryNotifications = notificationController?.let { { groupNotificationError = null; it.requestRefresh() } },
                            trackedOrders = trackedOrders,
                            onOpenNotificationGroup = if (groupActivity != null && groupDirectory != null && userId != null) {
                                { item: InboxNotification ->
                                    if (!groupNotificationOpening) {
                                        groupNotificationOpening = true
                                        groupNotificationError = null
                                        accountScope.launch {
                                            try {
                                                groupDirectory.refresh()
                                                while (groupDirectory.refreshing) delay(50)
                                                val ids = groupDirectory.directory?.forAccount(userId).orEmpty().map { it.id }.toSet()
                                                val target = groupActivity.resolveNotification(item, ids)
                                                if (backStack.last() == Route.Main && state.currentTab == MainTab.NOTIFICATIONS) {
                                                    if (target != null) push(Route.GroupDetail(userId, target))
                                                    else groupNotificationError = if (groupDirectory.readError != null) {
                                                        "그룹 목록을 불러오지 못했어요. 다시 확인해 주세요."
                                                    } else if (item.groupSessionTarget == null) {
                                                        "이 알림에 연결된 그룹 주문 정보가 없어요. 그룹 탭에서 확인해 주세요."
                                                    } else {
                                                        "그룹방을 찾을 수 없어요. 가입 상태를 확인해 주세요."
                                                    }
                                                }
                                            } catch (e: CancellationException) { throw e }
                                            catch (_: Exception) { groupNotificationError = "그룹방을 열지 못했어요. 다시 시도해 주세요." }
                                            finally { groupNotificationOpening = false }
                                        }
                                    }
                                }
                            } else null,
                            onOpenNotificationOrder = userId?.takeIf { customerReady }?.let { owner ->
                                { orderId: String -> push(Route.OrderDetail(owner, orderId)) }
                            },
                        )
                        Route.Auth -> if (auth != null) AuthScreen(auth, onBack = ::pop, onAuthenticated = { if (backStack.last() == Route.Auth || backStack.last() == Route.SignUp) pop() })
                        Route.SignUp -> if (auth != null) AuthScreen(auth, onBack = ::pop, onAuthenticated = { if (backStack.last() == Route.Auth || backStack.last() == Route.SignUp) pop() }, startInSignUp = true)
                        Route.Settings -> SettingsScreen(
                            state, sessionStatus, profile, profileLoading, profileError,
                            onBack = ::pop, onRetry = { profileRetry++ }, onLoginRequired = ::openAuth,
                            signingOut = accountSigningOut, signOutNotice = accountNotice, onSignOut = ::signOutAccount,
                            onNotificationSettings = { push(Route.NotificationSettings) },
                            profileAvatar = profileAvatar,
                            editingAllowed = !profileTabRefreshing && !avatarLoading && !accountSigningOut,
                            onSaveName = { newName ->
                                val owner = checkNotNull(userId)
                                val saved = checkNotNull(auth).updateOwnName(owner, newName)
                                profile = saved
                                state.showFeedback("이름이 변경되었습니다.")
                            },
                            onSavePhoto = { photo ->
                                val owner = checkNotNull(userId)
                                checkNotNull(auth).saveOwnAvatar(owner, photo)
                                profileAvatar = photo
                                state.showFeedback("프로필 사진이 변경되었습니다.")
                            },
                        )
                        Route.NotificationSettings -> com.cafeorder.app.ui.profile.NotificationSettingsScreen(state, ::pop)
                        is Route.MembershipGrade -> if (auth != null && customerReady && userId == route.ownerId) {
                            MembershipGradeScreen(route.ownerId, profile?.takeIf { it.id == route.ownerId }?.grade,
                                auth, onBack = ::pop, onGradeConfirmed = { grade ->
                                    profile = profile?.takeIf { it.id == route.ownerId }?.copy(grade = grade) ?: profile
                                })
                        } else {
                            MemberAccessScreen("회원 등급", true, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        Route.OrderHistory -> if (userId != null) {
                            OrderHistoryScreen(userId, orderHistory, onBack = ::pop,
                                onOpenOrder = { push(Route.OrderDetail(userId, it)) },
                                onRetry = { historyRetry++ }, refreshing = historyRefreshing,
                                filter = historyFilter, onFilterChange = { historyFilter = it })
                        } else {
                            MemberAccessScreen("주문 내역", true, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        is Route.OrderDetail -> if (userId != null && userId == route.ownerId) {
                            OrderDetailScreen(userId, route.orderId, orderHistory, onBack = ::pop,
                                state = state, onOpenCart = { push(if (state.hasUnresolvedOrder) Route.Payment else Route.Cart) },
                                onRetry = { historyRetry++ }, refreshing = historyRefreshing)
                        } else {
                            MemberAccessScreen("주문 내역", userId == null, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        Route.Cart -> CartScreen(state, onBack = ::pop, onCheckout = {
                            if (userId == null) openAuth()
                            else if (state.hasUnresolvedOrder) push(Route.Payment)
                            else if (state.beginTestCheckout()) {
                                checkoutDraft = CheckoutDraft()
                                push(Route.Checkout)
                            }
                        }, onEditItem = { item ->
                            if (state.canEditCart && state.cartOptionEditEligible(item)) push(Route.CartEdit(item, userId))
                        })
                        is Route.CartEdit -> {
                            val currentMenu = state.cartOptionEditMenu(route.item)
                            val sameOwner = route.ownerId == userId
                            MenuDetailScreen(
                                menu = currentMenu ?: route.item.menu,
                                isFavorite = false,
                                onToggleFavorite = {},
                                onBack = { if (!state.cartBusy) pop() },
                                onConfirm = { options, quantity ->
                                    val saved = sameOwner && state.editConfiguredCartItem(route.item, options, quantity)
                                    if (saved && backStack.last() == route) pop()
                                    saved
                                },
                                orderingEnabled = sameOwner && currentMenu != null && state.canEditCart,
                                confirmFailureMessage = { state.cartError },
                                orderingBlockReason = if (!sameOwner || currentMenu == null)
                                    "장바구니 정보가 변경되었어요. 장바구니로 돌아가 다시 확인해 주세요." else null,
                                syncLoading = state.cartBusy,
                                editingCartItem = true,
                                initialOptions = route.item.options,
                                initialQuantity = route.item.quantity,
                                editQuantityLimit = { state.cartOptionEditQuantityLimit(route.item, it) },
                            )
                        }
                        Route.Checkout -> CheckoutScreen(
                            state, checkoutDraft,
                            onDraftChange = { checkoutDraft = it }, onBack = ::pop,
                            onPayment = { push(Route.Payment) },
                            paymentPresenter = paymentPresenter,
                            onOpenCoupons = { push(Route.CheckoutCoupons) },
                            onLoadCoupons = { auth?.loadMyCoupons() ?: Result.failure(IllegalStateException("로그인이 필요합니다.")) })
                        Route.CheckoutCoupons -> if (userId != null && customerReady) {
                            CheckoutCouponScreen(state, onBack = ::pop,
                                onLoadCoupons = { auth?.loadMyCoupons() ?: Result.failure(IllegalStateException("로그인이 필요합니다.")) })
                        } else {
                            MemberAccessScreen("쿠폰 선택", userId == null, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        Route.Payment -> if (userId != null && customerReady) {
                            PaymentScreen(state, checkoutDraft, onBack = ::pop,
                                paymentPresenter = paymentPresenter,
                                canReviewCheckout = if (state.personalPayment.canRetry) state.canRestorePaymentCheckout
                                    else backStack.getOrNull(backStack.lastIndex - 1) == Route.Checkout &&
                                        state.canOrderCheckout && checkoutDraft.serviceType != null,
                                onRetryCheckout = {
                                    if (!state.hasUnresolvedOrder) {
                                        val parentIsCheckout = backStack.getOrNull(backStack.lastIndex - 1) == Route.Checkout
                                        if (state.personalPayment.canRetry) {
                                            val restoredDraft = state.restorePaymentCheckout()
                                            if (restoredDraft != null) {
                                                checkoutDraft = restoredDraft
                                                if (parentIsCheckout) pop()
                                                else { reset(Route.Main); push(Route.Cart); push(Route.Checkout) }
                                            } else {
                                                state.showFeedback("주문 정보를 다시 확인해 주세요.")
                                                reset(Route.Main); push(Route.Cart)
                                            }
                                        } else if (parentIsCheckout && state.canOrderCheckout && checkoutDraft.serviceType != null) pop()
                                        else { reset(Route.Main); push(Route.Cart) }
                                    }
                                },
                                onOpenHistory = { state.currentTab = MainTab.MY; reset(Route.Main); push(Route.OrderHistory) },
                                onOpenReceipt = { orderId ->
                                    state.currentTab = MainTab.MY
                                    reset(Route.Main)
                                    push(Route.OrderHistory)
                                    push(Route.OrderDetail(userId, orderId))
                                },
                                onOpenCart = { reset(Route.Main); push(Route.Cart) },
                                onDone = { state.selectMainTab(MainTab.MENU); reset(Route.Main) })
                        } else {
                            MemberAccessScreen("결제", true, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        is Route.GroupCreate, is Route.GroupJoin -> {
                            val owner = when (route) {
                                is Route.GroupCreate -> route.ownerId
                                is Route.GroupJoin -> route.ownerId
                                else -> error("Not a group form")
                            }
                            if (groupDirectory != null && owner == groupDirectory.ownerId) {
                                key(owner, route) {
                                    GroupMembershipFormScreen(
                                        controller = groupDirectory,
                                        creating = route is Route.GroupCreate,
                                        initialNickname = profile?.name.orEmpty(),
                                        onBack = ::pop,
                                        onSuccess = { id ->
                                            state.showFeedback(if (route is Route.GroupCreate)
                                                "그룹이 생성되었습니다." else "그룹에 참여했습니다.")
                                            pop()
                                            push(Route.GroupDetail(owner, id))
                                        },
                                    )
                                }
                            } else {
                                MemberAccessScreen("그룹", userId == null, sessionStatus == SessionStatus.Initializing,
                                    auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                            }
                        }
                        is Route.GroupSettings -> if (groupDirectory != null && route.ownerId == groupDirectory.ownerId) {
                            key(route.ownerId, route.groupId) {
                                GroupSettingsScreen(groupDirectory, route.groupId, pinned = route.groupId in state.pinnedGroupIds,
                                    onTogglePin = { state.togglePinnedGroup(route.groupId) }, onBack = ::pop,
                                    onExitGroup = { state.currentTab = MainTab.GROUP; reset(Route.Main) })
                            }
                        } else {
                            MemberAccessScreen("그룹 관리", userId == null, sessionStatus == SessionStatus.Initializing,
                                auth != null, onLoginRequired = ::openAuth, onBack = ::pop)
                        }
                        is Route.GroupDetail -> if (groupDirectory != null && activeGroupRoom != null && route.ownerId == groupDirectory.ownerId) {
                            key(route.ownerId, route.groupId) {
                                GroupDetailScreen(groupDirectory, activeGroupRoom, route.groupId,
                                    branches = state.branches, branchesLoading = state.isLoadingBranches,
                                    location = state.currentLocation,
                                    catalogState = state,
                                    activity = groupActivity,
                                    onReloadBranches = { state.loadBranches() }, onBack = ::pop,
                                    onSettings = { push(Route.GroupSettings(route.ownerId, route.groupId)) },
                                    onOpenPersonalCart = { push(Route.Cart) })
                            }
                        } else {
                            com.cafeorder.app.ui.profile.MemberAccessScreen(
                                if (userId == null) "그룹" else "그룹 정보를 불러올 수 없어요",
                                userId == null, sessionStatus == SessionStatus.Initializing, auth != null,
                                onLoginRequired = ::openAuth, onBack = ::pop,
                            )
                        }
                    }
                }
                val groupSubpage = when (val route = backStack.last()) {
                    is Route.GroupDetail -> route.ownerId == userId
                    is Route.GroupSettings -> route.ownerId == userId
                    else -> false
                }
                if (groupSubpage && groupDirectory != null && groupDirectory.ownerId == userId) {
                    CustomerBottomBar(
                        MainTab.GROUP,
                        (notificationController?.inbox ?: NotificationInbox.NotConnected).forAccount(userId).unreadCount,
                        enabled = !groupDirectory.writing && activeGroupRoom?.writing != true && activeGroupRoom?.selectionSessionId == null && activeGroupRoom?.checkoutActionPending != true,
                        onSelect = { tab -> state.selectMainTab(tab); reset(Route.Main) },
                    )
                }
            }
            }
        }
        }
    }
}









