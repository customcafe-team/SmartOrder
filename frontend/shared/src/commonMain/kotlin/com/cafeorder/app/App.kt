package com.cafeorder.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.cafeorder.app.data.ObserveBranchLocation
import com.cafeorder.app.data.rememberCafeLocalStore
import com.cafeorder.app.navigation.Route
import com.cafeorder.app.ui.branch.BranchSelectScreen
import com.cafeorder.app.ui.group.GroupDetailScreen
import com.cafeorder.app.ui.main.CartScreen
import com.cafeorder.app.ui.main.MainScreen
import com.cafeorder.app.ui.profile.MembershipBarcodeDialog
import com.cafeorder.app.ui.theme.AppTheme

@Composable
fun App() {
    AppTheme {
        val storage = rememberCafeLocalStore()
        val state = remember(storage) { AppState(storage) }

        // 앱 시작 시 Supabase menus 테이블에서 전체 메뉴 목록을 불러온다.
        LaunchedEffect(state) {
            state.loadMenus()
        }

        // 앱 시작 시 저장된 설정을 한 번만 읽는다. 설정을 켠 즉시 팝업을 띄우지는 않는다.
        var showLaunchBarcode by remember(state) { mutableStateOf(state.profile.showBarcodeOnLaunch) }
        val backStack = remember { mutableStateListOf<Route>(Route.BranchSelect) }
        fun push(r: Route) { backStack.add(r) }
        fun pop() { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
        fun reset(r: Route) { backStack.clear(); backStack.add(r) }

        // 자동 바코드 팝업을 먼저 보여 주고, 닫힌 뒤 위치를 요청한다.
        if (!showLaunchBarcode) ObserveBranchLocation(state::applyCurrentLocation)
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                when (val route = backStack.last()) {
                    Route.BranchSelect -> BranchSelectScreen(
                        state,
                        onSelected = { state.currentTab = MainTab.MENU; reset(Route.Main) },
                        onBack = if (backStack.size > 1) ::pop else null,
                        onOpenFavorites = {
                            state.favoriteTab = FavoriteTab.STORE
                            state.currentTab = MainTab.STORE
                            reset(Route.Main)
                        },
                    )
                    Route.Main -> MainScreen(
                        state,
                        onOpenCart = { push(Route.Cart) },
                        onOpenGroup = { push(Route.GroupDetail(it)) },
                        onChangeBranch = { push(Route.BranchSelect) },
                    )
                    Route.Cart -> CartScreen(state, onBack = ::pop)
                    is Route.GroupDetail -> GroupDetailScreen(state, route.groupId, onBack = ::pop)
                }
            }
        }
        if (showLaunchBarcode) {
            MembershipBarcodeDialog(state.profile.membershipCode, onDismiss = { showLaunchBarcode = false })
        }
    }
}