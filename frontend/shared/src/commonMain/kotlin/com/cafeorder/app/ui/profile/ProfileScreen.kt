package com.cafeorder.app.ui.profile

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.components.FakeBarcode

/** Session-specific profile layouts. Member controls are never composed for guests. */
@Composable
fun ProfileScreen(
    auth: CafeAuthRepository?, sessionStatus: SessionStatus?,
    accountProfile: AccountProfile?, profileLoading: Boolean, profileError: Boolean,
    onLoginRequired: () -> Unit, onOpenSettings: () -> Unit,
    onOpenOrderHistory: () -> Unit, onSignUpRequired: () -> Unit,
) {
    val user = (sessionStatus as? SessionStatus.Authenticated)?.session?.user
    val initializing = sessionStatus == SessionStatus.Initializing
    val scope = rememberCoroutineScope()
    var busy by remember(user?.id) { mutableStateOf(false) }
    var notice by remember(user?.id) { mutableStateOf<String?>(null) }

    // Reset scroll position when switching between guest and member layouts.
    val scroll = androidx.compose.runtime.key(user?.id) { rememberScrollState() }
    Column(
        Modifier.fillMaxSize().background(Paper).verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("내 정보", style = MaterialTheme.typography.headlineSmall, color = Espresso)
        when {
            initializing -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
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
                    HaruImage(HaruAsset.PROFILE, Modifier.size(64.dp).clip(CircleShape),
                        contentDescription = null, contentScale = ContentScale.Fit)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(displayName?.let { "${it}님" } ?: when {
                            profileLoading -> "이름 확인 중"
                            profileError -> "이름을 불러올 수 없어요"
                            else -> "이름 미등록 또는 조회 제한"
                        }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        if (grade != null) Text("${grade} 회원", color = Walnut)
                    }
                    SettingsIconButton(onOpenSettings)
                }
                Column(
                    Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(12.dp)).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("나의 멤버십", color = Walnut, style = MaterialTheme.typography.labelLarge)
                    Text(grade ?: if (profileLoading) "등급 확인 중" else "등급 정보 없음",
                        color = Espresso, style = MaterialTheme.typography.headlineSmall)
                    HorizontalDivider(color = Sand)
                    // No demo barcode or fabricated membership ID for authenticated users.
                    Text("멤버십 바코드 연동 준비 중", color = Muted,
                        style = MaterialTheme.typography.bodySmall)
                }
                Column(Modifier.fillMaxWidth()) {
                    ProfileMenuRow("주문 내역", "주문 및 결제 내역 확인", onOpenOrderHistory)
                    HorizontalDivider(color = Hairline)
                    ProfileMenuRow("개인정보 설정", "회원 정보 및 앱 설정", onOpenSettings)
                    HorizontalDivider(color = Hairline)
                }
                OutlinedButton(
                    onClick = {
                        if (auth != null && !busy) {
                            busy = true
                            notice = null
                            scope.launch {
                                try {
                                    auth.signOut()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    notice = "로그아웃 처리 중 문제가 발생했습니다. 로그인 상태를 확인해 주세요."
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                    enabled = auth != null && !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(8.dp),
                ) { Text(if (busy) "처리 중…" else "로그아웃") }
                notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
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
private fun ProfileMenuRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 64.dp).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Espresso, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Text("›", color = Walnut, style = MaterialTheme.typography.titleLarge)
    }
}

/** 마이페이지 및 앱 시작 시 공통으로 사용하는 확대 바코드. */
@Composable
fun MembershipBarcodeDialog(code: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("멤버십 바코드") },
        shape = RoundedCornerShape(12.dp), containerColor = Paper,
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                FakeBarcode(code, Modifier.fillMaxWidth().height(120.dp))
                Text(code, Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

@Composable
private fun SettingsIconButton(onClick: () -> Unit) {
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
            drawPath(outline, Espresso, style = Stroke(width = 1.6f * u, join = StrokeJoin.Round))
            drawCircle(Espresso, radius = 3.5f * u, center = Offset(12f * u, 12f * u), style = Stroke(1.6f * u))
        }
    }
}
