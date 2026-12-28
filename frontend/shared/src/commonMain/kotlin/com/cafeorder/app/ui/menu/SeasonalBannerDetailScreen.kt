package com.cafeorder.app.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import com.cafeorder.app.repository.ClaimCouponResult
import kotlinx.coroutines.launch

data class SeasonalBannerContent(
    val id: String,
    val topBarTitle: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val meta: String,
    val imageAsset: HaruAsset,
    val ctaTitle: String,
    val ctaSubtitle: String,
    val ctaButtonText: String,
)

private val seasonalBannerContents = mapOf(
    "seasonal_1" to SeasonalBannerContent(
        id = "seasonal_1",
        topBarTitle = "여름 신메뉴 이야기",
        eyebrow = "SEASON SPECIAL STORY",
        title = "초록빛 말차와 붉은 딸기,\n여름의 싱그러운 하모니",
        subtitle = "제주 말차와 국산 생딸기가 선사하는 Berry & Matcha Blossom",
        meta = "시소커피 메뉴개발팀 | 2026.06.21",
        imageAsset = HaruAsset.SEASONAL_1_DETAIL,
        ctaTitle = "여름 신메뉴 페어링 세트",
        ctaSubtitle = "말차 크림 베리 라떼 + 생딸기 타르트 → 9,500원 (800원 특별 할인)",
        ctaButtonText = "신메뉴 주문하러 가기 →",
    ),
    "seasonal_2" to SeasonalBannerContent(
        id = "seasonal_2",
        topBarTitle = "모닝 할인 이벤트",
        eyebrow = "MORNING SMART ORDER EVENT",
        title = "오늘도 시원하게,\n하루 한 잔 1,000원 할인",
        subtitle = "평일 오전 8시부터 11시까지 스마트오더 쿠폰 혜택",
        meta = "시소커피 이벤트팀 | 평일 08:00 ~ 11:00",
        imageAsset = HaruAsset.SEASONAL_2_DETAIL,
        ctaTitle = "여름 모닝 특별 혜택",
        ctaSubtitle = "오늘의 모닝 커피 1,000원 즉시 할인 받기",
        ctaButtonText = "쿠폰 받고 주문하러 가기 →",
    ),
    "seasonal_3" to SeasonalBannerContent(
        id = "seasonal_3",
        topBarTitle = "여름 에이드 페어링",
        eyebrow = "SUMMER SPECIAL PAIRING",
        title = "상큼한 과일과 시원한 에이드",
        subtitle = "Fresh Citrus Ade & Fruit Desserts",
        meta = "시소커피 메뉴개발팀 | 2026.06.21",
        imageAsset = HaruAsset.SEASONAL_3_DETAIL,
        ctaTitle = "에이드 + 디저트 페어링 세트",
        ctaSubtitle = "시원한 에이드 + 과일 타르트 → 8,500원 (800원 특별 할인)",
        ctaButtonText = "인기 메뉴 주문하러 가기 →",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeasonalBannerDetailScreen(
    bannerId: String,
    onBack: () -> Unit,
    onCtaClick: (String) -> Unit,
    onClaimCoupon: suspend (String) -> Result<ClaimCouponResult>,
) {
    val content = seasonalBannerContents[bannerId] ?: seasonalBannerContents.getValue("seasonal_1")
    val creamBg = Color(0xFFFAF7F2)
    val darkBrown = Color(0xFF2E2119)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var claiming by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = creamBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(content.topBarTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Text("‹", fontSize = 28.sp, fontWeight = FontWeight.Normal, color = darkBrown)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = creamBg),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(creamBg)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Text(content.eyebrow, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3E6B48))
                Spacer(Modifier.height(6.dp))
                Text(content.title, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = darkBrown)
                Spacer(Modifier.height(6.dp))
                Text(content.subtitle, fontSize = 13.sp, color = Color(0xFF6B5E54))
                Spacer(Modifier.height(8.dp))
                Text(content.meta, fontSize = 11.sp, color = Color(0xFF8C7F75))
            }

            HaruImage(
                asset = content.imageAsset,
                modifier = Modifier.fillMaxWidth(),
                contentDescription = content.title,
                contentScale = ContentScale.FillWidth,
            )

            Surface(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFF3ECE2),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(content.ctaTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = darkBrown)
                    Spacer(Modifier.height(4.dp))
                    Text(content.ctaSubtitle, fontSize = 12.sp, color = Color(0xFF5A4C43))
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = !claiming,
                        onClick = {
                            if (content.id == "seasonal_2") {
                                scope.launch {
                                    claiming = true
                                    onClaimCoupon("MORNING_1000")
                                        .onSuccess { res ->
                                            val msg = when {
                                                res.used -> "오늘 발급받은 쿠폰을 이미 사용하셨어요."
                                                res.alreadyClaimed -> "이미 오늘 발급받은 1,000원 할인 쿠폰이 있어요!"
                                                else -> "1,000원 할인 쿠폰이 발급되었어요!"
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                        .onFailure { e ->
                                            snackbarHostState.showSnackbar(e.message ?: "쿠폰 발급에 실패했습니다.")
                                        }
                                    claiming = false
                                }
                            } else {
                                onCtaClick(content.id)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = darkBrown),
                    ) {
                        Text(
                            if (claiming) "발급 중..." else content.ctaButtonText,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

