package com.cafeorder.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.NSUserDefaults

/** Native Keychain bridge for recovery data. A failed read is distinct from a missing item. */
data class IosPaymentReadResult(val success: Boolean, val value: String?)

interface IosPaymentStore {
    fun readPaymentValue(key: String): IosPaymentReadResult
    fun writePaymentValue(key: String, value: String): Boolean
}

internal val LocalIosPaymentStore = staticCompositionLocalOf<IosPaymentStore?> { null }

@Composable
actual fun rememberCafeLocalStore(): CafeLocalStore {
    val paymentStore = LocalIosPaymentStore.current
    return remember(paymentStore) {
        val defaults = NSUserDefaults.standardUserDefaults
        object : CafeLocalStore {
            private fun isPaymentKey(key: String) =
                key.endsWith(".pending_personal_payment") || key.endsWith(".toss_customer_key")

            override fun read(key: String): String? {
                if (!isPaymentKey(key)) return defaults.stringForKey("cafe_haru_local_v1.$key")
                val result = checkNotNull(paymentStore).readPaymentValue(key)
                check(result.success) { "Could not read payment recovery data" }
                return result.value
            }

            override fun write(key: String, value: String) {
                if (isPaymentKey(key)) {
                    writeDurable(key, value)
                } else {
                    defaults.setObject(value, forKey = "cafe_haru_local_v1.$key")
                }
            }

            override fun writeDurable(key: String, value: String) {
                if (isPaymentKey(key)) {
                    check(checkNotNull(paymentStore).writePaymentValue(key, value)) {
                        "Could not persist payment recovery data"
                    }
                } else {
                    write(key, value)
                }
            }
        }
    }
}
