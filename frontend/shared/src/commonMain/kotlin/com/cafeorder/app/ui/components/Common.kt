package com.cafeorder.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.MenuItem

fun Int.toWon(): String {
    val s = this.toString()
    val sb = StringBuilder()
    s.forEachIndexed { i, c ->
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
        sb.append(c)
    }
    return "${sb}원"
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text("‹", fontSize = 28.sp, color = Espresso)
        }
        Text(title, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
    }
    HorizontalDivider(color = Hairline)
}

/** 임시 상품 일러스트. 실제 메뉴 사진은 추후 리소스로 교체한다. */
@Composable
fun MenuThumbnail(menu: MenuItem, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Cream, RoundedCornerShape(8.dp))) {
        val w = size.width
        val h = size.height
        if (menu.categoryId == "dessert") {
            val cake = Path().apply {
                moveTo(w * .20f, h * .43f); lineTo(w * .64f, h * .23f)
                lineTo(w * .82f, h * .43f); lineTo(w * .82f, h * .72f)
                lineTo(w * .20f, h * .72f); close()
            }
            drawPath(cake, Sand)
            drawLine(Walnut, Offset(w * .20f, h * .55f), Offset(w * .82f, h * .55f), h * .045f)
        } else {
            val cup = Path().apply {
                moveTo(w * .24f, h * .28f); lineTo(w * .76f, h * .28f)
                lineTo(w * .68f, h * .79f); lineTo(w * .32f, h * .79f); close()
            }
            val drink = when (menu.categoryId) {
                "ade" -> Sand
                "latte" -> Color(0xFFB79679)
                else -> Walnut
            }
            drawPath(cup, drink)
            drawRoundRect(Espresso, Offset(w * .21f, h * .22f), Size(w * .58f, h * .08f), CornerRadius(h * .025f))
            drawLine(Paper, Offset(w * .37f, h * .48f), Offset(w * .63f, h * .48f), h * .025f)
        }
    }
}

/** 공통 찜 버튼: 채워진 하트는 등록 상태, 빈 하트는 미등록 상태. */
@Composable
fun FavoriteButton(selected: Boolean, onToggle: () -> Unit, itemName: String, modifier: Modifier = Modifier) {
    val description = if (selected) "$itemName 찜 해제" else "$itemName 찜하기"
    IconButton(
        onClick = onToggle,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Canvas(Modifier.size(23.dp)) {
            val u = size.width / 24f
            val heart = Path().apply {
                moveTo(12*u, 21*u)
                cubicTo(8*u, 17*u, 1*u, 12*u, 2*u, 7*u)
                cubicTo(3*u, 2*u, 9*u, 2*u, 12*u, 7*u)
                cubicTo(15*u, 2*u, 21*u, 2*u, 22*u, 7*u)
                cubicTo(23*u, 12*u, 16*u, 17*u, 12*u, 21*u)
                close()
            }
            if (selected) drawPath(heart, Walnut)
            else drawPath(heart, Muted, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.7f*u))
        }
    }
}

@Composable
fun MenuRow(
    menu: MenuItem,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenDetails: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val detailClick = if (onOpenDetails != null) Modifier.clickable(onClick = onOpenDetails) else Modifier
        MenuThumbnail(menu, Modifier.size(76.dp).then(detailClick))
        Column(Modifier.weight(1f).then(detailClick)) {
            Text(menu.name, fontWeight = FontWeight.SemiBold, color = Espresso)
            Spacer(Modifier.height(3.dp))
            Text(menu.description, style = MaterialTheme.typography.bodySmall, color = Muted)
            Spacer(Modifier.height(6.dp))
            Text(menu.price.toWon(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (onToggleFavorite != null) {
                FavoriteButton(isFavorite, onToggleFavorite, menu.name)
            }
            Button(onClick = onAction, enabled = enabled, shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text(actionLabel) }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Hairline)
}

/** 실제 바코드 규격이 아닌 더미 막대. TODO: 바코드 라이브러리 또는 서버 값으로 교체 */
@Composable
fun FakeBarcode(code: String, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val widths = code.flatMap { ch -> (0 until 5).map { i -> 1 + ((ch.code shr i) and 1) } }
        val unit = size.width / (widths.sum() * 2)
        var x = 0f
        widths.forEach { w ->
            drawRect(Color.Black, topLeft = Offset(x, 0f), size = Size(w * unit, size.height))
            x += w * unit * 2
        }
    }
}
