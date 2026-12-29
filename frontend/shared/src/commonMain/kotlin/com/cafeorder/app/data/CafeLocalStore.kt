package com.cafeorder.app.data

import androidx.compose.runtime.Composable

/** 서버 연동 전 기기에 저장하는 작은 문자열 데이터. */
interface CafeLocalStore {
    fun read(key: String): String?
    fun write(key: String, value: String)
    fun writeDurable(key: String, value: String) = write(key, value)
}

@Composable
expect fun rememberCafeLocalStore(): CafeLocalStore
