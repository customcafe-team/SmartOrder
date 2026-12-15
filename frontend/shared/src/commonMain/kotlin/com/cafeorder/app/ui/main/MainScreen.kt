package com.cafeorder.app.ui.main

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.MainTab
import com.cafeorder.app.ui.group.GroupListScreen
import com.cafeorder.app.ui.menu.MenuScreen
import com.cafeorder.app.ui.profile.ProfileScreen
import com.cafeorder.app.ui.store.StoreScreen

/** 하단 탭 4개: M(메뉴) / ♡(매장) / G(그룹) / 사람(내 정보) */
@Composable
fun MainScreen(
    state: AppState,
    onOpenCart: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onChangeBranch: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (state.currentTab) {
                MainTab.MENU -> MenuScreen(state, onOpenCart)
                MainTab.STORE -> StoreScreen(state, onChangeBranch)
                MainTab.GROUP -> GroupListScreen(state, onOpenGroup)
                MainTab.MY -> ProfileScreen(state)
            }
        }
        NavigationBar(windowInsets = WindowInsets(0.dp)) {
            MainTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = state.currentTab == tab,
                    onClick = { state.currentTab = tab },
                    icon = { Text(tab.symbol, style = MaterialTheme.typography.titleMedium) },
                    label = { Text(tab.label) },
                )
            }
        }
    }
}
