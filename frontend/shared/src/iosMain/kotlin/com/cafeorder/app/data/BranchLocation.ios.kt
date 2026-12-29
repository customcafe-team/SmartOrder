@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.cafeorder.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import com.cafeorder.app.model.GeoPoint
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyHundredMeters
import platform.Foundation.NSError
import platform.darwin.NSObject

/** One foreground location request, matching the shared nearby-store workflow. */
@Composable
actual fun ObserveBranchLocation(onLocation: (GeoPoint) -> Unit) {
    val callback = rememberUpdatedState(onLocation)
    LaunchedEffect(Unit) {
        // Core Location delivers delegate events on the manager's creation run loop.
        val point = withContext(Dispatchers.Main.immediate) {
            val request = IosBranchLocationRequest()
            try {
                request.read()
            } finally {
                // Also runs if location is switched off, the account changes,
                // or a new explicit refresh replaces this composable.
                request.close()
            }
        }
        if (point != null) callback.value(point)
    }
}

/**
 * Retain the manager and its weak delegate together until the request completes.
 * No continuous updates, background mode, location history, or server upload.
 */
private class IosBranchLocationRequest : NSObject(), CLLocationManagerDelegateProtocol {
    private val permission = CompletableDeferred<Boolean>()
    private val result = CompletableDeferred<GeoPoint?>()
    private val manager = CLLocationManager()

    init {
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
        manager.delegate = this
    }

    suspend fun read(): GeoPoint? {
        updateAuthorization(manager)
        if (manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
            manager.requestWhenInUseAuthorization()
        }
        // Permission UI is asynchronous. Allow time for the user's choice, then
        // bound the actual location lookup independently.
        if (withTimeoutOrNull(60_000L) { permission.await() } != true) return null
        if (manager.authorizationStatus != kCLAuthorizationStatusAuthorizedWhenInUse &&
            manager.authorizationStatus != kCLAuthorizationStatusAuthorizedAlways) return null

        manager.requestLocation()
        return withTimeoutOrNull(12_000L) { result.await() }
    }

    private fun updateAuthorization(source: CLLocationManager) {
        when (source.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedWhenInUse, kCLAuthorizationStatusAuthorizedAlways ->
                permission.complete(true)
            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted -> {
                permission.complete(false)
                result.complete(null)
            }
            kCLAuthorizationStatusNotDetermined -> Unit
            else -> {
                permission.complete(false)
                result.complete(null)
            }
        }
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        updateAuthorization(manager)
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val location = didUpdateLocations.filterIsInstance<CLLocation>()
            .lastOrNull { it.horizontalAccuracy >= 0.0 }
        val point = location?.coordinate?.useContents { GeoPoint(latitude, longitude) }
        result.complete(point)
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        // Denial, disabled services and temporary failures leave store selection usable.
        result.complete(null)
    }

    fun close() {
        manager.stopUpdatingLocation()
        manager.delegate = null
        permission.cancel()
        result.cancel()
    }
}
