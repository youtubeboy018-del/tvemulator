package com.example.data

import android.view.KeyEvent
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

object PresetLibrary {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val nodeListType = Types.newParameterizedType(List::class.java, KeyBindingNode::class.java)
    private val nodeListAdapter = moshi.adapter<List<KeyBindingNode>>(nodeListType)

    fun serializeBindings(bindings: List<KeyBindingNode>): String {
        return nodeListAdapter.toJson(bindings)
    }

    fun deserializeBindings(json: String): List<KeyBindingNode> {
        if (json.isBlank()) return emptyList()
        return runCatching { nodeListAdapter.fromJson(json) ?: emptyList() }
            .getOrDefault(emptyList())
    }

    fun isFreeFireOrShooter(packageName: String, gameName: String): Boolean {
        val pkg = packageName.lowercase()
        val name = gameName.lowercase()
        return pkg.contains("freefire") ||
            pkg.contains("dts.freefire") ||
            pkg.contains("tencent.ig") ||
            pkg.contains("pubg") ||
            pkg.contains("activision.callofduty") ||
            name.contains("free fire") ||
            name.contains("pubg") ||
            name.contains("bgmi") ||
            name.contains("shooter")
    }

    fun defaultPresetForGame(
        packageName: String,
        gameName: String,
        activeInputMode: ActiveInputMode = ActiveInputMode.KEYBOARD_MOUSE
    ): PresetStyle {
        return when (activeInputMode) {
            ActiveInputMode.GAMEPAD -> PresetStyle.UNIVERSAL_SHOOTER
            ActiveInputMode.TV_REMOTE -> PresetStyle.FREE_FIRE_TV_REMOTE
            ActiveInputMode.KEYBOARD_MOUSE -> PresetStyle.FREE_FIRE_PC_EMULATOR
        }
    }

    fun createBindingsForPreset(style: PresetStyle): List<KeyBindingNode> = when (style) {
        PresetStyle.FREE_FIRE_PC_EMULATOR -> freeFirePcEmulatorBindings()
        PresetStyle.FREE_FIRE_PRO_RUSH -> freeFireProRushBindings()
        PresetStyle.FREE_FIRE_TV_REMOTE -> freeFireTvRemoteBindings()
        PresetStyle.UNIVERSAL_SHOOTER -> gamepadProBindings()
        PresetStyle.CUSTOM -> freeFirePcEmulatorBindings()
    }

