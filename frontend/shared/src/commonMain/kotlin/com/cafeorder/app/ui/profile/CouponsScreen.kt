package com.cafeorder.app.ui.profile

import androidx.compose.foundation.background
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
import com.cafeorder.app.model.couponHoursLabel
import com.cafeorder.app.model.couponSeoulTime
import com.cafeorder.app.model.hasBeenRedeemed
import com.cafeorder.app.model.isIssuedToday
import com.cafeorder.app.ui.components.rememberCouponNow
import com.cafeorder.app.ui.components.ScreenHeader

@Composable
fun CouponsScreen(
    onBack: () -> Unit,
    onLoadCoupons: suspend () -> Result<List<UserCouponRow>>,
    onGoOrder: () -> Unit,
) {
    val creamBg = Color(0xFFFAF7F2)
    val darkBrown = Color(0xFF2E2119)
    val muted = Color(0xFF7D6E63)
    var coupons by remember { mutableStateOf<List<UserCouponRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val now = rememberCouponNow()
    val seoulTime = couponSeoulTime(now)
    val todaysCoupons = coupons.filter { it.isIssuedToday(seoulTime) }
    var refreshVersion by remember { mutableStateOf(0) }

    LaunchedEffect(seoulTime.date, refreshVersion) {
        loading = true
        errorMsg = null
        onLoadCoupons()
            .onSuccess { coupons = it }
            .onFailure { errorMsg = it.message ?: "쿠폰을 불러오지 못했습니다." }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(creamBg),
    ) {
        ScreenHeader("쿠폰함", onBack)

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
            todaysCoupons.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("보유한 쿠폰이 없어요.", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = darkBrown)
                        Spacer(Modifier.height(6.dp))
                        Text("메뉴 화면 배너에서 오늘의 쿠폰을 받아보세요!", fontSize = 13.sp, color = muted)
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(todaysCoupons, key = { it.id }) { item ->
                        val isUsed = item.hasBeenRedeemed()
                        val info = item.coupons
                        // No cart selected here: actual minimum-order validation belongs to checkout.
                        val reason = item.checkoutCouponUnavailableReason(Int.MAX_VALUE, seoulTime)
                        val usable = reason == null
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = if (usable) Color.White else Color(0xFFEEE8E0),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (isUsed) "사용 완료" else if (usable) "사용 가능" else "사용 불가",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (usable) Color(0xFF3E6B48) else muted,
                                    )
                                    Text(
                                        text = "발급일 ${item.issuedDate}",
                                        fontSize = 11.sp,
                                        color = muted,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = info?.title ?: item.couponId,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUsed) muted else darkBrown,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${info?.discountAmount ?: 0}원 할인 · 최소 ${info?.minOrderAmount ?: 0}원 주문",
                                    fontSize = 13.sp,
                                    color = muted,
                                )
                                if (info != null) {
                                    Text(
                                        text = info.couponHoursLabel(),
                                        fontSize = 12.sp,
                                        color = muted,
                                    )
                                }
                                if (!isUsed && reason != null) {
                                    Text(
                                        reason,
                                        color = MaterialTheme.colorScheme.error,
                                        fontSize = 12.sp,
                                    )
                                }
                                if (usable) {
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = onGoOrder,
                                        modifier = Modifier.fillMaxWidth().height(40.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = darkBrown),
                                    ) {
                                        Text("주문하러 가기", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
