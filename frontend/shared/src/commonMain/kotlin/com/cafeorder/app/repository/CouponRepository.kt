package com.cafeorder.app.repository

import com.cafeorder.app.model.couponSeoulTime
import com.cafeorder.app.model.isIssuedToday
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class ClaimCouponResult(
    @SerialName("user_coupon_id") val userCouponId: String,
    @SerialName("coupon_id") val couponId: String,
    @SerialName("discount_amount") val discountAmount: Int,
    @SerialName("issued_date") val issuedDate: String,
    @SerialName("already_claimed") val alreadyClaimed: Boolean,
    val used: Boolean,
)

@Serializable
data class CouponMasterInfo(
    val id: String,
    val title: String,
    @SerialName("discount_amount") val discountAmount: Int,
    @SerialName("min_order_amount") val minOrderAmount: Int,
    @SerialName("valid_start_hour") val validStartHour: Int,
    @SerialName("valid_end_hour") val validEndHour: Int,
    @SerialName("weekdays_only") val weekdaysOnly: Boolean,
)

@Serializable
data class UserCouponRow(
    val id: String,
    @SerialName("coupon_id") val couponId: String,
    @SerialName("issued_date") val issuedDate: String,
    @SerialName("used_at") val usedAt: String? = null,
    @SerialName("used_order_id") val usedOrderId: String? = null,
    val coupons: CouponMasterInfo? = null,
)

class CouponRepository(
    private val client: SupabaseClient,
) {
    suspend fun claimCoupon(couponId: String): Result<ClaimCouponResult> = runCatching {
        client.postgrest.rpc(
            function = "claim_coupon",
            parameters = buildJsonObject {
                put("p_coupon_id", couponId)
            },
        ).decodeAs<ClaimCouponResult>()
    }

    suspend fun loadMyCoupons(): Result<List<UserCouponRow>> = runCatching {
        val today = couponSeoulTime()
        val rows = client.from("user_coupons")
            .select(
                columns = Columns.raw(
                    "id, coupon_id, issued_date, used_at, used_order_id, coupons(id, title, discount_amount, min_order_amount, valid_start_hour, valid_end_hour, weekdays_only)"
                )
            ) {
                filter { eq("issued_date", today.date) }
            }.decodeList<UserCouponRow>()
        // Recheck after the request, in case midnight passed while loading.
        val current = couponSeoulTime()
        rows.filter { it.isIssuedToday(current) }.sortedByDescending { it.issuedDate }
    }
}
