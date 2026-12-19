package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import android.view.KeyEvent
import com.example.data.ActiveInputMode
import com.example.data.InputSourceType
import com.example.data.KeyBindingNode
import com.example.data.KeyCodeTranslator
import com.example.data.MappingType
import com.example.data.VirtualMouseCodes
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

sealed interface AiAutoMapState {
    data object Idle : AiAutoMapState
    data class Scanning(val message: String) : AiAutoMapState
    data class Success(val count: Int, val summary: String) : AiAutoMapState
    data class Error(val message: String) : AiAutoMapState
}

/**
 * BlueStacks-style AI Vision HUD detector powered by Firebase AI Logic (Gemini).
 * Analyzes a game screenshot (captured live in-game on Android 11+ or picked via Photo Picker)
 * and returns exact normalized button coordinates for Free Fire or any mobile/TV game.
 */
object AiHudAutoMapper {

    private const val TAG = "AiHudAutoMapper"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded"
    )

    private val hudControlSchema = Schema.obj(
        properties = mapOf(
            "detectedGame" to Schema.string(description = "Detected game title or genre"),
            "controls" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "action" to Schema.string(
                            description = "Short canonical action name such as Move Joystick, Fire, Left Fire, Scope, Jump, Crouch, Prone, Grenade/Gloo Wall, Medkit, Bag, Sprint, Reload, Weapon 1, Weapon 2, Weapon 3, Revive, Loot/Use, Active Skill, Mini Map"
                        ),
                        "mappingType" to Schema.enumeration(
                            values = listOf("JOYSTICK_4WAY", "TAP", "AIM_CROSSHAIR"),
                            description = "Control gesture type"
                        ),
                        "key" to Schema.string(
                            description = "Recommended single key string: WASD, K, L, U, SPACE, C, Z, G, 4, TAB, SHIFT, R, 1, 2, 3, X, F, E, M, F1, or for TV remote: D-PAD, OK, PLAY, CH+, CH-, FF, REW, MENU"
                        ),
                        "xPercent" to Schema.double(
                            description = "Horizontal center coordinate normalized from 0.0 (left edge) to 1.0 (right edge)"
                        ),
                        "yPercent" to Schema.double(
                            description = "Vertical center coordinate normalized from 0.0 (top edge) to 1.0 (bottom edge)"
                        ),
                        "radiusPercent" to Schema.double(
                            description = "Approximate button radius normalized to screen height (0.04 to 0.12)"
                        ),
                        "holdMode" to Schema.boolean(
                            description = "True for joystick and primary fire button that should stay held continuously"
                        )
                    )
                ),
                description = "All visible gameplay touch control buttons detected in the screenshot"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = hudControlSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun detectHudBindings(
        screenshot: Bitmap,
        gameName: String,
        inputMode: ActiveInputMode
    ): Pair<String, List<KeyBindingNode>> {
        val scaled = scaleBitmapForVision(screenshot, maxDimension = 1280)
        val modeInstructions = when (inputMode) {
            ActiveInputMode.GAMEPAD ->
                "Target input mode is GAMEPAD (use standard shooter keys: L-STICK, R2 for Fire, L2 for Scope, A Jump, B Crouch, Y Prone, X Reload, L1 Gloo/Grenade, R1 Medkit)."
            ActiveInputMode.TV_REMOTE ->
                "Target input mode is TV_REMOTE (use D-PAD for Move, OK for Fire, PLAY for Scope, CH+ Jump, CH- Crouch, FF Gloo/Grenade, REW Reload, MENU Medkit)."
            ActiveInputMode.KEYBOARD_MOUSE ->
                "Target input mode is KEYBOARD_MOUSE (BlueStacks PC emulator style: WASD for Move Joystick, K for Fire, L for Scope, U for Left Fire, SPACE Jump, C Crouch, Z Prone, G Grenade/Gloo Wall, 4 Medkit, TAB Backpack/Bag, SHIFT Sprint, R Reload, 1/2/3 Weapon slots, F Loot/Use, X Revive, E Active Skill, M Mini Map). NEVER use ENTER for Fire."
        }

        val promptText = """
            You are an expert Android TV emulator HUD vision engine (like BlueStacks Smart Controls).
            Analyze this landscape screenshot of the game "$gameName".
            Locate the EXACT visual center (xPercent, yPercent from 0.0 to 1.0) of EVERY visible on-screen touch button.
            Pay careful attention to:
            - Move joystick circle (usually bottom-left)
            - Primary Fire / Shoot bullet icon (large button on right)
            - Scope / Crosshair ADS icon (usually far-right above jump)
            - Jump icon vs Crouch icon vs Prone (lying down) icon — DO NOT swap Crouch and Prone!
            - Backpack / Bag icon, Medkit (+) icon, Sprint running icon, Grenade / Gloo Wall icon
            - Top-right weapon slots (1, 2, 3) and ammo/reload area (R)
            - Mini map (top-left) and any active skill/revive buttons
            Ignore any floating overlay toolbar if present.
            $modeInstructions
        """.trimIndent()

        val inputContent = content {
            image(scaled)
            text(promptText)
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty HUD map. Please retry with a clear in-game screenshot.")
        }

        return parseDetectedControls(jsonText, inputMode)
    }

    private fun parseDetectedControls(
        rawJson: String,
        inputMode: ActiveInputMode
    ): Pair<String, List<KeyBindingNode>> {
        val root = JSONObject(rawJson)
        val detectedGame = root.optString("detectedGame", "Detected Game")
        val controlsArray = root.optJSONArray("controls")
            ?: throw IllegalStateException("AI response did not include any controls.")

        val nodes = mutableListOf<KeyBindingNode>()
        for (i in 0 until controlsArray.length()) {
            val obj = controlsArray.optJSONObject(i) ?: continue
            val action = obj.optString("action").trim().ifEmpty { "Action ${i + 1}" }
            val typeStr = obj.optString("mappingType", "TAP")
            val keyStr = obj.optString("key").trim().uppercase()
            val x = obj.optDouble("xPercent", 0.5).toFloat().coerceIn(0.03f, 0.97f)
            val y = obj.optDouble("yPercent", 0.5).toFloat().coerceIn(0.05f, 0.95f)
            val radius = obj.optDouble("radiusPercent", 0.055).toFloat().coerceIn(0.04f, 0.12f)
            val holdMode = obj.optBoolean("holdMode", false)

            val mappingType = when (typeStr) {
                "JOYSTICK_4WAY" -> MappingType.JOYSTICK_4WAY
                "AIM_CROSSHAIR" -> MappingType.AIM_CROSSHAIR
                else -> MappingType.TAP
            }

            val (keyCode, display, secondary, source) = mapAiKeySpec(keyStr, mappingType, inputMode)
            val safeId = "ai_${action.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}_${UUID.randomUUID().toString().take(4)}"

            nodes.add(
                KeyBindingNode(
                    id = safeId,
                    actionLabel = action,
                    keyCode = keyCode,
                    keyDisplay = display,
                    secondaryKeyCodes = secondary,
                    inputSource = source,
                    type = mappingType,
                    xPercent = x,
                    yPercent = y,
                    radiusPercent = if (mappingType == MappingType.JOYSTICK_4WAY) radius.coerceAtLeast(0.075f) else radius,
                    holdMode = holdMode || mappingType == MappingType.JOYSTICK_4WAY
                )
            )
        }

        if (nodes.isEmpty()) {
            throw IllegalStateException("No gameplay buttons were detected in that screenshot.")
        }

        // Ensure an Aim Mode toggle exists for keyboard/mouse mode if AI didn't add one
        if (inputMode == ActiveInputMode.KEYBOARD_MOUSE && nodes.none { it.type == MappingType.AIM_CROSSHAIR }) {
            nodes.add(
                KeyBindingNode(
                    id = "aim_lock_ai",
                    actionLabel = "Aim Mode Toggle",
                    keyCode = KeyEvent.KEYCODE_F1,
                    keyDisplay = "F1 / CTRL",
                    secondaryKeyCodes = listOf(KeyEvent.KEYCODE_CTRL_LEFT),
                    inputSource = InputSourceType.KEYBOARD,
                    type = MappingType.AIM_CROSSHAIR,
                    xPercent = 0.60f,
                    yPercent = 0.48f,
                    radiusPercent = 0.055f
                )
            )
        }

        return detectedGame to nodes
    }

    private data class MappedKeySpec(
        val keyCode: Int,
        val display: String,
        val secondary: List<Int>,
        val source: InputSourceType
    )

    private fun mapAiKeySpec(
        keyStr: String,
        mappingType: MappingType,
        inputMode: ActiveInputMode
    ): MappedKeySpec {
        if (mappingType == MappingType.JOYSTICK_4WAY) {
            return when (inputMode) {
                ActiveInputMode.TV_REMOTE -> MappedKeySpec(
                    KeyEvent.KEYCODE_DPAD_UP,
                    "D-PAD",
                    listOf(
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT
                    ),
                    InputSourceType.TV_REMOTE
                )
                ActiveInputMode.GAMEPAD -> MappedKeySpec(
                    KeyEvent.KEYCODE_DPAD_UP,
                    "L-STICK",
                    listOf(
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT
                    ),
                    InputSourceType.GAMEPAD
                )
                ActiveInputMode.KEYBOARD_MOUSE -> MappedKeySpec(
                    KeyEvent.KEYCODE_W,
                    "WASD",
                    listOf(
                        KeyEvent.KEYCODE_W,
                        KeyEvent.KEYCODE_S,
                        KeyEvent.KEYCODE_A,
                        KeyEvent.KEYCODE_D
                    ),
                    InputSourceType.KEYBOARD
                )
            }
        }

        return when (keyStr) {
            "K", "LMB", "FIRE", "LEFT CLICK" -> MappedKeySpec(
                KeyEvent.KEYCODE_K,
                "K / LMB",
                listOf(VirtualMouseCodes.MOUSE_LEFT, KeyEvent.KEYCODE_J),
                InputSourceType.KEYBOARD
            )
            "L", "RMB", "SCOPE", "RIGHT CLICK" -> MappedKeySpec(
                KeyEvent.KEYCODE_L,
                "L / RMB",
                listOf(VirtualMouseCodes.MOUSE_RIGHT),
                InputSourceType.KEYBOARD
            )
            "U" -> MappedKeySpec(KeyEvent.KEYCODE_U, "U", emptyList(), InputSourceType.KEYBOARD)
            "SPACE", "JUMP" -> MappedKeySpec(KeyEvent.KEYCODE_SPACE, "SPACE", emptyList(), InputSourceType.KEYBOARD)
            "C", "CROUCH" -> MappedKeySpec(KeyEvent.KEYCODE_C, "C", emptyList(), InputSourceType.KEYBOARD)
            "Z", "PRONE" -> MappedKeySpec(KeyEvent.KEYCODE_Z, "Z", emptyList(), InputSourceType.KEYBOARD)
            "G", "GLOO", "GRENADE" -> MappedKeySpec(KeyEvent.KEYCODE_G, "G", emptyList(), InputSourceType.KEYBOARD)
            "4", "MEDKIT", "HEAL" -> MappedKeySpec(KeyEvent.KEYCODE_4, "4", emptyList(), InputSourceType.KEYBOARD)
            "TAB", "BAG", "BACKPACK" -> MappedKeySpec(KeyEvent.KEYCODE_TAB, "TAB", emptyList(), InputSourceType.KEYBOARD)
            "SHIFT", "SPRINT" -> MappedKeySpec(KeyEvent.KEYCODE_SHIFT_LEFT, "SHIFT", emptyList(), InputSourceType.KEYBOARD)
            "R", "RELOAD" -> MappedKeySpec(KeyEvent.KEYCODE_R, "R", emptyList(), InputSourceType.KEYBOARD)
            "1" -> MappedKeySpec(KeyEvent.KEYCODE_1, "1", emptyList(), InputSourceType.KEYBOARD)
            "2" -> MappedKeySpec(KeyEvent.KEYCODE_2, "2", emptyList(), InputSourceType.KEYBOARD)
            "3" -> MappedKeySpec(KeyEvent.KEYCODE_3, "3", emptyList(), InputSourceType.KEYBOARD)
            "F", "USE", "LOOT" -> MappedKeySpec(KeyEvent.KEYCODE_F, "F", emptyList(), InputSourceType.KEYBOARD)
            "E", "SKILL" -> MappedKeySpec(KeyEvent.KEYCODE_E, "E", emptyList(), InputSourceType.KEYBOARD)
            "X", "REVIVE" -> MappedKeySpec(KeyEvent.KEYCODE_X, "X", emptyList(), InputSourceType.KEYBOARD)
            "M", "MAP" -> MappedKeySpec(KeyEvent.KEYCODE_M, "M", emptyList(), InputSourceType.KEYBOARD)
            "F1", "CTRL" -> MappedKeySpec(
                KeyEvent.KEYCODE_F1,
                "F1 / CTRL",
                listOf(KeyEvent.KEYCODE_CTRL_LEFT),
                InputSourceType.KEYBOARD
            )
            // TV Remote
            "OK" -> MappedKeySpec(KeyEvent.KEYCODE_DPAD_CENTER, "OK", emptyList(), InputSourceType.TV_REMOTE)
            "PLAY" -> MappedKeySpec(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "PLAY", emptyList(), InputSourceType.TV_REMOTE)
            "CH+" -> MappedKeySpec(KeyEvent.KEYCODE_CHANNEL_UP, "CH+", emptyList(), InputSourceType.TV_REMOTE)
            "CH-" -> MappedKeySpec(KeyEvent.KEYCODE_CHANNEL_DOWN, "CH-", emptyList(), InputSourceType.TV_REMOTE)
            "FF" -> MappedKeySpec(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, "FF", emptyList(), InputSourceType.TV_REMOTE)
            "REW" -> MappedKeySpec(KeyEvent.KEYCODE_MEDIA_REWIND, "REW", emptyList(), InputSourceType.TV_REMOTE)
            "MENU" -> MappedKeySpec(KeyEvent.KEYCODE_MENU, "MENU", emptyList(), InputSourceType.TV_REMOTE)
            // Gamepad
            "R2" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_R2, "R2", emptyList(), InputSourceType.GAMEPAD)
            "L2" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_L2, "L2", emptyList(), InputSourceType.GAMEPAD)
            "R1" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_R1, "R1", emptyList(), InputSourceType.GAMEPAD)
            "L1" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_L1, "L1", emptyList(), InputSourceType.GAMEPAD)
            "A", "BTN A" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_A, "BTN A", emptyList(), InputSourceType.GAMEPAD)
            "B", "BTN B" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_B, "BTN B", emptyList(), InputSourceType.GAMEPAD)
            "X_BTN", "BTN X" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_X, "BTN X", emptyList(), InputSourceType.GAMEPAD)
            "Y", "BTN Y" -> MappedKeySpec(KeyEvent.KEYCODE_BUTTON_Y, "BTN Y", emptyList(), InputSourceType.GAMEPAD)
            else -> {
                val parsed = if (keyStr.length == 1 && keyStr[0] in 'A'..'Z') {
                    KeyEvent.KEYCODE_A + (keyStr[0] - 'A')
                } else {
                    KeyEvent.KEYCODE_E
                }
                MappedKeySpec(
                    parsed,
                    KeyCodeTranslator.formatKeyCode(parsed),
                    emptyList(),
                    if (inputMode == ActiveInputMode.TV_REMOTE) InputSourceType.TV_REMOTE else InputSourceType.KEYBOARD
                )
            }
        }
    }

    private fun scaleBitmapForVision(src: Bitmap, maxDimension: Int): Bitmap {
        val w = src.width
        val h = src.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxDimension) {
            return if (src.config == Bitmap.Config.HARDWARE) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                src
            }
        }
        val ratio = maxDimension.toFloat() / maxSide.toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        val software = if (src.config == Bitmap.Config.HARDWARE) {
            src.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            src
        }
        return Bitmap.createScaledBitmap(software, nw, nh, true)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
