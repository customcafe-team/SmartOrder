package com.cafeorder.app.model

internal const val PROFILE_PHOTO_SIDE = 512
internal const val PROFILE_PHOTO_MAX_BYTES = 512 * 1024

internal fun isProfileJpeg(bytes: ByteArray): Boolean =
    bytes.size in 4..PROFILE_PHOTO_MAX_BYTES &&
        bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() &&
        bytes[bytes.lastIndex - 1] == 0xff.toByte() && bytes.last() == 0xd9.toByte()
