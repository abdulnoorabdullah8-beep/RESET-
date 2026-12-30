package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

data class BarDatum(
    val label: String,
    val value: Float,
)

@Composable
fun ResetBarChart(
    data: List<BarDatum>,
    maxValue: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
    goalLineValue: Float? = null,
    showLabels: Boolean = true,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val safeMax = maxValue.coerceAtLeast(1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            val count = data.size.coerceAtLeast(1)
            val spacing = if (count <= 7) 10.dp.toPx() else 3.dp.toPx()
            val totalSpacing = spacing * (count - 1)
            val barWidth = ((size.width - totalSpacing) / count).coerceAtLeast(2f)
            val radius = CornerRadius((barWidth / 2f).coerceAtMost(8.dp.toPx()))

            data.forEachIndexed { index, item ->
                val x = index * (barWidth + spacing)
                // Background track bar
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = radius,
                )
                val ratio = (item.value / safeMax).coerceIn(0f, 1f)
                if (ratio > 0f) {
                    val barHeight = (size.height * ratio).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius,
                    )
                }
            }

            if (goalLineValue != null && goalLineValue > 0f) {
                val goalRatio = (goalLineValue / safeMax).coerceIn(0f, 1f)
                val y = size.height - (size.height * goalRatio)
                drawLine(
                    color = goalColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                )
            }
        }

        if (showLabels && data.size <= 7) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                data.forEach { item ->
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
