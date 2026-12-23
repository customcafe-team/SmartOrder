package com.cafeorder.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.ui.theme.Paper
import com.cafeorder.app.ui.theme.Walnut

private val MenuFavoriteRose = Color(0xFFC77A89)

/** The photo and its row still open details; only the small heart toggles the favorite. */
@Composable
fun FavoriteMenuThumbnail(
    menu: MenuItem,
    modifier: Modifier = Modifier,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    favoriteEnabled: Boolean = true,
) {
    Box(modifier.clipToBounds()) {
        MenuThumbnail(menu, Modifier.matchParentSize())
        Box(
            Modifier.align(Alignment.BottomStart).size(32.dp)
                .clickable(enabled = favoriteEnabled, role = Role.Button, onClick = onToggleFavorite)
                .semantics {
                    contentDescription = favoriteDescription(menu.name, isFavorite)
                },
        ) {
            MenuFavoriteHeart(
                selected = isFavorite,
                onPhoto = true,
                modifier = Modifier.align(Alignment.BottomStart)
                    .padding(start = 5.dp, bottom = 5.dp).size(20.dp),
            )
        }
    }
}

/** Menu detail action with the same rose heart as the list. */
@Composable
fun MenuFavoriteButton(
    selected: Boolean,
    onToggle: () -> Unit,
    itemName: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onToggle,
        enabled = enabled,
        modifier = modifier.size(48.dp)
            .semantics { contentDescription = favoriteDescription(itemName, selected) },
    ) {
        MenuFavoriteHeart(selected, onPhoto = false, modifier = Modifier.size(26.dp))
    }
}

/** Same action footprint as the menu-list add button, but removes a saved menu. */
@Composable
internal fun FavoriteListHeartButton(itemName: String, onToggle: () -> Unit) {
    IconButton(
        onClick = onToggle,
        modifier = Modifier.size(40.dp, 44.dp)
            .semantics { contentDescription = favoriteDescription(itemName, selected = true) },
    ) {
        MenuFavoriteHeart(selected = true, onPhoto = false, modifier = Modifier.size(24.dp))
    }
}

private fun favoriteDescription(name: String, selected: Boolean): String =
    if (selected) "$name 찜 해제" else "$name 찜하기"

@Composable
private fun MenuFavoriteHeart(
    selected: Boolean,
    onPhoto: Boolean,
    modifier: Modifier,
) {
    Canvas(modifier) {
        val u = size.width / 24f
        val heart = Path().apply {
            moveTo(12 * u, 21 * u)
            cubicTo(8 * u, 17 * u, 1 * u, 12 * u, 2 * u, 7 * u)
            cubicTo(3 * u, 2 * u, 9 * u, 2 * u, 12 * u, 7 * u)
            cubicTo(15 * u, 2 * u, 21 * u, 2 * u, 22 * u, 7 * u)
            cubicTo(23 * u, 12 * u, 16 * u, 17 * u, 12 * u, 21 * u)
            close()
        }
        if (selected) {
            if (onPhoto) {
                drawPath(heart, Paper, style = Stroke(width = 2.4.dp.toPx(), join = StrokeJoin.Round))
            }
            drawPath(heart, MenuFavoriteRose)
        } else {
            // Keep a single white contour on photos and a matching coffee-colored contour on the footer.
            val outlineWidth = if (onPhoto) 1.7.dp.toPx() else 1.7f * u
            val outlineColor = if (onPhoto) Color.White else Walnut
            drawPath(heart, outlineColor, style = Stroke(width = outlineWidth, join = StrokeJoin.Round))
        }
    }
}
