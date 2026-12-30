package com.cafeorder.app.repository

import com.cafeorder.app.data.MenuRepository
import com.cafeorder.app.data.SupabaseStoreRepository
import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.MembershipProgress
import com.cafeorder.app.model.checked
import io.github.jan.supabase.postgrest.postgrest
import com.cafeorder.app.data.remote.CafeSupabaseConfig
import com.cafeorder.app.data.remote.createCafeSupabaseClient
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import com.cafeorder.app.model.isProfileJpeg
import io.ktor.http.ContentType
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class AccountProfile(
    val id: String,
    val name: String? = null,
    val grade: String? = null,
    val role: String? = null,
    val status: String? = null,
    @SerialName("staff_store_id") val staffStoreId: String? = null,
) {
    val isActiveStaff: Boolean get() = role == "ADMIN" && status == "ACTIVE"
    val isActiveCustomer: Boolean get() = role == "USER" && status == "ACTIVE"
}

/** Remote authentication only. Never store a password or a synthetic logged-in flag. */
class CafeAuthRepository private constructor(private val client: SupabaseClient) {
    val sessionStatus get() = client.auth.sessionStatus

    suspend fun signIn(address: String, secret: String) {
        client.auth.signInWith(Email) {
            email = address
            password = secret
        }
        check(client.auth.currentSessionOrNull() != null)
    }

    /** False means no session was issued (for example, email confirmation is required). */
    suspend fun signUp(address: String, secret: String, displayName: String): Boolean {
        client.auth.signUpWith(Email) {
            email = address
            password = secret
            data = buildJsonObject { put("name", displayName) }
        }
        return client.auth.currentSessionOrNull() != null
    }

    /** Read only the signed-in user's profile. The server must also enforce RLS. */
    suspend fun loadOwnProfile(userId: String): AccountProfile? {
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        return client.from("profiles").select(columns = Columns.list("id", "name", "grade", "role", "status", "staff_store_id")) {
            filter { eq("id", userId) }
        }.decodeList<AccountProfile>().singleOrNull()
    }

    suspend fun updateOwnName(userId: String, name: String): AccountProfile {
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        val saved = client.postgrest.rpc("siso_update_my_name", buildJsonObject {
            put("p_name", name)
        }).decodeAs<AccountProfile>()
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        check(saved.id == userId && saved.isActiveCustomer)
        return saved
    }

    suspend fun loadOwnAvatar(userId: String): ByteArray? {
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        val bucket = client.storage.from("siso-profile-photos")
        val path = "$userId/profile.jpg"
        val photo = if (bucket.exists(path)) bucket.downloadAuthenticated(path) else null
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        return photo?.takeIf(::isProfileJpeg)
    }

    suspend fun saveOwnAvatar(userId: String, photo: ByteArray) {
        require(isProfileJpeg(photo))
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        client.storage.from("siso-profile-photos").upload("$userId/profile.jpg", photo) {
            upsert = true
            contentType = ContentType.Image.JPEG
        }
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
    }

    /** Read-only, authenticated membership progress. Actual eligible purchases are computed by DB. */
    internal suspend fun loadOwnMembershipProgress(userId: String): MembershipProgress {
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        check(loadOwnProfile(userId)?.isActiveCustomer == true)
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        val progress = client.postgrest.rpc(
            function = "get_my_membership_progress",
            parameters = buildJsonObject {},
        ).decodeAs<MembershipProgress>()
        check(client.auth.currentSessionOrNull()?.user?.id == userId)
        return progress.checked(userId)
    }

    suspend fun loadMenus(): List<MenuItem> = MenuRepository(client).fetchMenus()

    suspend fun loadStores(): List<Branch> = SupabaseStoreRepository(client).fetchStores()

    fun favoritesFor(userId: String): FavoriteRepository = SupabaseFavoriteRepository(client, userId)
    fun ordersFor(userId: String): OrderRepository = SupabaseOrderRepository(client, userId)

    fun orderHistoryFor(userId: String): OrderHistoryRepository =
        OrderHistoryRepository(client, userId, ::loadOwnProfile)

    fun notificationsFor(userId: String): NotificationRepository =
        SupabaseNotificationRepository(client, userId, ::loadOwnProfile)

    fun groupsFor(userId: String): GroupDirectoryRepository =
        SupabaseGroupDirectoryRepository(client, userId, ::loadOwnProfile)

    fun groupRoomFor(userId: String): GroupRoomRepository =
        GroupRoomRepository(client, userId, ::loadOwnProfile)

    fun staffFor(profile: AccountProfile): StaffRepository =
        StaffRepository(client, profile, ::loadOwnProfile)

    suspend fun signOut() {
        client.auth.signOut()
    }

    companion object {
        // Keep one client across recomposition and Activity recreation.
        val instance: CafeAuthRepository? by lazy {
            val url = CafeSupabaseConfig.projectUrl
            val key = CafeSupabaseConfig.publishableKey
            if (url.isBlank() || key.isBlank()) null
            else CafeAuthRepository(createCafeSupabaseClient(url, key))
        }
    }

    suspend fun claimCoupon(couponId: String): Result<ClaimCouponResult> =
        CouponRepository(client).claimCoupon(couponId)

    suspend fun loadMyCoupons(): Result<List<UserCouponRow>> =
        CouponRepository(client).loadMyCoupons()

    suspend fun loadPastCoupons(userId: String): Result<List<UserCouponRow>> =
        CouponRepository(client).loadPastCoupons(userId)
}
