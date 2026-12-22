package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MembershipTier(
    val grade: String,
    @SerialName("minimum_amount") val minimumAmount: Long,
)

/** Previously agreed three-month criteria; used only as a guide if live progress is unavailable. */
internal val membershipGuideTiers = listOf(
    MembershipTier("BASIC", 0L),
    MembershipTier("SILVER", 100_000L),
    MembershipTier("GOLD", 500_000L),
    MembershipTier("DIAMOND", 1_000_000L),
)

@Serializable
data class MembershipProgress(
    @SerialName("user_id") val userId: String,
    @SerialName("current_grade") val currentGrade: String,
    @SerialName("eligible_amount") val eligibleAmount: Long,
    val tiers: List<MembershipTier>,
) {
    val nextTier: MembershipTier?
        get() = tiers.indexOfFirst { it.grade == currentGrade }.takeIf { it >= 0 }
            ?.let { tiers.getOrNull(it + 1) }

    /** Use only the server's qualifying amount, never the client's test order total. */
    val amountToNext: Long?
        get() = nextTier?.let { (it.minimumAmount - eligibleAmount).coerceAtLeast(0L) }
}

internal fun MembershipProgress.checked(ownerId: String): MembershipProgress {
    require(ownerId.isNotBlank() && userId == ownerId)
    require(eligibleAmount >= 0L)
    require(tiers.isNotEmpty() && tiers.first().minimumAmount == 0L)
    require(tiers.all { it.grade.isNotBlank() && it.minimumAmount >= 0 })
    require(tiers.map { it.grade }.distinct().size == tiers.size)
    require(tiers.zipWithNext().all { (a, b) -> a.minimumAmount < b.minimumAmount })
    require(tiers.any { it.grade == currentGrade })
    return this
}

internal fun Long.membershipWon(): String {
    val digits = toString()
    return digits.reversed().chunked(3).joinToString(",").reversed() + "원"
}
