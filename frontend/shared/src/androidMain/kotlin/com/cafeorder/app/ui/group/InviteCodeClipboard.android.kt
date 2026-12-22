package com.cafeorder.app.ui.group

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberInviteCodeCopier(): (String) -> Boolean {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        { code: String ->
            runCatching {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("그룹 초대 코드", code))
                true
            }.getOrDefault(false)
        }
    }
}
