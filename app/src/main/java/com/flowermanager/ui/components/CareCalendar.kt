package com.flowermanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowermanager.domain.CareLog
import com.flowermanager.domain.DateUtils
import com.flowermanager.ui.theme.GardenColors
import java.time.LocalDate
import java.time.YearMonth

/**
 * 原生日历组件：点击有记录的日期直接在月历下方内联展开当日明细，点击条目可直达植物详情（无老式弹窗）。
 */
@Composable
fun CareCalendarCardContent(
    logs: List<CareLog>,
    modifier: Modifier = Modifier,
    plantNameResolver: ((Long) -> String)? = null,
    onOpenPlant: ((Long) -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }

    val logsByDate = remember(logs) {
        logs.mapNotNull { log ->
            val d = DateUtils.parseLocalDate(log.date) ?: return@mapNotNull null
            d to log
        }.groupBy({ it.first }, { it.second })
    }

    val today = LocalDate.now()
    val firstDay = displayedMonth.atDay(1)
    val leadingBlanks = firstDay.dayOfWeek.value % 7
    val daysInMonth = displayedMonth.lengthOfMonth()
    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    displayedMonth = displayedMonth.minusMonths(1)
                    selectedDate = null
                },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "上个月",
                    tint = GardenColors.TextPrimary,
                )
            }
            Text(
                text = "${displayedMonth.year}年${displayedMonth.monthValue}月",
                style = MaterialTheme.typography.titleMedium,
                color = GardenColors.TextPrimary,
            )
            IconButton(
                onClick = {
                    displayedMonth = displayedMonth.plusMonths(1)
                    selectedDate = null
                },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "下个月",
                    tint = GardenColors.TextPrimary,
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("日", "一", "二", "三", "四", "五", "六").forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = GardenColors.TextMuted,
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        for (row in 0 until totalCells / 7) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (col in 0 until 7) {
                    val idx = row * 7 + col
                    val dayNum = idx - leadingBlanks + 1
                    if (dayNum !in 1..daysInMonth) {
                        Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val date = displayedMonth.atDay(dayNum)
                        val dayLogs = logsByDate[date].orEmpty()
                        val hasWater = dayLogs.any { it.isWater }
                        val hasFert = dayLogs.any { it.isFertilize }
                        val isToday = date == today
                        val isSelected = date == selectedDate

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    when {
                                        isSelected -> Modifier.background(GardenColors.Primary)
                                        isToday -> Modifier
                                            .background(GardenColors.PrimarySoft)
                                            .border(1.dp, GardenColors.Primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                        dayLogs.isNotEmpty() -> Modifier.background(GardenColors.SurfaceMuted)
                                        else -> Modifier
                                    },
                                )
                                .clickable(enabled = dayLogs.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedDate = if (isSelected) null else date
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = dayNum.toString(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (isSelected || isToday || dayLogs.isNotEmpty()) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Normal
                                        },
                                    ),
                                    color = when {
                                        isSelected -> Color.White
                                        isToday -> GardenColors.Primary
                                        else -> GardenColors.TextPrimary
                                    },
                                )
                                if (hasWater || hasFert) {
                                    Row(
                                        modifier = Modifier.padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        if (hasWater) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) Color.White else GardenColors.Water,
                                                    ),
                                            )
                                        }
                                        if (hasFert) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) Color.White.copy(alpha = 0.85f) else GardenColors.Fertilize,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CalendarLegendDot(color = GardenColors.Water, label = "浇水")
            Spacer(Modifier.size(16.dp))
            CalendarLegendDot(color = GardenColors.Fertilize, label = "施肥")
        }

        val activeDate = selectedDate
        val selectedLogs = if (activeDate != null) logsByDate[activeDate].orEmpty() else emptyList()
        AnimatedVisibility(
            visible = activeDate != null && selectedLogs.isNotEmpty(),
            enter = GardenMotion.softExpand(),
            exit = GardenMotion.softCollapse(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                ListHairlineDivider(startIndent = 0.dp)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${activeDate?.let(DateUtils::formatDate).orEmpty()} · ${selectedLogs.size} 条记录",
                    style = MaterialTheme.typography.labelMedium,
                    color = GardenColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(4.dp))
                selectedLogs.forEachIndexed { idx, log ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = onOpenPlant != null) {
                                onOpenPlant?.invoke(log.plantId)
                            }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (log.isWater) GardenColors.Water else GardenColors.Fertilize),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val title = buildString {
                                if (plantNameResolver != null) {
                                    append(plantNameResolver(log.plantId))
                                    append(" · ")
                                }
                                append(if (log.isWater) "浇水" else "施肥")
                                if (log.fertilizerSummary.isNotBlank()) {
                                    append(" (${log.fertilizerSummary})")
                                }
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = GardenColors.TextPrimary,
                            )
                            if (log.notes.isNotBlank()) {
                                Text(
                                    text = log.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GardenColors.TextMuted,
                                )
                            }
                        }
                        if (onOpenPlant != null) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = GardenColors.TextMuted.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (idx < selectedLogs.lastIndex) {
                        ListHairlineDivider(startIndent = 20.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = GardenColors.TextMuted,
        )
    }
}
