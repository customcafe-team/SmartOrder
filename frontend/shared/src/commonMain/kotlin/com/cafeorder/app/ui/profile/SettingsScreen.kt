package com.cafeorder.app.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.theme.*
import io.github.jan.supabase.auth.status.SessionStatus

@Composable
fun SettingsScreen(
    state: AppState, sessionStatus: SessionStatus?, profile: AccountProfile?,
    loading: Boolean, error: Boolean, onBack: () -> Unit, onRetry: () -> Unit,
    onLoginRequired: () -> Unit,
) {
    val user = (sessionStatus as? SessionStatus.Authenticated)?.session?.user
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("설정", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("개인정보", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (user == null) {
                Text(if (sessionStatus == SessionStatus.Initializing) "로그인 상태 확인 중" else "로그인 후 개인정보를 확인할 수 있어요.", color = Muted)
                if (sessionStatus != SessionStatus.Initializing) {
                    Button(onClick = onLoginRequired, shape = RoundedCornerShape(8.dp)) { Text("로그인 / 회원가입") }
                }
            } else {
                val own = profile?.takeIf { it.id == user.id }
                val emptyLabel = when {
                    loading -> "확인 중…"
                    error -> "조회 실패"
                    else -> "미등록 또는 조회 권한 없음"
                }
                AccountField("이름", own?.name?.takeIf { it.isNotBlank() } ?: emptyLabel)
                AccountField("이메일", user.email ?: "미등록")
                AccountField("회원 등급", own?.grade?.takeIf { it.isNotBlank() } ?: emptyLabel)
                if (error || (!loading && own == null)) {
                    Text("프로필 정보를 확인할 수 없어요. 회원 정보 등록 및 조회 권한을 확인해 주세요.", color = Muted)
                    TextButton(onClick = onRetry) { Text("다시 조회") }
                }
                HorizontalDivider(color = Hairline)
                Text("앱 설정", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("앱 시작 시 멤버십 바코드 표시 (DB 연동 후 적용)", Modifier.weight(1f))
                    Switch(checked = state.profile.showBarcodeOnLaunch, onCheckedChange = state::setShowBarcodeOnLaunch)
                }
            }
        }
    }
}

@Composable
private fun AccountField(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
        Text(value, color = Espresso, style = MaterialTheme.typography.bodyLarge)
        HorizontalDivider(Modifier.padding(top = 8.dp), color = Hairline)
    }
}

/** Protected tabs display only this prompt until an authenticated user exists. */
@Composable
fun MemberAccessScreen(
    feature: String, loginRequired: Boolean, initializing: Boolean, configured: Boolean,
    onLoginRequired: () -> Unit, onBack: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize()) {
        if (onBack != null) ScreenHeader("", onBack)
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(when {
                    initializing -> "로그인 상태 확인 중"
                    !loginRequired -> feature
                    else -> "로그인이 필요해요"
                }, style = MaterialTheme.typography.titleMedium, color = Espresso)
                if (loginRequired && !initializing) {
                    Text(if (configured) "로그인 후 ${feature} 기능을 이용해 주세요." else "Supabase 연결 설정이 필요해요.", color = Muted)
                    Button(onClick = onLoginRequired, enabled = configured, shape = RoundedCornerShape(8.dp)) {
                        Text("로그인 / 회원가입")
                    }
                }
            }
        }
    }
}
