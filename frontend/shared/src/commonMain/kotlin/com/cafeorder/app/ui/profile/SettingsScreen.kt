package com.cafeorder.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.components.CafeSwitch
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.theme.*
import io.github.jan.supabase.auth.status.SessionStatus

@Composable
fun SettingsScreen(
    state: AppState, sessionStatus: SessionStatus?, profile: AccountProfile?,
    loading: Boolean, error: Boolean, onBack: () -> Unit, onRetry: () -> Unit,
    onLoginRequired: () -> Unit,
    signingOut: Boolean = false, signOutNotice: String? = null,
    onSignOut: () -> Unit, onNotificationSettings: () -> Unit,
    profileAvatar: ByteArray? = null,
    editingAllowed: Boolean = false,
    onSaveName: suspend (String) -> Unit = {},
    onSavePhoto: suspend (ByteArray) -> Unit = {},
) {
    val user = (sessionStatus as? SessionStatus.Authenticated)?.session?.user
    var confirmSignOut by remember(user?.id) { mutableStateOf(false) }
    var clearHistory by remember(state) { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Paper)) {
        ScreenHeader("설정", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (user == null) {
                Text(if (sessionStatus == SessionStatus.Initializing) "로그인 상태 확인 중" else "로그인 후 계정 정보를 확인할 수 있어요.",
                    color = Muted, style = MaterialTheme.typography.bodyMedium)
                if (sessionStatus != SessionStatus.Initializing)
                    SettingsAction("로그인 / 회원가입", onLoginRequired)
            } else {
                val own = profile?.takeIf { it.id == user.id }
                val emptyLabel = when {
                    loading -> "확인 중…"
                    error -> "조회 실패"
                    else -> "정보 없음"
                }
                if (own?.isActiveCustomer == true) {
                    key(user.id) {
                        SettingsProfileHeader(own, profileAvatar, editingAllowed && !loading,
                            onSaveName, onSavePhoto)
                    }
                }
                if (own?.isActiveCustomer != true)
                    AccountField("이름", own?.name?.takeIf { it.isNotBlank() } ?: emptyLabel)
                AccountField("이메일", user.email ?: "미등록")
                AccountField("회원 등급", own?.grade?.takeIf { it.isNotBlank() } ?: emptyLabel)
                if (error || (!loading && own == null))
                    TextButton(onClick = onRetry) { Text("계정 정보 다시 조회") }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Hairline)
            if (user != null) SettingsAction("알림 설정", onNotificationSettings)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("위치 기반 매장 찾기", style = MaterialTheme.typography.bodyLarge)
                    Text("현재 위치로 매장 거리 계산 · 위치 저장 안 함", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                CafeSwitch(checked = state.locationEnabled, onCheckedChange = state::updateLocationEnabled)
            }
            SettingsAction("최근 검색어 삭제", { clearHistory = true }, enabled = state.storeSearchHistory.isNotEmpty())
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Hairline)
            SettingsAction("이용 안내", { help = true })
            if (user != null) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Hairline)
                Text(
                    if (signingOut) "로그아웃 중…" else "로그아웃",
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                        .padding(vertical = 12.dp)
                        .clickable(enabled = !signingOut, role = Role.Button) { confirmSignOut = true },
                    color = if (signingOut) Muted else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                signOutNotice?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    if (confirmSignOut) CafeAlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("로그아웃할까요?") }, text = { Text("다시 로그인하면 주문 내역과 찜을 확인할 수 있어요.") },
        confirmButton = { CafeDialogButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("로그아웃") } },
        dismissButton = { CafeDialogButton(primary = false, onClick = { confirmSignOut = false }) { Text("취소") } },
    )
    if (clearHistory) {
        CafeAlertDialog(onDismissRequest = { clearHistory = false },
            title = { Text("최근 검색어를 삭제할까요?") },
            text = { Text("이 기기에 저장된 검색 기록만 삭제돼요. 주문 내역이나 찜한 매장은 유지돼요.") },
            confirmButton = { CafeDialogButton(destructive = true, onClick = {
                state.clearStoreSearchHistory()
                clearHistory = false
            }) { Text("삭제") } },
            dismissButton = { CafeDialogButton(primary = false, onClick = { clearHistory = false }) { Text("취소") } })
    }
    if (help) UsageHelpDialog { help = false }
}

/** Push preference (local only until delivery is integrated) and in-app list presentation. */
@Composable
fun NotificationSettingsScreen(state: AppState, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper)) {
        ScreenHeader("알림 설정", onBack)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionLabel("푸시 알림")
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("앱 푸시 알림", style = MaterialTheme.typography.bodyLarge)
                    Text("수신 기능 준비 중 · 설정만 저장돼요.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                CafeSwitch(checked = state.pushNotificationsEnabled, onCheckedChange = state::updatePushNotificationsEnabled,
                    modifier = Modifier.semantics { contentDescription = "앱 푸시 알림" })
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Hairline)
            SectionLabel("알림 목록 표시")
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("안 읽은 알림만 보기", style = MaterialTheme.typography.bodyLarge)
                    Text("알림 목록의 표시 방식만 바꿔요.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                CafeSwitch(checked = state.unreadNotificationsOnly, onCheckedChange = state::updateUnreadNotificationsOnly)
            }
            Text("주문·그룹 알림의 수신이나 읽음 상태는 변경하지 않아요.",
                color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SectionLabel(label: String) {
    Text(label, color = Muted, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 5.dp, bottom = 6.dp))
}

@Composable
private fun SettingsAction(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = if (enabled) Espresso else Muted,
            style = MaterialTheme.typography.bodyLarge)
        if (enabled) Text("›", color = Walnut, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun AccountField(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1f), color = Espresso, style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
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
