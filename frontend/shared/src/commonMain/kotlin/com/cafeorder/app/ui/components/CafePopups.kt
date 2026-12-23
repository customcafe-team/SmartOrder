package com.cafeorder.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(18.dp),
        containerColor = Paper,
        titleContentColor = Espresso,
        textContentColor = Muted,
        tonalElevation = 0.dp,
        title = {
            ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp, lineHeight = 27.sp,
            )) { title() }
        },
        text = {
            ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
        },
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}

/** Normal confirmation is dark coffee; destructive confirmation is red on warm cream. */
@Composable
fun CafeDialogButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(9.dp)
    val modifier = Modifier.widthIn(min = 76.dp).heightIn(min = 42.dp)
    val padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    val danger = MaterialTheme.colorScheme.error
    if (primary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = shape,
            contentPadding = padding,
            border = if (destructive) BorderStroke(1.dp, danger.copy(alpha = if (enabled) .35f else .12f)) else null,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (destructive) Cream else Walnut,
                contentColor = if (destructive) danger else Paper,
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
