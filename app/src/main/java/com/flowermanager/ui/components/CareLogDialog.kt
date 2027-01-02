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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.Fertilizer
import com.flowermanager.domain.GardenConstants
import com.flowermanager.ui.theme.GardenColors
import java.time.LocalDate

private val CUSTOM_FERTILIZER_SPLIT_REGEX = Regex("[，,、\\n]+")

private fun parseCustomFertilizers(raw: String): List<String> =
    raw.split(CUSTOM_FERTILIZER_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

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
    onSubmit: (type: String, date: LocalDate, notes: String, fertilizerTypes: List<String>) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val haptic = LocalHapticFeedback.current
    var careType by remember(initialType) { mutableStateOf(initialType) }
    var date by remember { mutableStateOf(today) }
    var showDateStepper by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var selectedFertilizers by remember { mutableStateOf<List<String>>(emptyList()) }
    var showCustomInput by remember { mutableStateOf(fertilizers.isEmpty()) }
    var customFertilizerInput by remember { mutableStateOf("") }

    val libraryNames = remember(fertilizers) { fertilizers.map { it.name }.toSet() }
    val customSelected = remember(selectedFertilizers, libraryNames) {
        selectedFertilizers.filterNot { it in libraryNames }
    }
    val fertilizerByName = remember(fertilizers) { fertilizers.associateBy { it.name } }

    fun toggleFertilizer(name: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selectedFertilizers = if (name in selectedFertilizers) {
            selectedFertilizers.filterNot { it == name }
        } else {
            selectedFertilizers + name
        }
    }

    fun appendCustomFertilizers() {
        val parsed = parseCustomFertilizers(customFertilizerInput)
        if (parsed.isNotEmpty()) {
            selectedFertilizers = (selectedFertilizers + parsed).distinct()
            customFertilizerInput = ""
        }
    }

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
                .imePadding()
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
                val pendingCustom = parseCustomFertilizers(customFertilizerInput)
                val previewTotal = (selectedFertilizers + pendingCustom).distinct().size
                val selectedFertInfos = selectedFertilizers
                    .mapNotNull { fertilizerByName[it] }
                    .filter {
                        it.dilutionRatio.isNotBlank() || it.tags.isNotEmpty() || it.notes.isNotBlank()
                    }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "肥料",
                            style = MaterialTheme.typography.labelMedium,
                            color = GardenColors.TextMuted,
                        )
                        Text(
                            text = if (previewTotal > 0) "已选 $previewTotal 种" else "可多选",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (previewTotal > 0) GardenColors.Fertilize else GardenColors.TextMuted,
                        )
                    }

                    if (fertilizers.isNotEmpty() || customSelected.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            fertilizers.forEach { fert ->
                                val selected = fert.name in selectedFertilizers
                                FilterChip(
                                    selected = selected,
                                    onClick = { toggleFertilizer(fert.name) },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    label = { Text(fert.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.FertilizeSoft,
                                        selectedLabelColor = GardenColors.Fertilize,
                                        selectedLeadingIconColor = GardenColors.Fertilize,
                                    ),
                                )
                            }
                            customSelected.forEach { name ->
                                FilterChip(
                                    selected = true,
                                    onClick = { toggleFertilizer(name) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    },
                                    label = { Text(name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.FertilizeSoft,
                                        selectedLabelColor = GardenColors.Fertilize,
                                        selectedLeadingIconColor = GardenColors.Fertilize,
                                    ),
                                )
                            }
                            if (fertilizers.isNotEmpty()) {
                                FilterChip(
                                    selected = showCustomInput,
                                    onClick = { showCustomInput = !showCustomInput },
                                    leadingIcon = if (!showCustomInput) {
                                        {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    label = { Text("自定义") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.FertilizeSoft,
                                        selectedLabelColor = GardenColors.Fertilize,
                                    ),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showCustomInput,
                        enter = GardenMotion.softExpand(),
                        exit = GardenMotion.softCollapse(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = customFertilizerInput,
                                onValueChange = { customFertilizerInput = it },
                                placeholder = { Text("输入肥料名称，如：螯合铁") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { appendCustomFertilizers() }),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { appendCustomFertilizers() },
                                enabled = customFertilizerInput.isNotBlank(),
                            ) {
                                Text(
                                    text = "添加",
                                    color = if (customFertilizerInput.isNotBlank()) {
                                        GardenColors.Fertilize
                                    } else {
                                        GardenColors.TextMuted
                                    },
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = selectedFertInfos.isNotEmpty(),
                        enter = GardenMotion.softExpand(),
                        exit = GardenMotion.softCollapse(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = GardenColors.SurfaceMuted,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val showTitle = selectedFertilizers.size > 1
                                selectedFertInfos.forEachIndexed { idx, fert ->
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        if (showTitle) {
                                            Text(
                                                text = fert.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = GardenColors.TextPrimary,
                                            )
                                        }
                                        if (fert.dilutionRatio.isNotBlank() || fert.tags.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                if (fert.dilutionRatio.isNotBlank()) {
                                                    FertilizerTagPill(text = fert.dilutionRatio, accent = true)
                                                }
                                                fert.tags.forEach { tag ->
                                                    FertilizerTagPill(text = tag, accent = false)
                                                }
                                            }
                                        }
                                        if (fert.notes.isNotBlank()) {
                                            Text(
                                                text = fert.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = GardenColors.TextMuted,
                                            )
                                        }
                                    }
                                    if (idx < selectedFertInfos.lastIndex) {
                                        ListHairlineDivider(startIndent = 0.dp)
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
                    val fertList = if (isWater) {
                        emptyList()
                    } else {
                        (selectedFertilizers + parseCustomFertilizers(customFertilizerInput)).distinct()
                    }
                    onSubmit(careType, date, notes.trim(), fertList)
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
