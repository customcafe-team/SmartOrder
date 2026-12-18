package com.cafeorder.app.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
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
import com.cafeorder.app.model.NotificationInbox
import com.cafeorder.app.ui.notification.NotificationScreen

/** 하단 탭: 메뉴 / 찜 / 알림 / 그룹 / 내 정보 */
@Composable
fun MainScreen(
    state: AppState,
    auth: CafeAuthRepository?,
    sessionStatus: SessionStatus?,
    onOpenCart: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onChangeBranch: () -> Unit,
    accountProfile: AccountProfile?,
    profileLoading: Boolean,
    profileError: Boolean,
    onLoginRequired: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOrderHistory: () -> Unit,
    onSignUpRequired: () -> Unit,
    // 서버 명세 확정 후 App에서 로그인 회원의 상태 및 실제 읽음 콜백을 전달한다.
    notificationInbox: NotificationInbox = NotificationInbox.NotConnected,
    onNotificationRead: ((String) -> Unit)? = null,
    onAllNotificationsRead: (() -> Unit)? = null,
    onRetryNotifications: (() -> Unit)? = null,
) {
    val user = (sessionStatus as? SessionStatus.Authenticated)?.session?.user
    val signedIn = state.canUseMemberFeatures && user != null
    val visibleInbox = notificationInbox.forAccount(if (signedIn) user?.id else null)
    val initializing = sessionStatus == SessionStatus.Initializing
    Column(Modifier.fillMaxSize()) {
        val menu = state.menuDetail
        if (menu != null) {
            MenuDetailScreen(
                menu = menu,
                orderingEnabled = state.canAddMenu(menu),
                availableQuantity = state.remainingStock(menu),
                isFavorite = state.isMenuFavorite(menu.id),
                onToggleFavorite = { if (signedIn) state.toggleMenuFavorite(menu.id) else onLoginRequired() },
                onBack = { state.menuDetail = null },
                onConfirm = { options, quantity ->
                    state.addConfiguredToCartSynced(menu, options, quantity).also { success ->
                        if (success) state.menuDetail = null
                    }
                },
            )
        } else {
            Box(Modifier.weight(1f)) {
                when (state.currentTab) {
                    MainTab.MENU -> MenuScreen(state, onOpenCart, onChangeBranch, onLoginRequired)
                    MainTab.STORE -> if (signedIn) StoreScreen(state, onChangeBranch)
                        else MemberAccessScreen("찜", true, initializing, auth != null, onLoginRequired)
                    MainTab.NOTIFICATIONS -> if (signedIn) NotificationScreen(
                        inbox = visibleInbox,
                        onRead = onNotificationRead,
                        onReadAll = onAllNotificationsRead,
                        onRetry = onRetryNotifications,
                    ) else MemberAccessScreen("알림", true, initializing, auth != null, onLoginRequired)
                    MainTab.GROUP -> if (signedIn) GroupListScreen(state, onOpenGroup)
                        else MemberAccessScreen("그룹", true, initializing, auth != null, onLoginRequired)
                    MainTab.MY -> ProfileScreen(auth, sessionStatus, accountProfile,
                        profileLoading, profileError, onLoginRequired, onOpenSettings, onOpenOrderHistory, onSignUpRequired)
                }
            }
            HorizontalDivider(color = Hairline)
            NavigationBar(windowInsets = WindowInsets(0.dp), containerColor = Paper, tonalElevation = 0.dp) {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = state.currentTab == tab,
                        onClick = { state.currentTab = tab },
                        icon = {
                            val unread = if (tab == MainTab.NOTIFICATIONS) visibleInbox.unreadCount else 0
                            if (unread > 0) {
                                BadgedBox(badge = { Badge { Text(if (unread > 99) "99+" else unread.toString()) } }) {
                                    TabIcon(tab, state.currentTab == tab)
                                }
                            } else {
                                TabIcon(tab, state.currentTab == tab)
                            }
                        },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Espresso, selectedTextColor = Espresso,
                            indicatorColor = Cream, unselectedIconColor = Muted, unselectedTextColor = Muted,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean) {
    val ink = if (selected) Espresso else Muted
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
