package com.cafeorder.app.ui.group

import androidx.compose.runtime.Composable

/** Native clipboard write for a user-initiated copy action; never reads clipboard contents. */
@Composable
internal expect fun rememberInviteCodeCopier(): (String) -> Boolean
