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

/** 인증 화면 초안. 실제 로그인/가입은 Supabase 연결 후 구현한다. */
@Composable
fun AuthScreen(onBack: () -> Unit) {
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var email by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    // 비밀번호는 rememberSaveable이나 로컬 저장소에 넣지 않는다.
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val isSignUp = mode == AuthMode.SIGN_UP
    val errors = if (submitted) validateAuthForm(mode, email, password, confirmation, displayName) else AuthErrors()

    fun submit() {
        submitted = true
        notice = false
        if (validateAuthForm(mode, email, password, confirmation, displayName).isValid) {
            // TODO: Supabase Auth 호출 및 응답 처리. 현재는 인증 성공으로 처리하지 않는다.
            focus.clearFocus()
            password = ""
            confirmation = ""
            submitted = false
            notice = true
        }
    }

    fun switchMode() {
        mode = if (isSignUp) AuthMode.LOGIN else AuthMode.SIGN_UP
        displayName = ""
        focus.clearFocus()
        password = ""
        confirmation = ""
        submitted = false
        notice = false
    }

    Column(Modifier.fillMaxSize().background(Paper).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "뒤로" }) {
                Text("‹", fontSize = 30.sp, color = Espresso)
            }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("CAFE HARU", color = Walnut, fontSize = 15.sp, letterSpacing = 3.sp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (isSignUp) "회원가입" else "로그인", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold)
                Text(if (isSignUp) "하루커피와 함께 시작해 보세요." else "하루의 시작, 하루커피.", color = Muted)
            }
            Spacer(Modifier.height(4.dp))
            if (isSignUp) {
                AuthField(
                    value = displayName,
                    onValueChange = { displayName = it; notice = false },
                    label = "닉네임",
                    error = errors.displayName,
                    keyboardType = KeyboardType.Text,
                )
                Text("그룹 주문에서 표시할 이름이에요.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            AuthField(
                value = email,
                onValueChange = { email = it; notice = false },
                label = "이메일",
                error = errors.email,
                keyboardType = KeyboardType.Email,
            )
            AuthField(
                value = password,
                onValueChange = { password = it; notice = false },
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
                    onValueChange = { confirmation = it; notice = false },
                    label = "비밀번호 확인",
                    error = errors.confirmation,
                    keyboardType = KeyboardType.Password,
                    secret = true,
                    last = true,
                    onDone = ::submit,
                )
                Text("비밀번호는 8자 이상 입력해 주세요.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Button(onClick = ::submit, modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(8.dp)) {
                Text(if (isSignUp) "회원가입" else "로그인")
            }
            if (notice) {
                Text("입력값 확인 완료. 실제 인증은 Supabase 연동 후 가능합니다.",
                    modifier = Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(8.dp)).padding(12.dp),
                    color = Espresso, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSignUp) "이미 회원이신가요?" else "아직 회원이 아니신가요?",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = ::switchMode) { Text(if (isSignUp) "로그인" else "회원가입") }
            }
            HorizontalDivider(color = Hairline)
            Text("현재는 화면 및 입력 검사 단계입니다. 계정은 생성되지 않으며 비밀번호는 저장하지 않습니다.",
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
    secret: Boolean = false,
    last: Boolean = false,
    onDone: () -> Unit = {},
) {
    var visible by remember(label) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextField(
            value = value,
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
