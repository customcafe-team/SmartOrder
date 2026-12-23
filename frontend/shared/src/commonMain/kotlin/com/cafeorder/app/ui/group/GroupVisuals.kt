package com.cafeorder.app.ui.group

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI
import com.cafeorder.app.ui.theme.*
import com.cafeorder.app.ui.components.BackNavigationButton

@Composable
internal fun GroupAvatar(name: String, member: Boolean = false,
    avatarSize: Dp = if (member) 40.dp else 48.dp) {
    val trimmed = name.trim()
    val initial = if (trimmed.length >= 2 && trimmed[0].isHighSurrogate() && trimmed[1].isLowSurrogate())
        trimmed.take(2) else trimmed.take(1).ifBlank { "?" }
    Box(
        Modifier.size(avatarSize).background(Cream, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initial, color = Walnut, style = if (avatarSize >= 64.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun GroupChevron() {
    Canvas(Modifier.size(16.dp)) {
        val path = Path().apply {
            moveTo(size.width * .37f, size.height * .22f)
            lineTo(size.width * .65f, size.height * .50f)
            lineTo(size.width * .37f, size.height * .78f)
        }
        drawPath(path, Muted, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun InviteCopyIcon(copied: Boolean) {
    Canvas(Modifier.size(22.dp)) {
        val u = size.width / 24f
        val stroke = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (copied) {
            drawPath(Path().apply {
                moveTo(4f * u, 12f * u)
                lineTo(9f * u, 17f * u)
                lineTo(20f * u, 6f * u)
            }, Espresso, style = stroke)
        } else {
            drawRoundRect(Espresso, topLeft = Offset(3f * u, 3f * u),
                size = Size(13f * u, 13f * u), cornerRadius = CornerRadius(2f * u),
                style = stroke)
            drawRoundRect(Paper, topLeft = Offset(8f * u, 8f * u),
                size = Size(13f * u, 13f * u), cornerRadius = CornerRadius(2f * u))
            drawRoundRect(Espresso, topLeft = Offset(8f * u, 8f * u),
                size = Size(13f * u, 13f * u), cornerRadius = CornerRadius(2f * u),
                style = stroke)
        }
    }
}

internal enum class GroupGlyph { BACK, PLUS, MENU, STAR, DOWN, UP, CLOSE }

@Composable
internal fun GroupIconButton(
    glyph: GroupGlyph, description: String, enabled: Boolean = true,
    filled: Boolean = false, onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description }) {
        GroupIcon(glyph, filled, enabled)
    }
}

@Composable
internal fun GroupIcon(glyph: GroupGlyph, filled: Boolean = false, enabled: Boolean = true) {
    val ink = if (enabled) Espresso else Muted.copy(alpha = .5f)
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        val stroke = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(ink, Offset(x1*u, y1*u), Offset(x2*u, y2*u), stroke.width, StrokeCap.Round)
        when (glyph) {
            GroupGlyph.BACK -> { line(15f, 5f, 8f, 12f); line(8f, 12f, 15f, 19f) }
            GroupGlyph.PLUS -> {
                drawCircle(ink, radius = 10f*u, style = stroke)
                line(7.5f, 12f, 16.5f, 12f); line(12f, 7.5f, 12f, 16.5f)
            }
            GroupGlyph.MENU -> {
                line(4f, 6f, 20f, 6f); line(4f, 12f, 20f, 12f); line(4f, 18f, 20f, 18f)
            }
            GroupGlyph.UP -> { line(6f, 15f, 12f, 9f); line(12f, 9f, 18f, 15f) }
            GroupGlyph.DOWN -> { line(6f, 9f, 12f, 15f); line(12f, 15f, 18f, 9f) }
            GroupGlyph.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            GroupGlyph.STAR -> {
                val star = Path().apply {
                    for (i in 0..9) {
                        val angle = -PI / 2 + i * PI / 5
                        val radius = if (i % 2 == 0) 10f else 4.8f
                        val x = (12f + cos(angle).toFloat() * radius) * u
                        val y = (12f + sin(angle).toFloat() * radius) * u
                        if (i == 0) moveTo(x,y) else lineTo(x,y)
                    }
                    close()
                }
                if (filled) drawPath(star, Walnut)
                drawPath(star, if (filled) Walnut else ink, style = stroke)
            }
        }
    }
}

@Composable
internal fun GroupTopBar(title: String, onBack: (() -> Unit)?, trailing: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        if (onBack != null) Box(Modifier.align(Alignment.CenterStart)) {
            BackNavigationButton(onClick = onBack)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 62.dp))
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) { trailing() }
    }
}
