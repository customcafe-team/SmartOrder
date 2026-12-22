package com.cafeorder.app.model

import com.cafeorder.app.data.distanceKm
import kotlin.math.roundToInt

internal data class GroupStoreSuggestion(val branch: Branch, val distance: Double?) {
    val distanceLabel: String?
        get() = distance?.let {
            if (it < 1.0) "${(it * 1000).roundToInt()}m"
            else (it * 10).roundToInt().let { tenths -> "${tenths / 10}.${tenths % 10}km" }
        }
}

internal data class GroupStoreSuggestions(
    val recent: List<GroupStoreSuggestion>,
    val nearby: List<GroupStoreSuggestion>,
    val all: List<GroupStoreSuggestion>,
)

internal fun groupStoreSuggestions(
    branches: List<Branch>,
    location: GeoPoint?,
    recentOrderStoreIds: List<String>,
): GroupStoreSuggestions {
    val all = branches.filter { it.isOpen }.distinctBy { it.id }.map { branch ->
        val distance = if (location != null && branch.location != null)
            distanceKm(location, branch.location).takeIf { it.isFinite() } else null
        GroupStoreSuggestion(branch, distance)
    }.sortedBy { it.distance ?: Double.POSITIVE_INFINITY }
    val byId = all.associateBy { it.branch.id }
    val recent = recentOrderStoreIds.distinct().mapNotNull(byId::get).take(3)
    val recentIds = recent.map { it.branch.id }.toSet()
    val nearby = all.filterNot { it.branch.id in recentIds }
        .filter { location == null || it.distance != null }.take(5)
    return GroupStoreSuggestions(recent, nearby, all)
}

internal fun List<GroupStoreSuggestion>.matchingStoreQuery(query: String): List<GroupStoreSuggestion> {
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return filter { store ->
        terms.all { term ->
            store.branch.name.contains(term, ignoreCase = true) ||
                store.branch.address.contains(term, ignoreCase = true)
        }
    }
}
