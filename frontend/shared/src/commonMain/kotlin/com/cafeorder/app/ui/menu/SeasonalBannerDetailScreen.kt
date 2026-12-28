package com.cafeorder.app.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.COUPON_TIME_UNAVAILABLE
import com.cafeorder.app.model.couponHoursLabel
import com.cafeorder.app.model.couponSeoulTime
import com.cafeorder.app.model.hasBeenRedeemed
import com.cafeorder.app.model.isWithinCouponWindow
import com.cafeorder.app.model.isCouponTimeRejection
import com.cafeorder.app.model.seasonalRecommendations
import com.cafeorder.app.repository.ClaimCouponResult
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.RegisterBackPreviewPage
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.rememberCouponNow
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private const val MORNING_COUPON_ID = "MORNING_1000"

@Composable
fun SeasonalBannerDetailScreen(
    bannerId: String,
    state: AppState,
    onBack: () -> Unit,
    accountId: String?,
    accountReady: Boolean,
    authLoading: Boolean,
    onLoginRequired: () -> Unit,
    onOpenCart: () -> Unit,
    onOpenCouponWallet: () -> Unit,
    onLoadCoupons: suspend () -> Result<List<UserCouponRow>>,
    onClaimCoupon: suspend (String) -> Result<ClaimCouponResult>,
) {
    when (bannerId) {
        "seasonal_2" -> MorningCouponEvent(
            state, onBack, accountId, accountReady, authLoading, onLoginRequired,
            onOpenCouponWallet, onLoadCoupons, onClaimCoupon,
        )
        "seasonal_1", "seasonal_3" -> SeasonalStoreMenus(state, bannerId, onBack, onLoginRequired, onOpenCart)
        else -> Column(Modifier.fillMaxSize().background(Paper)) {
            ScreenHeader("이벤트", onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("이벤트 정보를 확인할 수 없어요.", color = Muted)
            }
        }
    }
}

