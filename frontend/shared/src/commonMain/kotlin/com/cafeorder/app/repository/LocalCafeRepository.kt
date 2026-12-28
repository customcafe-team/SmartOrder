package com.cafeorder.app.repository

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.data.FakeData
import com.cafeorder.app.model.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

/**
 * 서버 연동 전 사용하는 로컬 데이터 계층.
 * 화면 상태와 저장 키/직렬화 형식을 분리하되 기존 저장값은 그대로 호환한다.
 * Supabase용 Repository는 네트워크 호출을 위한 suspend API로 별도 구현한다.
 * 이 클래스의 더미 사용자/주문은 실제 인증 또는 서버 주문이 아니다.
 */
class LocalCafeRepository(
    private val storage: CafeLocalStore? = null,
    private val accountScoped: Boolean = false,
    private val accountId: String? = null,
) {
    val canUseMemberFeatures: Boolean get() = !accountScoped || accountId != null

    companion object {
        /** Never adopt old shared personal data into a real account. */
        fun forAccount(storage: CafeLocalStore, userId: String?): LocalCafeRepository {
            val prefix = if (userId == null) "guest" else "account.${userId.length}:$userId"
            val scoped = object : CafeLocalStore {
                private fun scopedKey(key: String) = if (key == "branch") key else "$prefix.$key"
                override fun read(key: String): String? = storage.read(scopedKey(key))
                override fun write(key: String, value: String) = storage.write(scopedKey(key), value)
                override fun writeDurable(key: String, value: String) = storage.writeDurable(scopedKey(key), value)
            }
            return LocalCafeRepository(scoped, accountScoped = true, accountId = userId)
        }
    }

    fun loadBranches(): List<Branch> = FakeData.branches
    fun loadCategories(): List<MenuCategory> = FakeData.categories.filterNot { it.id == "all" }
    fun loadMenus(): List<MenuItem> = FakeData.menus

    fun loadSavedBranch(branches: List<Branch>): Branch? =
        branches.firstOrNull { it.id == storage?.read("branch") }

    fun loadSelectedBranch(branches: List<Branch>): Branch? =
        loadSavedBranch(branches) ?: branches.firstOrNull()

    fun saveSelectedBranch(branch: Branch?) {
        storage?.write("branch", branch?.id.orEmpty())
    }

    fun loadSearchHistory(): List<String> = loadRecentValues("store_search_history", 10)
    fun saveSearchHistory(values: List<String>) = saveRecentValues("store_search_history", values, 10)

    private fun loadRecentValues(key: String, limit: Int): List<String> = runCatching {
        Json.decodeFromString<List<String>>(storage?.read(key).orEmpty())
            .filter { it.isNotBlank() }.distinct().take(limit)
    }.getOrDefault(emptyList())

    private fun saveRecentValues(key: String, values: List<String>, limit: Int) {
        storage?.write(key, Json.encodeToString(values.filter { it.isNotBlank() }.distinct().take(limit)))
    }

    fun loadLocationEnabled(): Boolean = storage?.read("nearby_location_enabled") != "false"
    fun saveLocationEnabled(value: Boolean) { storage?.write("nearby_location_enabled", value.toString()) }

    // Per-account preference on this device. Default off until push is integrated.
    fun loadPushNotificationsEnabled(): Boolean = storage?.read("push_notifications_enabled") == "true"
    fun savePushNotificationsEnabled(value: Boolean) { storage?.write("push_notifications_enabled", value.toString()) }

    fun loadUnreadOnly(): Boolean = storage?.read("notification_unread_only") == "true"
    fun saveUnreadOnly(value: Boolean) { storage?.write("notification_unread_only", value.toString()) }

    fun loadProfile(): UserProfile = (if (accountScoped) {
        UserProfile(id = accountId.orEmpty(), name = "", grade = "", membershipCode = "")
    } else FakeData.me).copy(
        showBarcodeOnLaunch = storage?.read("barcode_on_launch") == "true",
    )

    fun saveShowBarcodeOnLaunch(value: Boolean) {
        storage?.write("barcode_on_launch", value.toString())
    }

    fun loadFavoriteMenuIds(menus: List<MenuItem>): List<String> {
        if (!canUseMemberFeatures) return emptyList()
        val saved = storage?.read("favorite_menus").orEmpty().split(',').toSet()
        return menus.filter { it.id in saved || it.favoriteCatalogKey in saved }
            .map { it.favoriteCatalogKey }.distinct()
    }

    fun saveFavoriteMenuIds(ids: List<String>) {
        if (!canUseMemberFeatures) return
        storage?.write("favorite_menus", ids.joinToString(","))
    }

    fun loadFavoriteBranchIds(branches: List<Branch>): List<String> {
        if (!canUseMemberFeatures) return emptyList()
        val saved = storage?.read("favorite_branches").orEmpty().split(',').toSet()
        return branches.filter { it.id in saved }.map { it.id }
    }

    fun saveFavoriteBranchIds(ids: List<String>) {
        if (!canUseMemberFeatures) return
        storage?.write("favorite_branches", ids.joinToString(","))
    }

    fun loadPinnedGroupIds(): Set<String> {
        if (!canUseMemberFeatures) return emptySet()
        return runCatching {
            Json.decodeFromString<List<String>>(storage?.read("pinned_groups").orEmpty()).toSet()
        }.getOrDefault(emptySet())
    }

    fun savePinnedGroupIds(ids: Set<String>) {
        if (!canUseMemberFeatures) return
        storage?.write("pinned_groups", Json.encodeToString(ids.sorted()))
    }

    fun loadGroupReadMarkers(): Map<String, String> {
        if (!canUseMemberFeatures) return emptyMap()
        return runCatching {
            Json.decodeFromString<Map<String, String>>(storage?.read("group_read_markers").orEmpty())
        }.getOrDefault(emptyMap())
    }

    fun saveGroupReadMarkers(markers: Map<String, String>) {
        if (canUseMemberFeatures) storage?.write("group_read_markers", Json.encodeToString(markers))
    }

    // 이전 장바구니 포맷도 기본 옵션으로 복원한다.
    fun loadCart(menus: List<MenuItem>): List<ConfiguredCartItem> =
        decodeCart(storage?.read("cart").orEmpty(), menus)

    fun saveCart(items: List<ConfiguredCartItem>) {
        storage?.write("cart", encodeCart(items))
    }

    // Only the pending test attempt, not an authoritative order or payment, is stored locally.
    fun loadPendingTestOrder(): PendingTestOrder? {
        if (!accountScoped || accountId == null) return null
        val value = storage?.read("pending_test_order").orEmpty()
        return if (value.isBlank()) null else Json.decodeFromString<PendingTestOrder>(value)
            .also { check(it.cartRows.all { row -> row.userId == accountId }) }
    }

    fun savePendingTestOrder(attempt: PendingTestOrder?) {
        check(accountScoped && accountId != null)
        check(attempt == null || attempt.cartRows.all { it.userId == accountId })
        checkNotNull(storage).write("pending_test_order", attempt?.let { Json.encodeToString(it) }.orEmpty())
    }

    // Account-scoped sandbox recovery data. Never store a card number or a server secret.
    fun loadPendingPersonalPayment(): PendingPersonalPayment? {
        if (!accountScoped || accountId == null) return null
        val value = storage?.read("pending_personal_payment").orEmpty()
        return if (value.isBlank()) null else Json.decodeFromString<PendingPersonalPayment>(value)
            .also { it.validate(); check(it.cartRows.all { row -> row.userId == accountId }) }
    }

    fun savePendingPersonalPayment(attempt: PendingPersonalPayment?) {
        check(accountScoped && accountId != null)
        attempt?.let { it.validate(); check(it.cartRows.all { row -> row.userId == accountId }) }
        checkNotNull(storage).writeDurable("pending_personal_payment", attempt?.let { Json.encodeToString(it) }.orEmpty())
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    fun tossCustomerKey(): String {
        check(accountScoped && accountId != null)
        val store = checkNotNull(storage)
        val existing = store.read("toss_customer_key")
        if (!existing.isNullOrBlank()) {
            check(Regex("[A-Za-z0-9_=.@-]{22,255}").matches(existing))
            return existing
        }
        return kotlin.uuid.Uuid.random().toString().also { store.writeDurable("toss_customer_key", it) }
    }

    fun loadGroupNickname(groupId: String, userId: String): String? =
        storage?.read(groupNicknameKey(groupId, userId))?.takeIf { groupNicknameError(it) == null }

    fun saveGroupNickname(groupId: String, userId: String, nickname: String) {
        storage?.write(groupNicknameKey(groupId, userId), nickname)
    }

    // 기존 데모 그룹 상태/단일 메뉴 선택만 복원한다. 신규 회차 필드는 아직 저장하지 않는다.
    fun loadGroups(menus: List<MenuItem>): List<Group> = if (accountScoped) emptyList() else FakeData.groups.map { group ->
        val saved = storage?.read("group.${group.id}") ?: return@map group
        val parts = saved.split('|', limit = 2)
        val status = GroupOrderStatus.entries.firstOrNull { it.name == parts.firstOrNull() }
            ?: return@map group
        val selections = parts.getOrNull(1).orEmpty().split(',').mapNotNull { entry ->
            val pair = entry.split(':', limit = 2)
            val member = group.members.firstOrNull { it.id == pair.firstOrNull() }
            val menu = menus.firstOrNull { it.id == pair.getOrNull(1) }
            if (member != null && menu != null) member.id to menu else null
        }.toMap()
        group.copy(status = status, selections = selections)
    }

    fun saveGroup(group: Group) {
        if (accountScoped) return
        val picks = group.selections.entries.joinToString(",") { "${it.key}:${it.value.id}" }
        storage?.write("group.${group.id}", "${group.status.name}|$picks")
    }
}
