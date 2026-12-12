package com.example

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.configureAppCheck
import com.example.model.AppScreen
import com.example.model.TimePeriod
import com.example.model.WallpaperTarget
import com.example.ui.AiResultsScreen
import com.example.ui.ChronoWallViewModel
import com.example.ui.HomeScreen
import com.example.ui.PreviewConfirmScreen
import com.example.ui.WhereToSetSheet
import com.example.ui.theme.ChronoWallTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ChronoWallTheme {
                val vm: ChronoWallViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val snackbarHostState = remember { SnackbarHostState() }

                // Zero-permission Android Photo Picker
                var pendingPickPeriod by remember { mutableStateOf(TimePeriod.DAY) }
                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        vm.importUserPhoto(uri, pendingPickPeriod)
                    }
                }

                // Runtime GPS location permission launcher (for GPS-only sunrise/sunset lookup)
                val locationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { grants ->
                    val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
                    if (fineGranted) {
                        vm.enableAndFetchSolarFromGps()
                    } else {
                        vm.reportLocationPermissionDenied()
                    }
                }

                fun requestGpsSolar() {
                    val hasFine = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine) {
                        vm.enableAndFetchSolarFromGps()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    }
                }

                fun onToggleGpsSolar(enabled: Boolean) {
                    if (enabled) requestGpsSolar() else vm.disableGpsSolar()
                }

                fun launchPhotoPicker(period: TimePeriod) {
                    pendingPickPeriod = period
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }

                // Refresh live system clock every 15 seconds
                LaunchedEffect(Unit) {
                    while (true) {
                        vm.refreshSystemTime()
                        delay(15_000L)
                    }
                }

                // Surface status notifications
                LaunchedEffect(uiState.statusMessage) {
                    val msg = uiState.statusMessage
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(
                            message = msg,
                            duration = SnackbarDuration.Short,
                        )
                        vm.clearStatusMessage()
                    }
                }

                BackHandler(enabled = uiState.currentScreen != AppScreen.HOME) {
                    vm.navigateBack()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Crossfade(
                        targetState = uiState.currentScreen,
                        animationSpec = tween(260),
                        label = "screenTransition",
                    ) { screen ->
                        when (screen) {
                            AppScreen.HOME -> {
                                HomeScreen(
                                    uiState = uiState,
                                    onSelectPeriod = vm::selectGenerationPeriod,
                                    onSelectStyle = vm::selectStyle,
                                    onHintChanged = vm::updateCustomHint,
                                    onPickPhotoClick = ::launchPhotoPicker,
                                    onResetPhotoClick = vm::resetPeriodWallpaper,
                                    onGenerateClick = { vm.generateAiVariants() },
                                    onPreviewClick = { vm.navigateTo(AppScreen.PREVIEW_CONFIRM) },
                                )
                            }

                            AppScreen.AI_RESULTS -> {
                                AiResultsScreen(
                                    uiState = uiState,
                                    onBack = { vm.navigateBack() },
                                    onSelectVariant = vm::selectVariant,
                                    onRetryVariant = vm::retrySingleVariant,
                                    onRegenerateAll = { vm.generateAiVariants() },
                                    onConfirmSelection = vm::confirmSelectedVariantAndPreview,
                                )
                            }

                            AppScreen.PREVIEW_CONFIRM -> {
                                PreviewConfirmScreen(
                                    uiState = uiState,
                                    onBack = { vm.navigateBack() },
                                    onHourChanged = vm::updatePreviewHour,
                                    onToggleLockScreen = vm::togglePreviewMode,
                                    onPickPhotoForPeriod = ::launchPhotoPicker,
                                    onToggleGpsSolar = ::onToggleGpsSolar,
                                    onRefreshSolar = ::requestGpsSolar,
                                    onUpdatePeriodTime = vm::updatePeriodStartTime,
                                    onConfirmInstallClick = vm::openWhereToSetSheet,
                                )
                            }
                        }
                    }

                    if (uiState.showWhereToSetSheet) {
                        WhereToSetSheet(
                            isApplying = uiState.isApplyingWallpaper,
                            onDismiss = vm::dismissWhereToSetSheet,
                            onSelectTarget = vm::applyWallpaperToTarget,
                            onLaunchLiveWallpaperPicker = {
                                vm.dismissWhereToSetSheet()
                                try {
                                    context.startActivity(vm.buildLiveWallpaperChooserIntent())
                                } catch (_: ActivityNotFoundException) {
                                    vm.applyWallpaperToTarget(WallpaperTarget.BOTH)
                                }
                            },
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = if (uiState.isStatusError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (uiState.isStatusError) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}
