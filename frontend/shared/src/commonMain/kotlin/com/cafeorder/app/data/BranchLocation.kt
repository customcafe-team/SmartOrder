package com.cafeorder.app.data

import androidx.compose.runtime.Composable
import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.GeoPoint
import kotlin.math.*

/** 한 번의 앱 실행에서 위치를 얻는다. 권한 거부/미지원 시 호출하지 않는다. */
@Composable
expect fun ObserveBranchLocation(onLocation: (GeoPoint) -> Unit)

fun distanceKm(from: GeoPoint, to: GeoPoint): Double {
    val radians = PI / 180.0
    val dLat = (to.latitude - from.latitude) * radians
    val dLon = (to.longitude - from.longitude) * radians
    val a = sin(dLat / 2).pow(2) + cos(from.latitude * radians) *
        cos(to.latitude * radians) * sin(dLon / 2).pow(2)
    return 6371.0 * 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

fun branchesByDistance(branches: List<Branch>, location: GeoPoint?): List<Branch> =
    if (location == null) branches else branches.sortedBy { branch ->
        branch.location?.let { distanceKm(location, it) } ?: Double.POSITIVE_INFINITY
    }
