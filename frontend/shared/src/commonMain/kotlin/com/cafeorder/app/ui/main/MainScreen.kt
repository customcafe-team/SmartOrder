package com.cafeorder.app.ui.main

import androidx.compose.foundation.Canvas
import com.cafeorder.app.ui.components.RegisterBackPreviewPage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.GroupDirectoryController
import com.cafeorder.app.MainTab
import com.cafeorder.app.repository.CafeAuthRepository
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.profile.MemberAccessScreen
import io.github.jan.supabase.auth.status.SessionStatus
import com.cafeorder.app.ui.group.GroupListScreen
import com.cafeorder.app.ui.menu.MenuScreen
import com.cafeorder.app.ui.profile.ProfileScreen
import com.cafeorder.app.ui.store.StoreScreen
import com.cafeorder.app.ui.menu.MenuDetailScreen
import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.NotificationInbox
import com.cafeorder.app.model.TrackedOrders
import com.cafeorder.app.model.TrackedOrder
import com.cafeorder.app.ui.notification.NotificationScreen
import com.cafeorder.app.ui.components.OrderProgressSteps
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.PageMotion
import com.cafeorder.app.ui.components.PageMotionDirection

/** 하단 탭: 메뉴 / 찜 / 알림 / 그룹 / 내 정보 */
@Composable
fun MainScreen(
    state: AppState,
    auth: CafeAuthRepository?,
    sessionStatus: SessionStatus?,
    onOpenCart: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onChangeBranch: () -> Unit,
    onOpenMenuSearch: () -> Unit,
    onOpenSeasonalBanner: (String) -> Unit,
    onOpenCoupons: () -> Unit,
    accountProfile: AccountProfile?,
    profileLoading: Boolean,
    profileError: Boolean,
    onLoginRequired: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenMembershipGrade: () -> Unit,
    onOpenOrderHistory: () -> Unit,
    onSignUpRequired: () -> Unit,
    // Account-scoped server state from App.
    notificationInbox: NotificationInbox = NotificationInbox.NotConnected,
    notificationRefreshing: Boolean = false,
    notificationWriting: Boolean = false,
    notificationNotice: String? = null,
    onNotificationRead: ((String) -> Unit)? = null,
    onAllNotificationsRead: (() -> Unit)? = null,
    onRetryNotifications: (() -> Unit)? = null,
    onOpenNotificationOrder: ((String) -> Unit)? = null,
    onOpenNotificationGroup: ((InboxNotification) -> Unit)? = null,
    groupActivity: com.cafeorder.app.GroupActivityController? = null,
    trackedOrders: TrackedOrders? = null,
    groupDirectory: GroupDirectoryController? = null,
    onCreateGroup: () -> Unit = {},
    onJoinGroup: () -> Unit = {},
    profileRefreshing: Boolean = false,
) {
    val user = (sessionStatus as? SessionStatus.Authenticated)?.session?.user
    val signedIn = state.canUseMemberFeatures && user != null
    val visibleInbox = notificationInbox.forAccount(if (signedIn) user?.id else null)
    val initializing = sessionStatus == SessionStatus.Initializing
    val menu = state.menuDetail
    val listPage = Triple("main-tab", state.currentTab, state.tabSelectionVersion)
    RegisterBackPreviewPage(
        pageKey = if (menu == null) listPage else listPage to menu.id,
        backPageKey = if (menu != null) listPage else null,
    )
    PageMotion(
        pageKey = menu?.id,
        direction = if (menu != null) PageMotionDirection.FORWARD else PageMotionDirection.BACK,
        modifier = Modifier.fillMaxSize(),
        retainPageState = true, stateOwner = state,
    ) {
        Column(Modifier.fillMaxSize()) {
            if (menu != null) {
                MenuDetailScreen(
                    menu = menu,
                    orderingEnabled = state.canAddMenu(menu),
                    availableQuantity = state.remainingStock(menu),
                    isFavorite = state.isMenuFavorite(menu.id),
                    syncLoading = state.favoritesBusy || (state.hasRemoteCart && !state.cartReady && state.cartError == null),
                    onToggleFavorite = { if (signedIn) state.toggleMenuFavorite(menu.id) else onLoginRequired() },
                    onBack = { state.menuDetail = null },
                    onConfirm = { options, quantity ->
                        state.addConfiguredToCartSynced(menu, options, quantity).also { success ->
                            if (success) state.menuDetail = null
                        }
                    },
                )
            } else {
                PageMotion(state.currentTab to state.tabSelectionVersion, PageMotionDirection.TAB, Modifier.weight(1f).fillMaxWidth()) {
                    key(state.currentTab, state.tabSelectionVersion) {
                        when (state.currentTab) {
                            MainTab.MENU -> MenuScreen(state, onOpenCart, onChangeBranch, onLoginRequired, onOpenMenuSearch, onOpenSeasonalBanner)
                            MainTab.STORE -> if (signedIn) StoreScreen(state, onChangeBranch)
                                else MemberAccessScreen("찜", true, initializing, auth != null, onLoginRequired)
                            MainTab.NOTIFICATIONS -> if (signedIn) NotificationScreen(
                                inbox = visibleInbox,
                                onRead = onNotificationRead,
                                onReadAll = onAllNotificationsRead,
                                onRetry = onRetryNotifications,
                                refreshing = notificationRefreshing,
                                writing = notificationWriting,
                                notice = notificationNotice,
                                onOpenOrder = onOpenNotificationOrder,
                                onOpenGroupSession = onOpenNotificationGroup,
                                unreadOnly = state.unreadNotificationsOnly,
                                onSetUnreadOnly = state::updateUnreadNotificationsOnly,
                                onOpenSettings = onOpenNotificationSettings,
                            ) else MemberAccessScreen("알림", true, initializing, auth != null, onLoginRequired)
                            MainTab.GROUP -> if (signedIn && groupDirectory != null && groupDirectory.ownerId == user?.id)
                                GroupListScreen(groupDirectory, onOpenGroup, onCreateGroup, onJoinGroup, state.pinnedGroupIds, groupActivity)
                            else MemberAccessScreen("그룹", !signedIn, initializing, auth != null, onLoginRequired)
                            MainTab.MY -> Box(Modifier.fillMaxSize()) {
                                ProfileScreen(
                                auth, sessionStatus, accountProfile,
                                    profileLoading, profileError, onLoginRequired, onOpenSettings, onOpenOrderHistory, onSignUpRequired,
                                    onOpenFavorites = { state.selectMainTab(MainTab.STORE) },
                                    onOpenGroups = { state.selectMainTab(MainTab.GROUP) },
                                    onOpenNotifications = { state.selectMainTab(MainTab.NOTIFICATIONS) },
                                    onFindStore = onChangeBranch,
                                    onOpenMembershipGrade = onOpenMembershipGrade,
                                    onOpenCoupons = onOpenCoupons)
                                LoadingRingOverlay(profileRefreshing, Modifier.matchParentSize())
                            }
                        }
                    }
                }
                val visibleOrders = trackedOrders?.forAccount(if (signedIn) user?.id else null).orEmpty()
                if (visibleOrders.isNotEmpty() && onOpenNotificationOrder != null) {
                    Column(
                        Modifier.fillMaxWidth().background(Paper)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val remaining = (visibleOrders.size - 3).coerceAtLeast(0)
                        if (remaining > 0) {
                            TextButton(
                                onClick = onOpenOrderHistory,
                                modifier = Modifier.align(Alignment.End),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            ) { Text("외 ${remaining}건 · 주문 내역 보기 →", style = MaterialTheme.typography.labelMedium) }
                        }
                        visibleOrders.take(3).forEach { order ->
                            TrackedOrderBar(
                                order = order,
                                storeName = state.branches.firstOrNull { it.id == order.storeId }?.name,
                                onClick = { onOpenNotificationOrder(order.id) },
                            )
                        }
                    }
                }
                CustomerBottomBar(state.currentTab, visibleInbox.unreadCount, onSelect = state::selectMainTab)
            }
        }
    }
}

