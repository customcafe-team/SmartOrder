package com.cafeorder.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.model.checkoutCouponUnavailableReason
import com.cafeorder.app.model.couponSeoulTime
import com.cafeorder.app.model.hasBeenRedeemed
import com.cafeorder.app.model.isIssuedToday
import com.cafeorder.app.ui.components.CouponCardContent
import com.cafeorder.app.ui.components.rememberCouponNow
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.theme.Cream
import com.cafeorder.app.ui.theme.Hairline
import com.cafeorder.app.ui.theme.Paper

@Composable
fun CouponsScreen(
    ownerId: String,
    onBack: () -> Unit,
    onLoadCoupons: suspend () -> Result<List<UserCouponRow>>,
    past: Boolean = false,
    onOpenPastCoupons: (() -> Unit)? = null,
) {
    val creamBg = Color(0xFFFAF7F2)
    val darkBrown = Color(0xFF2E2119)
    val muted = Color(0xFF7D6E63)
    var coupons by remember(ownerId, past) { mutableStateOf<List<UserCouponRow>>(emptyList()) }
    var loading by remember(ownerId, past) { mutableStateOf(true) }
    var errorMsg by remember(ownerId, past) { mutableStateOf<String?>(null) }
    val now = rememberCouponNow()
    val seoulTime = couponSeoulTime(now)
    val visibleCoupons = coupons.filter {
        if (past) it.issuedDate < seoulTime.date else it.isIssuedToday(seoulTime)
    }
    var refreshVersion by remember(ownerId, past) { mutableStateOf(0) }

    LaunchedEffect(ownerId, past, seoulTime.date, refreshVersion) {
        loading = true
        errorMsg = null
        onLoadCoupons()
            .onSuccess { coupons = it }
            .onFailure { errorMsg = if (past) "지난 쿠폰을 불러오지 못했어요." else "쿠폰을 불러오지 못했어요." }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(creamBg),
    ) {
        ScreenHeader(if (past) "지난 쿠폰" else "쿠폰함", onBack, trailing = {
            if (!past && onOpenPastCoupons != null) {
                TextButton(onClick = onOpenPastCoupons, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text("지난 쿠폰", color = muted, style = MaterialTheme.typography.labelLarge)
                }
            }
        })

        when {
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = darkBrown)
                }
            }
            errorMsg != null -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(errorMsg ?: "", color = muted)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { refreshVersion++ }, colors = ButtonDefaults.buttonColors(containerColor = darkBrown)) {
                            Text("다시 시도", color = Color.White)
                        }
                    }
                }
            }
            visibleCoupons.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (past) "지난 쿠폰이 없어요." else "보유한 쿠폰이 없어요.",
                            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = darkBrown)
                        if (!past) {
                            Spacer(Modifier.height(6.dp))
                            Text("메뉴 화면 배너에서 오늘의 쿠폰을 받아보세요!", fontSize = 13.sp, color = muted)
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(visibleCoupons, key = { it.id }) { item ->
                        val isUsed = item.hasBeenRedeemed()
                        val info = item.coupons
                        // No cart selected here: actual minimum-order validation belongs to checkout.
                        val reason = if (past && !isUsed) "사용 기간이 지났어요."
                            else item.checkoutCouponUnavailableReason(Int.MAX_VALUE, seoulTime)
                        val usable = !past && reason == null
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (usable) Paper else Cream,
                            border = BorderStroke(1.dp, Hairline),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                CouponCardContent(
                                    coupon = item,
                                    discountAmount = info?.discountAmount,
                                    available = usable,
                                    statusText = when {
                                        isUsed -> "사용 완료"
                                        past -> "기간 만료"
                                        usable -> "사용 가능"
                                        else -> "사용 불가"
                                    },
                                    reason = if (isUsed) null else reason,
                                    highlightReason = !isUsed && reason != null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
