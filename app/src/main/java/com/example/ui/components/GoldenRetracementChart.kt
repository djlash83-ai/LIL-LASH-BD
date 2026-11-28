package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.data.model.Candle
import com.example.data.model.RetracementSnapshot
import com.example.ui.theme.TitanTheme

@Composable
fun GoldenRetracementChart(
    candles: List<Candle>,
    snapshot: RetracementSnapshot,
    modifier: Modifier = Modifier
) {
    val colors = TitanTheme.colors
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.goldSoft)

    if (candles.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "Waiting for market candles…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val visible = candles.takeLast(36)
    val highBound = (visible.maxOfOrNull { it.high } ?: 1.0).coerceAtLeast(snapshot.swingHigh)
    val lowBound = (visible.minOfOrNull { it.low } ?: 0.0).coerceAtMost(
        if (snapshot.swingLow > 0.0) snapshot.swingLow else Double.MAX_VALUE
    )
    val span = (highBound - lowBound).coerceAtLeast(1e-6)
    val pad = span * 0.08
    val maxPrice = highBound + pad
    val minPrice = lowBound - pad
    val totalRange = (maxPrice - minPrice).coerceAtLeast(1e-6)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val rightMargin = 58.dp.toPx()
        val chartW = (w - rightMargin).coerceAtLeast(1f)

        fun yFor(price: Double): Float {
            val norm = ((maxPrice - price) / totalRange).toFloat().coerceIn(0f, 1f)
            return norm * h
        }

        // Subtle horizontal grid lines
        for (i in 1..3) {
            val gy = h * (i / 4f)
            drawLine(
                color = colors.cardBorder.copy(alpha = 0.45f),
                start = Offset(0f, gy),
                end = Offset(chartW, gy),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Shaded 0.618 - 0.705 Golden Pocket band
        if (snapshot.fib618 > 0.0 && snapshot.fib705 > 0.0) {
            val y1 = yFor(snapshot.fib618)
            val y2 = yFor(snapshot.fib705)
            val topY = minOf(y1, y2)
            val bandH = kotlin.math.abs(y2 - y1).coerceAtLeast(2.dp.toPx())
            drawRect(
                color = colors.gold.copy(alpha = 0.14f),
                topLeft = Offset(0f, topY),
                size = Size(chartW, bandH)
            )
        }

        // 0.680 Golden Trigger Dashed Line
        if (snapshot.golden680 > 0.0) {
            val goldenY = yFor(snapshot.golden680)
            drawLine(
                color = colors.gold,
                start = Offset(0f, goldenY),
                end = Offset(chartW, goldenY),
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
            )
            drawLabel(textMeasurer, "0.68", labelStyle, chartW + 4.dp.toPx(), goldenY)
        }

        // Candlesticks
        val step = chartW / visible.size.coerceAtLeast(1)
        val bodyWidth = (step * 0.56f).coerceIn(3f, 16f)
        val emaPath = Path()

        visible.forEachIndexed { index, candle ->
            val cx = step * index + step / 2f
            val bull = candle.close >= candle.open
            val candleColor = if (bull) colors.profit else colors.loss

            val highY = yFor(candle.high)
            val lowY = yFor(candle.low)
            val openY = yFor(candle.open)
            val closeY = yFor(candle.close)

            drawLine(
                color = candleColor,
                start = Offset(cx, highY),
                end = Offset(cx, lowY),
                strokeWidth = 1.3.dp.toPx()
            )

            val rectTop = minOf(openY, closeY)
            val rectHeight = kotlin.math.abs(closeY - openY).coerceAtLeast(2.dp.toPx())
            drawRect(
                color = candleColor,
                topLeft = Offset(cx - bodyWidth / 2f, rectTop),
                size = Size(bodyWidth, rectHeight)
            )

            // Smooth close trajectory curve
            if (index == 0) emaPath.moveTo(cx, closeY) else emaPath.lineTo(cx, closeY)
        }

        drawPath(
            path = emaPath,
            color = colors.feedCyan.copy(alpha = 0.5f),
            style = Stroke(width = 1.2.dp.toPx())
        )

        // Current live price line
        if (snapshot.currentPrice > 0.0) {
            val curY = yFor(snapshot.currentPrice)
            drawLine(
                color = colors.feedCyan,
                start = Offset(0f, curY),
                end = Offset(chartW, curY),
                strokeWidth = 1.2.dp.toPx()
            )
            drawCircle(
                color = colors.feedCyan,
                radius = 3.5.dp.toPx(),
                center = Offset(chartW, curY)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    measurer: TextMeasurer,
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    x: Float,
    y: Float
) {
    val result = measurer.measure(text = text, style = style)
    val clampedY = (y - result.size.height / 2f).coerceIn(0f, (size.height - result.size.height).coerceAtLeast(0f))
    drawText(
        textLayoutResult = result,
        topLeft = Offset(x, clampedY)
    )
}
