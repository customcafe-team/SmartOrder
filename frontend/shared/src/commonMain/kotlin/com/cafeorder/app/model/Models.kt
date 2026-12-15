package com.cafeorder.app.model

data class GeoPoint(val latitude: Double, val longitude: Double)

data class Branch(
    val id: String,
    val name: String,
    val address: String,
    val location: GeoPoint? = null,
)

data class MenuCategory(val id: String, val name: String)

data class MenuItem(
    val id: String,
    val categoryId: String,
    val name: String,
    val price: Int,
    val description: String = "",
)

data class CartItem(val menu: MenuItem, val quantity: Int = 1)

data class Member(val id: String, val name: String)

/** 그룹 주문 진행 상태: 대기 → 팀원 메뉴 수집 중 → 주문 완료 */
enum class GroupOrderStatus(val label: String) {
    WAITING("대기 중"),
    COLLECTING("메뉴 선택 중"),
    ORDERED("주문 완료"),
}

data class Group(
    val id: String,
    val name: String,
    val leaderId: String,
    val members: List<Member>,
    val status: GroupOrderStatus = GroupOrderStatus.WAITING,
    /** key = memberId, value = 그 팀원이 고른 메뉴 */
    val selections: Map<String, MenuItem> = emptyMap(),
)

data class UserProfile(
    val id: String,
    val name: String,
    val grade: String,
    val membershipCode: String,
    val showBarcodeOnLaunch: Boolean = false,
)
