package com.example.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ConnectedInputSummary
import com.example.data.GameKeyProfile
import com.example.data.PresetLibrary
import com.example.ui.components.AppDrawableIcon
import com.example.ui.components.KeycapBadge
import com.example.ui.components.TvActionButton
import com.example.ui.components.TvFocusableCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary

@Composable
fun TvDashboardScreen(
    games: List<GameKeyProfile>,
    connectedInputs: ConnectedInputSummary,
    isServiceActive: Boolean,
    lastKeyDiagnostic: String,
    totalKeysMapped: Int,
    getAppIcon: (String) -> Drawable?,
    onAddGameClick: () -> Unit,
    onLoadFreeFireDemo: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenPracticeArena: () -> Unit,
    onLaunchGame: (GameKeyProfile) -> Unit,
    onCustomizeGame: (GameKeyProfile) -> Unit,
    onRemoveGame: (GameKeyProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val columns = when {
            maxWidth >= 980.dp -> 3
            maxWidth >= 620.dp -> 2
            else -> 1
        }
        val horizontalPadding = if (maxWidth >= 760.dp) 32.dp else 16.dp

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                horizontal = horizontalPadding,
                vertical = 20.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Hero Command Banner
            item(span = { GridItemSpan(columns) }) {
                HeroCommandBanner(
                    isServiceActive = isServiceActive,
                    connectedInputs = connectedInputs,
                    lastKeyDiagnostic = lastKeyDiagnostic,
                    totalKeysMapped = totalKeysMapped,
                    onAddGameClick = onAddGameClick,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenAppInfoSettings = onOpenAppInfoSettings,
                    onOpenPracticeArena = onOpenPracticeArena
                )
            }

            // Section header
            item(span = { GridItemSpan(columns) }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Column {
                        Text(
                            text = "MY TV GAME DOCK",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Select any game to auto-load keymapping & play",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    if (games.isNotEmpty()) {
                        KeycapBadge(
                            keyText = "${games.size} READY",
                            accentColor = ElectricCyan
                        )
                    }
                }
            }

            if (games.isEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    EmptyGameDockCard(
                        onAddGameClick = onAddGameClick,
                        onLoadFreeFireDemo = onLoadFreeFireDemo
                    )
                }
            } else {
                items(games, key = { it.packageName }) { profile ->
                    GameDockCard(
                        profile = profile,
                        iconDrawable = getAppIcon(profile.packageName),
                        onLaunch = { onLaunchGame(profile) },
                        onCustomize = { onCustomizeGame(profile) },
                        onRemove = { onRemoveGame(profile) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCommandBanner(
    isServiceActive: Boolean,
    connectedInputs: ConnectedInputSummary,
    lastKeyDiagnostic: String,
    totalKeysMapped: Int,
    onAddGameClick: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenPracticeArena: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.5.dp, HairlineBorder, RoundedCornerShape(24.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_arena),
            contentDescription = "FireKey TV Command Center",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xF20B0E14),
                            Color(0xD90E1420),
                            Color(0x99121927)
                        )
                    )
                )
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_firekey_logo),
                        contentDescription = "FireKey TV Logo",
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, BlazeOrange, RoundedCornerShape(14.dp))
                    )
                    Column {
                        Text(
                            text = "FIREKEY TV",
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White
                        )
                        Text(
                            text = "Emulator-Grade KeyMapper for Free Fire & Android TV Games",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                // Engine status pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isServiceActive) {
                        EmeraldActive.copy(alpha = 0.16f)
                    } else {
                        AmberWarning.copy(alpha = 0.18f)
                    },
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isServiceActive) EmeraldActive else AmberWarning
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (isServiceActive) EmeraldActive else AmberWarning)
                        )
                        Text(
                            text = if (isServiceActive) "KEYMAP ENGINE ON" else "ENGINE SETUP NEEDED",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isServiceActive) EmeraldActive else AmberWarning
                        )
                    }
                }
            }

            // Strict Single Active Input Mode Banner (Gamepad > Keyboard/Mouse > TV Remote)
            val activeMode = connectedInputs.activeInputMode
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                InputStatusChip(
                    icon = when (activeMode) {
                        com.example.data.ActiveInputMode.GAMEPAD -> Icons.Default.Gamepad
                        com.example.data.ActiveInputMode.KEYBOARD_MOUSE -> Icons.Default.Keyboard
                        com.example.data.ActiveInputMode.TV_REMOTE -> Icons.Default.Tv
                    },
                    label = "ACTIVE: ${activeMode.label.uppercase()}",
                    connected = true
                )
                Text(
                    text = when (activeMode) {
                        com.example.data.ActiveInputMode.GAMEPAD ->
                            "TV Remote disabled for gameplay (Gamepad priority)"
                        com.example.data.ActiveInputMode.KEYBOARD_MOUSE ->
                            "TV Remote disabled for gameplay • Press ESC/SHOP to buy guns"
                        com.example.data.ActiveInputMode.TV_REMOTE ->
                            "No Keyboard/Mouse/Gamepad detected — using TV Remote"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Primary Action Strip (D-pad focusable!)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TvActionButton(
                    label = "Add Game",
                    icon = Icons.Default.Add,
                    onClick = onAddGameClick,
                    isPrimary = true,
                    modifier = Modifier.testTag("add_game_button")
                )
                TvActionButton(
                    label = "Test Controls",
                    icon = Icons.Default.SportsEsports,
                    onClick = onOpenPracticeArena,
                    modifier = Modifier.testTag("practice_arena_button")
                )
                if (!isServiceActive) {
                    TvActionButton(
                        label = "Enable KeyMap Service",
                        icon = Icons.Default.SettingsAccessibility,
                        onClick = onOpenAccessibilitySettings,
                        accentColor = AmberWarning,
                        modifier = Modifier.testTag("enable_accessibility_button")
                    )
                    TvActionButton(
                        label = "Allow Restricted (TV 13+)",
                        icon = Icons.Default.VerifiedUser,
                        onClick = onOpenAppInfoSettings,
                        modifier = Modifier.testTag("open_app_info_button")
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldActive.copy(alpha = 0.12f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldActive.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = EmeraldActive,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Live • $lastKeyDiagnostic ($totalKeysMapped hits)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmeraldActive,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (!isServiceActive) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmberWarning.copy(alpha = 0.12f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Required on Android TV: Enable 'FireKey TV KeyMapper Engine' in Accessibility settings so WASD, Arrow Keys, Space, K (Fire) & L (Scope) work inside Free Fire. On Android 13+, tap 'Allow Restricted' first if Accessibility is greyed out.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFFE5B8),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InputStatusChip(
    icon: ImageVector,
    label: String,
    connected: Boolean
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (connected) ElectricCyan.copy(alpha = 0.14f) else GunmetalCard.copy(alpha = 0.7f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (connected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (connected) ElectricCyan else TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (connected) Color.White else TextSecondary
            )
        }
    }
}

@Composable
private fun GameDockCard(
    profile: GameKeyProfile,
    iconDrawable: Drawable?,
    onLaunch: () -> Unit,
    onCustomize: () -> Unit,
    onRemove: () -> Unit
) {
    val bindingsCount = PresetLibrary.deserializeBindings(profile.bindingsJson).count { it.enabled }

    TvFocusableCard(
        onClick = onLaunch,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("game_card_${profile.packageName}")
    ) { isFocused ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AppDrawableIcon(
                    drawable = iconDrawable,
                    contentDescription = profile.gameName,
                    fallbackLetter = profile.gameName,
                    modifier = Modifier.size(56.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.gameName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = profile.presetStyle.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isFocused) BlazeOrange else ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                KeycapBadge(
                    keyText = "$bindingsCount KEYS",
                    isHighlighted = isFocused
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TvActionButton(
                    label = "Play",
                    icon = Icons.Default.PlayArrow,
                    onClick = onLaunch,
                    isPrimary = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("play_game_button")
                )
                TvActionButton(
                    label = "Keys",
                    icon = Icons.Default.Tune,
                    onClick = onCustomize,
                    modifier = Modifier.testTag("customize_keys_button")
                )
                TvActionButton(
                    label = "",
                    icon = Icons.Default.DeleteOutline,
                    onClick = onRemove,
                    modifier = Modifier.testTag("remove_game_button")
                )
            }
        }
    }
}

@Composable
private fun EmptyGameDockCard(
    onAddGameClick: () -> Unit,
    onLoadFreeFireDemo: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = GunmetalCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SportsEsports,
                contentDescription = null,
                tint = BlazeOrange,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = "Your TV Game Dock is Empty",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )
            Text(
                text = "Click Add Game to select Free Fire or any sideloaded game on your TV. Emulator-style WASD & Mouse controls auto-load as soon as you open the game.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvActionButton(
                    label = "Add Game From TV",
                    icon = Icons.Default.Add,
                    onClick = onAddGameClick,
                    isPrimary = true,
                    modifier = Modifier.testTag("empty_add_game_button")
                )
                TvActionButton(
                    label = "Preview Free Fire Preset",
                    icon = Icons.Default.Tune,
                    onClick = onLoadFreeFireDemo,
                    modifier = Modifier.testTag("load_demo_button")
                )
            }
        }
    }
}
