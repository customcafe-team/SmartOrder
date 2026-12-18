package com.cafeorder.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.ui.theme.*
import com.cafeorder.app.repository.CafeAuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Email/password authentication using the real Supabase Auth session. */
@Composable
fun AuthScreen(auth: CafeAuthRepository, onBack: () -> Unit, onAuthenticated: () -> Unit,
    startInSignUp: Boolean = false,
) {
    var mode by remember(startInSignUp) { mutableStateOf(if (startInSignUp) AuthMode.SIGN_UP else AuthMode.LOGIN) }
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    // 비밀번호는 rememberSaveable이나 로컬 저장소에 넣지 않는다.
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val isSignUp = mode == AuthMode.SIGN_UP
    val errors = if (submitted) validateAuthForm(mode, email, password, confirmation, name) else AuthErrors()

    fun submit() {
        if (busy) return
        submitted = true
        notice = null
        failed = false
        if (!validateAuthForm(mode, email, password, confirmation, name).isValid) return
        focus.clearFocus()
        val address = email.trim()
        val secret = password
        val signingUp = isSignUp
        val displayName = cleanSignUpName(name)
        busy = true
        scope.launch {
            try {
                if (signingUp) {
                    if (auth.signUp(address, secret, displayName)) onAuthenticated()
                    else {
                        mode = AuthMode.LOGIN
                        name = ""
                        notice = "가입 요청이 처리되었습니다. 인증 메일을 확인한 뒤 로그인해 주세요. 이미 가입했다면 로그인해 주세요."
                    }
                } else {
                    auth.signIn(address, secret)
                    onAuthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
                notice = if (signingUp) "회원가입을 완료하지 못했습니다. 이메일, 비밀번호 조건과 인터넷 연결을 확인해 주세요."
                    else "로그인하지 못했습니다. 이메일, 비밀번호, 이메일 인증 여부와 인터넷 연결을 확인해 주세요."
            } finally {
                password = ""
                confirmation = ""
                submitted = false
                busy = false
            }
        }
    }

    fun switchMode() {
        if (busy) return
        mode = if (isSignUp) AuthMode.LOGIN else AuthMode.SIGN_UP
        name = ""
        focus.clearFocus()
        password = ""
        confirmation = ""
        submitted = false
        notice = null
        failed = false
    }

    Column(Modifier.fillMaxSize().background(Paper).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = !busy, modifier = Modifier.semantics { contentDescription = "뒤로" }) {
                Text("‹", fontSize = 30.sp, color = Espresso)
            }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("siso coffee", color = Walnut, fontSize = 15.sp, letterSpacing = 3.sp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (isSignUp) "회원가입" else "로그인", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold)
                Text(if (isSignUp) "시소커피와 함께 시작해 보세요." else "하루의 시작, 시소커피.", color = Muted)
            }
            Spacer(Modifier.height(4.dp))
            if (isSignUp) {
                AuthField(
                    value = name,
                    onValueChange = { name = it; notice = null },
                    enabled = !busy,
                    label = "이름 (${SIGN_UP_MIN_NAME_LENGTH}~${SIGN_UP_MAX_NAME_LENGTH}자)",
                    error = errors.name,
                    keyboardType = KeyboardType.Text,
                )
            }
            AuthField(
                value = email,
                onValueChange = { email = it; notice = null },
                enabled = !busy,
                label = "이메일",
                error = errors.email,
                keyboardType = KeyboardType.Email,
            )
            AuthField(
                value = password,
                onValueChange = { password = it; notice = null },
                enabled = !busy,
                label = "비밀번호",
                error = errors.password,
                keyboardType = KeyboardType.Password,
                secret = true,
                last = !isSignUp,
                onDone = ::submit,
            )
            if (isSignUp) {
                AuthField(
                    value = confirmation,
                    onValueChange = { confirmation = it; notice = null },
                    enabled = !busy,
                    label = "비밀번호 확인",
                    error = errors.confirmation,
                    keyboardType = KeyboardType.Password,
                    secret = true,
                    last = true,
                    onDone = ::submit,
                )
                Text("비밀번호는 ${SIGN_UP_MIN_PASSWORD_LENGTH}자 이상 입력해 주세요.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Button(onClick = ::submit, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(8.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                else Text(if (isSignUp) "회원가입" else "로그인")
            }
            notice?.let { message ->
                Text(message,
                    modifier = Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(8.dp)).padding(12.dp),
                    color = if (failed) MaterialTheme.colorScheme.error else Espresso, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSignUp) "이미 회원이신가요?" else "아직 회원이 아니신가요?",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = ::switchMode, enabled = !busy) { Text(if (isSignUp) "로그인" else "회원가입") }
            }
            HorizontalDivider(color = Hairline)
            Text("비밀번호는 앱의 로컬 데이터 저장소에 저장하지 않습니다.",
                color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    keyboardType: KeyboardType,
    enabled: Boolean = true,
    secret: Boolean = false,
    last: Boolean = false,
    onDone: () -> Unit = {},
) {
    var visible by remember(label) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextField(
            value = value,
            enabled = enabled,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(label) },
            singleLine = true,
            isError = error != null,
            visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType,
                imeAction = if (last) ImeAction.Done else ImeAction.Next),
            keyboardActions = if (last) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
            trailingIcon = if (secret) {
                { TextButton(onClick = { visible = !visible }) { Text(if (visible) "숨기기" else "보기", fontSize = 12.sp) } }
            } else null,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
            ),
        )
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
    }
}
