package com.cafeorder.app.ui.menu

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.cafeorder.app.navigation.Route

/** Only the currently composed menu detail can request drawing behind the status bar. */
internal class MenuDetailWindowState {
    private var active by mutableStateOf<Pair<Route, Any>?>(null)

    fun show(route: Route, token: Any) {
        active = route to token
    }

    fun hide(token: Any) {
        if (active?.second === token) active = null
    }

    fun isActive(route: Route): Boolean = active?.first == route
}

internal val LocalMenuDetailWindow = staticCompositionLocalOf<MenuDetailWindowState?> { null }
internal val LocalMenuDetailHost = compositionLocalOf<Route?> { null }
internal val LocalMenuDetailTopInset = compositionLocalOf { 0.dp }
