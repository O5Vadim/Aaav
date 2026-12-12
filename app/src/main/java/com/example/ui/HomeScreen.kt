package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TimePeriod
import com.example.model.WallpaperStyle
import com.example.ui.theme.NightVoid
import com.example.ui.theme.SunGold
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: ChronoWallUiState,
    onSelectPeriod: (TimePeriod) -> Unit,
    onSelectStyle: (WallpaperStyle) -> Unit,
    onHintChanged: (String) -> Unit,
    onPickPhotoClick: (TimePeriod) -> Unit,
    onResetPhotoClick: (TimePeriod) -> Unit,
    onGenerateClick: () -> Unit,
    onPreviewClick: () -> Unit,
) {
    val activeTimeText = String.format(
        Locale.getDefault(),
        "%02d:%02d",
        uiState.currentSystemHour,
        uiState.currentSystemMinute,
    )
    val activePeriod = TimePeriod.fromHour(uiState.currentSystemHour)
    val heroBitmap = uiState.wallpapersByPeriod[uiState.targetGenerationPeriod]
        ?: uiState.wallpapersByPeriod[TimePeriod.DAY]
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0E172A),
                        NightVoid,
                        Color(0xFF05080F),
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Header with live system time pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "ХроноОбои",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Обои, которые живут по времени",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, activePeriod.accent.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Системное время",
                            tint = activePeriod.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = activeTimeText,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Hero phone preview card (initially showing only the single daytime wallpaper)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        width = 1.5.dp,
                        color = uiState.targetGenerationPeriod.accent.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(28.dp),
                    )
                    .clickable { onPreviewClick() }
                    .testTag("hero_wallpaper_card"),
            ) {
                if (heroBitmap != null) {
                    val heroImage = androidx.compose.runtime.remember(heroBitmap) {
                        heroBitmap.asImageBitmap()
                    }
                    Image(
                        bitmap = heroImage,
                        contentDescription = "Текущие обои",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }

                // Subtle top and bottom scrims
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.78f),
                                )
                            )
                        )
                )

                // Top status badge + quick gallery picker chip
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = periodIcon(uiState.targetGenerationPeriod),
                                contentDescription = null,
                                tint = SunGold,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (uiState.configuredPeriods.size == 1) {
                                    "1 базовая: Дневная"
                                } else {
                                    "Настроено: ${uiState.configuredPeriods.size} из 4"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                        }
                    }

                    Surface(
                        onClick = { onPickPhotoClick(uiState.targetGenerationPeriod) },
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(1.dp, SunGold.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("hero_pick_photo_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Выбрать своё фото",
                                tint = SunGold,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Своё фото",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Bottom clock mockup info
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = activeTimeText,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Light,
                        color = Color.White,
                        letterSpacing = (-1).sp,
                    )
                    Text(
                        text = if (uiState.targetGenerationPeriod in uiState.configuredPeriods) {
                            "Выбрано: «${uiState.targetGenerationPeriod.titleRu}» (готово). Нажмите для предпросмотра."
                        } else {
                            "Выбрано: «${uiState.targetGenerationPeriod.titleRu}» (пока без фото). Создайте с ИИ или выберите своё."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.90f),
                    )
                }
            }

            // 4-Slot Time-of-Day Timeline Selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Время суток",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TimePeriod.entries.forEach { period ->
                        val isConfigured = period in uiState.configuredPeriods
                        val isSelected = period == uiState.targetGenerationPeriod
                        val thumb = uiState.wallpapersByPeriod[period]

                        TimePeriodSlotCard(
                            period = period,
                            isConfigured = isConfigured,
                            isSelected = isSelected,
                            bitmap = thumb,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectPeriod(period) },
                        )
                    }
                }

                // Quick actions for the currently selected period (pick photo from gallery / reset)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { onPickPhotoClick(uiState.targetGenerationPeriod) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, uiState.targetGenerationPeriod.accent.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slot_pick_photo_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = uiState.targetGenerationPeriod.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Фото для «${uiState.targetGenerationPeriod.titleRu}»",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (uiState.targetGenerationPeriod in uiState.customPeriods) {
                        OutlinedButton(
                            onClick = { onResetPhotoClick(uiState.targetGenerationPeriod) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("slot_reset_photo_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Сбросить",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Сброс",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            // Style chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Стиль генерации",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WallpaperStyle.entries.forEach { style ->
                        val selected = style == uiState.selectedStyle
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectStyle(style) },
                            label = {
                                Text(
                                    text = style.labelRu,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = uiState.targetGenerationPeriod.accent.copy(alpha = 0.22f),
                                selectedLabelColor = uiState.targetGenerationPeriod.accent,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                selectedBorderColor = uiState.targetGenerationPeriod.accent,
                            ),
                            modifier = Modifier.testTag("style_chip_${style.name.lowercase()}"),
                        )
                    }
                }
            }

            // Optional custom wish input
            OutlinedTextField(
                value = uiState.customHint,
                onValueChange = onHintChanged,
                label = { Text("Детали (по желанию)") },
                placeholder = { Text("Например: мягкий туман или звёздное небо") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = uiState.targetGenerationPeriod.accent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_hint_input"),
            )

            // Primary CTA
            Button(
                onClick = onGenerateClick,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = uiState.targetGenerationPeriod.accent,
                    contentColor = Color(0xFF0A0F1D),
                ),
                contentPadding = PaddingValues(vertical = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_ai_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Подобрать варианты: ${uiState.targetGenerationPeriod.titleRu}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Secondary button to jump to preview & confirm
            OutlinedButton(
                onClick = onPreviewClick,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_preview_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Preview,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.lastAppliedTarget != null) {
                        "Предпросмотр и смена экрана (${uiState.lastAppliedTarget.titleRu})"
                    } else {
                        "Предпросмотр и установка"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AnimatedVisibility(visible = uiState.lastAppliedTarget != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Установлено на: ${uiState.lastAppliedTarget?.titleRu.orEmpty()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TimePeriodSlotCard(
    period: TimePeriod,
    isConfigured: Boolean,
    isSelected: Boolean,
    bitmap: android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val borderColor = when {
        isSelected -> period.accent
        isConfigured -> Color.White.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (isSelected) period.accent.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("period_slot_${period.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = period.titleRu,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = periodIcon(period),
                    contentDescription = period.titleRu,
                    tint = if (isSelected) period.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }

            if (isConfigured) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Готово",
                        tint = period.accent,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        Text(
            text = period.shortTitleRu,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) period.accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

fun periodIcon(period: TimePeriod): ImageVector {
    return when (period) {
        TimePeriod.MORNING -> Icons.Rounded.WbTwilight
        TimePeriod.DAY -> Icons.Rounded.WbSunny
        TimePeriod.EVENING -> Icons.Rounded.NightsStay
        TimePeriod.NIGHT -> Icons.Rounded.Bedtime
    }
}
