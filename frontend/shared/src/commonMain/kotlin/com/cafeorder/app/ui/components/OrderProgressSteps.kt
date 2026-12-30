package com.cafeorder.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.OrderProgressStage

/** A status stepper, not a historical timestamp log. */
@Composable
fun OrderProgressSteps(
    stage: OrderProgressStage,
    foreground: Color,
    background: Color,
    pendingLine: Color,
    pendingText: Color,
    compact: Boolean = false,
    allFinished: Boolean = false,
) {
    val stages = OrderProgressStage.entries
    val current = stage.ordinal
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(if (compact) 22.dp else 30.dp)) {
            val scale = if (compact) .75f else 1f
            val d = 1.dp.toPx() * scale
            val stepWidth = size.width / stages.size
            val y = size.height / 2
            fun point(index: Int) = Offset(stepWidth * (index + .5f), y)
            for (i in 0 until stages.lastIndex) {
                drawLine(
                    color = if (i < current) foreground else pendingLine,
                    start = point(i), end = point(i + 1),
                    strokeWidth = 2*d, cap = StrokeCap.Round,
                )
            }
            stages.forEachIndexed { i, _ ->
                val p = point(i)
                when {
                    i < current || allFinished -> {
                        drawCircle(foreground, radius = 9*d, center = p)
                        drawLine(background, p + Offset(-4*d, 0f), p + Offset(-1*d, 3*d),
                            strokeWidth = 1.8f*d, cap = StrokeCap.Round)
                        drawLine(background, p + Offset(-1*d, 3*d), p + Offset(4*d, -3*d),
                            strokeWidth = 1.8f*d, cap = StrokeCap.Round)
                    }
                    i == current -> {
                        drawCircle(background, radius = 12*d, center = p)
                        drawCircle(foreground, radius = 10*d, center = p, style = Stroke(1.5f*d))
                        drawCircle(foreground, radius = 6*d, center = p)
                    }
                    else -> {
                        drawCircle(background, radius = 8*d, center = p)
                        drawCircle(pendingLine, radius = 8*d, center = p, style = Stroke(1.5f*d))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            stages.forEachIndexed { i, item ->
                val label = if (allFinished && i == stages.lastIndex) "수령 완료" else item.label
                Text(label, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    color = if (i <= current) foreground else pendingText,
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                    fontWeight = if (i == current) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
