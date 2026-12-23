package com.cafeorder.app.model

import com.cafeorder.app.data.distanceKm
import kotlin.math.roundToInt

/** Display the server-provided name without adding or replacing a brand prefix. */
internal val Branch.displayBranchName: String
    get() = name.trim().ifBlank { "매장 정보 확인 필요" }

internal fun Branch.matchesStoreSearch(query: String): Boolean =
    query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.all { term ->
        name.contains(term, ignoreCase = true) || address.contains(term, ignoreCase = true) ||
            "siso coffee 시소커피".contains(term, ignoreCase = true)
    }

internal fun Branch.distanceLabelFrom(location: GeoPoint?): String? {
    val point = this.location ?: return null
    if (location == null) return null
    val distance = distanceKm(location, point).takeIf { it.isFinite() && it >= 0 } ?: return null
    return if (distance < 1.0) "${(distance * 1000).roundToInt()}m"
    else (distance * 10).roundToInt().let { "${it / 10}.${it % 10}km" }
}
