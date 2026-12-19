package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardVoice
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ai.AiAutoMapState
import com.example.data.GameKeyProfile
import com.example.data.InputSourceType
import com.example.data.KeyBindingNode
import com.example.data.KeyCodeTranslator
import com.example.data.MappingType
import com.example.data.PresetStyle
import com.example.data.VirtualMouseCodes
import com.example.ui.components.KeycapBadge
import com.example.ui.components.TvActionButton
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun KeymapEditorScreen(
    profile: GameKeyProfile,
    bindings: List<KeyBindingNode>,
    selectedNodeId: String?,
    isCapturingKey: Boolean,
    aiAutoMapState: AiAutoMapState,
    backgroundScreenshot: Bitmap?,
    onAutoMapScreenshotUri: (Uri) -> Unit,
    onDismissAiState: () -> Unit,
    onSelectNode: (String) -> Unit,
    onMoveNodeDelta: (Float, Float) -> Unit,
    onDragNodePosition: (String, Float, Float) -> Unit,
    onStartKeyCapture: () -> Unit,
    onCancelKeyCapture: () -> Unit,
    onCapturedKey: (Int, InputSourceType) -> Unit,
    onApplyPreset: (PresetStyle) -> Unit,
    onToggleHoldMode: () -> Unit,
    onToggleEnabled: () -> Unit,
    onAddCustomNode: (String, MappingType, Int) -> Unit,
    onDeleteSelectedNode: () -> Unit,
    onUpdateSettings: (autoActivate: Boolean?, showHud: Boolean?, hudOpacity: Float?) -> Unit,
    onLaunchGame: () -> Unit,
    onOpenPractice: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        if (isCapturingKey) {
            onCancelKeyCapture()
        } else {
            onBack()
        }
    }

    var showAddNodeDialog by remember { mutableStateOf(false) }
    val selectedNode = bindings.firstOrNull { it.id == selectedNodeId }
    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAutoMapScreenshotUri(uri)
        }
    }
    val launchScreenshotPicker = {
        screenshotPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Top Studio Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TvActionButton(
                    label = "Back",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBack,
                    modifier = Modifier.testTag("editor_back_button")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${profile.gameName.uppercase()} • KEYMAP STUDIO",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Drag keys or nudge with TV Remote • Bind Keyboard, Mouse, Gamepad, or Remote",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TvActionButton(
                    label = "AI Auto-Map",
                    icon = Icons.Default.AutoAwesome,
                    onClick = launchScreenshotPicker,
                    accentColor = Color(0xFFA855F7),
                    modifier = Modifier.testTag("ai_auto_map_button")
                )
                TvActionButton(
                    label = "Test",
                    icon = Icons.Default.SportsEsports,
                    onClick = onOpenPractice
                )
                TvActionButton(
                    label = "Play Now",
                    icon = Icons.Default.PlayArrow,
                    onClick = onLaunchGame,
                    isPrimary = true,
                    modifier = Modifier.testTag("editor_play_button")
                )
            }

            // Preset Strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val presets = listOf(
                    PresetStyle.FREE_FIRE_PC_EMULATOR,
                    PresetStyle.FREE_FIRE_PRO_RUSH,
                    PresetStyle.FREE_FIRE_TV_REMOTE,
                    PresetStyle.UNIVERSAL_SHOOTER
                )
                items(presets) { preset ->
                    val active = profile.presetStyle == preset
                    TvActionButton(
                        label = preset.displayName,
                        icon = null,
                        isPrimary = active,
                        accentColor = if (active) BlazeOrange else ElectricCyan,
                        onClick = { onApplyPreset(preset) },
                        modifier = Modifier.testTag("preset_${preset.name}")
                    )
                }
            }

            // Inline AI Vision Status Banner
            if (aiAutoMapState !is AiAutoMapState.Idle) {
                AiAutoMapStatusBanner(
                    state = aiAutoMapState,
                    onRetry = launchScreenshotPicker,
                    onDismiss = onDismissAiState
                )
            }

            // Main Adaptive Workspace (Widescreen TV: Side-by-Side; Narrow: Stacked)
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val isWide = maxWidth >= 820.dp

                if (isWide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1.45f)
                                .fillMaxHeight()
                        ) {
                            FreeFireHudCanvas(
                                bindings = bindings,
                                selectedNodeId = selectedNodeId,
                                backgroundScreenshot = backgroundScreenshot,
                                onSelectNode = onSelectNode,
                                onDragNode = onDragNodePosition,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                            )
                        }
                        EditorInspectorPanel(
                            profile = profile,
                            bindings = bindings,
                            selectedNode = selectedNode,
                            onSelectNode = onSelectNode,
                            onStartKeyCapture = onStartKeyCapture,
                            onMoveNodeDelta = onMoveNodeDelta,
                            onToggleHoldMode = onToggleHoldMode,
                            onToggleEnabled = onToggleEnabled,
                            onDeleteSelected = onDeleteSelectedNode,
                            onOpenAddDialog = { showAddNodeDialog = true },
                            onUpdateSettings = onUpdateSettings,
                            modifier = Modifier
                                .weight(0.95f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            FreeFireHudCanvas(
                                bindings = bindings,
                                selectedNodeId = selectedNodeId,
                                backgroundScreenshot = backgroundScreenshot,
                                onSelectNode = onSelectNode,
                                onDragNode = onDragNodePosition,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                            )
                        }
                        item {
                            EditorInspectorPanel(
                                profile = profile,
                                bindings = bindings,
                                selectedNode = selectedNode,
                                onSelectNode = onSelectNode,
                                onStartKeyCapture = onStartKeyCapture,
                                onMoveNodeDelta = onMoveNodeDelta,
                                onToggleHoldMode = onToggleHoldMode,
                                onToggleEnabled = onToggleEnabled,
                                onDeleteSelected = onDeleteSelectedNode,
                                onOpenAddDialog = { showAddNodeDialog = true },
                                onUpdateSettings = onUpdateSettings,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Live Key Capture Overlay (captures TV Remote, Keyboard, Mouse Click, Gamepad)
        if (isCapturingKey && selectedNode != null) {
            KeyCaptureOverlay(
                targetNode = selectedNode,
                onCapturedKey = onCapturedKey,
                onCancel = onCancelKeyCapture
            )
        }

        if (showAddNodeDialog) {
            AddCustomKeyDialog(
                onDismiss = { showAddNodeDialog = false },
                onConfirm = { label, type, keyCode ->
                    onAddCustomNode(label, type, keyCode)
                    showAddNodeDialog = false
                }
            )
        }
    }
}

@Composable
private fun AiAutoMapStatusBanner(
    state: AiAutoMapState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val bgColor: Color
    val borderColor: Color
    val iconTint: Color
    when (state) {
        is AiAutoMapState.Scanning -> {
            bgColor = Color(0xFF231336)
            borderColor = Color(0xFFA855F7)
            iconTint = Color(0xFFD8B4FE)
        }
        is AiAutoMapState.Success -> {
            bgColor = EmeraldContainer
            borderColor = EmeraldActive
            iconTint = EmeraldActive
        }
        is AiAutoMapState.Error -> {
            bgColor = CrimsonContainer
            borderColor = CrimsonAlert
            iconTint = CrimsonAlert
        }
        AiAutoMapState.Idle -> return
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_status_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            when (state) {
                is AiAutoMapState.Scanning -> {
                    CircularProgressIndicator(
                        color = iconTint,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                is AiAutoMapState.Success -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "AI mapping complete",
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = state.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss AI status",
                            tint = Color.White
                        )
                    }
                }
                is AiAutoMapState.Error -> {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "AI mapping error",
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRetry) {
                        Text("Retry", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss AI error",
                            tint = Color.White
                        )
                    }
                }
                AiAutoMapState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun FreeFireHudCanvas(
    bindings: List<KeyBindingNode>,
    selectedNodeId: String?,
    backgroundScreenshot: Bitmap? = null,
    onSelectNode: (String) -> Unit,
    onDragNode: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize(1280, 720)) }
    val screenshotImageBitmap = remember(backgroundScreenshot) {
        backgroundScreenshot?.asImageBitmap()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0A1019))
            .border(2.dp, HairlineBorder, RoundedCornerShape(20.dp))
            .onSizeChanged { canvasSize = it }
    ) {
        // Real game screenshot backdrop when user picks a screenshot for AI Auto-Map
        if (screenshotImageBitmap != null) {
            Image(
                bitmap = screenshotImageBitmap,
                contentDescription = "Game HUD screenshot",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x450A1019))
            )
        }

        // Tactical Free Fire 16:9 HUD Blueprint Background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle tactical grid
            val step = w / 16f
            val gridAlpha = if (screenshotImageBitmap != null) 0x0EFFFFFF else 0x18FFFFFF
            var x = step
            while (x < w) {
                drawLine(Color(gridAlpha), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < h) {
                drawLine(Color(gridAlpha), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                y += step
            }

            if (screenshotImageBitmap == null) {
                // Minimap silhouette (top-left)
                drawRoundRect(
                    color = Color(0x2800E5FF),
                    topLeft = Offset(w * 0.025f, h * 0.04f),
                    size = Size(w * 0.13f, h * 0.22f),
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 2f)
                )
                // Weapon HUD silhouette (top-right)
                drawRoundRect(
                    color = Color(0x28FF6B1A),
                    topLeft = Offset(w * 0.72f, h * 0.04f),
                    size = Size(w * 0.25f, h * 0.17f),
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 2f)
                )
                // Center Aim Crosshair guide
                drawCircle(
                    color = Color(0x4400E5FF),
                    radius = 16f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = 2f)
                )
                // HP bar silhouette (bottom-center)
                drawRoundRect(
                    color = Color(0x2822C55E),
                    topLeft = Offset(w * 0.36f, h * 0.88f),
                    size = Size(w * 0.28f, h * 0.06f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
        }

        // Mapped Key Nodes
        for (node in bindings) {
            val isSelected = node.id == selectedNodeId
            val cxPx = (node.xPercent * canvasSize.width).roundToInt()
            val cyPx = (node.yPercent * canvasSize.height).roundToInt()

            if (node.type == MappingType.JOYSTICK_4WAY) {
                val diameterDp = 82.dp
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset {
                            IntOffset(cxPx - 41.dp.roundToPx(), cyPx - 41.dp.roundToPx())
                        }
                        .size(diameterDp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) BlazeOrange.copy(alpha = 0.28f)
                            else ElectricCyan.copy(alpha = 0.14f)
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.5.dp,
                            color = if (isSelected) BlazeOrange else ElectricCyan,
                            shape = CircleShape
                        )
                        .clickable { onSelectNode(node.id) }
                        .pointerInput(node.id, canvasSize) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                onDragNode(
                                    node.id,
                                    node.xPercent + dragAmount.x / w,
                                    node.yPercent + dragAmount.y / h
                                )
                            }
                        }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        KeycapBadge(
                            keyText = node.keyDisplay,
                            isHighlighted = isSelected,
                            accentColor = ElectricCyan
                        )
                        Text(
                            text = "MOVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            } else {
                val accent = when {
                    !node.enabled -> TextSecondary
                    node.type == MappingType.AIM_CROSSHAIR -> ElectricCyan
                    node.type == MappingType.SWIPE_MACRO -> EmeraldActive
                    else -> BlazeOrange
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset {
                            IntOffset(cxPx - 32.dp.roundToPx(), cyPx - 20.dp.roundToPx())
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) accent.copy(alpha = 0.3f) else Color.Transparent
                        )
                        .clickable { onSelectNode(node.id) }
                        .pointerInput(node.id, canvasSize) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                onDragNode(
                                    node.id,
                                    node.xPercent + dragAmount.x / w,
                                    node.yPercent + dragAmount.y / h
                                )
                            }
                        }
                        .padding(3.dp)
                ) {
                    KeycapBadge(
                        keyText = node.keyDisplay,
                        isHighlighted = isSelected,
                        accentColor = accent
                    )
                    Text(
                        text = node.actionLabel.substringBefore(" /").take(10),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (node.enabled) Color.White else TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorInspectorPanel(
    profile: GameKeyProfile,
    bindings: List<KeyBindingNode>,
    selectedNode: KeyBindingNode?,
    onSelectNode: (String) -> Unit,
    onStartKeyCapture: () -> Unit,
    onMoveNodeDelta: (Float, Float) -> Unit,
    onToggleHoldMode: () -> Unit,
    onToggleEnabled: () -> Unit,
    onDeleteSelected: () -> Unit,
    onOpenAddDialog: () -> Unit,
    onUpdateSettings: (autoActivate: Boolean?, showHud: Boolean?, hudOpacity: Float?) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = GunmetalCard,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "SELECTED KEY CONTROL",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    TvActionButton(
                        label = "Add Key",
                        icon = Icons.Default.Add,
                        onClick = onOpenAddDialog,
                        modifier = Modifier.testTag("add_custom_key_button")
                    )
                }
            }

            if (selectedNode != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GunmetalElevated,
                        border = BorderStroke(1.dp, BlazeOrange.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedNode.actionLabel,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Source: ${selectedNode.inputSource.name} • ${selectedNode.type.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                KeycapBadge(
                                    keyText = selectedNode.keyDisplay,
                                    isHighlighted = true
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvActionButton(
                                    label = "Bind Any Key",
                                    icon = Icons.Default.KeyboardVoice,
                                    onClick = onStartKeyCapture,
                                    isPrimary = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("rebind_key_button")
                                )
                                TvActionButton(
                                    label = "",
                                    icon = Icons.Default.DeleteOutline,
                                    onClick = onDeleteSelected,
                                    accentColor = CrimsonAlert
                                )
                            }

                            // D-Pad Nudge Controls for TV Remote positioning
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Position (${(selectedNode.xPercent * 100).roundToInt()}%, ${(selectedNode.yPercent * 100).roundToInt()}%)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TvActionButton(
                                        label = "",
                                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        onClick = { onMoveNodeDelta(-0.02f, 0f) }
                                    )
                                    TvActionButton(
                                        label = "",
                                        icon = Icons.Default.KeyboardArrowUp,
                                        onClick = { onMoveNodeDelta(0f, -0.02f) }
                                    )
                                    TvActionButton(
                                        label = "",
                                        icon = Icons.Default.KeyboardArrowDown,
                                        onClick = { onMoveNodeDelta(0f, 0.02f) }
                                    )
                                    TvActionButton(
                                        label = "",
                                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        onClick = { onMoveNodeDelta(0.02f, 0f) }
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Continuous Hold / Spray Mode",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                                Switch(
                                    checked = selectedNode.holdMode,
                                    onCheckedChange = { onToggleHoldMode() },
                                    colors = SwitchDefaults.colors(checkedTrackColor = BlazeOrange)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Control Active",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                                Switch(
                                    checked = selectedNode.enabled,
                                    onCheckedChange = { onToggleEnabled() },
                                    colors = SwitchDefaults.colors(checkedTrackColor = EmeraldActive)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Node Selector List (so TV Remote users can jump to any button easily!)
            item {
                Text(
                    text = "ALL MAPPED CONTROLS (${bindings.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
            }
            items(bindings, key = { it.id }) { node ->
                val isSelected = node.id == selectedNode?.id
                Surface(
                    onClick = { onSelectNode(node.id) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) BlazeOrange.copy(alpha = 0.2f) else ObsidianBg,
                    border = BorderStroke(1.dp, if (isSelected) BlazeOrange else HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = node.actionLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (node.enabled) Color.White else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        KeycapBadge(
                            keyText = node.keyDisplay,
                            isHighlighted = isSelected
                        )
                    }
                }
            }

            // Profile HUD & Auto-Launch Settings
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Auto-Activate on Game Launch",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Switch(
                            checked = profile.autoActivateOnLaunch,
                            onCheckedChange = { onUpdateSettings(it, null, null) },
                            colors = SwitchDefaults.colors(checkedTrackColor = EmeraldActive)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Show Key Overlay Over Game",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Switch(
                            checked = profile.showHudOverlay,
                            onCheckedChange = { onUpdateSettings(null, it, null) },
                            colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                        )
                    }
                    Text(
                        text = "Overlay Opacity: ${(profile.hudOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Slider(
                        value = profile.hudOpacity,
                        onValueChange = { onUpdateSettings(null, null, it) },
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = BlazeOrange,
                            activeTrackColor = BlazeOrange
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyCaptureOverlay(
    targetNode: KeyBindingNode,
    onCapturedKey: (Int, InputSourceType) -> Unit,
    onCancel: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD905070B))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    val native = keyEvent.nativeKeyEvent
                    if (native.keyCode == KeyEvent.KEYCODE_BACK || native.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                        onCancel()
                    } else {
                        val source = KeyCodeTranslator.detectSource(native)
                        onCapturedKey(native.keyCode, source)
                    }
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press) {
                            when {
                                event.buttons.isSecondaryPressed -> {
                                    onCapturedKey(VirtualMouseCodes.MOUSE_RIGHT, InputSourceType.MOUSE)
                                }
                                event.buttons.isTertiaryPressed -> {
                                    onCapturedKey(VirtualMouseCodes.MOUSE_MIDDLE, InputSourceType.MOUSE)
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = GunmetalCard,
            border = BorderStroke(2.dp, ElectricCyan),
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.7f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.TouchApp,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "PRESS ANY KEY FOR: ${targetNode.actionLabel.uppercase()}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    text = "Press any button on your TV Remote, Keyboard, Gamepad, or Right-Click Mouse. Or pick a Mouse / Remote button below:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton(
                        label = "Left Click (LMB)",
                        icon = null,
                        isPrimary = true,
                        onClick = { onCapturedKey(VirtualMouseCodes.MOUSE_LEFT, InputSourceType.MOUSE) }
                    )
                    TvActionButton(
                        label = "Right Click (RMB)",
                        icon = null,
                        onClick = { onCapturedKey(VirtualMouseCodes.MOUSE_RIGHT, InputSourceType.MOUSE) }
                    )
                    TvActionButton(
                        label = "Remote OK",
                        icon = null,
                        onClick = { onCapturedKey(KeyEvent.KEYCODE_DPAD_CENTER, InputSourceType.TV_REMOTE) }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                TvActionButton(
                    label = "Cancel",
                    icon = null,
                    onClick = onCancel
                )
            }
        }
    }
}

@Composable
private fun AddCustomKeyDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, MappingType, Int) -> Unit
) {
    var actionName by remember { mutableStateOf("Quick Skill") }
    var selectedType by remember { mutableStateOf(MappingType.TAP) }
    var selectedKeyCode by remember { mutableStateOf(KeyEvent.KEYCODE_E) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GunmetalCard,
        title = {
            Text(
                text = "Add Custom Key Control",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = actionName,
                    onValueChange = { actionName = it },
                    label = { Text("Action Name (e.g. Gloo Wall, Scope)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Control Type",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        MappingType.TAP to "Tap / Hold",
                        MappingType.SWIPE_MACRO to "Swipe Macro",
                        MappingType.JOYSTICK_4WAY to "Joystick"
                    ).forEach { (type, title) ->
                        TvActionButton(
                            label = title,
                            icon = null,
                            isPrimary = selectedType == type,
                            onClick = { selectedType = type }
                        )
                    }
                }
                Text(
                    text = "Default Key: ${KeyCodeTranslator.formatKeyCode(selectedKeyCode)} (you can rebind to any key after adding)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ElectricCyan
                )
            }
        },
        confirmButton = {
            TvActionButton(
                label = "Add to HUD",
                icon = Icons.Default.Add,
                isPrimary = true,
                onClick = { onConfirm(actionName, selectedType, selectedKeyCode) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
