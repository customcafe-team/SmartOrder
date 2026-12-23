package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal const val RECENT_ORDER_STORE_LIMIT = 20

@Serializable
internal data class RecentOrderStoreIds(
    @SerialName("user_id") val userId: String,
    @SerialName("store_ids") val storeIds: List<String>,
) {
    fun checked(ownerId: String): List<String> {
        require(ownerId.isNotBlank() && userId == ownerId)
        require(storeIds.size <= RECENT_ORDER_STORE_LIMIT)
        require(storeIds.all { it.isNotBlank() } && storeIds.distinct().size == storeIds.size)
        return storeIds
    }
}

/** Keep the server's most-recent-order ordering; never infer IDs from store names. */
internal fun recentOrderBranches(storeIds: List<String>, branches: List<Branch>): List<Branch> {
    val byId = branches.associateBy { it.id }
    return storeIds.distinct().mapNotNull(byId::get)
}