/** Shared bottom bar, also used on group detail and settings pages. */
@Composable
fun CustomerBottomBar(
    selected: MainTab,
    unreadCount: Int,
    enabled: Boolean = true,
    onSelect: (MainTab) -> Unit,
) {
    HorizontalDivider(color = Hairline)
    // The root already consumes the device's safe drawing insets. Only reduce the
    // navigation content height; keep the iOS home indicator / Android system bar safe.
    Row(
        Modifier.fillMaxWidth().height(60.dp).background(Paper).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { tab ->
            val active = selected == tab
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .selectable(selected = active, enabled = enabled, role = Role.Tab, onClick = { onSelect(tab) })
                    .alpha(if (enabled) 1f else .5f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.width(52.dp).height(28.dp)
                        .background(if (active) Cream else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    val unread = if (tab == MainTab.NOTIFICATIONS) unreadCount else 0
                    if (unread > 0) {
                        BadgedBox(badge = { Badge(containerColor = Walnut, contentColor = Paper) { Text(if (unread > 99) "99+" else unread.toString()) } }) {
                            TabIcon(tab, active)
                        }
                    } else {
                        TabIcon(tab, active)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(tab.label, color = if (active) Walnut else Muted,
                    style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

/** Individual compact cards stack above the bottom navigation. */
@Composable
private fun TrackedOrderBar(order: TrackedOrder, storeName: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Walnut, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val orderLabel = "${if (order.isTestOrder) "테스트 " else ""}주문 ${order.id.takeLast(8)}"
            Text(
                if (storeName.isNullOrBlank()) orderLabel else "$orderLabel · $storeName",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Paper,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("상세 →", color = Paper, style = MaterialTheme.typography.labelMedium)
        }
        OrderProgressSteps(
            stage = order.stage, foreground = Paper, background = Walnut,
            pendingLine = Sand.copy(alpha = .45f), pendingText = Sand.copy(alpha = .8f),
            compact = true,
        )
    }
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean) {
    val ink = if (selected) Walnut else Muted
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        val stroke = Stroke(width = 1.7f * u, cap = StrokeCap.Round)
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        when (tab) {
            MainTab.MENU -> {
                val p = Path().apply {
                    moveTo(3*u, 6*u); lineTo(17*u, 6*u); lineTo(17*u, 13*u)
                    cubicTo(17*u, 16.3f*u, 14.7f*u, 18*u, 10*u, 18*u)
                    cubicTo(5.3f*u, 18*u, 3*u, 16.3f*u, 3*u, 13*u); close()
                    moveTo(17*u, 8*u); cubicTo(24*u, 7*u, 24*u, 15*u, 17*u, 14*u)
                }
                drawPath(p, ink, style = stroke)
                drawLine(ink, point(2f, 21f), point(20f, 21f), stroke.width, StrokeCap.Round)
            }
            MainTab.STORE -> {
                val p = Path().apply {
                    moveTo(12*u, 21*u)
                    cubicTo(8*u, 17*u, 1*u, 12*u, 2*u, 7*u)
                    cubicTo(3*u, 2*u, 9*u, 2*u, 12*u, 7*u)
                    cubicTo(15*u, 2*u, 21*u, 2*u, 22*u, 7*u)
                    cubicTo(23*u, 12*u, 16*u, 17*u, 12*u, 21*u); close()
                }
                drawPath(p, ink, style = stroke)
            }
            MainTab.NOTIFICATIONS -> {
                val bell = Path().apply {
                    moveTo(4*u, 17*u)
                    cubicTo(6*u, 15*u, 6*u, 13*u, 6*u, 10*u)
                    cubicTo(6*u, 6*u, 8*u, 4*u, 12*u, 4*u)
                    cubicTo(16*u, 4*u, 18*u, 6*u, 18*u, 10*u)
                    cubicTo(18*u, 13*u, 18*u, 15*u, 20*u, 17*u)
                    lineTo(4*u, 17*u)
                    close()
                    moveTo(10*u, 20*u)
                    quadraticTo(12*u, 23*u, 14*u, 20*u)
                }
                drawPath(bell, ink, style = stroke)
            }
            MainTab.GROUP -> {
                drawCircle(ink, 3.5f*u, point(9f, 6f), style = stroke)
                drawCircle(ink, 2.8f*u, point(18f, 8f), style = stroke)
                drawArc(ink, 180f, 180f, false, point(1f, 13f), Size(16*u, 14*u), style = stroke)
                drawArc(ink, 270f, 90f, false, point(12f, 14f), Size(11*u, 12*u), style = stroke)
            }
            MainTab.MY -> {
                drawCircle(ink, 4f*u, point(12f, 6.5f), style = stroke)
                drawArc(ink, 180f, 180f, false, point(3f, 13f), Size(18*u, 16*u), style = stroke)
            }
        }
    }
}





