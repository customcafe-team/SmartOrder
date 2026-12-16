package com.cafeorder.app.ui.auth

internal enum class AuthMode { LOGIN, SIGN_UP }

internal data class AuthErrors(
    val email: String? = null,
    val password: String? = null,
    val confirmation: String? = null,
    val displayName: String? = null,
) {
    val isValid: Boolean
        get() = email == null && password == null && confirmation == null && displayName == null
}

/** 화면 입력 검사. 실제 인증 및 비밀번호 정책은 Supabase 연동 시 서버 설정과 맞춘다. */
internal fun validateAuthForm(
    mode: AuthMode,
    email: String,
    password: String,
    confirmation: String,
    displayName: String,
): AuthErrors {
    val emailError = when {
        email.isBlank() -> "이메일을 입력해 주세요."
        !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email.trim()) -> "이메일 형식을 확인해 주세요."
        else -> null
    }
    val passwordError = when {
        password.isBlank() -> "비밀번호를 입력해 주세요."
        mode == AuthMode.SIGN_UP && password.length < 8 -> "비밀번호는 8자 이상 입력해 주세요."
        else -> null
    }
    val confirmationError = when {
        mode != AuthMode.SIGN_UP -> null
        confirmation.isEmpty() -> "비밀번호를 한 번 더 입력해 주세요."
        confirmation != password -> "비밀번호가 일치하지 않아요."
        else -> null
    }
    val displayNameError = when {
        mode != AuthMode.SIGN_UP -> null
        displayName.trim().length < 2 -> "닉네임은 2자 이상 입력해 주세요."
        displayName.trim().length > 20 -> "닉네임은 20자 이하로 입력해 주세요."
        else -> null
    }
    return AuthErrors(emailError, passwordError, confirmationError, displayNameError)
}
