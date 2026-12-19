package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.hardware.input.InputManager
import android.provider.Settings
import android.view.InputDevice
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ConnectedInputSummary
import com.example.data.GameKeyProfile
import com.example.data.GameRepository
import com.example.data.InputSourceType
import com.example.data.InstalledAppInfo
import com.example.data.InstalledAppsScanner
import com.example.data.KeyBindingNode
import com.example.data.KeyCodeTranslator
import com.example.data.MappingType
import com.example.data.PresetLibrary
import com.example.data.PresetStyle
import com.example.service.KeyMapperAccessibilityService
import com.example.service.KeyMapperRuntimeBridge
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface AppScreen {
    data object Home : AppScreen
    data object AppPicker : AppScreen
    data class KeymapEditor(val packageName: String) : AppScreen
    data class PracticeArena(val packageName: String?) : AppScreen
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val scanner = InstalledAppsScanner(appContext)
    private val repository = GameRepository(
        dao = AppDatabase.getInstance(appContext).gameProfileDao(),
        scanner = scanner
    )

    val addedGames: StateFlow<List<GameKeyProfile>> = repository.addedGames
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isServiceConnected: StateFlow<Boolean> = KeyMapperRuntimeBridge.isServiceConnected
    val lastKeyDiagnostic: StateFlow<String> = KeyMapperRuntimeBridge.lastKeyDiagnostic
    val totalKeysMapped: StateFlow<Int> = KeyMapperRuntimeBridge.totalKeysMapped

    private val _isAccessibilityEnabledInSettings = MutableStateFlow(false)
    val isAccessibilityEnabledInSettings: StateFlow<Boolean> =
        _isAccessibilityEnabledInSettings.asStateFlow()

    private val _pendingLaunchProfile = MutableStateFlow<GameKeyProfile?>(null)
    val pendingLaunchProfile: StateFlow<GameKeyProfile?> = _pendingLaunchProfile.asStateFlow()

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _connectedInputs = MutableStateFlow(ConnectedInputSummary())
    val connectedInputs: StateFlow<ConnectedInputSummary> = _connectedInputs.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isScanningApps = MutableStateFlow(false)
    val isScanningApps: StateFlow<Boolean> = _isScanningApps.asStateFlow()

    private val _editingProfile = MutableStateFlow<GameKeyProfile?>(null)
    val editingProfile: StateFlow<GameKeyProfile?> = _editingProfile.asStateFlow()

    private val _editingBindings = MutableStateFlow<List<KeyBindingNode>>(emptyList())
    val editingBindings: StateFlow<List<KeyBindingNode>> = _editingBindings.asStateFlow()

    private val _selectedNodeId = MutableStateFlow<String?>(null)
    val selectedNodeId: StateFlow<String?> = _selectedNodeId.asStateFlow()

    private val _isCapturingKey = MutableStateFlow(false)
    val isCapturingKey: StateFlow<Boolean> = _isCapturingKey.asStateFlow()

    private val _uiMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessage = _uiMessage.asSharedFlow()

    private val iconCache = mutableMapOf<String, Drawable?>()

    private val inputManager = appContext.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshConnectedInputDevices()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshConnectedInputDevices()
        override fun onInputDeviceChanged(deviceId: Int) = refreshConnectedInputDevices()
    }

    init {
        inputManager.registerInputDeviceListener(inputDeviceListener, null)
        refreshConnectedInputDevices()
        refreshAccessibilityStatus()
    }

    override fun onCleared() {
        super.onCleared()
        inputManager.unregisterInputDeviceListener(inputDeviceListener)
    }

    fun refreshAccessibilityStatus() {
        val expectedComponent = ComponentName(appContext, KeyMapperAccessibilityService::class.java)
            .flattenToString()
        val enabledServices = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        _isAccessibilityEnabledInSettings.value = enabledServices
            .split(':')
            .any { it.equals(expectedComponent, ignoreCase = true) }
    }

    fun refreshConnectedInputDevices() {
        var hasKeyboard = false
        var hasMouse = false
        var hasGamepad = false
        val names = mutableListOf<String>()

        for (id in inputManager.inputDeviceIds) {
            val device = inputManager.getInputDevice(id) ?: continue
            if (device.isVirtual) continue
            val sources = device.sources
            if ((sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) {
                hasMouse = true
                names.add(device.name)
            }
            if ((sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            ) {
                hasGamepad = true
                names.add(device.name)
            }
            if (device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC) {
                hasKeyboard = true
                names.add(device.name)
            }
        }
        _connectedInputs.value = ConnectedInputSummary(
            hasKeyboard = hasKeyboard,
            hasMouse = hasMouse,
            hasGamepad = hasGamepad,
            hasTvRemote = true,
            deviceNames = names.distinct()
        )
    }

    fun getAppIcon(packageName: String): Drawable? {
        return iconCache.getOrPut(packageName) {
            scanner.loadAppIcon(packageName)
        }
    }

    fun navigateHome() {
        _isCapturingKey.value = false
        _currentScreen.value = AppScreen.Home
    }

    fun openAppPicker() {
        _currentScreen.value = AppScreen.AppPicker
        scanInstalledApps()
    }

    fun scanInstalledApps() {
        viewModelScope.launch {
            _isScanningApps.value = true
            val addedSet = addedGames.value.map { it.packageName }.toSet()
            _installedApps.value = scanner.scanLaunchableApps(addedSet)
            _isScanningApps.value = false
        }
    }

    fun addGameAndOpen(app: InstalledAppInfo, openEditorImmediately: Boolean = false) {
        viewModelScope.launch {
            val profile = repository.addGameWithAutoPreset(app)
            _uiMessage.tryEmit("${app.label} added with ${profile.presetStyle.displayName}")
            if (openEditorImmediately) {
                openKeymapEditor(profile.packageName)
            } else {
                navigateHome()
            }
        }
    }

    fun loadFreeFireDemoProfile() {
        viewModelScope.launch {
            val profile = repository.addFreeFireDemoProfile()
            _uiMessage.tryEmit("Free Fire PC Emulator profile added. Customize or test controls!")
            openKeymapEditor(profile.packageName)
        }
    }

    fun removeGame(packageName: String) {
        viewModelScope.launch {
            repository.removeGame(packageName)
            if (_editingProfile.value?.packageName == packageName) {
                _editingProfile.value = null
                navigateHome()
            }
            _uiMessage.tryEmit("Removed game from library")
        }
    }

    fun launchGameWithKeymap(context: Context, profile: GameKeyProfile, forceLaunch: Boolean = false) {
        refreshAccessibilityStatus()
        val serviceReady = isServiceConnected.value || isAccessibilityEnabledInSettings.value

        if (!serviceReady && !forceLaunch) {
            _pendingLaunchProfile.value = profile
            return
        }

        _pendingLaunchProfile.value = null
        viewModelScope.launch {
            KeyMapperRuntimeBridge.armGameForLaunch(profile)
            repository.markPlayed(profile.packageName)

            val intent = scanner.createLaunchIntent(profile.packageName)
            if (intent != null) {
                runCatching {
                    context.startActivity(intent)
                }.onFailure {
                    _uiMessage.tryEmit("Could not launch ${profile.gameName}. Check if it is installed.")
                }
            } else {
                _uiMessage.tryEmit(
                    "${profile.gameName} is not installed on this device. Install the APK on your TV or open Test Controls."
                )
            }
        }
    }

    fun dismissLaunchGuard() {
        _pendingLaunchProfile.value = null
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                _uiMessage.tryEmit("Open TV Settings > Accessibility > FireKey TV KeyMapper Engine")
            }
    }

    fun openAppInfoSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                _uiMessage.tryEmit("Open TV Settings > Apps > FireKey TV > Allow restricted settings")
            }
    }

    fun openKeymapEditor(packageName: String) {
        viewModelScope.launch {
            val profile = repository.getProfile(packageName) ?: return@launch
            val bindings = PresetLibrary.deserializeBindings(profile.bindingsJson)
            _editingProfile.value = profile
            _editingBindings.value = bindings
            _selectedNodeId.value = bindings.firstOrNull()?.id
            _isCapturingKey.value = false
            _currentScreen.value = AppScreen.KeymapEditor(packageName)
        }
    }

    fun openPracticeArena(packageName: String? = null) {
        viewModelScope.launch {
            val target = if (packageName != null) {
                repository.getProfile(packageName)
            } else {
                addedGames.value.firstOrNull()
            }
            if (target != null) {
                KeyMapperRuntimeBridge.setActiveProfile(target)
            }
            _currentScreen.value = AppScreen.PracticeArena(target?.packageName)
        }
    }

    fun selectNode(nodeId: String) {
        _selectedNodeId.value = nodeId
        _isCapturingKey.value = false
    }

    fun startKeyCapture() {
        if (_selectedNodeId.value != null) {
            _isCapturingKey.value = true
        }
    }

    fun cancelKeyCapture() {
        _isCapturingKey.value = false
    }

    fun assignCapturedKey(keyCode: Int, source: InputSourceType) {
        val selectedId = _selectedNodeId.value ?: return
        val formatted = KeyCodeTranslator.formatKeyCode(keyCode)
        val updated = _editingBindings.value.map { node ->
            if (node.id == selectedId) {
                node.copy(
                    keyCode = keyCode,
                    keyDisplay = formatted,
                    inputSource = source
                )
            } else {
                node
            }
        }
        _editingBindings.value = updated
        _isCapturingKey.value = false
        persistEditorChanges(markCustom = true)
    }

    fun applyPresetToEditingGame(preset: PresetStyle) {
        val current = _editingProfile.value ?: return
        val newBindings = PresetLibrary.createBindingsForPreset(preset)
        val updatedProfile = current.copy(
            presetStyle = preset,
            bindingsJson = PresetLibrary.serializeBindings(newBindings)
        )
        _editingProfile.value = updatedProfile
        _editingBindings.value = newBindings
        _selectedNodeId.value = newBindings.firstOrNull()?.id
        _isCapturingKey.value = false
        viewModelScope.launch {
            repository.saveProfile(updatedProfile)
            KeyMapperRuntimeBridge.setActiveProfile(updatedProfile)
            _uiMessage.tryEmit("Applied ${preset.displayName}")
        }
    }

    fun moveSelectedNode(dx: Float, dy: Float) {
        val selectedId = _selectedNodeId.value ?: return
        val updated = _editingBindings.value.map { node ->
            if (node.id == selectedId) {
                node.copy(
                    xPercent = (node.xPercent + dx).coerceIn(0.04f, 0.96f),
                    yPercent = (node.yPercent + dy).coerceIn(0.06f, 0.94f)
                )
            } else {
                node
            }
        }
        _editingBindings.value = updated
        persistEditorChanges(markCustom = true)
    }

    fun setNodePosition(nodeId: String, xPercent: Float, yPercent: Float) {
        val updated = _editingBindings.value.map { node ->
            if (node.id == nodeId) {
                node.copy(
                    xPercent = xPercent.coerceIn(0.04f, 0.96f),
                    yPercent = yPercent.coerceIn(0.06f, 0.94f)
                )
            } else {
                node
            }
        }
        _editingBindings.value = updated
        persistEditorChanges(markCustom = true)
    }

    fun toggleSelectedHoldMode() {
        val selectedId = _selectedNodeId.value ?: return
        val updated = _editingBindings.value.map { node ->
            if (node.id == selectedId) node.copy(holdMode = !node.holdMode) else node
        }
        _editingBindings.value = updated
        persistEditorChanges(markCustom = true)
    }

    fun toggleSelectedEnabled() {
        val selectedId = _selectedNodeId.value ?: return
        val updated = _editingBindings.value.map { node ->
            if (node.id == selectedId) node.copy(enabled = !node.enabled) else node
        }
        _editingBindings.value = updated
        persistEditorChanges(markCustom = true)
    }

    fun addCustomBindingNode(label: String, type: MappingType, keyCode: Int) {
        val node = KeyBindingNode(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            actionLabel = label.ifBlank { "Custom Action" },
            keyCode = keyCode,
            keyDisplay = KeyCodeTranslator.formatKeyCode(keyCode),
            inputSource = InputSourceType.ANY,
            type = type,
            xPercent = 0.50f,
            yPercent = 0.50f,
            radiusPercent = if (type == MappingType.JOYSTICK_4WAY) 0.095f else 0.055f,
            swipeEndXPercent = if (type == MappingType.SWIPE_MACRO) 0.65f else null,
            swipeEndYPercent = if (type == MappingType.SWIPE_MACRO) 0.38f else null
        )
        _editingBindings.value = _editingBindings.value + node
        _selectedNodeId.value = node.id
        persistEditorChanges(markCustom = true)
    }

    fun deleteSelectedNode() {
        val selectedId = _selectedNodeId.value ?: return
        val remaining = _editingBindings.value.filterNot { it.id == selectedId }
        _editingBindings.value = remaining
        _selectedNodeId.value = remaining.firstOrNull()?.id
        persistEditorChanges(markCustom = true)
    }

    fun updateProfileSettings(
        autoActivate: Boolean? = null,
        showHud: Boolean? = null,
        hudOpacity: Float? = null,
        aimSensitivity: Float? = null
    ) {
        val current = _editingProfile.value ?: return
        val updated = current.copy(
            autoActivateOnLaunch = autoActivate ?: current.autoActivateOnLaunch,
            showHudOverlay = showHud ?: current.showHudOverlay,
            hudOpacity = hudOpacity ?: current.hudOpacity,
            aimSensitivity = aimSensitivity ?: current.aimSensitivity
        )
        _editingProfile.value = updated
        viewModelScope.launch {
            repository.saveProfile(updated)
            if (KeyMapperRuntimeBridge.activeProfile.value?.packageName == updated.packageName) {
                KeyMapperRuntimeBridge.setActiveProfile(updated)
            }
        }
    }

    private fun persistEditorChanges(markCustom: Boolean) {
        val current = _editingProfile.value ?: return
        val updated = current.copy(
            presetStyle = if (markCustom) PresetStyle.CUSTOM else current.presetStyle,
            bindingsJson = PresetLibrary.serializeBindings(_editingBindings.value)
        )
        _editingProfile.value = updated
        viewModelScope.launch {
            repository.saveProfile(updated)
            if (KeyMapperRuntimeBridge.activeProfile.value?.packageName == updated.packageName) {
                KeyMapperRuntimeBridge.setActiveProfile(updated)
            }
        }
    }
}
