@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.cafeorder.app.ui.profile

import androidx.compose.runtime.*
import androidx.compose.ui.uikit.LocalUIViewController
import com.cafeorder.app.model.PROFILE_PHOTO_SIDE
import com.cafeorder.app.model.PROFILE_PHOTO_MAX_BYTES
import com.cafeorder.app.model.isProfileJpeg
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.*
import platform.darwin.NSObject
import platform.posix.memcpy

@Composable
internal actual fun rememberProfilePhotoPicker(onResult: (Result<ByteArray?>) -> Unit): () -> Unit {
    val controller = LocalUIViewController.current
    val callback = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    val delegate = remember(scope) {
        object : NSObject(), PHPickerViewControllerDelegateProtocol {
            override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                picker.dismissViewControllerAnimated(true, completion = null)
                val selected = didFinishPicking.firstOrNull() as? PHPickerResult
                if (selected == null) {
                    callback.value(Result.success(null))
                    return
                }
                selected.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, error ->
                    scope.launch(Dispatchers.Main) {
                        val result = runCatching {
                            check(error == null && data != null)
                            preparePhoto(checkNotNull(data))
                        }
                        callback.value(result)
                    }
                }
            }
        }
    }
    return {
        try {
            val configuration = PHPickerConfiguration().apply {
                selectionLimit = 1
                filter = PHPickerFilter.imagesFilter
            }
            val picker = PHPickerViewController(configuration)
            picker.delegate = delegate
            controller.presentViewController(picker, animated = true, completion = null)
        } catch (e: Exception) {
            callback.value(Result.failure(e))
        }
    }
}

private fun preparePhoto(data: NSData): ByteArray {
    require(data.length in 1uL..(25uL * 1024uL * 1024uL))
    val image = checkNotNull(UIImage.imageWithData(data))
    val (width, height) = image.size.useContents { width to height }
    require(width > 0 && height > 0)
    // Avoid decoding exceptionally large photographs into a huge native bitmap.
    require(width * height <= 64_000_000)
    val side = PROFILE_PHOTO_SIDE.toDouble()
    val scale = side / minOf(width, height)
    val drawWidth = width * scale
    val drawHeight = height * scale
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(side, side), true, 1.0)
    val square = try {
        UIColor.whiteColor.setFill()
        UIRectFill(CGRectMake(0.0, 0.0, side, side))
        image.drawInRect(CGRectMake((side - drawWidth) / 2, (side - drawHeight) / 2, drawWidth, drawHeight))
        checkNotNull(UIGraphicsGetImageFromCurrentImageContext())
    } finally {
        UIGraphicsEndImageContext()
    }
    for (quality in listOf(0.85, 0.7, 0.5, 0.35)) {
        val jpeg = UIImageJPEGRepresentation(square, quality) ?: continue
        if (jpeg.length > PROFILE_PHOTO_MAX_BYTES.toULong() || jpeg.length == 0uL) continue
        val bytes = ByteArray(jpeg.length.toInt())
        bytes.usePinned { memcpy(it.addressOf(0), jpeg.bytes, jpeg.length) }
        if (isProfileJpeg(bytes)) return bytes
    }
    error("Profile image is too large")
}
