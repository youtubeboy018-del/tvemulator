package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.AppScreen
import com.example.ui.MainViewModel
import com.example.ui.components.TvActionButton
import com.example.ui.screens.AppPickerScreen
import com.example.ui.screens.KeymapEditorScreen
import com.example.ui.screens.PracticeArenaScreen
import com.example.ui.screens.TvDashboardScreen
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.FireKeyTheme
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent BEFORE Compose UI / ViewModels.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            FireKeyTheme {
                FireKeyTvApp()
            }
        }
    }
}

@Composable
fun FireKeyTvApp(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val games by viewModel.addedGames.collectAsStateWithLifecycle()
    val connectedInputs by viewModel.connectedInputs.collectAsStateWithLifecycle()
    val isServiceConnected by viewModel.isServiceConnected.collectAsStateWithLifecycle()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabledInSettings.collectAsStateWithLifecycle()
    val lastKeyDiagnostic by viewModel.lastKeyDiagnostic.collectAsStateWithLifecycle()
    val totalKeysMapped by viewModel.totalKeysMapped.collectAsStateWithLifecycle()
    val pendingLaunchProfile by viewModel.pendingLaunchProfile.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isScanningApps by viewModel.isScanningApps.collectAsStateWithLifecycle()

    val editingProfile by viewModel.editingProfile.collectAsStateWithLifecycle()
    val editingBindings by viewModel.editingBindings.collectAsStateWithLifecycle()
    val selectedNodeId by viewModel.selectedNodeId.collectAsStateWithLifecycle()
    val isCapturingKey by viewModel.isCapturingKey.collectAsStateWithLifecycle()
    val aiAutoMapState by viewModel.aiAutoMapState.collectAsStateWithLifecycle()
    val editorScreenshotBitmap by viewModel.editorScreenshotBitmap.collectAsStateWithLifecycle()

    val engineActive = isServiceConnected || isAccessibilityEnabled

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshAccessibilityStatus()
        viewModel.refreshConnectedInputDevices()
    }

    LaunchedEffect(Unit) {
        viewModel.uiMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val screen = currentScreen) {
                AppScreen.Home -> {
                    TvDashboardScreen(
                        games = games,
                        connectedInputs = connectedInputs,
                        isServiceActive = engineActive,
                        lastKeyDiagnostic = lastKeyDiagnostic,
                        totalKeysMapped = totalKeysMapped,
                        getAppIcon = viewModel::getAppIcon,
                        onAddGameClick = viewModel::openAppPicker,
                        onLoadFreeFireDemo = viewModel::loadFreeFireDemoProfile,
                        onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings(context) },
                        onOpenAppInfoSettings = { viewModel.openAppInfoSettings(context) },
                        onOpenPracticeArena = { viewModel.openPracticeArena() },
                        onLaunchGame = { profile -> viewModel.launchGameWithKeymap(context, profile) },
                        onCustomizeGame = { profile -> viewModel.openKeymapEditor(profile.packageName) },
                        onRemoveGame = { profile -> viewModel.removeGame(profile.packageName) }
                    )
                }

                AppScreen.AppPicker -> {
                    AppPickerScreen(
                        apps = installedApps,
                        isScanning = isScanningApps,
                        getAppIcon = viewModel::getAppIcon,
                        onRefresh = viewModel::scanInstalledApps,
                        onSelectApp = { app -> viewModel.addGameAndOpen(app, openEditorImmediately = false) },
                        onBack = viewModel::navigateHome
                    )
                }

                is AppScreen.KeymapEditor -> {
                    val profile = editingProfile
                    if (profile != null) {
                        KeymapEditorScreen(
                            profile = profile,
                            bindings = editingBindings,
                            selectedNodeId = selectedNodeId,
                            isCapturingKey = isCapturingKey,
                            aiAutoMapState = aiAutoMapState,
                            backgroundScreenshot = editorScreenshotBitmap,
                            onAutoMapScreenshotUri = { uri -> viewModel.autoMapFromScreenshotUri(uri) },
                            onDismissAiState = viewModel::clearAiAutoMapState,
                            onSelectNode = viewModel::selectNode,
                            onMoveNodeDelta = viewModel::moveSelectedNode,
                            onDragNodePosition = viewModel::setNodePosition,
                            onStartKeyCapture = viewModel::startKeyCapture,
                            onCancelKeyCapture = viewModel::cancelKeyCapture,
                            onCapturedKey = viewModel::assignCapturedKey,
                            onApplyPreset = viewModel::applyPresetToEditingGame,
                            onToggleHoldMode = viewModel::toggleSelectedHoldMode,
                            onToggleEnabled = viewModel::toggleSelectedEnabled,
                            onAddCustomNode = viewModel::addCustomBindingNode,
                            onDeleteSelectedNode = viewModel::deleteSelectedNode,
                            onUpdateSettings = { auto, hud, opacity ->
                                viewModel.updateProfileSettings(
                                    autoActivate = auto,
                                    showHud = hud,
                                    hudOpacity = opacity
                                )
                            },
                            onLaunchGame = { viewModel.launchGameWithKeymap(context, profile) },
                            onOpenPractice = { viewModel.openPracticeArena(profile.packageName) },
                            onBack = viewModel::navigateHome
                        )
                    }
                }

                is AppScreen.PracticeArena -> {
                    val targetProfile = games.firstOrNull { it.packageName == screen.packageName }
                        ?: games.firstOrNull()
                    PracticeArenaScreen(
                        activeProfile = targetProfile,
                        onBack = viewModel::navigateHome
                    )
                }
            }

            pendingLaunchProfile?.let { profile ->
                AlertDialog(
                    onDismissRequest = viewModel::dismissLaunchGuard,
                    containerColor = GunmetalCard,
                    title = {
                        Text(
                            text = "Enable KeyMap Service First",
                            color = Color.White
                        )
                    },
                    text = {
                        Text(
                            text = "Without the 'FireKey TV KeyMapper Engine' turned ON in Android TV Accessibility Settings, WASD and other keys cannot control ${profile.gameName}.\n\nIf Android 13+ blocks the switch, tap 'App Info' → Allow Restricted Settings first.",
                            color = TextSecondary
                        )
                    },
                    confirmButton = {
                        TvActionButton(
                            label = "Open Accessibility",
                            icon = null,
                            isPrimary = true,
                            accentColor = AmberWarning,
                            onClick = {
                                viewModel.dismissLaunchGuard()
                                viewModel.openAccessibilitySettings(context)
                            }
                        )
                    },
                    dismissButton = {
                        androidx.compose.foundation.layout.Row {
                            TextButton(
                                onClick = {
                                    viewModel.dismissLaunchGuard()
                                    viewModel.openAppInfoSettings(context)
                                }
                            ) {
                                Text("App Info (13+)", color = Color.White)
                            }
                            TextButton(
                                onClick = {
                                    viewModel.launchGameWithKeymap(context, profile, forceLaunch = true)
                                }
                            ) {
                                Text("Launch Anyway", color = TextSecondary)
                            }
                        }
                    }
                )
            }
        }
    }
}
