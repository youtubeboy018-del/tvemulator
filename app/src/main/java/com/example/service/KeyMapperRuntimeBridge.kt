package com.example.service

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

    private val _foregroundPackage = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = _foregroundPackage.asStateFlow()

    private val _isAimModeActive = MutableStateFlow(false)
    val isAimModeActive: StateFlow<Boolean> = _isAimModeActive.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _pressedKeyCodes = MutableStateFlow<Set<Int>>(emptySet())
    val pressedKeyCodes: StateFlow<Set<Int>> = _pressedKeyCodes.asStateFlow()

    private val _triggeredActions = MutableSharedFlow<TriggeredActionEvent>(extraBufferCapacity = 32)
    val triggeredActions: SharedFlow<TriggeredActionEvent> = _triggeredActions.asSharedFlow()

    fun setServiceConnected(connected: Boolean) {
        _isServiceConnected.value = connected
    }

    fun setActiveProfile(profile: GameKeyProfile?) {
        _activeProfile.value = profile
        _activeBindings.value = if (profile != null) {
            PresetLibrary.deserializeBindings(profile.bindingsJson).filter { it.enabled }
        } else {
            emptyList()
        }
        _isPaused.value = false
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

    fun updatePressedKeys(keys: Set<Int>) {
        _pressedKeyCodes.value = keys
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
