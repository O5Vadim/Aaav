package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.PeriodSchedule
import com.example.model.TimePeriod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleSection(
    schedule: PeriodSchedule,
    useGpsSolar: Boolean,
    isFetchingSolar: Boolean,
    solarSummary: String?,
    solarError: String?,
    onToggleGpsSolar: (Boolean) -> Unit,
    onRefreshSolar: () -> Unit,
    onUpdatePeriodTime: (TimePeriod, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingPeriod by remember { mutableStateOf<TimePeriod?>(null) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Время переключения обоев",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Checkbox toggle: GPS-only location + internet sunrise/sunset lookup
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (useGpsSolar) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                },
                border = BorderStroke(
                    1.dp,
                    if (useGpsSolar) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleGpsSolar(!useGpsSolar) }
                    .testTag("gps_solar_toggle_row"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = useGpsSolar,
                        onCheckedChange = onToggleGpsSolar,
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.secondary,
                        ),
                        modifier = Modifier.testTag("gps_solar_checkbox"),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "По GPS (не по сети)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = "Рассчитывает рассвет и закат в интернете по спутниковым координатам GPS",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (useGpsSolar) {
                        if (isFetchingSolar) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp)
                                    .size(20.dp),
                            )
                        } else {
                            IconButton(
                                onClick = onRefreshSolar,
                                modifier = Modifier.testTag("refresh_gps_solar_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Обновить по GPS",
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = useGpsSolar && !solarSummary.isNullOrBlank()) {
                Text(
                    text = solarSummary.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            AnimatedVisibility(visible = !solarError.isNullOrBlank()) {
                Text(
                    text = solarError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // 4 Editable Period Start Time Chips (2x2 grid)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScheduleTimeChip(
                        period = TimePeriod.MORNING,
                        startMin = schedule.morningStartMin,
                        modifier = Modifier.weight(1f),
                        onClick = { editingPeriod = TimePeriod.MORNING },
                    )
                    ScheduleTimeChip(
                        period = TimePeriod.DAY,
                        startMin = schedule.dayStartMin,
                        modifier = Modifier.weight(1f),
                        onClick = { editingPeriod = TimePeriod.DAY },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScheduleTimeChip(
                        period = TimePeriod.EVENING,
                        startMin = schedule.eveningStartMin,
                        modifier = Modifier.weight(1f),
                        onClick = { editingPeriod = TimePeriod.EVENING },
                    )
                    ScheduleTimeChip(
                        period = TimePeriod.NIGHT,
                        startMin = schedule.nightStartMin,
                        modifier = Modifier.weight(1f),
                        onClick = { editingPeriod = TimePeriod.NIGHT },
                    )
                }
            }
        }
    }

    editingPeriod?.let { period ->
        val currentMin = schedule.startMinutesFor(period)
        val pickerState = rememberTimePickerState(
            initialHour = currentMin / 60,
            initialMinute = currentMin % 60,
            is24Hour = true,
        )
        var useKeyboardInput by remember(period) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { editingPeriod = null },
            title = {
                Text("Начало периода «${period.titleRu}»")
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (useKeyboardInput) {
                        androidx.compose.material3.TimeInput(state = pickerState)
                    } else {
                        TimePicker(state = pickerState)
                    }
                    TextButton(
                        onClick = { useKeyboardInput = !useKeyboardInput },
                        modifier = Modifier.testTag("time_picker_mode_toggle"),
                    ) {
                        Text(
                            if (useKeyboardInput) "Переключить на циферблат" else "Ввести с клавиатуры"
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdatePeriodTime(period, pickerState.hour, pickerState.minute)
                        editingPeriod = null
                    },
                    modifier = Modifier.testTag("time_picker_confirm"),
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPeriod = null }) {
                    Text("Отмена")
                }
            },
        )
    }
}

@Composable
private fun ScheduleTimeChip(
    period: TimePeriod,
    startMin: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = period.accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, period.accent.copy(alpha = 0.4f)),
        modifier = modifier.testTag("schedule_chip_${period.name.lowercase()}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = periodIcon(period),
                    contentDescription = null,
                    tint = period.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = period.shortTitleRu,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = PeriodSchedule.formatTime(startMin),
                style = MaterialTheme.typography.labelLarge,
                color = period.accent,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
