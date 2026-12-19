package com.example.service

import com.example.data.ActiveInputMode
import com.example.data.GameKeyProfile
import com.example.data.KeyBindingNode
import com.example.data.PresetLibrary
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class TriggeredActionEvent(
    val nodeId: String,
    val actionLabel: String,
    val keyDisplay: String,
    val timestamp: Long = System.currentTimeMillis()
)

object KeyMapperRuntimeBridge {

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _activeProfile = MutableStateFlow<GameKeyProfile?>(null)
    val activeProfile: StateFlow<GameKeyProfile?> = _activeProfile.asStateFlow()

    private val _activeBindings = MutableStateFlow<List<KeyBindingNode>>(emptyList())
    val activeBindings: StateFlow<List<KeyBindingNode>> = _activeBindings.asStateFlow()

    private val _armedPackageName = MutableStateFlow<String?>(null)
    val armedPackageName: StateFlow<String?> = _armedPackageName.asStateFlow()

    private val _armedTimestamp = MutableStateFlow(0L)
    val armedTimestamp: StateFlow<Long> = _armedTimestamp.asStateFlow()

    private val _foregroundPackage = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = _foregroundPackage.asStateFlow()

    private val _activeInputMode = MutableStateFlow(ActiveInputMode.TV_REMOTE)
    val activeInputMode: StateFlow<ActiveInputMode> = _activeInputMode.asStateFlow()

    private val _externalKeyboardDetectedByEvent = MutableStateFlow(false)
    val externalKeyboardDetectedByEvent: StateFlow<Boolean> = _externalKeyboardDetectedByEvent.asStateFlow()

    private val _isAimModeActive = MutableStateFlow(false)
    val isAimModeActive: StateFlow<Boolean> = _isAimModeActive.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _isEditOverlayMode = MutableStateFlow(false)
    val isEditOverlayMode: StateFlow<Boolean> = _isEditOverlayMode.asStateFlow()

    private val _showHudBadges = MutableStateFlow(true)
    val showHudBadges: StateFlow<Boolean> = _showHudBadges.asStateFlow()

    private val _arrowsActAsWasd = MutableStateFlow(true)
    val arrowsActAsWasd: StateFlow<Boolean> = _arrowsActAsWasd.asStateFlow()

    private val _pressedKeyCodes = MutableStateFlow<Set<Int>>(emptySet())
    val pressedKeyCodes: StateFlow<Set<Int>> = _pressedKeyCodes.asStateFlow()

    private val _lastKeyDiagnostic = MutableStateFlow("Ready")
    val lastKeyDiagnostic: StateFlow<String> = _lastKeyDiagnostic.asStateFlow()

    private val _totalKeysMapped = MutableStateFlow(0)
    val totalKeysMapped: StateFlow<Int> = _totalKeysMapped.asStateFlow()

    private val _triggeredActions = MutableSharedFlow<TriggeredActionEvent>(extraBufferCapacity = 32)
    val triggeredActions: SharedFlow<TriggeredActionEvent> = _triggeredActions.asSharedFlow()

    fun setServiceConnected(connected: Boolean) {
        _isServiceConnected.value = connected
    }

    fun setActiveInputMode(mode: ActiveInputMode) {
        _activeInputMode.value = mode
    }

    fun markExternalKeyboardDetected() {
        _externalKeyboardDetectedByEvent.value = true
        if (_activeInputMode.value == ActiveInputMode.TV_REMOTE) {
            _activeInputMode.value = ActiveInputMode.KEYBOARD_MOUSE
        }
    }

    fun armGameForLaunch(profile: GameKeyProfile) {
        _armedPackageName.value = profile.packageName
        _armedTimestamp.value = System.currentTimeMillis()
        _showHudBadges.value = profile.showHudOverlay
        _isEditOverlayMode.value = false
        setActiveProfile(profile)
        _lastKeyDiagnostic.value = "Armed: ${profile.gameName}"
    }

    fun clearArmedGame() {
        _armedPackageName.value = null
        _armedTimestamp.value = 0L
        _isEditOverlayMode.value = false
    }

    fun setActiveProfile(profile: GameKeyProfile?) {
        _activeProfile.value = profile
        _activeBindings.value = if (profile != null) {
            PresetLibrary.deserializeBindings(profile.bindingsJson).filter { it.enabled }
        } else {
            emptyList()
        }
        if (profile != null) {
            _showHudBadges.value = profile.showHudOverlay
        }
        _isPaused.value = false
    }

    fun updateActiveBindingsInMemory(bindings: List<KeyBindingNode>) {
        _activeBindings.value = bindings.filter { it.enabled }
        val current = _activeProfile.value ?: return
        _activeProfile.value = current.copy(
            bindingsJson = PresetLibrary.serializeBindings(bindings)
        )
    }

    fun setForegroundPackage(pkg: String?) {
        _foregroundPackage.value = pkg
    }

    fun toggleAimMode() {
        _isAimModeActive.value = !_isAimModeActive.value
    }

    fun togglePaused() {
        _isPaused.value = !_isPaused.value
    }

    fun setPaused(paused: Boolean) {
        _isPaused.value = paused
    }

    fun setEditOverlayMode(enabled: Boolean) {
        _isEditOverlayMode.value = enabled
        if (enabled) {
            _showHudBadges.value = true
        }
    }

    fun toggleShowHudBadges() {
        _showHudBadges.value = !_showHudBadges.value
    }

    fun toggleArrowsActAsWasd() {
        _arrowsActAsWasd.value = !_arrowsActAsWasd.value
    }

    fun updatePressedKeys(keys: Set<Int>) {
        _pressedKeyCodes.value = keys
    }

    fun updateDiagnostic(message: String, incrementMapped: Boolean = false) {
        _lastKeyDiagnostic.value = message
        if (incrementMapped) {
            _totalKeysMapped.value = _totalKeysMapped.value + 1
        }
    }

    fun emitTriggeredAction(node: KeyBindingNode) {
        _triggeredActions.tryEmit(
            TriggeredActionEvent(
                nodeId = node.id,
                actionLabel = node.actionLabel,
                keyDisplay = node.keyDisplay
            )
        )
    }
}
