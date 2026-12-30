package com.cafeorder.app.ui.auth

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cafeorder.app.ui.theme.*
import com.cafeorder.app.repository.CafeAuthRepository
import com.cafeorder.app.ui.components.BackNavigationButton
import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BackNavigationButton(onClick = onBack, enabled = !busy)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Limit the form width on tablets while keeping the phone layout fluid.
            Column(
                Modifier.widthIn(max = 400.dp).fillMaxWidth()
                    .padding(top = if (isSignUp) 6.dp else 24.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HaruImage(
                    asset = HaruAsset.LOGO,
                    modifier = Modifier.width(if (isSignUp) 132.dp else 156.dp)
                        .aspectRatio(922f / 470f),
                    contentDescription = "시소커피",
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.height(if (isSignUp) 14.dp else 22.dp))
                Text(if (isSignUp) "회원가입" else "로그인",
                    color = Espresso, style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(if (isSignUp) 20.dp else 28.dp))
                Column(Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(if (isSignUp) 10.dp else 16.dp)) {
                    if (isSignUp) {
                        AuthField(
                            value = name,
                            onValueChange = { name = it; notice = null },
                            enabled = !busy,
                            label = "이름",
                            hint = "${SIGN_UP_MIN_NAME_LENGTH}~${SIGN_UP_MAX_NAME_LENGTH}자",
                            error = errors.name,
                            keyboardType = KeyboardType.Text,
                        )
                    }
                    AuthField(
                        value = email,
                        onValueChange = { email = it; notice = null },
                        enabled = !busy,
                        label = "이메일",
                        hint = "example@email.com",
                        error = errors.email,
                        keyboardType = KeyboardType.Email,
                    )
                    AuthField(
                        value = password,
                        onValueChange = { password = it; notice = null },
                        enabled = !busy,
                        label = "비밀번호",
                        hint = if (isSignUp) "${SIGN_UP_MIN_PASSWORD_LENGTH}자 이상" else null,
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
                    }
                }
                Spacer(Modifier.height(22.dp))
                Button(onClick = ::submit, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(8.dp)) {
                    if (busy) CircularProgressIndicator(Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    else Text(if (isSignUp) "회원가입" else "로그인",
                        fontWeight = FontWeight.SemiBold)
                }
                notice?.let { message ->
                    Spacer(Modifier.height(12.dp))
                    Text(message,
                        modifier = Modifier.fillMaxWidth().background(
                            if (failed) DangerSurface else Cream, RoundedCornerShape(8.dp)).padding(12.dp),
                        color = if (failed) MaterialTheme.colorScheme.error else Espresso,
                        style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isSignUp) "이미 회원이신가요?" else "아직 회원이 아니신가요?",
                        color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = ::switchMode, enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(if (isSignUp) "로그인" else "회원가입", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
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
    hint: String? = null,
    enabled: Boolean = true,
    secret: Boolean = false,
    last: Boolean = false,
    onDone: () -> Unit = {},
) {
    var visible by remember(label) { mutableStateOf(false) }
    // A cleared password (mode change or request completion) must be masked again.
    LaunchedEffect(value.isEmpty(), enabled) {
        if (value.isEmpty() || !enabled) visible = false
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Espresso, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium)
        OutlinedTextField(
            value = value,
            enabled = enabled,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                .semantics { contentDescription = label },
            placeholder = if (hint != null) {
                { Text(hint, style = MaterialTheme.typography.bodyMedium) }
            } else null,
            textStyle = MaterialTheme.typography.bodyMedium,
            singleLine = true,
            isError = error != null,
            visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType,
                imeAction = if (last) ImeAction.Done else ImeAction.Next),
            keyboardActions = if (last) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
            trailingIcon = if (secret) {
                {
                    IconButton(onClick = { visible = !visible }, enabled = enabled,
                        modifier = Modifier.semantics {
                            contentDescription = if (visible) "비밀번호 숨기기" else "비밀번호 보기"
                        }) {
                        PasswordEye(visible = visible)
                    }
                }
            } else null,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Walnut,
                unfocusedBorderColor = Hairline,
                disabledBorderColor = Hairline,
                errorBorderColor = Danger,
                focusedContainerColor = Paper,
                unfocusedContainerColor = Paper,
                disabledContainerColor = Paper,
                focusedPlaceholderColor = Muted,
                unfocusedPlaceholderColor = Muted,
            ),
        )
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PasswordEye(visible: Boolean) {
    Canvas(Modifier.size(21.dp)) {
        val w = size.width
        val h = size.height
        val outline = Path().apply {
            moveTo(w * .08f, h * .5f)
            quadraticTo(w * .5f, h * .04f, w * .92f, h * .5f)
            quadraticTo(w * .5f, h * .96f, w * .08f, h * .5f)
            close()
        }
        val stroke = 1.5.dp.toPx()
        drawPath(outline, Muted, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(Muted, radius = w * .12f, center = Offset(w * .5f, h * .5f), style = Stroke(stroke))
        if (!visible) {
            // Cut the outline under the slash to keep the icon readable at small sizes.
            drawLine(Paper, Offset(w * .17f, h * .17f), Offset(w * .83f, h * .83f),
                strokeWidth = stroke * 3, cap = StrokeCap.Round)
            drawLine(Muted, Offset(w * .17f, h * .17f), Offset(w * .83f, h * .83f),
                strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}
