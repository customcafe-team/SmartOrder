@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.cafeorder.app.ui.group

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIPasteboard

@Composable
internal actual fun rememberInviteCodeCopier(): (String) -> Boolean = remember {
    { code: String ->
        runCatching {
            UIPasteboard.generalPasteboard.string = code
            true
        }.getOrDefault(false)
    }
}
