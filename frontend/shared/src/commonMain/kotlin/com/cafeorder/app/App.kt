package com.cafeorder.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.cafeorder.app.navigation.Route
import com.cafeorder.app.ui.branch.BranchSelectScreen
import com.cafeorder.app.ui.group.GroupDetailScreen
import com.cafeorder.app.ui.main.CartScreen
import com.cafeorder.app.ui.main.MainScreen
import com.cafeorder.app.ui.theme.AppTheme

@Composable
fun App() {
    AppTheme {
        val state = remember { AppState() }
        val backStack = remember { mutableStateListOf<Route>(Route.BranchSelect) }
        fun push(r: Route) { backStack.add(r) }
        fun pop() { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
        fun reset(r: Route) { backStack.clear(); backStack.add(r) }

        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                when (val route = backStack.last()) {
                    Route.BranchSelect -> BranchSelectScreen(state, onSelected = { reset(Route.Main) })
                    Route.Main -> MainScreen(
                        state,
                        onOpenCart = { push(Route.Cart) },
                        onOpenGroup = { push(Route.GroupDetail(it)) },
                        onChangeBranch = { reset(Route.BranchSelect) },
                    )
                    Route.Cart -> CartScreen(state, onBack = ::pop)
                    is Route.GroupDetail -> GroupDetailScreen(state, route.groupId, onBack = ::pop)
                }
            }
        }
    }
}