@Composable
private fun MorningCouponEvent(
    state: AppState,
    onBack: () -> Unit,
    accountId: String?,
    accountReady: Boolean,
    authLoading: Boolean,
    onLoginRequired: () -> Unit,
    onOpenCouponWallet: () -> Unit,
    onLoadCoupons: suspend () -> Result<List<UserCouponRow>>,
    onClaimCoupon: suspend (String) -> Result<ClaimCouponResult>,
) {
    val now = rememberCouponNow()
    val time = couponSeoulTime(now)
    val today = time.date
    val scope = rememberCoroutineScope()
    var owned by remember(accountId) { mutableStateOf<UserCouponRow?>(null) }
    var claimResult by remember(accountId) { mutableStateOf<ClaimCouponResult?>(null) }
    var checking by remember(accountId, today) { mutableStateOf(accountReady) }
    var claiming by remember(accountId) { mutableStateOf(false) }

    LaunchedEffect(accountId, accountReady, today) {
        if (accountReady && accountId != null) {
            checking = true
            val result = onLoadCoupons()
            currentCoroutineContext().ensureActive()
            result.onSuccess { rows ->
                owned = rows.firstOrNull { it.couponId == MORNING_COUPON_ID && it.issuedDate == today }
            }
            checking = false
        } else {
            owned = null
            checking = false
        }
    }

    val currentResult = claimResult?.takeIf { it.issuedDate == today && it.couponId == MORNING_COUPON_ID }
    val currentCoupon = owned?.takeIf { it.issuedDate == today && it.couponId == MORNING_COUPON_ID }
    val received = currentCoupon != null || currentResult != null
    val used = currentCoupon?.hasBeenRedeemed() == true || currentResult?.used == true
    val info = currentCoupon?.coupons
    // The event's confirmed campaign copy is used before issuance. Once available,
    // use the actual coupon definition/claim response, never a fabricated set or price.
    val discount = info?.discountAmount ?: currentResult?.discountAmount ?: 1000
    val hours = info?.couponHoursLabel() ?: "평일 08:00 ~ 11:00 사용 가능"
    val outOfTime = currentCoupon?.let { !it.isWithinCouponWindow(time) }
        ?: (!time.isWeekday || time.hour !in 8 until 11)

    Column(Modifier.fillMaxSize().background(Paper)) {
        ScreenHeader("모닝 할인 이벤트", if (claiming) null else onBack)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // Keep only the original photograph's upper area. The old printed coupon button
            // and its embedded terms are below this crop and are intentionally not controls.
            HaruImage(
                asset = HaruAsset.SEASONAL_2_DETAIL,
                modifier = Modifier.fillMaxWidth().aspectRatio(1.9f),
                contentDescription = "커피와 크루아상 이미지",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${discount.toWon()} 할인 쿠폰", style = MaterialTheme.typography.headlineSmall,
                        color = Walnut, fontWeight = FontWeight.Bold)
                    Text("평일 아침, 스마트오더로 주문할 때", style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
                HorizontalDivider(color = Hairline)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    CouponEventCondition("사용 시간", hours.removeSuffix(" 사용 가능"))
                    CouponEventCondition("사용 기간", "발급 당일")
                    info?.let { CouponEventCondition("최소 주문", it.minOrderAmount.toWon()) }
                    CouponEventCondition("사용 방법", "주문하기에서 쿠폰 적용")
                }
                if (received) {
                    Text(if (used) "오늘 받은 쿠폰을 이미 사용했어요." else "오늘 쿠폰을 발급받았어요.",
                        color = Walnut, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                if (!used && outOfTime) {
                    Text(COUPON_TIME_UNAVAILABLE, color = Danger, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        HorizontalDivider(color = Hairline)
        Column(Modifier.fillMaxWidth().background(Paper).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = {
                    when {
                        received -> onOpenCouponWallet()
                        accountId == null -> onLoginRequired()
                        accountReady -> scope.launch {
                            claiming = true
                            try {
                                val result = onClaimCoupon(MORNING_COUPON_ID)
                                currentCoroutineContext().ensureActive()
                                result.onSuccess { issued ->
                                    if (issued.couponId != MORNING_COUPON_ID || issued.issuedDate != couponSeoulTime().date) {
                                        state.showFeedback("쿠폰 발급 정보를 다시 확인해 주세요.")
                                    } else {
                                        claimResult = issued
                                        state.showFeedback(when {
                                            issued.used -> "오늘 받은 쿠폰을 이미 사용했어요."
                                            issued.alreadyClaimed -> "이미 오늘 발급받은 쿠폰이 있어요."
                                            else -> "${issued.discountAmount.toWon()} 할인 쿠폰이 발급되었어요."
                                        })
                                        val latest = onLoadCoupons()
                                        currentCoroutineContext().ensureActive()
                                        latest.onSuccess { rows ->
                                            owned = rows.firstOrNull { it.couponId == MORNING_COUPON_ID &&
                                                it.issuedDate == couponSeoulTime().date }
                                        }
                                    }
                                }.onFailure {
                                    state.showFeedback(if (isCouponTimeRejection(it.message, true)) COUPON_TIME_UNAVAILABLE
                                        else "쿠폰 발급에 실패했어요. 다시 시도해 주세요.")
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                state.showFeedback("쿠폰 발급 상태를 확인하지 못했어요. 다시 시도해 주세요.")
                            } finally {
                                claiming = false
                            }
                        }
                    }
                },
                enabled = !claiming && !checking && !authLoading && (accountId == null || accountReady),
                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(when {
                    claiming -> "발급 중…"
                    checking || authLoading || (accountId != null && !accountReady) -> "확인 중…"
                    received -> "쿠폰함 보기"
                    accountId == null -> "로그인하고 쿠폰 받기"
                    else -> "쿠폰 받기"
                }, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun CouponEventCondition(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
        Text(value, color = Walnut, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SeasonalStoreMenus(
    state: AppState,
    bannerId: String,
    onBack: () -> Unit,
    onLoginRequired: () -> Unit,
    onOpenCart: () -> Unit,
) {
    val branch = state.selectedBranch
    val recommendations = seasonalRecommendations(state.menus, branch?.id, bannerId)
    var detailId by remember(state, bannerId) { mutableStateOf<String?>(null) }
    val detail = state.menus.firstOrNull { menu ->
        menu.id == detailId && branch != null &&
            (menu.storeId == branch.id || menu.storeId == null) &&
            (menu.exclusiveStoreId == null || menu.exclusiveStoreId == branch.id)
    }
    LaunchedEffect(detailId, detail?.id) { if (detailId != null && detail == null) detailId = null }
    RegisterBackPreviewPage("seasonal:$bannerId" to detail?.id, if (detail != null) "seasonal:$bannerId" to null else null)
    if (detail != null) {
        MenuDetailScreen(
            menu = detail,
            isFavorite = state.isMenuFavorite(detail.id),
            onToggleFavorite = {
                if (state.canUseMemberFeatures) state.toggleMenuFavorite(detail.id) else onLoginRequired()
            },
            onBack = { detailId = null },
            orderingEnabled = state.canAddMenu(detail),
            availableQuantity = state.remainingStock(detail),
            syncLoading = state.favoritesBusy || (state.hasRemoteCart && !state.cartReady && state.cartError == null),
            onConfirm = { options, quantity ->
                if (!state.canUseMemberFeatures) {
                    onLoginRequired()
                    false
                } else {
                    state.addConfiguredToCartSynced(detail, options, quantity).also { success ->
                        if (success) detailId = null
                    }
                }
            },
        )
        return
    }
    val title = if (bannerId == "seasonal_1") "여름 추천 메뉴" else "에이드 & 디저트"
    val scope = rememberCoroutineScope()
    val loading = state.isLoadingMenus || state.isLoadingBranches
    val failed = state.menuLoadError != null || state.branchLoadError != null
    Column(Modifier.fillMaxSize().background(Paper)) {
        ScreenHeader(title, onBack, trailing = { CartIconButton(state.cartCount, onOpenCart) })
        Column(Modifier.fillMaxWidth().padding(horizontal = CompactListGutter, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(branch?.name ?: "매장 선택 필요", style = MaterialTheme.typography.titleMedium, color = Walnut)
            Text("현재 매장에서 판매하는 추천 메뉴", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        HorizontalDivider(color = Hairline)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                failed -> Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text("메뉴 정보를 불러오지 못했어요.", color = Muted)
                    TextButton(onClick = { scope.launch { state.loadBranches(); state.loadMenus() } }) { Text("다시 시도") }
                }
                loading && recommendations.isEmpty() -> Unit
                recommendations.isEmpty() -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text(if (branch == null) "매장을 선택한 후 확인해 주세요." else "현재 매장에서 주문 가능한 추천 메뉴가 없어요.",
                        color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = CompactListGutter)) {
                    items(recommendations, key = { it.id }) { menu ->
                        CustomerMenuRow(
                            menu = menu,
                            isFavorite = state.isMenuFavorite(menu.id),
                            inCart = state.isMenuInCart(menu.id),
                            orderingEnabled = state.canAddMenu(menu),
                            onToggleFavorite = {
                                if (state.canUseMemberFeatures) state.toggleMenuFavorite(menu.id) else onLoginRequired()
                            },
                            onOpenDetails = { detailId = menu.id },
                        )
                    }
                }
            }
            LoadingRingOverlay(loading, Modifier.matchParentSize())
        }
    }
}
