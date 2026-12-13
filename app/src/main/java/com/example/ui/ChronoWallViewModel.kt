package com.example.ui

import android.app.Application
import android.content.Intent
import android.content.ComponentName
import android.app.WallpaperManager
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SolarScheduleService
import com.example.data.WallpaperAiRepository
import com.example.data.WallpaperStorage
import com.example.model.AiWallpaperVariant
import com.example.model.AppScreen
import com.example.model.PeriodSchedule
import com.example.model.TimePeriod
import com.example.model.WallpaperStyle
import com.example.model.WallpaperTarget
import com.example.wallpaper.TimeOfDayWallpaperService
import com.example.wallpaper.WallpaperAlarmScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class ChronoWallUiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val currentSystemHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    val currentSystemMinute: Int = Calendar.getInstance().get(Calendar.MINUTE),
    val wallpapersByPeriod: Map<TimePeriod, Bitmap> = emptyMap(),
    val customPeriods: Set<TimePeriod> = emptySet(),
    val targetGenerationPeriod: TimePeriod = TimePeriod.NIGHT,
    val selectedStyle: WallpaperStyle = WallpaperStyle.REALISM,
    val customHint: String = "",
    val aiVariants: List<AiWallpaperVariant> = emptyList(),
    val selectedVariantId: String? = null,
    val previewHour: Float = Calendar.getInstance().get(Calendar.HOUR_OF_DAY).toFloat() +
        Calendar.getInstance().get(Calendar.MINUTE) / 60f,
    val previewIsLockScreen: Boolean = true,
    val showWhereToSetSheet: Boolean = false,
    val isApplyingWallpaper: Boolean = false,
    val lastAppliedTarget: WallpaperTarget? = null,
    val schedule: PeriodSchedule = PeriodSchedule(),
    val useGpsSolar: Boolean = false,
    val isFetchingSolar: Boolean = false,
    val solarSummary: String? = null,
    val solarError: String? = null,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
) {
    val configuredPeriods: Set<TimePeriod>
        get() = wallpapersByPeriod.keys

    val isGenerating: Boolean
        get() = aiVariants.any { it.isLoading }

    val selectedVariant: AiWallpaperVariant?
        get() = aiVariants.firstOrNull { it.id == selectedVariantId && it.bitmap != null }

    fun bitmapForHour(hourFloat: Float): Pair<TimePeriod, Bitmap?> {
        val totalMin = kotlin.math.round(hourFloat * 60f).toInt().coerceIn(0, 24 * 60 - 1)
        val hour = totalMin / 60
        val minute = totalMin % 60
        val period = schedule.periodAt(hour, minute)
        wallpapersByPeriod[period]?.let { return period to it }
        return period to wallpapersByPeriod[TimePeriod.DAY]
    }
}

class ChronoWallViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = WallpaperStorage(application.applicationContext)
    private val aiRepository = WallpaperAiRepository()
    private val solarService = SolarScheduleService(application.applicationContext)

    private val _uiState = MutableStateFlow(ChronoWallUiState())
    val uiState: StateFlow<ChronoWallUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    init {
        loadInitialState()
    }

    private fun loadInitialState() {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = storage.loadAllWallpapers()
            val customs = TimePeriod.entries.filter { storage.hasCustomWallpaper(it) }.toSet()
            val lastTarget = storage.getLastAppliedTarget()
            val savedSchedule = storage.loadSchedule()
            val savedUseGps = storage.isUseGpsSolar()
            val savedSummary = storage.getLastSolarSummary()
            val firstEmpty = listOf(TimePeriod.NIGHT, TimePeriod.EVENING, TimePeriod.MORNING, TimePeriod.DAY)
                .firstOrNull { it !in loaded.keys } ?: TimePeriod.NIGHT
            _uiState.update { state ->
                state.copy(
                    wallpapersByPeriod = loaded,
                    customPeriods = customs,
                    targetGenerationPeriod = firstEmpty,
                    lastAppliedTarget = lastTarget,
                    schedule = savedSchedule,
                    useGpsSolar = savedUseGps,
                    solarSummary = savedSummary,
                )
            }
        }
    }

    /**
     * Updates the start time for switching to [period] and disables auto GPS override.
     */
    fun updatePeriodStartTime(period: TimePeriod, hour: Int, minute: Int) {
        val updated = _uiState.value.schedule.withStartMinutes(period, hour * 60 + minute)
        storage.saveSchedule(updated)
        storage.setUseGpsSolar(false)
        WallpaperAlarmScheduler.scheduleNext(getApplication())
        _uiState.update {
            it.copy(
                schedule = updated,
                useGpsSolar = false,
                solarError = null,
                statusMessage = "Время «${period.titleRu}» изменено на ${PeriodSchedule.formatTime(hour * 60 + minute)}",
                isStatusError = false,
            )
        }
    }

    /**
     * Turns off GPS solar auto-schedule.
     */
    fun disableGpsSolar() {
        storage.setUseGpsSolar(false)
        _uiState.update {
            it.copy(
                useGpsSolar = false,
                isFetchingSolar = false,
                solarError = null,
            )
        }
    }

    /**
     * Enables GPS-only location lookup and fetches real sunrise/sunset times over the internet.
     * Caller must ensure `ACCESS_FINE_LOCATION` permission is granted first.
     */
    fun enableAndFetchSolarFromGps() {
        storage.setUseGpsSolar(true)
        _uiState.update {
            it.copy(
                useGpsSolar = true,
                isFetchingSolar = true,
                solarError = null,
            )
        }

        viewModelScope.launch {
            val location = solarService.getGpsLocationOnly()
            if (location == null) {
                _uiState.update {
                    it.copy(
                        isFetchingSolar = false,
                        solarError = "Не удалось получить GPS-координаты. Проверьте, что геолокация (GPS) включена, и выйдите ближе к окну.",
                    )
                }
                return@launch
            }

            val result = solarService.fetchSolarSchedule(location.latitude, location.longitude)
            result.fold(
                onSuccess = { solar ->
                    storage.saveSchedule(solar.schedule)
                    storage.setLastSolarSummary(solar.summaryRu)
                    WallpaperAlarmScheduler.scheduleNext(getApplication())
                    _uiState.update {
                        it.copy(
                            schedule = solar.schedule,
                            isFetchingSolar = false,
                            solarSummary = solar.summaryRu,
                            solarError = null,
                            statusMessage = "Расписание обновлено по GPS и восходу/закату",
                            isStatusError = false,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isFetchingSolar = false,
                            solarError = "Ошибка загрузки времени суток: ${err.localizedMessage ?: "нет соединения"}",
                        )
                    }
                },
            )
        }
    }

    fun reportLocationPermissionDenied() {
        storage.setUseGpsSolar(false)
        _uiState.update {
            it.copy(
                useGpsSolar = false,
                isFetchingSolar = false,
                solarError = "Нужно разрешение на геолокацию (GPS), чтобы автоматически рассчитывать день и ночь.",
            )
        }
    }

    /**
     * Imports a user-selected gallery photo via Android Photo Picker for [period].
     */
    fun importUserPhoto(uri: android.net.Uri, period: TimePeriod) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                storage.decodeUserPhoto(uri)
            }
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        statusMessage = "Не удалось открыть выбранное фото",
                        isStatusError = true,
                    )
                }
                return@launch
            }
            val saved = withContext(Dispatchers.IO) {
                storage.saveWallpaper(period, bitmap)
            }
            _uiState.update { state ->
                val updatedMap = state.wallpapersByPeriod.toMutableMap().apply { put(period, bitmap) }
                val updatedCustom = state.customPeriods + period
                state.copy(
                    wallpapersByPeriod = updatedMap,
                    customPeriods = updatedCustom,
                    targetGenerationPeriod = period,
                    previewHour = period.defaultHour + period.defaultMinute / 60f,
                    statusMessage = if (saved) {
                        "Ваше фото установлено для «${period.titleRu}»"
                    } else {
                        "Не удалось сохранить фото"
                    },
                    isStatusError = !saved,
                )
            }
        }
    }

    /**
     * Resets a period's custom wallpaper (DAY reverts to bundled alpine lake).
     */
    fun resetPeriodWallpaper(period: TimePeriod) {
        viewModelScope.launch {
            val replacement = withContext(Dispatchers.IO) {
                storage.clearWallpaper(period)
                if (period == TimePeriod.DAY) storage.loadBundledDayWallpaper() else null
            }
            _uiState.update { state ->
                val updatedMap = state.wallpapersByPeriod.toMutableMap().apply {
                    if (replacement != null) put(period, replacement) else remove(period)
                }
                state.copy(
                    wallpapersByPeriod = updatedMap,
                    customPeriods = state.customPeriods - period,
                    statusMessage = if (period == TimePeriod.DAY) {
                        "Возвращена стандартная дневная обоя"
                    } else {
                        "Обоя для «${period.titleRu}» сброшена"
                    },
                    isStatusError = false,
                )
            }
        }
    }

    fun refreshSystemTime() {
        val cal = Calendar.getInstance()
        _uiState.update {
            it.copy(
                currentSystemHour = cal.get(Calendar.HOUR_OF_DAY),
                currentSystemMinute = cal.get(Calendar.MINUTE),
            )
        }
    }

    fun selectGenerationPeriod(period: TimePeriod) {
        _uiState.update { it.copy(targetGenerationPeriod = period) }
    }

    fun selectStyle(style: WallpaperStyle) {
        _uiState.update { it.copy(selectedStyle = style) }
    }

    fun updateCustomHint(text: String) {
        _uiState.update { it.copy(customHint = text) }
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update { it.copy(currentScreen = screen) }
    }

    fun navigateBack(): Boolean {
        return when (_uiState.value.currentScreen) {
            AppScreen.HOME -> false
            AppScreen.AI_RESULTS -> {
                _uiState.update { it.copy(currentScreen = AppScreen.HOME) }
                true
            }
            AppScreen.PREVIEW_CONFIRM -> {
                _uiState.update {
                    it.copy(
                        currentScreen = if (it.aiVariants.any { v -> v.bitmap != null }) {
                            AppScreen.AI_RESULTS
                        } else {
                            AppScreen.HOME
                        },
                        showWhereToSetSheet = false,
                    )
                }
                true
            }
        }
    }

    private var lastRecipes: List<com.example.data.AtmosphereRecipe> = emptyList()

    /**
     * Generates 3 distinct wallpapers completely FREE:
     * 1) Asks free-tier `gemini-3.5-flash-lite` (no billing required) for tailored atmospheric recipes.
     * 2) Renders high-resolution 9:16 variants locally on top of the real daytime alpine lake photo.
     */
    fun generateAiVariants(period: TimePeriod = _uiState.value.targetGenerationPeriod) {
        generationJob?.cancel()
        val style = _uiState.value.selectedStyle
        val hint = _uiState.value.customHint

        val initialPlaceholders = listOf("Вариант 1", "Вариант 2", "Вариант 3").mapIndexed { idx, label ->
            AiWallpaperVariant(
                id = "${period.name.lowercase()}_loading_$idx",
                titleRu = label,
                period = period,
                isLoading = true,
            )
        }

        _uiState.update {
            it.copy(
                targetGenerationPeriod = period,
                currentScreen = AppScreen.AI_RESULTS,
                aiVariants = initialPlaceholders,
                selectedVariantId = null,
                statusMessage = null,
                isStatusError = false,
            )
        }

        generationJob = viewModelScope.launch {
            val baseDayBitmap = withContext(Dispatchers.IO) {
                storage.loadSavedWallpaper(TimePeriod.DAY) ?: storage.loadBundledDayWallpaper()
            }

            try {
                val (recipes, usedAi) = withContext(Dispatchers.IO) {
                    aiRepository.fetchFreeRecipes(
                        period = period,
                        style = style,
                        customHint = hint,
                    )
                }
                lastRecipes = recipes

                val renderedVariants = recipes.map { recipe ->
                    AiWallpaperVariant(
                        id = recipe.id,
                        titleRu = recipe.titleRu,
                        period = period,
                        isLoading = true,
                    )
                }
                _uiState.update { state ->
                    state.copy(
                        aiVariants = renderedVariants,
                        statusMessage = if (usedAi) {
                            "ИИ подобрал бесплатные световые пресеты для «${period.titleRu}»"
                        } else {
                            "Создано локально бесплатно (встроенные пресеты)"
                        },
                        isStatusError = false,
                    )
                }

                coroutineScope {
                    recipes.forEach { recipe ->
                        async(Dispatchers.Default) {
                            val bmp = aiRepository.renderVariantBitmap(
                                referenceDayBitmap = baseDayBitmap,
                                recipe = recipe,
                                period = period,
                                style = style,
                            )
                            _uiState.update { state ->
                                val updatedList = state.aiVariants.map { item ->
                                    if (item.id == recipe.id) {
                                        item.copy(bitmap = bmp, isLoading = false, errorMessage = null)
                                    } else item
                                }
                                val autoSelectId = state.selectedVariantId
                                    ?: updatedList.firstOrNull { it.bitmap != null }?.id
                                state.copy(
                                    aiVariants = updatedList,
                                    selectedVariantId = autoSelectId,
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        aiVariants = state.aiVariants.map {
                            it.copy(
                                isLoading = false,
                                errorMessage = e.localizedMessage ?: "Не удалось создать обои.",
                            )
                        }
                    )
                }
            }
        }
    }

    fun retrySingleVariant(variantId: String) {
        val stateSnapshot = _uiState.value
        val period = stateSnapshot.targetGenerationPeriod
        val recipe = lastRecipes.firstOrNull { it.id == variantId }
            ?: aiRepository.defaultRecipes(period).firstOrNull { it.id == variantId }
            ?: return
        val style = stateSnapshot.selectedStyle

        _uiState.update { state ->
            state.copy(
                aiVariants = state.aiVariants.map {
                    if (it.id == variantId) it.copy(isLoading = true, errorMessage = null) else it
                }
            )
        }

        viewModelScope.launch {
            val baseDayBitmap = withContext(Dispatchers.IO) {
                storage.loadSavedWallpaper(TimePeriod.DAY) ?: storage.loadBundledDayWallpaper()
            }
            val bmp = withContext(Dispatchers.Default) {
                aiRepository.renderVariantBitmap(
                    referenceDayBitmap = baseDayBitmap,
                    recipe = recipe.copy(seed = recipe.seed + 31),
                    period = period,
                    style = style,
                )
            }
            _uiState.update { state ->
                val updated = state.aiVariants.map { item ->
                    if (item.id == variantId) {
                        item.copy(bitmap = bmp, isLoading = false, errorMessage = null)
                    } else item
                }
                val autoSelect = state.selectedVariantId ?: updated.firstOrNull { it.bitmap != null }?.id
                state.copy(aiVariants = updated, selectedVariantId = autoSelect)
            }
        }
    }

    fun selectVariant(variantId: String) {
        val target = _uiState.value.aiVariants.firstOrNull { it.id == variantId && it.bitmap != null } ?: return
        _uiState.update { it.copy(selectedVariantId = target.id) }
    }

    fun confirmSelectedVariantAndPreview() {
        val chosen = _uiState.value.selectedVariant ?: return
        val bitmap = chosen.bitmap ?: return
        val period = chosen.period

        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                storage.saveWallpaper(period, bitmap)
            }
            _uiState.update { state ->
                val updatedMap = state.wallpapersByPeriod.toMutableMap().apply {
                    put(period, bitmap)
                }
                state.copy(
                    wallpapersByPeriod = updatedMap,
                    previewHour = period.defaultHour + period.defaultMinute / 60f,
                    currentScreen = AppScreen.PREVIEW_CONFIRM,
                    statusMessage = if (saved) {
                        "Вариант «${chosen.titleRu}» сохранён для времени «${period.titleRu}»"
                    } else {
                        "Не удалось сохранить файл на устройство"
                    },
                    isStatusError = !saved,
                )
            }
        }
    }

    fun updatePreviewHour(hourFloat: Float) {
        _uiState.update { it.copy(previewHour = hourFloat.coerceIn(0f, 23.98f)) }
    }

    fun togglePreviewMode(isLockScreen: Boolean) {
        _uiState.update { it.copy(previewIsLockScreen = isLockScreen) }
    }

    fun openWhereToSetSheet() {
        _uiState.update { it.copy(showWhereToSetSheet = true) }
    }

    fun dismissWhereToSetSheet() {
        _uiState.update { it.copy(showWhereToSetSheet = false) }
    }

    fun applyWallpaperToTarget(target: WallpaperTarget) {
        _uiState.update { it.copy(isApplyingWallpaper = true, statusMessage = null, isStatusError = false) }

        viewModelScope.launch {
            val cal = Calendar.getInstance()
            val currentHour = cal.get(Calendar.HOUR_OF_DAY)
            val currentMinute = cal.get(Calendar.MINUTE)
            val result = withContext(Dispatchers.IO) {
                val (_, bmp) = storage.resolveWallpaperForHour(currentHour, currentMinute)
                storage.applySystemWallpaper(bmp, target)
            }

            result.fold(
                onSuccess = {
                    WallpaperAlarmScheduler.scheduleNext(getApplication())
                    _uiState.update { state ->
                        state.copy(
                            isApplyingWallpaper = false,
                            showWhereToSetSheet = false,
                            lastAppliedTarget = target,
                            statusMessage = "Установлено с автосменой по расписанию: ${target.titleRu}",
                            isStatusError = false,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            isApplyingWallpaper = false,
                            showWhereToSetSheet = false,
                            statusMessage = "Ошибка установки: ${err.localizedMessage ?: "неизвестная ошибка"}",
                            isStatusError = true,
                        )
                    }
                },
            )
        }
    }

    fun buildLiveWallpaperChooserIntent(): Intent {
        return Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(getApplication<Application>(), TimeOfDayWallpaperService::class.java),
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, isStatusError = false) }
    }
}
