package com.flowermanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.Fertilizer
import com.flowermanager.domain.GardenConstants
import com.flowermanager.ui.theme.GardenColors
import java.time.LocalDate

/**
 * 单层底部抽屉式养护记录表单，内联日期快选与步进器，彻底避免「弹窗套弹窗」。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CareLogDialog(
    initialType: String,
    title: String,
    fertilizers: List<Fertilizer>,
    allowTypeSwitch: Boolean = false,
    submitting: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (type: String, date: LocalDate, notes: String, fertilizerType: String) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var careType by remember(initialType) { mutableStateOf(initialType) }
    var date by remember { mutableStateOf(today) }
    var showDateStepper by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var selectedFertilizer by remember(fertilizers) {
        mutableStateOf(fertilizers.firstOrNull()?.name ?: "")
    }
    var useCustomFertilizer by remember(fertilizers) { mutableStateOf(fertilizers.isEmpty()) }
    var customFertilizer by remember { mutableStateOf("") }

    val isWater = careType == GardenConstants.CARE_WATER
    val accentColor = if (isWater) GardenColors.Water else GardenColors.Fertilize
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!submitting) onDismiss() },
        sheetState = sheetState,
        containerColor = GardenColors.Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = GardenColors.TextPrimary,
            )

            if (allowTypeSwitch) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isWater,
                        onClick = { careType = GardenConstants.CARE_WATER },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.WaterDrop,
                                contentDescription = null,
                                tint = GardenColors.Water,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        label = { Text("浇水") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GardenColors.WaterSoft,
                            selectedLabelColor = GardenColors.Water,
                        ),
                    )
                    FilterChip(
                        selected = !isWater,
                        onClick = { careType = GardenConstants.CARE_FERTILIZE },
                        leadingIcon = { FertilizeIcon(fontSize = 13.sp) },
                        label = { Text("施肥") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GardenColors.FertilizeSoft,
                            selectedLabelColor = GardenColors.Fertilize,
                        ),
                    )
                }
            }

            // Inline date selection (no nested DatePickerDialog)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "日期",
                    style = MaterialTheme.typography.labelMedium,
                    color = GardenColors.TextMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val yesterday = today.minusDays(1)
                    val dayBefore = today.minusDays(2)
                    FilterChip(
                        selected = !showDateStepper && date == today,
                        onClick = {
                            date = today
                            showDateStepper = false
                        },
                        label = { Text("今天") },
                    )
                    FilterChip(
                        selected = !showDateStepper && date == yesterday,
                        onClick = {
                            date = yesterday
                            showDateStepper = false
                        },
                        label = { Text("昨天") },
                    )
                    FilterChip(
                        selected = !showDateStepper && date == dayBefore,
                        onClick = {
                            date = dayBefore
                            showDateStepper = false
                        },
                        label = { Text("前天") },
                    )
                    FilterChip(
                        selected = showDateStepper || date.isBefore(dayBefore),
                        onClick = { showDateStepper = !showDateStepper },
                        label = { Text("其他") },
                    )
                }
                AnimatedVisibility(
                    visible = showDateStepper || date.isBefore(today.minusDays(2)),
                    enter = GardenMotion.softExpand(),
                    exit = GardenMotion.softCollapse(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = GardenColors.SurfaceMuted,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(onClick = { date = date.minusDays(1) }) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "前一天")
                            }
                            Text(
                                text = DateUtils.formatDate(date),
                                style = MaterialTheme.typography.titleSmall,
                                color = GardenColors.TextPrimary,
                            )
                            IconButton(
                                onClick = { if (date.isBefore(today)) date = date.plusDays(1) },
                                enabled = date.isBefore(today),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "后一天")
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !isWater,
                enter = GardenMotion.softExpand(),
                exit = GardenMotion.softCollapse(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "肥料",
                        style = MaterialTheme.typography.labelMedium,
                        color = GardenColors.TextMuted,
                    )
                    if (fertilizers.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            fertilizers.forEach { fert ->
                                val selected = !useCustomFertilizer && selectedFertilizer == fert.name
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        useCustomFertilizer = false
                                        selectedFertilizer = fert.name
                                    },
                                    label = { Text(fert.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.FertilizeSoft,
                                        selectedLabelColor = GardenColors.Fertilize,
                                    ),
                                )
                            }
                            FilterChip(
                                selected = useCustomFertilizer,
                                onClick = { useCustomFertilizer = true },
                                label = { Text("自定义") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GardenColors.FertilizeSoft,
                                    selectedLabelColor = GardenColors.Fertilize,
                                ),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = useCustomFertilizer,
                        enter = GardenMotion.softExpand(),
                        exit = GardenMotion.softCollapse(),
                    ) {
                        OutlinedTextField(
                            value = customFertilizer,
                            onValueChange = { customFertilizer = it },
                            placeholder = { Text("肥料名称") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val activeFert = if (!useCustomFertilizer) {
                        fertilizers.firstOrNull { it.name == selectedFertilizer }
                    } else {
                        null
                    }
                    val hasFertInfo = activeFert != null && (
                        activeFert.dilutionRatio.isNotBlank() ||
                            activeFert.tags.isNotEmpty() ||
                            activeFert.notes.isNotBlank()
                        )
                    AnimatedVisibility(
                        visible = hasFertInfo,
                        enter = GardenMotion.softExpand(),
                        exit = GardenMotion.softCollapse(),
                    ) {
                        if (activeFert != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GardenColors.SurfaceMuted,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (activeFert.dilutionRatio.isNotBlank() || activeFert.tags.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            if (activeFert.dilutionRatio.isNotBlank()) {
                                                FertilizerTagPill(text = activeFert.dilutionRatio, accent = true)
                                            }
                                            activeFert.tags.forEach { tag ->
                                                FertilizerTagPill(text = tag, accent = false)
                                            }
                                        }
                                    }
                                    if (activeFert.notes.isNotBlank()) {
                                        Text(
                                            text = activeFert.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = GardenColors.TextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("备注") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    val fertName = if (isWater) {
                        ""
                    } else if (useCustomFertilizer) {
                        customFertilizer.trim()
                    } else {
                        selectedFertilizer
                    }
                    onSubmit(careType, date, notes.trim(), fertName)
                },
                enabled = !submitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White,
                ),
            ) {
                Text(if (submitting) "保存中..." else "保存")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
