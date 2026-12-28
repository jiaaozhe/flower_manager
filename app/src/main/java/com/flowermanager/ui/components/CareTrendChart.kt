package com.flowermanager.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.flowermanager.domain.CareLog
import com.flowermanager.domain.DateUtils
import com.flowermanager.ui.theme.GardenColors
import java.time.LocalDate
import kotlin.math.max

/**
 * 近 30 天浇水 / 施肥分组柱状图（原生 Compose Canvas 绘制，零第三方图表依赖）。
 */
@Composable
fun CareTrendChart(
    logs: List<CareLog>,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val startDate = today.minusDays(29)

    val series = remember(logs, today) {
        val waterCounts = IntArray(30)
        val fertCounts = IntArray(30)
        for (log in logs) {
            val date = DateUtils.parseLocalDate(log.date) ?: continue
            if (date.isBefore(startDate) || date.isAfter(today)) continue
            val idx = java.time.temporal.ChronoUnit.DAYS.between(startDate, date).toInt()
            if (idx in 0..29) {
                if (log.isWater) waterCounts[idx]++
                else if (log.isFertilize) fertCounts[idx]++
            }
        }
        Triple(waterCounts, fertCounts, max(1, max(waterCounts.max(), fertCounts.max())))
    }

    val (waterCounts, fertCounts, maxCount) = series
    val total30Water = waterCounts.sum()
    val total30Fert = fertCounts.sum()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "近 30 天养护趋势",
                style = MaterialTheme.typography.titleSmall,
                color = GardenColors.TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendChip(color = GardenColors.Water, text = "浇水 $total30Water")
                LegendChip(color = GardenColors.Fertilize, text = "施肥 $total30Fert")
            }
        }

        Spacer(Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp),
        ) {
            val gridLines = 3
            for (i in 0..gridLines) {
                val y = size.height * i / gridLines
                drawLine(
                    color = GardenColors.Border,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val groupWidth = size.width / 30f
            val barWidth = (groupWidth * 0.36f).coerceAtLeast(2f)
            val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

            for (day in 0 until 30) {
                val xCenter = day * groupWidth + groupWidth / 2f
                val wVal = waterCounts[day]
                if (wVal > 0) {
                    val h = (wVal.toFloat() / maxCount) * (size.height - 6.dp.toPx())
                    drawRoundRect(
                        color = GardenColors.Water,
                        topLeft = Offset(xCenter - barWidth - 0.5f, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = corner,
                    )
                }
                val fVal = fertCounts[day]
                if (fVal > 0) {
                    val h = (fVal.toFloat() / maxCount) * (size.height - 6.dp.toPx())
                    drawRoundRect(
                        color = GardenColors.Fertilize,
                        topLeft = Offset(xCenter + 0.5f, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = corner,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${startDate.monthValue}/${startDate.dayOfMonth}",
                style = MaterialTheme.typography.labelSmall,
                color = GardenColors.TextMuted,
            )
            val mid = startDate.plusDays(14)
            Text(
                text = "${mid.monthValue}/${mid.dayOfMonth}",
                style = MaterialTheme.typography.labelSmall,
                color = GardenColors.TextMuted,
            )
            Text(
                text = "今天",
                style = MaterialTheme.typography.labelSmall,
                color = GardenColors.TextMuted,
            )
        }
    }
}

@Composable
private fun LegendChip(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = GardenColors.TextMuted,
        )
    }
}
