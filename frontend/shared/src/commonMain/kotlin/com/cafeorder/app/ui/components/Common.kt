package com.cafeorder.app.ui.components

import androidx.compose.foundation.Canvas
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
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) TextButton(onClick = onBack) { Text("←") }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp))
    }
    HorizontalDivider()
}

@Composable
fun MenuRow(
    menu: MenuItem,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // TODO: 메뉴 이미지 (Coil3 multiplatform)
        Column(Modifier.weight(1f)) {
            Text(menu.name, fontWeight = FontWeight.SemiBold)
            Text(menu.description, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Text(menu.price.toWon(), style = MaterialTheme.typography.bodyMedium)
        }
        Button(onClick = onAction, enabled = enabled) { Text(actionLabel) }
    }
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
