package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryPerformance
import com.example.data.model.InvestmentCategory
import com.example.data.model.MonthlyGrowthPoint
import com.example.data.model.ProjectionHorizon
import com.example.domain.InrFormatter
import com.example.ui.theme.CatBondsGovt
import com.example.ui.theme.CatCustom
import com.example.ui.theme.CatFdRd
import com.example.ui.theme.CatGoldSilver
import com.example.ui.theme.CatMutualFund
import com.example.ui.theme.CatRealEstate
import com.example.ui.theme.CatRetirement
import com.example.ui.theme.CatStock
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneySmallStyle

fun categoryColor(category: InvestmentCategory): Color = when (category) {
    InvestmentCategory.MUTUAL_FUND -> CatMutualFund
    InvestmentCategory.STOCK -> CatStock
    InvestmentCategory.GOLD_SILVER -> CatGoldSilver
    InvestmentCategory.FD_RD -> CatFdRd
    InvestmentCategory.RETIREMENT -> CatRetirement
    InvestmentCategory.BONDS_GOVT -> CatBondsGovt
    InvestmentCategory.REAL_ESTATE -> CatRealEstate
    InvestmentCategory.CUSTOM -> CatCustom
}

@Composable
fun AssetAllocationDonutChart(
    categories: List<CategoryPerformance>,
    totalValue: Double,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    if (categories.isEmpty() || totalValue <= 0.0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Add investments to visualize asset allocation",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(144.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 22.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                var startAngle = -90f
                categories.forEach { cat ->
                    val sweep = ((cat.currentValue / totalValue) * 360.0).toFloat()
                    if (sweep > 0.4f) {
                        drawArc(
                            color = categoryColor(cat.category),
                            startAngle = startAngle,
                            sweepAngle = (sweep - 1.2f).coerceAtLeast(0.5f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                        startAngle += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Portfolio",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = InrFormatter.formatCompact(totalValue),
                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.take(6).forEach { cat ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(categoryColor(cat.category), CircleShape)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = cat.category.shortLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = InrFormatter.formatPercent(cat.allocationPercent),
                        style = MoneySmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun PortfolioGrowthChart(
    points: List<MonthlyGrowthPoint>,
    modifier: Modifier = Modifier
) {
    val wealthColors = LocalWealthColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val primaryLine = wealthColors.profit
    val principalLine = wealthColors.gold

    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(150.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Record investments over time to view your portfolio growth curve",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            LegendDot(color = primaryLine, label = "Current Value")
            LegendDot(color = principalLine, label = "Invested Principal")
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            val maxVal = points.maxOf { maxOf(it.estimatedValue, it.investedCumulative) }.coerceAtLeast(1.0)
            val padTop = 10.dp.toPx()
            val padBottom = 10.dp.toPx()
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val stepX = size.width / (points.size - 1).coerceAtLeast(1)

            // Horizontal reference lines
            for (i in 0..3) {
                val y = padTop + usableH * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val valuePath = Path()
            val areaPath = Path()
            val principalPath = Path()

            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val yVal = padTop + usableH * (1f - (pt.estimatedValue / maxVal).toFloat())
                val yPrin = padTop + usableH * (1f - (pt.investedCumulative / maxVal).toFloat())

                if (idx == 0) {
                    valuePath.moveTo(x, yVal)
                    areaPath.moveTo(x, size.height - padBottom)
                    areaPath.lineTo(x, yVal)
                    principalPath.moveTo(x, yPrin)
                } else {
                    valuePath.lineTo(x, yVal)
                    areaPath.lineTo(x, yVal)
                    principalPath.lineTo(x, yPrin)
                }
                if (idx == points.lastIndex) {
                    areaPath.lineTo(x, size.height - padBottom)
                    areaPath.close()
                }
            }

            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(primaryLine.copy(alpha = 0.28f), primaryLine.copy(alpha = 0.02f))
                )
            )
            drawPath(
                path = principalPath,
                color = principalLine,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = valuePath,
                color = primaryLine,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Highlight latest point
            val last = points.last()
            val lastX = (points.size - 1) * stepX
            val lastY = padTop + usableH * (1f - (last.estimatedValue / maxVal).toFloat())
            drawCircle(color = primaryLine, radius = 5.dp.toPx(), center = Offset(lastX, lastY))
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = points.first().label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (points.size > 2) {
                Text(
                    text = points[points.size / 2].label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = points.last().label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ProjectionComparisonChart(
    horizons: List<ProjectionHorizon>,
    modifier: Modifier = Modifier
) {
    if (horizons.isEmpty()) return
    val wealthColors = LocalWealthColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val consColor = Color(0xFF0D9488)
    val modColor = wealthColors.gold
    val optColor = wealthColors.profit

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            LegendDot(color = consColor, label = "Conservative")
            LegendDot(color = modColor, label = "Moderate")
            LegendDot(color = optColor, label = "Optimistic")
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
        ) {
            val maxVal = horizons.maxOf { it.optimisticValue }.coerceAtLeast(1.0)
            val padTop = 8.dp.toPx()
            val padBottom = 6.dp.toPx()
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val groupW = size.width / horizons.size.coerceAtLeast(1)
            val barW = (groupW * 0.22f).coerceAtLeast(4.dp.toPx())

            for (i in 0..3) {
                val y = padTop + usableH * (i / 3f)
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }

            horizons.forEachIndexed { idx, h ->
                val centerX = idx * groupW + groupW / 2f
                val values = listOf(h.conservativeValue to consColor, h.moderateValue to modColor, h.optimisticValue to optColor)
                values.forEachIndexed { bIdx, (v, col) ->
                    val barH = ((v / maxVal) * usableH).toFloat().coerceAtLeast(2f)
                    val left = centerX + (bIdx - 1.5f) * (barW + 2.dp.toPx())
                    drawRect(
                        color = col,
                        topLeft = Offset(left, size.height - padBottom - barH),
                        size = Size(barW, barH)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            horizons.forEach { h ->
                Text(
                    text = "${h.years}Y",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
