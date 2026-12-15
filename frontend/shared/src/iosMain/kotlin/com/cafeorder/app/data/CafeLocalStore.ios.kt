package com.cafeorder.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSUserDefaults

@Composable
actual fun rememberCafeLocalStore(): CafeLocalStore = remember {
    val defaults = NSUserDefaults.standardUserDefaults
    object : CafeLocalStore {
        override fun read(key: String): String? = defaults.stringForKey("cafe_haru_local_v1.$key")
        override fun write(key: String, value: String) {
            defaults.setObject(value, forKey = "cafe_haru_local_v1.$key")
        }
    }
}
