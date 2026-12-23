package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FolioColors
import kotlin.math.max

/**
 * Displays cumulative monthly spending line up to today, followed by a dashed
 * projection to month-end, plus a horizontal budget cap reference line.
 */
@Composable
fun SpendForecastChart(
    dailyCumulative: List<Double>,
    projectedMonthEnd: Double,
    budgetCap: Double,
    dayOfMonth: Int,
    daysInMonth: Int,
    modifier: Modifier = Modifier,
) {
    val positive = FolioColors.current.positive
    val gold = FolioColors.current.gold
    val negative = FolioColors.current.negative
    val gridColor = FolioColors.current.positive.copy(alpha = 0.14f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val w = size.width
        val h = size.height
        val padTop = 12f
        val padBottom = 14f
        val chartH = (h - padTop - padBottom).coerceAtLeast(10f)

        val currentSpend = dailyCumulative.lastOrNull() ?: 0.0
        val maxVal = max(max(currentSpend, projectedMonthEnd), max(budgetCap, 100.0)) * 1.15

        fun xForDay(day: Int): Float {
            if (daysInMonth <= 1) return 0f
            return ((day - 1).toFloat() / (daysInMonth - 1).toFloat()) * w
        }

        fun yForVal(v: Double): Float {
            val ratio = (v / maxVal).toFloat().coerceIn(0f, 1f)
            return padTop + chartH * (1f - ratio)
        }

        // Subtle horizontal guide lines
        for (i in 0..2) {
            val y = padTop + chartH * (i / 2f)
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f,
            )
        }

        // Budget cap reference line
        if (budgetCap > 0.0) {
            val capY = yForVal(budgetCap)
            drawLine(
                color = negative.copy(alpha = 0.55f),
                start = Offset(0f, capY),
                end = Offset(w, capY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }

        // Actual spend path
        val actualPath = Path()
        val fillPath = Path()
        val safePoints = if (dailyCumulative.isEmpty()) listOf(0.0) else dailyCumulative
        safePoints.forEachIndexed { idx, value ->
            val x = xForDay(idx + 1)
            val y = yForVal(value)
            if (idx == 0) {
                actualPath.moveTo(x, y)
                fillPath.moveTo(x, h - padBottom)
                fillPath.lineTo(x, y)
            } else {
                actualPath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        val todayX = xForDay(dayOfMonth.coerceIn(1, daysInMonth))
        val todayY = yForVal(currentSpend)
        fillPath.lineTo(todayX, h - padBottom)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(positive.copy(alpha = 0.28f), Color.Transparent),
                startY = padTop,
                endY = h - padBottom,
            ),
        )
        drawPath(
            path = actualPath,
            color = positive,
            style = Stroke(width = 4f, cap = StrokeCap.Round),
        )

        // Dashed projection line from today to end of month
        val endX = xForDay(daysInMonth)
        val endY = yForVal(projectedMonthEnd)
        val projColor = if (budgetCap > 0.0 && projectedMonthEnd > budgetCap) negative else gold
        drawLine(
            color = projColor,
            start = Offset(todayX, todayY),
            end = Offset(endX, endY),
            strokeWidth = 3.5f,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
        )

        // Endpoint dots
        drawCircle(color = positive, radius = 7f, center = Offset(todayX, todayY))
        drawCircle(color = projColor, radius = 6f, center = Offset(endX, endY))
    }
}

/**
 * Multi-month savings trajectory bar chart.
 */
@Composable
fun SavingsProjectionBars(
    monthlyValues: List<Double>,
    modifier: Modifier = Modifier,
) {
    val positive = FolioColors.current.positive
    val negative = FolioColors.current.negative
    val gold = FolioColors.current.gold

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
    ) {
        if (monthlyValues.isEmpty()) return@Canvas
        val maxAbs = monthlyValues.maxOf { kotlin.math.abs(it) }.coerceAtLeast(100.0)
        val barCount = monthlyValues.size
        val gap = 14f
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(8f)
        val hasNegative = monthlyValues.any { it < 0 }
        val baselineY = if (hasNegative) size.height * 0.62f else size.height - 8f
        val usableUp = (baselineY - 8f).coerceAtLeast(10f)
        val usableDown = (size.height - baselineY - 8f).coerceAtLeast(10f)

        drawLine(
            color = gold.copy(alpha = 0.25f),
            start = Offset(0f, baselineY),
            end = Offset(size.width, baselineY),
            strokeWidth = 1.5f,
        )

        monthlyValues.forEachIndexed { i, value ->
            val x = i * (barWidth + gap)
            val ratio = (kotlin.math.abs(value) / maxAbs).toFloat().coerceIn(0.06f, 1f)
            if (value >= 0) {
                val h = usableUp * ratio
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(positive, positive.copy(alpha = 0.45f)),
                        startY = baselineY - h,
                        endY = baselineY,
                    ),
                    topLeft = Offset(x, baselineY - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(10f, 10f),
                )
            } else {
                val h = usableDown * ratio
                drawRoundRect(
                    color = negative.copy(alpha = 0.78f),
                    topLeft = Offset(x, baselineY),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(10f, 10f),
                )
            }
        }
    }
}

/**
 * Portfolio allocation donut chart (Stocks, ETFs, Crypto).
 */
@Composable
fun AllocationDonutChart(
    slices: List<Pair<Double, Color>>,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 22f
        val inset = strokeWidth / 2f + 2f
        val diameter = (size.minDimension - inset * 2f).coerceAtLeast(10f)
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)

        val total = slices.sumOf { it.first.coerceAtLeast(0.0) }
        if (total <= 0.0) {
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            return@Canvas
        }

        var startAngle = -90f
        slices.filter { it.first > 0.0 }.forEach { (value, color) ->
            val sweep = ((value / total) * 360.0).toFloat()
            drawArc(
                color = color,
                startAngle = startAngle + 2f,
                sweepAngle = (sweep - 4f).coerceAtLeast(2f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            startAngle += sweep
        }
    }
}

/**
 * Compact sparkline for live stock/ETF 5-day price history.
 */
@Composable
fun SparklineMini(
    points: List<Double>,
    isPositive: Boolean,
    modifier: Modifier = Modifier,
) {
    val lineColor = if (isPositive) FolioColors.current.positive else FolioColors.current.negative
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minV = points.minOrNull() ?: return@Canvas
        val maxV = points.maxOrNull() ?: return@Canvas
        val range = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
        val path = Path()
        points.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (points.size - 1).toFloat()) * size.width
            val y = size.height - (((v - minV) / range).toFloat() * (size.height - 6f) + 3f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3f, cap = StrokeCap.Round),
        )
    }
}
