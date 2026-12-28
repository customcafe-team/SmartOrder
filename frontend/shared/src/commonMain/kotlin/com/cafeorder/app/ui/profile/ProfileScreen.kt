package com.cafeorder.app.ui.profile

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import com.cafeorder.app.ui.components.PageLoadingRing
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cafeorder.app.repository.CafeAuthRepository
import io.github.jan.supabase.auth.status.SessionStatus
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.components.FakeBarcode

/** Session-specific profile layouts. Member controls are never composed for guests. */
@Composable
fun ProfileScreen(
    auth: CafeAuthRepository?, sessionStatus: SessionStatus?,
    accountProfile: AccountProfile?, profileLoading: Boolean, profileError: Boolean,
    onLoginRequired: () -> Unit, onOpenSettings: () -> Unit,
    onOpenOrderHistory: () -> Unit, onSignUpRequired: () -> Unit,
    onOpenFavorites: () -> Unit, onOpenGroups: () -> Unit,
    onOpenNotifications: () -> Unit, onFindStore: () -> Unit,
    onOpenMembershipGrade: () -> Unit,
    onOpenCoupons: () -> Unit,
) {
    val user = (sessionStatus as? SessionStatus.Authenticated)?.session?.user
    val initializing = sessionStatus == SessionStatus.Initializing
    var showHelp by remember { mutableStateOf(false) }

    // Reset scroll position when switching between guest and member layouts.
    val scroll = androidx.compose.runtime.key(user?.id) { rememberScrollState() }
    Column(
        Modifier.fillMaxSize().background(Paper).verticalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (initializing || user == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SettingsIconButton(onOpenSettings)
            }
        }
        when {
            initializing -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PageLoadingRing()
                    Text("로그인 상태 확인 중", color = Muted)
                }
            }
            user == null -> GuestProfile(
                configured = auth != null,
                onLogin = onLoginRequired,
                onSignUp = onSignUpRequired,
            )
            else -> {
                val own = accountProfile?.takeIf { it.id == user.id }
                val displayName = own?.name?.takeIf { it.isNotBlank() }
                val grade = own?.grade?.takeIf { it.isNotBlank() }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HaruImage(HaruAsset.PROFILE, Modifier.size(56.dp).clip(CircleShape),
                        contentDescription = null, contentScale = ContentScale.Fit)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(displayName?.let { "${it}님" } ?: when {
                            profileLoading -> "이름 확인 중"
                            profileError -> "이름을 불러올 수 없어요"
                            else -> "이름 미등록 또는 조회 제한"
                        }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    SettingsIconButton(onOpenSettings)
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Cream)
                        .clickable(role = Role.Button, onClick = onOpenMembershipGrade).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("회원 등급", Modifier.weight(1f), color = Walnut, style = MaterialTheme.typography.bodyMedium)
                    Text(grade ?: if (profileLoading) "확인 중" else "정보 없음",
                        color = Espresso, style = MaterialTheme.typography.titleMedium)
                    Text("›", color = Walnut, style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.fillMaxWidth()) {
                    Text("나의 활동", color = Muted, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    ProfileMenuRow("주문 내역", onOpenOrderHistory)
                    ProfileMenuRow("쿠폰함", onOpenCoupons)
                    ProfileMenuRow("찜한 메뉴와 매장", onOpenFavorites)
                    ProfileMenuRow("내 그룹", onOpenGroups)
                    ProfileMenuRow("알림", onOpenNotifications)
                    HorizontalDivider(color = Hairline)
                    Text("서비스", color = Muted, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    ProfileMenuRow("매장 찾기", onFindStore)
                    ProfileMenuRow("이용 안내", { showHelp = true })
                }
            }
        }
    }
    if (showHelp) UsageHelpDialog { showHelp = false }
}

@Composable
private fun GuestProfile(configured: Boolean, onLogin: () -> Unit, onSignUp: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(12.dp)).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HaruImage(HaruAsset.PROFILE, Modifier.size(76.dp).clip(CircleShape),
            contentDescription = null, contentScale = ContentScale.Fit)
        Text("siso coffee", color = Walnut, style = MaterialTheme.typography.labelLarge)
        Text("시소커피와 함께하세요!", color = Espresso,
            style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("로그인하고 주문 내역, 찜, 그룹 서비스를 이용해 보세요.", color = Muted,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
    Button(onClick = onLogin, enabled = configured,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(8.dp)) {
        Text("로그인")
    }
    OutlinedButton(onClick = onSignUp, enabled = configured,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(8.dp)) {
        Text("회원가입")
    }
    if (!configured) Text("현재 로그인 서비스를 이용할 수 없어요.", color = Muted)
    HorizontalDivider(color = Hairline)
    Text("하루의 시작, 시소커피.", color = Muted, style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}

@Composable
private fun ProfileMenuRow(title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 52.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Espresso, style = MaterialTheme.typography.bodyLarge)
        Text("›", color = Walnut, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
internal fun UsageHelpDialog(onClose: () -> Unit) {
    CafeAlertDialog(onDismissRequest = onClose,
        title = { Text("이용 안내") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("매장 선택", fontWeight = FontWeight.SemiBold)
                Text("메뉴 화면에서 매장을 선택하면 해당 매장의 메뉴와 판매 상태를 확인할 수 있어요.", color = Muted)
                Text("그룹 주문", fontWeight = FontWeight.SemiBold)
                Text("초대 코드로 그룹에 참여하고, 주문 시작 안내에 따라 제한 시간 안에 메뉴를 선택하세요.", color = Muted)
                Text("픽업 안내", fontWeight = FontWeight.SemiBold)
                Text("주문 준비 완료 알림과 주문 상태를 확인한 뒤 선택한 매장에서 메뉴를 수령하세요.", color = Muted)
            }
        }, confirmButton = { CafeDialogButton(onClick = onClose) { Text("닫기") } })
}

/** 마이페이지 및 앱 시작 시 공통으로 사용하는 확대 바코드. */
@Composable
fun MembershipBarcodeDialog(code: String, onDismiss: () -> Unit) {
    CafeAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("멤버십 바코드") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                FakeBarcode(code, Modifier.fillMaxWidth().height(120.dp))
                Text(code, Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { CafeDialogButton(onClick = onDismiss) { Text("닫기") } },
    )
}

@Composable
internal fun SettingsIconButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = "설정" }) {
        Canvas(Modifier.size(24.dp)) {
            val u = size.width / 24f
            val outline = Path().apply {
                for (i in 0 until 8) {
                    for (j in 0 until 4) {
                        val angle = (i * 4 + j) * PI / 16.0 - PI / 2
                        val radius = if (j == 1 || j == 2) 10f else 7.8f
                        val x = (12f + radius * cos(angle).toFloat()) * u
                        val y = (12f + radius * sin(angle).toFloat()) * u
                        if (i == 0 && j == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                close()
            }
            drawPath(outline, Walnut, style = Stroke(width = 1.6f * u, join = StrokeJoin.Round))
            drawCircle(Walnut, radius = 3.5f * u, center = Offset(12f * u, 12f * u), style = Stroke(1.6f * u))
        }
    }
}

