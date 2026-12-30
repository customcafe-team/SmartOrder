package com.cafeorder.app.ui.auth

internal enum class AuthMode { LOGIN, SIGN_UP }

// Match the current Supabase Email provider minimum password length.
internal const val SIGN_UP_MIN_PASSWORD_LENGTH = 6
internal const val SIGN_UP_MIN_NAME_LENGTH = 2
internal const val SIGN_UP_MAX_NAME_LENGTH = 20

// The profile trigger removes ASCII control characters before checking length.
internal fun cleanSignUpName(name: String): String =
    name.filterNot { it.code in 0..31 || it.code == 127 }.trim()

// PostgreSQL char_length counts Unicode characters, not UTF-16 code units.
internal fun nameLength(name: String): Int = name.indices.count { i ->
    !(i > 0 && name[i] in '\uDC00'..'\uDFFF' && name[i - 1] in '\uD800'..'\uDBFF')
}

internal data class AuthErrors(
    val email: String? = null,
    val password: String? = null,
    val confirmation: String? = null,
    val name: String? = null,
) {
    val isValid: Boolean
        get() = email == null && password == null && confirmation == null && name == null
}

/** 화면 입력 검사. 실제 인증 및 비밀번호 정책은 Supabase 연동 시 서버 설정과 맞춘다. */
internal fun validateAuthForm(
    mode: AuthMode,
    email: String,
    password: String,
    confirmation: String,
    name: String,
): AuthErrors {
    val cleanName = cleanSignUpName(name)
    val nameError = when {
        mode != AuthMode.SIGN_UP -> null
        cleanName.isBlank() -> "이름을 입력해 주세요."
        nameLength(cleanName) !in SIGN_UP_MIN_NAME_LENGTH..SIGN_UP_MAX_NAME_LENGTH -> "이름은 ${SIGN_UP_MIN_NAME_LENGTH}~${SIGN_UP_MAX_NAME_LENGTH}자로 입력해 주세요."
        else -> null
    }
    val emailError = when {
        email.isBlank() -> "이메일을 입력해 주세요."
        !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email.trim()) -> "이메일 형식을 확인해 주세요."
        else -> null
    }
    val passwordError = when {
        password.isBlank() -> "비밀번호를 입력해 주세요."
        mode == AuthMode.SIGN_UP && password.length < SIGN_UP_MIN_PASSWORD_LENGTH -> "비밀번호는 ${SIGN_UP_MIN_PASSWORD_LENGTH}자 이상 입력해 주세요."
        else -> null
    }
    val confirmationError = when {
        mode != AuthMode.SIGN_UP -> null
        confirmation.isEmpty() -> "비밀번호를 한 번 더 입력해 주세요."
        confirmation != password -> "비밀번호가 일치하지 않아요."
        else -> null
    }
    return AuthErrors(emailError, passwordError, confirmationError, nameError)
}
