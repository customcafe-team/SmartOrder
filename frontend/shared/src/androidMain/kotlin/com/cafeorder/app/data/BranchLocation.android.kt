package com.cafeorder.app.data

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.cafeorder.app.model.GeoPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.findActivity()
    else -> null
}

private fun Context.hasLocationPermission(): Boolean =
    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
actual fun ObserveBranchLocation(onLocation: (GeoPoint) -> Unit) {
    val context = LocalContext.current
    val callback = rememberUpdatedState(onLocation)
    LaunchedEffect(context) {
        if (!context.hasLocationPermission()) {
            val activity = context.findActivity() ?: return@LaunchedEffect
            // 위치 권한이 없더라도 기본 매장에서 바로 주문할 수 있다.
            try {
                activity.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION), 7412)
            } catch (_: Exception) { return@LaunchedEffect }
            for (attempt in 0 until 60) {
                if (context.hasLocationPermission()) break
                delay(500)
            }
        }
        if (!context.hasLocationPermission()) return@LaunchedEffect
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@LaunchedEffect
        val point = try {
            withTimeoutOrNull(12_000L) { manager.readOneLocation() }
        } catch (_: SecurityException) { null }
        if (point != null) callback.value(point)
    }
}

@Suppress("DEPRECATION", "MissingPermission")
private suspend fun LocationManager.readOneLocation(): GeoPoint? = suspendCancellableCoroutine { continuation ->
    val providers = getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
    val cached = providers.mapNotNull { provider ->
        try { getLastKnownLocation(provider) } catch (_: Exception) { null }
    }.filter { System.currentTimeMillis() - it.time in 0L..120_000L }
        .minByOrNull { it.accuracy }
    if (cached != null) {
        continuation.resume(GeoPoint(cached.latitude, cached.longitude))
        return@suspendCancellableCoroutine
    }
    val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            removeUpdates(this)
            if (continuation.isActive) continuation.resume(GeoPoint(location.latitude, location.longitude))
        }
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }
    continuation.invokeOnCancellation { runCatching { removeUpdates(listener) } }
    var registered = false
    providers.forEach { provider ->
        try {
            requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            registered = true
        } catch (_: Exception) { /* 이 공급자를 사용할 수 없으면 다음 공급자 시도 */ }
    }
    if (!registered && continuation.isActive) continuation.resume(null)
}
