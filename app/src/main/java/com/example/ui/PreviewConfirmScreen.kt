package com.example.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TimePeriod
import com.example.ui.theme.NightVoid
import java.util.Locale

@Composable
fun PreviewConfirmScreen(
    uiState: ChronoWallUiState,
    onBack: () -> Unit,
    onHourChanged: (Float) -> Unit,
    onToggleLockScreen: (Boolean) -> Unit,
    onPickPhotoForPeriod: (TimePeriod) -> Unit,
    onToggleGpsSolar: (Boolean) -> Unit,
    onRefreshSolar: () -> Unit,
    onUpdatePeriodTime: (TimePeriod, Int, Int) -> Unit,
    onConfirmInstallClick: () -> Unit,
) {
    val (activePeriod, activeBitmap) = uiState.bitmapForHour(uiState.previewHour)
    val totalMin = kotlin.math.round(uiState.previewHour * 60f).toInt().coerceIn(0, 24 * 60 - 1)
    val hourInt = totalMin / 60
    val minuteInt = totalMin % 60
    val formattedTime = String.format(Locale.getDefault(), "%02d:%02d", hourInt, minuteInt)
    val isUsingFallbackDay = activePeriod !in uiState.configuredPeriods
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0E172A), NightVoid)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("preview_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Как это будет выглядеть",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Подвигайте ползунок времени, чтобы проверить переход",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Lock Screen / Home Screen toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = uiState.previewIsLockScreen,
                    onClick = { onToggleLockScreen(true) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Блокировка") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = activePeriod.accent.copy(alpha = 0.22f),
                        selectedLabelColor = activePeriod.accent,
                        selectedLeadingIconColor = activePeriod.accent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_mode_lock"),
                )
                FilterChip(
                    selected = !uiState.previewIsLockScreen,
                    onClick = { onToggleLockScreen(false) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Рабочий стол") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = activePeriod.accent.copy(alpha = 0.22f),
                        selectedLabelColor = activePeriod.accent,
                        selectedLeadingIconColor = activePeriod.accent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_mode_home"),
                )
            }

            // Realistic simulated smartphone frame
            Box(
                modifier = Modifier
                    .width(236.dp)
                    .aspectRatio(9f / 17.2f)
                    .clip(RoundedCornerShape(34.dp))
                    .border(
                        width = 4.dp,
                        color = Color(0xFF28344E),
                        shape = RoundedCornerShape(34.dp),
                    )
                    .background(Color.Black)
                    .testTag("phone_preview_mockup"),
            ) {
                Crossfade(
                    targetState = activeBitmap,
                    animationSpec = tween(420),
                    label = "wallpaperPreviewCrossfade",
                ) { bmp ->
                    if (bmp != null) {
                        val imageBmp = androidx.compose.runtime.remember(bmp) {
                            bmp.asImageBitmap()
                        }
                        Image(
                            bitmap = imageBmp,
                            contentDescription = "Предпросмотр обоев",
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
                }

                // Scrim for legibility
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.45f),
                                )
                            )
                        )
                )

                // Status bar notch indicator
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .width(64.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.72f))
                )

                if (uiState.previewIsLockScreen) {
                    // Simulated Lock Screen Overlay
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (isUsingFallbackDay) {
                                "${activePeriod.titleRu} • базовая дневная"
                            } else {
                                activePeriod.titleRu
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isUsingFallbackDay) activePeriod.accent else Color.White.copy(alpha = 0.9f),
                        )
                        Text(
                            text = formattedTime,
                            fontSize = 46.sp,
                            fontWeight = FontWeight.Light,
                            color = Color.White,
                            letterSpacing = (-1.5).sp,
                        )
                        Text(
                            text = "Сб, 12 дек",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }

                    // Bottom lockscreen quick icons
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.48f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FlashlightOn,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.48f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    // Simulated Home Screen App Grid + Dock
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            repeat(4) { idx ->
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(
                                            when (idx) {
                                                0 -> Color(0xFF3A86FF).copy(alpha = 0.85f)
                                                1 -> Color(0xFF06D6A0).copy(alpha = 0.85f)
                                                2 -> Color(0xFFFFB703).copy(alpha = 0.85f)
                                                else -> Color(0xFF8338EC).copy(alpha = 0.85f)
                                            }
                                        ),
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                listOf(
                                    Icons.Rounded.Phone,
                                    Icons.Rounded.Message,
                                    Icons.Rounded.PhotoCamera,
                                    Icons.Rounded.Wallpaper,
                                ).forEach { icon ->
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Interactive 24-hour time slider
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Симуляция времени суток",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$formattedTime • ${activePeriod.titleRu}",
                            style = MaterialTheme.typography.labelLarge,
                            color = activePeriod.accent,
                        )
                    }

                    Slider(
                        value = uiState.previewHour,
                        onValueChange = onHourChanged,
                        valueRange = 0f..23.98f,
                        colors = SliderDefaults.colors(
                            thumbColor = activePeriod.accent,
                            activeTrackColor = activePeriod.accent,
                        ),
                        modifier = Modifier.testTag("time_preview_slider"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TimePeriod.entries.forEach { period ->
                            val hasCustom = period in uiState.configuredPeriods
                            val startMin = uiState.schedule.startMinutesFor(period)
                            Surface(
                                onClick = { onHourChanged(startMin / 60f) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (period == activePeriod) {
                                    period.accent.copy(alpha = 0.22f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier.testTag("quick_time_${period.name.lowercase()}"),
                            ) {
                                Text(
                                    text = if (hasCustom) "${period.shortTitleRu} •" else period.shortTitleRu,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (period == activePeriod) {
                                        period.accent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Custom switch times & GPS-only solar schedule toggle
            ScheduleSection(
                schedule = uiState.schedule,
                useGpsSolar = uiState.useGpsSolar,
                isFetchingSolar = uiState.isFetchingSolar,
                solarSummary = uiState.solarSummary,
                solarError = uiState.solarError,
                onToggleGpsSolar = onToggleGpsSolar,
                onRefreshSolar = onRefreshSolar,
                onUpdatePeriodTime = onUpdatePeriodTime,
            )

            // Quick gallery photo override for the active preview period
            OutlinedButton(
                onClick = { onPickPhotoForPeriod(activePeriod) },
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, activePeriod.accent.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preview_pick_photo_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    tint = activePeriod.accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Выбрать своё фото для «${activePeriod.titleRu}»",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            // Final confirmation button -> asks Where to Install!
            Button(
                onClick = onConfirmInstallClick,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = activePeriod.accent,
                    contentColor = Color(0xFF0A0F1D),
                ),
                contentPadding = PaddingValues(vertical = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confirm_and_install_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Подтвердить и установить",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
