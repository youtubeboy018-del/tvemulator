package com.example.data

import android.view.InputDevice
import android.view.KeyEvent
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

enum class MappingType {
    TAP,
    JOYSTICK_4WAY,
    AIM_CROSSHAIR,
    SWIPE_MACRO,
    DOUBLE_TAP
}

enum class InputSourceType {
    KEYBOARD,
    MOUSE,
    TV_REMOTE,
    GAMEPAD,
    ANY
}

enum class PresetStyle(val displayName: String, val subtitle: String) {
    FREE_FIRE_PC_EMULATOR(
        "PC Emulator (WASD + Mouse)",
        "BlueStacks / LDPlayer style controls for Free Fire"
    ),
    FREE_FIRE_PRO_RUSH(
        "Free Fire Pro Rush",
        "Fast Gloo Wall, Active Skill (E) & Quick Switch"
    ),
    FREE_FIRE_TV_REMOTE(
        "TV Remote Mode",
        "Play using Android TV D-Pad, OK & Channel keys"
    ),
    UNIVERSAL_SHOOTER(
        "Gamepad Pro Shooter",
        "Bluetooth / USB controller sticks & triggers"
    ),
    CUSTOM(
        "Custom Profile",
        "User-customized key layout"
    )
}

object VirtualMouseCodes {
    const val MOUSE_LEFT = -101
    const val MOUSE_RIGHT = -102
    const val MOUSE_MIDDLE = -103
    const val MOUSE_AIM_LOOK = -104
}

@JsonClass(generateAdapter = true)
data class KeyBindingNode(
    val id: String,
    val actionLabel: String,
    val keyCode: Int,
    val keyDisplay: String,
    val secondaryKeyCodes: List<Int> = emptyList(),
    val inputSource: InputSourceType = InputSourceType.ANY,
    val type: MappingType = MappingType.TAP,
    val xPercent: Float,
    val yPercent: Float,
    val radiusPercent: Float = 0.055f,
    val swipeEndXPercent: Float? = null,
    val swipeEndYPercent: Float? = null,
    val holdMode: Boolean = false,
    val enabled: Boolean = true
)

@Entity(tableName = "game_profiles")
data class GameKeyProfile(
    @PrimaryKey val packageName: String,
    val gameName: String,
    val presetStyle: PresetStyle,
    val autoActivateOnLaunch: Boolean = true,
    val showHudOverlay: Boolean = true,
    val hudOpacity: Float = 0.72f,
    val aimSensitivity: Float = 1.4f,
    val bindingsJson: String,
    val lastPlayedAt: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis()
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isGame: Boolean,
    val isLeanback: Boolean,
    val isAlreadyAdded: Boolean = false
)

enum class ActiveInputMode(val label: String, val shortLabel: String) {
    GAMEPAD("Gamepad Active", "PAD"),
    KEYBOARD_MOUSE("Keyboard & Mouse Active", "KB/M"),
    TV_REMOTE("TV Remote Active", "REMOTE")
}

data class ConnectedInputSummary(
    val hasKeyboard: Boolean = false,
    val hasMouse: Boolean = false,
    val hasGamepad: Boolean = false,
    val hasTvRemote: Boolean = true,
    val detectedExternalByEvent: Boolean = false,
    val deviceNames: List<String> = emptyList()
) {
    val activeInputMode: ActiveInputMode
        get() = when {
            hasGamepad -> ActiveInputMode.GAMEPAD
            hasKeyboard || hasMouse || detectedExternalByEvent -> ActiveInputMode.KEYBOARD_MOUSE
            else -> ActiveInputMode.TV_REMOTE
        }
}

object KeyCodeTranslator {

    fun formatKeyCode(keyCode: Int): String = when (keyCode) {
        VirtualMouseCodes.MOUSE_LEFT -> "LMB"
        VirtualMouseCodes.MOUSE_RIGHT -> "RMB"
        VirtualMouseCodes.MOUSE_MIDDLE -> "MMB"
        VirtualMouseCodes.MOUSE_AIM_LOOK -> "AIM"
        KeyEvent.KEYCODE_SPACE -> "SPACE"
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> "SHIFT"
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> "CTRL"
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> "ALT"
        KeyEvent.KEYCODE_TAB -> "TAB"
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "ENTER"
        KeyEvent.KEYCODE_ESCAPE -> "ESC"
        KeyEvent.KEYCODE_DPAD_CENTER -> "OK"
        KeyEvent.KEYCODE_DPAD_UP -> "▲"
        KeyEvent.KEYCODE_DPAD_DOWN -> "▼"
        KeyEvent.KEYCODE_DPAD_LEFT -> "◄"
        KeyEvent.KEYCODE_DPAD_RIGHT -> "►"
        KeyEvent.KEYCODE_CHANNEL_UP -> "CH+"
        KeyEvent.KEYCODE_CHANNEL_DOWN -> "CH-"
        KeyEvent.KEYCODE_PAGE_UP -> "PG+"
        KeyEvent.KEYCODE_PAGE_DOWN -> "PG-"
        KeyEvent.KEYCODE_VOLUME_UP -> "VOL+"
        KeyEvent.KEYCODE_VOLUME_DOWN -> "VOL-"
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "PLAY"
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "FF"
        KeyEvent.KEYCODE_MEDIA_REWIND -> "REW"
        KeyEvent.KEYCODE_MENU -> "MENU"
        KeyEvent.KEYCODE_INFO -> "INFO"
        KeyEvent.KEYCODE_GUIDE -> "GUIDE"
        KeyEvent.KEYCODE_PROG_RED -> "RED"
        KeyEvent.KEYCODE_PROG_GREEN -> "GREEN"
        KeyEvent.KEYCODE_PROG_YELLOW -> "YELLOW"
        KeyEvent.KEYCODE_PROG_BLUE -> "BLUE"
        KeyEvent.KEYCODE_BUTTON_A -> "BTN A"
        KeyEvent.KEYCODE_BUTTON_B -> "BTN B"
        KeyEvent.KEYCODE_BUTTON_X -> "BTN X"
        KeyEvent.KEYCODE_BUTTON_Y -> "BTN Y"
        KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
        KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
        KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
        KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
        KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
        KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
        KeyEvent.KEYCODE_BUTTON_START -> "START"
        KeyEvent.KEYCODE_BUTTON_SELECT -> "SEL"
        KeyEvent.KEYCODE_F1 -> "F1"
        KeyEvent.KEYCODE_F2 -> "F2"
        KeyEvent.KEYCODE_F3 -> "F3"
        KeyEvent.KEYCODE_F4 -> "F4"
        else -> {
            val raw = KeyEvent.keyCodeToString(keyCode)
                .removePrefix("KEYCODE_")
            if (raw.length <= 6) raw else raw.take(6)
        }
    }

    fun detectSource(event: KeyEvent): InputSourceType {
        val device = event.device
        val sources = event.source
        return when {
            (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ->
                InputSourceType.GAMEPAD
            (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ->
                InputSourceType.MOUSE
            device != null && device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC ->
                InputSourceType.KEYBOARD
            event.keyCode in listOf(
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_CHANNEL_UP,
                KeyEvent.KEYCODE_CHANNEL_DOWN,
                KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_INFO,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                KeyEvent.KEYCODE_MEDIA_REWIND
            ) -> InputSourceType.TV_REMOTE
            (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD ->
                InputSourceType.KEYBOARD
            else -> InputSourceType.TV_REMOTE
        }
    }
}
