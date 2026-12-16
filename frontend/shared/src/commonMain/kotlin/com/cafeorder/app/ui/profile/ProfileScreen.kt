package com.cafeorder.app.ui.profile

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.repository.CafeAuthRepository
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.components.FakeBarcode

/** 와이어프레임 5: 사람 탭 - 이름/등급/설정, 구분선, 멤버십 바코드(클릭 시 확대) */
@Composable
fun ProfileScreen(
    auth: CafeAuthRepository?, sessionStatus: SessionStatus?,
    accountProfile: AccountProfile?, profileLoading: Boolean, profileError: Boolean,
    onLoginRequired: () -> Unit, onOpenSettings: () -> Unit,
) {

    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val signedIn = sessionStatus as? SessionStatus.Authenticated
    val initializing = sessionStatus == SessionStatus.Initializing

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(20.dp).background(Cream, RoundedCornerShape(8.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            HaruImage(
                HaruAsset.PROFILE,
                Modifier.size(64.dp).clip(CircleShape),
                contentDescription = null,
                contentScale = ContentScale.Fit,
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                val displayName = if (signedIn?.session?.user == null) "하루커피 회원"
                    else accountProfile?.takeIf { it.id == signedIn.session.user?.id }?.name?.takeIf { it.isNotBlank() } ?: when {
                        profileLoading -> "이름 확인 중"
                        profileError -> "이름을 불러올 수 없어요"
                        else -> "이름 미등록 또는 조회 제한"
                    }
                Text(displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (initializing) "로그인 상태 확인 중" else if (signedIn != null) "로그인됨" else "로그인이 필요해요", color = Muted)
            }
            SettingsIconButton(onOpenSettings)
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Hairline)
        Text("멤버십 정보는 프로필 DB 연동 후 표시됩니다.", Modifier.padding(20.dp), color = Muted)
        OutlinedButton(
            enabled = auth != null && !initializing && !busy,
            onClick = {
                notice = null
                if (signedIn == null) onLoginRequired()
                else if (auth != null && !busy) {
                    busy = true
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(8.dp),
        ) { Text(if (busy) "처리 중…" else if (signedIn != null) "로그아웃" else "로그인 / 회원가입") }
        if (auth == null) Text("Supabase 연결 설정이 필요합니다.", Modifier.padding(20.dp), color = Muted)
        notice?.let { Text(it, Modifier.padding(20.dp), color = MaterialTheme.colorScheme.error) }
        Text("인증 및 기본 프로필은 서버와 연결됩니다. 찜은 아직 기기 내에 저장되며 그룹·주문 데이터는 연동 예정입니다.",
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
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
