package com.cafeorder.app.model

data class GeoPoint(val latitude: Double, val longitude: Double)

data class Branch(
    val id: String,
    val name: String,
    val address: String,
    val location: GeoPoint? = null,
    val isOpen: Boolean = true,
    val imageUrl: String? = null,
)

data class MenuCategory(val id: String, val name: String)

enum class MenuSaleStatus { AVAILABLE, SOLD_OUT, STOPPED, UNKNOWN }

data class MenuItem(
    val id: String,
    val categoryId: String,
    val name: String,
    val price: Int,
    val description: String = "",
    val imageUrl: String? = null,
    val storeId: String? = null,
    val isAvailable: Boolean = true,
    val catalogId: String? = null,
    val saleStatus: MenuSaleStatus = MenuSaleStatus.AVAILABLE,
    val stockQuantity: Int? = null,
    val catalogActive: Boolean = true,
    // Null is an explicitly common catalog; a non-null id is the only permitted store.
    val exclusiveStoreId: String? = null,
) {
    val visibleInCatalog: Boolean
        get() = catalogActive && saleStatus != MenuSaleStatus.STOPPED
    val availabilityLabel: String?
        get() = when {
            !visibleInCatalog -> "판매 중지"
            saleStatus == MenuSaleStatus.SOLD_OUT || stockQuantity == 0 -> "품절"
            saleStatus == MenuSaleStatus.UNKNOWN -> "판매 상태 확인 필요"
            !isAvailable -> "주문 불가"
            else -> null
        }

    /** Only display a registered, positive stock count for a sellable menu. */
    val remainingStockLabel: String?
        get() = stockQuantity?.takeIf { it > 0 && canSupply(1) }?.let { "남은 수량 ${it}개" }

    fun canSupply(quantity: Int): Boolean = quantity > 0 && visibleInCatalog && isAvailable &&
        saleStatus == MenuSaleStatus.AVAILABLE && (stockQuantity == null || quantity <= stockQuantity)
}

/** Only catalog identity spans stores; names and branch menu IDs do not. */
internal val MenuItem.favoriteCatalogKey: String get() = catalogId?.takeIf { it.isNotBlank() } ?: id

data class CartItem(val menu: MenuItem, val quantity: Int = 1)

/** 그룹 내 역할 */
enum class GroupRole(val label: String) {
    LEADER("대표"),
    MEMBER("팀원"),
}

/** 그룹 멤버십 활성/이탈 여부 (과거 이력 보존을 위해 행 유지) */
enum class GroupMemberStatus(val label: String) {
    ACTIVE("참여 중"),
    LEFT("나감"),
}

/** 참여 여부 및 메뉴 담기/결제 진행 상태 */
enum class GroupParticipationState(val label: String) {
    OPTED_OUT("주문 미참여"),
    SELECTING("메뉴 담는 중"),
    MENU_CONFIRMED("메뉴 확정 완료"),
    PAID("결제 완료"),
}

/** 그룹 주문 결제 방식 */
enum class PaymentMode(val label: String) {
    LEADER_PAY("대표 결제"),
    DUTCH_PAY("더치페이"),
}

/** 그룹 진행 상태 */
enum class GroupOrderStatus(val label: String) {
    WAITING("대기 중"),
    COLLECTING("메뉴 선택 중"),
    ORDERED("주문 완료"),
    CANCELLED("그룹 종료"),
}

data class GroupMember(
    val id: String,
    val name: String,
    val role: GroupRole = GroupRole.MEMBER,
    val status: GroupMemberStatus = GroupMemberStatus.ACTIVE,
    val groupNickname: String? = null,
    val participationState: GroupParticipationState = GroupParticipationState.SELECTING,
) {
    /** 그룹 닉네임 미설정 시 기본 이름 사용 */
    val displayName: String
        get() = groupNickname?.trim()?.takeIf { it.isNotEmpty() } ?: name

    /** 주문 미참여(OPTED_OUT) 또는 이탈(LEFT) 멤버는 대기/완료 카운트 대상에서 제외 */
    val countsTowardOrder: Boolean
        get() = status == GroupMemberStatus.ACTIVE && participationState != GroupParticipationState.OPTED_OUT
}

data class Group(
    val id: String,
    val name: String,
    val branchId: String? = null,
    val leaderId: String,
    val members: List<GroupMember>,
    val paymentMode: PaymentMode = PaymentMode.LEADER_PAY,
    val deadlineEpochMillis: Long? = null,
    val status: GroupOrderStatus = GroupOrderStatus.WAITING,
    /** 기존 화면/로컬 저장 호환용: key = memberId, value = 선택 메뉴 */
    val selections: Map<String, MenuItem> = emptyMap(),
    /** 옵션/수량까지 포함한 멤버별 선택 내역 */
    val detailedSelections: Map<String, List<ConfiguredCartItem>> = emptyMap(),
) {
    val activeMembers: List<GroupMember>
        get() = members.filter { it.status == GroupMemberStatus.ACTIVE }

    val targetParticipants: List<GroupMember>
        get() = members.filter { it.countsTowardOrder }

    val completedCount: Int
        get() = when (paymentMode) {
            PaymentMode.LEADER_PAY -> targetParticipants.count {
                it.participationState == GroupParticipationState.MENU_CONFIRMED ||
                        it.participationState == GroupParticipationState.PAID
            }
            PaymentMode.DUTCH_PAY -> targetParticipants.count {
                it.participationState == GroupParticipationState.PAID
            }
        }

    val targetCount: Int
        get() = targetParticipants.size

    fun canLeaderProceed(nowEpochMillis: Long): Boolean {
        if (status != GroupOrderStatus.COLLECTING) return false
        val isTimeExpired = deadlineEpochMillis != null && nowEpochMillis >= deadlineEpochMillis
        val allCompleted = targetCount == 0 || completedCount >= targetCount
        return allCompleted || isTimeExpired
    }
}

data class UserProfile(
    val id: String,
    val name: String,
    val grade: String,
    val membershipCode: String,
    val showBarcodeOnLaunch: Boolean = false,
)