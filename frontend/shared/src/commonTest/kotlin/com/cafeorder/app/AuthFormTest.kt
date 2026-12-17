package com.cafeorder.app

import com.cafeorder.app.ui.auth.AuthMode
import com.cafeorder.app.ui.auth.cleanSignUpName
import com.cafeorder.app.ui.auth.validateAuthForm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthFormTest {
    private fun signUp(name: String) = validateAuthForm(
        AuthMode.SIGN_UP, "test@example.com", "test1234", "test1234", name,
    )

    @Test fun nameIsRequiredAndBounded() {
        assertFalse(signUp(" ").isValid)
        assertFalse(signUp("김").isValid)
        assertTrue(signUp("김하루").isValid)
        assertTrue(signUp("가".repeat(20)).isValid)
        assertFalse(signUp("가".repeat(21)).isValid)
        assertTrue(signUp("😀".repeat(20)).isValid)
        assertFalse(signUp("😀".repeat(21)).isValid)
    }

    @Test fun nameIsCleanedBeforeValidation() {
        assertEquals("김하루", cleanSignUpName("  김\t하루  "))
        assertFalse(signUp("  김\t ").isValid)
    }

    @Test fun loginDoesNotRequireName() {
        assertTrue(validateAuthForm(AuthMode.LOGIN, "test@example.com", "test1234", "", "").isValid)
    }

    @Test fun existingPasswordRulesArePreserved() {
        assertFalse(validateAuthForm(AuthMode.SIGN_UP, "test@example.com", "12345", "12345", "김하루").isValid)
        assertFalse(validateAuthForm(AuthMode.SIGN_UP, "test@example.com", "123456", "654321", "김하루").isValid)
        assertTrue(validateAuthForm(AuthMode.SIGN_UP, "test@example.com", "123456", "123456", "김하루").isValid)
    }
}
