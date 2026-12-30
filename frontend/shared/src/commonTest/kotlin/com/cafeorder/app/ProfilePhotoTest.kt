package com.cafeorder.app

import com.cafeorder.app.model.PROFILE_PHOTO_MAX_BYTES
import com.cafeorder.app.model.isProfileJpeg
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfilePhotoTest {
    @Test fun acceptsBoundedJpegMarkers() {
        assertTrue(isProfileJpeg(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte())))
    }
    @Test fun rejectsWrongFormatAndOversize() {
        assertFalse(isProfileJpeg(byteArrayOf(1, 2, 3, 4)))
        assertFalse(isProfileJpeg(byteArrayOf(0xff.toByte(), 0xd8.toByte())))
        val huge = ByteArray(PROFILE_PHOTO_MAX_BYTES + 1)
        huge[0] = 0xff.toByte()
        huge[1] = 0xd8.toByte()
        huge[huge.lastIndex - 1] = 0xff.toByte()
        huge[huge.lastIndex] = 0xd9.toByte()
        assertFalse(isProfileJpeg(huge))
    }
}
