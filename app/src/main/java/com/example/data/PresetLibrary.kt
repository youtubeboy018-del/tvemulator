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

    fun defaultPresetForGame(packageName: String, gameName: String): PresetStyle {
        return if (isFreeFireOrShooter(packageName, gameName)) {
            PresetStyle.FREE_FIRE_PC_EMULATOR
        } else {
            PresetStyle.FREE_FIRE_PC_EMULATOR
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
     * Calibrated for Free Fire's standard 16:9 landscape HUD (BlueStacks / LDPlayer PC Emulator style).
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
            xPercent = 0.14f,
            yPercent = 0.74f,
            radiusPercent = 0.095f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "aim_lock",
            actionLabel = "Mouse Aim Look",
            keyCode = KeyEvent.KEYCODE_F1,
            keyDisplay = "F1 / CTRL",
            secondaryKeyCodes = listOf(KeyEvent.KEYCODE_CTRL_LEFT),
            inputSource = InputSourceType.MOUSE,
            type = MappingType.AIM_CROSSHAIR,
            xPercent = 0.62f,
            yPercent = 0.48f,
            radiusPercent = 0.06f
        ),
        KeyBindingNode(
            id = "fire_primary",
            actionLabel = "Fire / Shoot",
            keyCode = VirtualMouseCodes.MOUSE_LEFT,
            keyDisplay = "LMB / K",
            secondaryKeyCodes = listOf(
                KeyEvent.KEYCODE_K,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER
            ),
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.85f,
            yPercent = 0.72f,
            radiusPercent = 0.065f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "scope_ads",
            actionLabel = "Scope / ADS",
            keyCode = VirtualMouseCodes.MOUSE_RIGHT,
            keyDisplay = "RMB / L",
            secondaryKeyCodes = listOf(KeyEvent.KEYCODE_L),
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.92f,
            yPercent = 0.48f,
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
            yPercent = 0.61f
        ),
        KeyBindingNode(
            id = "crouch",
            actionLabel = "Crouch",
            keyCode = KeyEvent.KEYCODE_C,
            keyDisplay = "C",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.88f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "prone",
            actionLabel = "Prone",
            keyCode = KeyEvent.KEYCODE_Z,
            keyDisplay = "Z",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.95f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "reload",
            actionLabel = "Reload",
            keyCode = KeyEvent.KEYCODE_R,
            keyDisplay = "R",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.79f,
            yPercent = 0.13f
        ),
        KeyBindingNode(
            id = "loot_interact",
            actionLabel = "Loot / Use / Drive",
            keyCode = KeyEvent.KEYCODE_F,
            keyDisplay = "F",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.68f,
            yPercent = 0.44f
        ),
        KeyBindingNode(
            id = "gloo_wall",
            actionLabel = "Gloo Wall / Grenade",
            keyCode = KeyEvent.KEYCODE_G,
            keyDisplay = "G",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.19f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "medkit",
            actionLabel = "Medkit / Heal",
            keyCode = KeyEvent.KEYCODE_4,
            keyDisplay = "4",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.26f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "sprint",
            actionLabel = "Sprint Lock",
            keyCode = KeyEvent.KEYCODE_SHIFT_LEFT,
            keyDisplay = "SHIFT",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.13f,
            yPercent = 0.46f
        ),
        KeyBindingNode(
            id = "weapon_1",
            actionLabel = "Weapon 1",
            keyCode = KeyEvent.KEYCODE_1,
            keyDisplay = "1",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.84f,
            yPercent = 0.12f
        ),
        KeyBindingNode(
            id = "weapon_2",
            actionLabel = "Weapon 2",
            keyCode = KeyEvent.KEYCODE_2,
            keyDisplay = "2",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.90f,
            yPercent = 0.12f
        ),
        KeyBindingNode(
            id = "weapon_3",
            actionLabel = "Melee / Fist",
            keyCode = KeyEvent.KEYCODE_3,
            keyDisplay = "3",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.96f,
            yPercent = 0.12f
        ),
        KeyBindingNode(
            id = "quick_switch",
            actionLabel = "Quick Switch",
            keyCode = KeyEvent.KEYCODE_Q,
            keyDisplay = "Q",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.73f,
            yPercent = 0.14f
        ),
        KeyBindingNode(
            id = "backpack",
            actionLabel = "Backpack / Bag",
            keyCode = KeyEvent.KEYCODE_TAB,
            keyDisplay = "TAB",
            inputSource = InputSourceType.KEYBOARD,
            type = MappingType.TAP,
            xPercent = 0.08f,
            yPercent = 0.66f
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
                actionLabel = "Active Skill (Alok/Tatsuya)",
                keyCode = KeyEvent.KEYCODE_E,
                keyDisplay = "E",
                inputSource = InputSourceType.KEYBOARD,
                type = MappingType.TAP,
                xPercent = 0.74f,
                yPercent = 0.78f
            ),
            KeyBindingNode(
                id = "fast_gloo_macro",
                actionLabel = "Fast Gloo Drag Macro",
                keyCode = KeyEvent.KEYCODE_V,
                keyDisplay = "V",
                inputSource = InputSourceType.KEYBOARD,
                type = MappingType.SWIPE_MACRO,
                xPercent = 0.19f,
                yPercent = 0.88f,
                swipeEndXPercent = 0.85f,
                swipeEndYPercent = 0.76f
            ),
            KeyBindingNode(
                id = "revive_help",
                actionLabel = "Revive / Help",
                keyCode = KeyEvent.KEYCODE_X,
                keyDisplay = "X",
                inputSource = InputSourceType.KEYBOARD,
                type = MappingType.TAP,
                xPercent = 0.64f,
                yPercent = 0.64f
            ),
            KeyBindingNode(
                id = "emote",
                actionLabel = "Emote Wheel",
                keyCode = KeyEvent.KEYCODE_B,
                keyDisplay = "B",
                inputSource = InputSourceType.KEYBOARD,
                type = MappingType.TAP,
                xPercent = 0.56f,
                yPercent = 0.13f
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
            xPercent = 0.14f,
            yPercent = 0.74f,
            radiusPercent = 0.095f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "tv_fire_ok",
            actionLabel = "Fire (Remote OK)",
            keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
            keyDisplay = "OK",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.85f,
            yPercent = 0.72f,
            radiusPercent = 0.065f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "tv_scope_play",
            actionLabel = "Scope / ADS",
            keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            keyDisplay = "PLAY",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.92f,
            yPercent = 0.48f
        ),
        KeyBindingNode(
            id = "tv_jump_ch_up",
            actionLabel = "Jump",
            keyCode = KeyEvent.KEYCODE_CHANNEL_UP,
            keyDisplay = "CH+",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.61f
        ),
        KeyBindingNode(
            id = "tv_crouch_ch_down",
            actionLabel = "Crouch",
            keyCode = KeyEvent.KEYCODE_CHANNEL_DOWN,
            keyDisplay = "CH-",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.88f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "tv_gloo_ff",
            actionLabel = "Gloo Wall",
            keyCode = KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            keyDisplay = "FF",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.19f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "tv_reload_rew",
            actionLabel = "Reload",
            keyCode = KeyEvent.KEYCODE_MEDIA_REWIND,
            keyDisplay = "REW",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.79f,
            yPercent = 0.13f
        ),
        KeyBindingNode(
            id = "tv_loot_menu",
            actionLabel = "Loot / Medkit",
            keyCode = KeyEvent.KEYCODE_MENU,
            keyDisplay = "MENU",
            inputSource = InputSourceType.TV_REMOTE,
            type = MappingType.TAP,
            xPercent = 0.68f,
            yPercent = 0.44f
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
            xPercent = 0.14f,
            yPercent = 0.74f,
            radiusPercent = 0.095f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "gp_fire",
            actionLabel = "Fire (R2)",
            keyCode = KeyEvent.KEYCODE_BUTTON_R2,
            keyDisplay = "R2",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.85f,
            yPercent = 0.72f,
            radiusPercent = 0.065f,
            holdMode = true
        ),
        KeyBindingNode(
            id = "gp_scope",
            actionLabel = "Scope (L2)",
            keyCode = KeyEvent.KEYCODE_BUTTON_L2,
            keyDisplay = "L2",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.92f,
            yPercent = 0.48f
        ),
        KeyBindingNode(
            id = "gp_jump",
            actionLabel = "Jump (A)",
            keyCode = KeyEvent.KEYCODE_BUTTON_A,
            keyDisplay = "BTN A",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.94f,
            yPercent = 0.61f
        ),
        KeyBindingNode(
            id = "gp_crouch",
            actionLabel = "Crouch (B)",
            keyCode = KeyEvent.KEYCODE_BUTTON_B,
            keyDisplay = "BTN B",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.88f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "gp_reload",
            actionLabel = "Reload (X)",
            keyCode = KeyEvent.KEYCODE_BUTTON_X,
            keyDisplay = "BTN X",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.79f,
            yPercent = 0.13f
        ),
        KeyBindingNode(
            id = "gp_loot",
            actionLabel = "Loot / Switch (Y)",
            keyCode = KeyEvent.KEYCODE_BUTTON_Y,
            keyDisplay = "BTN Y",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.68f,
            yPercent = 0.44f
        ),
        KeyBindingNode(
            id = "gp_gloo",
            actionLabel = "Gloo Wall (L1)",
            keyCode = KeyEvent.KEYCODE_BUTTON_L1,
            keyDisplay = "L1",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.19f,
            yPercent = 0.88f
        ),
        KeyBindingNode(
            id = "gp_medkit",
            actionLabel = "Medkit (R1)",
            keyCode = KeyEvent.KEYCODE_BUTTON_R1,
            keyDisplay = "R1",
            inputSource = InputSourceType.GAMEPAD,
            type = MappingType.TAP,
            xPercent = 0.26f,
            yPercent = 0.88f
        )
    )
}
