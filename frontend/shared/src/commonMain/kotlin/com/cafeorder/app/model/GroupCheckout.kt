package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Immutable, server-priced review. A commit must match this exact revision. */
@Serializable
data class GroupCheckoutSnapshot(
    @SerialName("group_id") val groupId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("leader_id") val leaderId: String,
    @SerialName("store_id") val storeId: String,
    val revision: String,
    @SerialName("can_confirm") val canConfirm: Boolean,
    @SerialName("all_others_declined") val allOthersDeclined: Boolean,
    @SerialName("can_convert") val canConvert: Boolean,
    @SerialName("total_amount") val totalAmount: Int,
    val participants: List<GroupCheckoutMember>,
)

@Serializable
data class GroupCheckoutMember(
    @SerialName("user_id") val userId: String,
    val nickname: String,
    val status: String,
    val items: List<GroupCheckoutLine>,
)

@Serializable
data class GroupCheckoutLine(
    @SerialName("menu_id") val menuId: String,
    @SerialName("menu_name") val menuName: String,
    @SerialName("selected_options") val selectedOptions: JsonObject,
    val quantity: Int,
    @SerialName("unit_price") val unitPrice: Int,
) {
    val amount: Long get() = unitPrice.toLong() * quantity
}

@Serializable
data class GroupConfirmedOrder(
    @SerialName("order_id") val orderId: String,
    @SerialName("store_id") val storeId: String,
    @SerialName("total_amount") val totalAmount: Int,
    val status: String,
)

@Serializable
data class GroupConvertedCart(
    @SerialName("session_id") val sessionId: String,
    @SerialName("moved_items") val movedItems: Int,
    @SerialName("session_status") val sessionStatus: String,
)

internal fun GroupCheckoutSnapshot.checked(groupId: String, sessionId: String, ownerId: String): GroupCheckoutSnapshot {
    require(this.groupId == groupId && this.sessionId == sessionId && leaderId == ownerId)
    require(storeId.isNotBlank() && revision.isNotBlank() && totalAmount >= 0)
    require(participants.isNotEmpty() && participants.map { it.userId }.distinct().size == participants.size)
    require(participants.all { member ->
        member.userId.isNotBlank() && member.nickname.isNotBlank() &&
            member.status in setOf("INVITED", "JOINED", "DECLINED", "MENU_CONFIRMED", "PAID") &&
            (member.status != "DECLINED" || member.items.isEmpty()) &&
            member.items.all { it.menuId.isNotBlank() && it.menuName.isNotBlank() &&
                it.quantity in 1..99 && it.unitPrice >= 0 && it.amount <= Int.MAX_VALUE } &&
            member.items.map { it.menuId to it.selectedOptions }.distinct().size == member.items.size
    })
    require(participants.sumOf { member -> member.items.sumOf { it.amount } } == totalAmount.toLong())
    val others = participants.filter { it.userId != ownerId }
    require(allOthersDeclined == (others.isNotEmpty() && others.all { it.status == "DECLINED" }))
    require(!canConfirm || (!allOthersDeclined && participants.any { it.items.isNotEmpty() }))
    require(!canConvert || (allOthersDeclined && participants.any { it.userId == ownerId && it.items.isNotEmpty() }))
    return this
}

internal fun GroupConfirmedOrder.matchesReview(review: GroupCheckoutSnapshot): Boolean =
    orderId.isNotBlank() && storeId == review.storeId && totalAmount == review.totalAmount && status == "RECEIVED"

internal fun GroupConvertedCart.matchesReview(review: GroupCheckoutSnapshot): Boolean =
    sessionId == review.sessionId && sessionStatus == "CANCELLED" && movedItems > 0
