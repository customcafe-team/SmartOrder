package com.cafeorder.app.data

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberCafeLocalStore(): CafeLocalStore {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val preferences = context.getSharedPreferences("cafe_haru_local_v1", Context.MODE_PRIVATE)
        object : CafeLocalStore {
            override fun read(key: String): String? = preferences.getString(key, null)
            override fun write(key: String, value: String) {
                preferences.edit().putString(key, value).apply()
            }
        }
    }
}
