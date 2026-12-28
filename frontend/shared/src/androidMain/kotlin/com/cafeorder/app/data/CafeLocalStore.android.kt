package com.cafeorder.app.data

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberCafeLocalStore(): CafeLocalStore {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val preferences = context.getSharedPreferences("cafe_haru_local_v1", Context.MODE_PRIVATE)
        val paymentDirectory = File(context.noBackupFilesDir, "cafe_payment")
        fun paymentFile(key: String): AtomicFile? {
            if (!key.endsWith(".pending_personal_payment") && !key.endsWith(".toss_customer_key")) return null
            val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            return AtomicFile(File(paymentDirectory, name))
        }
        object : CafeLocalStore {
            override fun read(key: String): String? {
                val file = paymentFile(key) ?: return preferences.getString(key, null)
                return try { file.readFully().toString(Charsets.UTF_8) }
                catch (e: FileNotFoundException) {
                    if (file.baseFile.exists()) throw e
                    null
                }
            }
            override fun write(key: String, value: String) {
                preferences.edit().putString(key, value).apply()
            }
            // Payment attempt metadata must be written before dispatch/approval.
            override fun writeDurable(key: String, value: String) {
                val file = paymentFile(key)
                if (file == null) {
                    check(preferences.edit().putString(key, value).commit())
                    return
                }
                check(paymentDirectory.exists() || paymentDirectory.mkdirs())
                val stream = file.startWrite()
                try {
                    stream.write(value.toByteArray(Charsets.UTF_8))
                    file.finishWrite(stream)
                } catch (e: Exception) {
                    file.failWrite(stream)
                    throw e
                }
            }
        }
    }
}
