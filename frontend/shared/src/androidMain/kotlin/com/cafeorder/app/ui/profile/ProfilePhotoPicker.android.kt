package com.cafeorder.app.ui.profile

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.cafeorder.app.model.PROFILE_PHOTO_SIDE
import com.cafeorder.app.model.isProfileJpeg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal actual fun rememberProfilePhotoPicker(onResult: (Result<ByteArray?>) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val callback = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        scope.launch {
            if (uri == null) callback.value(Result.success(null))
            else try {
                callback.value(Result.success(withContext(Dispatchers.IO) { preparePhoto(resolver, uri) }))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                callback.value(Result.failure(e))
            }
        }
    }
    return {
        try {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: Exception) {
            callback.value(Result.failure(e))
        }
    }
}

private fun preparePhoto(resolver: ContentResolver, uri: Uri): ByteArray {
    val original = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = minOf(1.0, 2048.0 / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1),
                (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0)
        val options = BitmapFactory.Options()
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
        options.inSampleSize = sample
        checkNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) })
    }
    val output = Bitmap.createBitmap(PROFILE_PHOTO_SIDE, PROFILE_PHOTO_SIDE, Bitmap.Config.ARGB_8888)
    try {
        val crop = minOf(original.width, original.height)
        val x = (original.width - crop) / 2
        val y = (original.height - crop) / 2
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(original, Rect(x, y, x + crop, y + crop),
            Rect(0, 0, PROFILE_PHOTO_SIDE, PROFILE_PHOTO_SIDE), Paint(Paint.FILTER_BITMAP_FLAG))
        for (quality in listOf(85, 70, 50, 35)) {
            val data = ByteArrayOutputStream()
            check(output.compress(Bitmap.CompressFormat.JPEG, quality, data))
            val bytes = data.toByteArray()
            if (isProfileJpeg(bytes)) return bytes
        }
        error("Profile image is too large")
    } finally {
        output.recycle()
        original.recycle()
    }
}
