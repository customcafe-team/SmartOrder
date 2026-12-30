package com.cafeorder.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cafeorder.app.ui.theme.*

/** One branded confirmation/info dialog for the entire customer and staff app. */
@Composable
fun CafeAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = Paper,
            contentColor = Espresso,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, Hairline),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Keep the actions accessible even when the message or font size is large.
                // Callers provide unscrolled bodies so this is the single scroll container.
                Column(
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                        .heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.fillMaxWidth().semantics { heading() }) {
                        ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp,
                        )) { title() }
                    }
                    CompositionLocalProvider(LocalContentColor provides Muted) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp)) {
                            Box(Modifier.fillMaxWidth()) { text() }
                        }
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (dismissButton == null) {
                        confirmButton()
                    } else if (maxWidth < 232.dp || LocalDensity.current.fontScale > 1.25f) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            dismissButton()
                            confirmButton()
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) { dismissButton() }
                            Box(Modifier.weight(1f)) { confirmButton() }
                        }
                    }
                }
            }
        }
    }
}

/** Full-width actions: brown for confirmation, muted red for destructive actions. */
@Composable
fun CafeDialogButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(7.dp)
    val modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
    val padding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    val danger = MaterialTheme.colorScheme.error
    if (primary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = shape,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (destructive) danger else Walnut,
                contentColor = Paper,
                disabledContainerColor = Hairline,
                disabledContentColor = Muted.copy(alpha = .65f),
            ),
            content = content,
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = shape,
            contentPadding = padding,
            border = BorderStroke(1.dp, if (enabled) Hairline else Hairline.copy(alpha = .55f)),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = Walnut,
                disabledContentColor = Muted.copy(alpha = .65f),
            ),
            content = content,
        )
    }
}

/** Selection popups use the same paper surface, including staff selectors. */
@Composable
fun CafeDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Paper,
    shadowElevation: Dp = 4.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        containerColor = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = shadowElevation,
        border = if (containerColor == Color.Transparent) null else BorderStroke(1.dp, Hairline),
        content = content,
    )
}