    /**
     * Pixel-calibrated directly against real 16:9 Android TV Free Fire HUD screenshot.
     * Note: KEYCODE_ENTER and KEYCODE_DPAD_CENTER are intentionally NOT mapped to Fire
     * so clicking/confirming guns in CS Rank Shop and lobby menus is never hijacked.
     */
    fun freeFirePcEmulatorBindings(): List<KeyBindingNode> = listOf(
        KeyBindingNode(
            id = "move_joystick",
            actionLabel = "Move Joystick",
            keyCode = KeyEvent.KEYCODE_W,
            keyDisplay = "WASD",
            secondaryKeyCodes = listOf(
                KeyEvent.KEYCODE_W,
                KeyEvent.KEYCODE_S,
                KeyEvent.KEYCODE_A,
                KeyEvent.KEYCODE_D
            ),
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.JOYSTICK_4WAY,
            xPercent = 0.16f,
            yPercent = 0.72f,
            radiusPercent = 0.088f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "aim_lock",
            actionLabel = "Aim Mode Toggle",
            keyCode = KeyEvent.KEYCODE_F1,
            keyDisplay = "F1 / CTRL",
            secondaryKeyCodes = listOf(KeyEvent.KEYCODE_CTRL_LEFT),
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.AIM_CROSSHAIR,
            xPercent = 0.60f,
            yPercent = 0.48f,
            radiusPercent = 0.055f
        ),
        KeyBindingNode(
            id = "fire_primary",
            actionLabel = "Fire / Shoot",
            keyCode = KeyEvent.KEYCODE_K,
            keyDisplay = "K / LMB",
            secondaryKeyCodes = listOf(
                VirtualMouseCodes.MOUSE_LEFT,
                KeyEvent.KEYCODE_J
            ),
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.81f,
            yPercent = 0.67f,
            radiusPercent = 0.068f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "fire_left",
            actionLabel = "Left Fire",
            keyCode = KeyEvent.KEYCODE_U,
            keyDisplay = "U",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.07f,
            yPercent = 0.49f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "scope_ads",
            actionLabel = "Scope / ADS",
            keyCode = KeyEvent.KEYCODE_L,
            keyDisplay = "L / RMB",
            secondaryKeyCodes = listOf(VirtualMouseCodes.MOUSE_RIGHT),
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.49f,
            radiusPercent = 0.05f,
            holdMode = false
        ),
        KeyBindingNode(
            id = "jump",
            actionLabel = "Jump / Vault",
            keyCode = KeyEvent.KEYCODE_SPACE,
            keyDisplay = "SPACE",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.69f
        ),
        KeyBindingNode(
            id = "prone",
            actionLabel = "Prone",
            keyCode = KeyEvent.KEYCODE_Z,
            keyDisplay = "Z",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.86f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "crouch",
            actionLabel = "Crouch",
            keyCode = KeyEvent.KEYCODE_C,
            keyDisplay = "C",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.95f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "gloo_wall",
            actionLabel = "Gloo Wall / Grenade",
            keyCode = KeyEvent.KEYCODE_G,
            keyDisplay = "G",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.67f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "medkit",
            actionLabel = "Medkit / Heal",
            keyCode = KeyEvent.KEYCODE_4,
            keyDisplay = "4",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.24f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "backpack",
            actionLabel = "Backpack / Bag",
            keyCode = KeyEvent.KEYCODE_TAB,
            keyDisplay = "TAB",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.08f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "sprint",
            actionLabel = "Sprint Lock",
            keyCode = KeyEvent.KEYCODE_SHIFT_LEFT,
            keyDisplay = "SHIFT",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.17f,
            yPercent = 0.44f
        ),
        KeyBindingNode(
            id = "reload",
            actionLabel = "Reload",
            keyCode = KeyEvent.KEYCODE_R,
            keyDisplay = "R",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.85f,
            yPercent = 0.08f
        ),
        KeyBindingNode(
            id = "loot_interact",
            actionLabel = "Loot / Use / Drive",
            keyCode = KeyEvent.KEYCODE_F,
            keyDisplay = "F",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.68f,
            yPercent = 0.39f
        ),
        KeyBindingNode(
            id = "weapon_1",
            actionLabel = "Weapon 1",
            keyCode = KeyEvent.KEYCODE_1,
            keyDisplay = "1",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.81f,
            yPercent = 0.18f
        ),
        KeyBindingNode(
            id = "weapon_2",
            actionLabel = "Weapon 2",
            keyCode = KeyEvent.KEYCODE_2,
            keyDisplay = "2",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.88f,
            yPercent = 0.18f
        ),
        KeyBindingNode(
            id = "weapon_3",
            actionLabel = "Melee / Fist",
            keyCode = KeyEvent.KEYCODE_3,
            keyDisplay = "3",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.18f
        ),
        KeyBindingNode(
            id = "revive_help",
            actionLabel = "Revive / Heal Help",
            keyCode = KeyEvent.KEYCODE_X,
            keyDisplay = "X",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.53f,
            yPercent = 0.57f
        ),
        KeyBindingNode(
            id = "minimap",
            actionLabel = "Mini Map",
            keyCode = KeyEvent.KEYCODE_M,
            keyDisplay = "M",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.09f,
            yPercent = 0.15f
        )
    )

    fun freeFireProRushBindings(): List<KeyBindingNode> =
        freeFirePcEmulatorBindings() + listOf(
            KeyBindingNode(
                id = "active_skill",
                actionLabel = "Active Skill",
                keyCode = KeyEvent.KEYCODE_E,
                keyDisplay = "E",
                inputSource = InputSourceType.KEYBOARD,
                type = MappingType.TAP,
                xPercent = 0.72f,
                yPercent = 0.74f
            ),
            KeyBindingNode(
                id = "fast_gloo_macro",
                actionLabel = "Fast Gloo Drag Macro",
                keyCode = KeyEvent.KEYCODE_V,
                keyDisplay = "V",
                inputSource = InputSourceType.KEYBOARD,
                type = MappingType.SWIPE_MACRO,
                xPercent = 0.67f,
                yPercent = 0.86f,
                swipeEndXPercent = 0.81f,
                swipeEndYPercent = 0.67f
            ),
            KeyBindingNode(
                id = "quick_switch",
                actionLabel = "Quick Switch",
                keyCode = KeyEvent.KEYCODE_Q,
                keyDisplay = "Q",
                inputSource = InputSourceType.KEYBOARD,
                type = MappingType.TAP,
                xPercent = 0.75f,
                yPercent = 0.18f
            )
        )

