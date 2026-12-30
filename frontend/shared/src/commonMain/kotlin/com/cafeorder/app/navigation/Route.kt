package com.cafeorder.app.navigation

import com.cafeorder.app.model.ConfiguredCartItem

/** 화면 이동 단위. 메인(탭 5개) 안쪽 이동은 AppState.currentTab 이 담당. */
sealed interface Route {
    data object BranchSelect : Route
    data object Main : Route
    data object MenuSearch : Route
    data object Auth : Route
    data object SignUp : Route
    data object Settings : Route
    data object NotificationSettings : Route
    data class MembershipGrade(val ownerId: String) : Route
    data object OrderHistory : Route
    data class OrderDetail(val ownerId: String, val orderId: String) : Route
    data object Cart : Route
    data class CartEdit(val item: ConfiguredCartItem, val ownerId: String?) : Route
    data object Checkout : Route
    data object CheckoutCoupons : Route
    data object Payment : Route
    data class GroupDetail(val ownerId: String, val groupId: String) : Route
    data class GroupSettings(val ownerId: String, val groupId: String) : Route
    data class GroupCreate(val ownerId: String) : Route
    data class GroupJoin(val ownerId: String) : Route
    data class SeasonalDetail(val bannerId: String) : Route
    data object Coupons : Route
    data class PastCoupons(val ownerId: String) : Route
}