    fun freeFireTvRemoteBindings(): List<KeyBindingNode> = listOf(
        KeyBindingNode(
            id = "tv_move_dpad",
            actionLabel = "Move (TV D-Pad)",
            keyCode = KeyEvent.KEYCODE_DPAD_UP,
            keyDisplay = "D-PAD",
            secondaryKeyCodes = listOf(
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT
            ),
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.JOYSTICK_4WAY,
            xPercent = 0.16f,
            yPercent = 0.72f,
            radiusPercent = 0.088f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "tv_fire_ok",
            actionLabel = "Fire (Remote OK)",
            keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
            keyDisplay = "OK",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.81f,
            yPercent = 0.67f,
            radiusPercent = 0.068f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "tv_scope_play",
            actionLabel = "Scope / ADS",
            keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            keyDisplay = "PLAY",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.49f
        ),
        KeyBindingNode(
            id = "tv_jump_ch_up",
            actionLabel = "Jump",
            keyCode = KeyEvent.KEYCODE_CHANNEL_UP,
            keyDisplay = "CH+",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.69f
        ),
        KeyBindingNode(
            id = "tv_crouch_ch_down",
            actionLabel = "Crouch",
            keyCode = KeyEvent.KEYCODE_CHANNEL_DOWN,
            keyDisplay = "CH-",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.95f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "tv_gloo_ff",
            actionLabel = "Gloo Wall",
            keyCode = KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            keyDisplay = "FF",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.67f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "tv_reload_rew",
            actionLabel = "Reload",
            keyCode = KeyEvent.KEYCODE_MEDIA_REWIND,
            keyDisplay = "REW",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.85f,
            yPercent = 0.08f
        ),
        KeyBindingNode(
            id = "tv_medkit_menu",
            actionLabel = "Medkit / Heal",
            keyCode = KeyEvent.KEYCODE_MENU,
            keyDisplay = "MENU",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.24f,
            yPercent = 0.86f
        )
    )

    fun gamepadProBindings(): List<KeyBindingNode> = listOf(
        KeyBindingNode(
            id = "gp_move",
            actionLabel = "Move (D-Pad / Stick)",
            keyCode = KeyEvent.KEYCODE_DPAD_UP,
            keyDisplay = "L-STICK",
            secondaryKeyCodes = listOf(
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT
            ),
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.JOYSTICK_4WAY,
            xPercent = 0.16f,
            yPercent = 0.72f,
            radiusPercent = 0.088f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "gp_fire",
            actionLabel = "Fire (R2)",
            keyCode = KeyEvent.KEYCODE_BUTTON_R2,
            keyDisplay = "R2",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.81f,
            yPercent = 0.67f,
            radiusPercent = 0.068f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "gp_scope",
            actionLabel = "Scope (L2)",
            keyCode = KeyEvent.KEYCODE_BUTTON_L2,
            keyDisplay = "L2",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.49f
        ),
        KeyBindingNode(
            id = "gp_jump",
            actionLabel = "Jump (A)",
            keyCode = KeyEvent.KEYCODE_BUTTON_A,
            keyDisplay = "BTN A",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.69f
        ),
        KeyBindingNode(
            id = "gp_crouch",
            actionLabel = "Crouch (B)",
            keyCode = KeyEvent.KEYCODE_BUTTON_B,
            keyDisplay = "BTN B",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.95f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "gp_reload",
            actionLabel = "Reload (X)",
            keyCode = KeyEvent.KEYCODE_BUTTON_X,
            keyDisplay = "BTN X",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.85f,
            yPercent = 0.08f
        ),
        KeyBindingNode(
            id = "gp_prone",
            actionLabel = "Prone (Y)",
            keyCode = KeyEvent.KEYCODE_BUTTON_Y,
            keyDisplay = "BTN Y",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.86f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "gp_gloo",
            actionLabel = "Gloo Wall (L1)",
            keyCode = KeyEvent.KEYCODE_BUTTON_L1,
            keyDisplay = "L1",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.67f,
            yPercent = 0.86f
        ),
        KeyBindingNode(
            id = "gp_medkit",
            actionLabel = "Medkit (R1)",
            keyCode = KeyEvent.KEYCODE_BUTTON_R1,
            keyDisplay = "R1",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.24f,
            yPercent = 0.86f
        )
    )
}
