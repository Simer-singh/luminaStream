package com.luminastream.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.luminastream.app.data.model.AccentPalette
import com.luminastream.app.data.model.AnimationStyle
import com.luminastream.app.data.model.AppSettings
import com.luminastream.app.data.model.BufferPreset
import com.luminastream.app.data.model.CardElevationLevel
import com.luminastream.app.data.model.HeroBannerStyle
import com.luminastream.app.data.model.PlayerAspectMode
import com.luminastream.app.data.model.PosterCardStyle
import com.luminastream.app.data.model.SubtitleEdgeStyle
import com.luminastream.app.data.model.SubtitleTextColor
import com.luminastream.app.data.model.ThemeMode
import com.luminastream.app.data.model.UiDensity
import com.luminastream.app.data.model.UserProfile
import com.luminastream.app.data.network.AiMoodCatalog
import com.luminastream.app.data.network.PrivacyStatus
import com.luminastream.app.ui.components.ProfileAvatarBadge

private enum class SettingsCategory(val label: String) {
    ALL("All"),
    PROFILES("Profiles"),
    THEME("Theme"),
    UI("UI & Layout"),
    PLAYER("Player"),
    TORRENT("Torrent"),
    SUBTITLES("Subtitles"),
    AI("AI & Catalogs"),
    PERFORMANCE("Performance"),
    BACKUP("Backup")
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    activeUserProfile: UserProfile,
    askProfileOnLaunch: Boolean,
    onOpenProfiles: () -> Unit,
    onToggleAskProfileOnLaunch: (Boolean) -> Unit,
    onClearVideoCache: () -> Unit,
    onClearTorrentCache: () -> Unit,
    onClearImageCache: () -> Unit,
    privacyStatus: PrivacyStatus,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRefreshPrivacy: () -> Unit,
    onExportProfile: ((String) -> Unit) -> Unit,
    onImportProfile: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedCategory by remember { mutableStateOf(SettingsCategory.ALL) }
    var tmdbInput by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
    var geminiInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var profileNameInput by remember(settings.profileName) { mutableStateOf(settings.profileName) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }

    fun show(cat: SettingsCategory): Boolean = selectedCategory == SettingsCategory.ALL || selectedCategory == cat

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Settings & Customization", style = MaterialTheme.typography.headlineSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SettingsCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = if (settings.uiLayout.floatingGlassNavBar) 104.dp else 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Profiles & PIN Security
            if (show(SettingsCategory.PROFILES)) {
                item(key = "cat_profiles") {
                    AnimatedSettingsCard(title = "Profiles & Who's Watching") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ProfileAvatarBadge(
                                    avatarId = activeUserProfile.avatarId,
                                    size = 48.dp,
                                    isLocked = activeUserProfile.isPinProtected
                                )
                                Column {
                                    Text(activeUserProfile.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (activeUserProfile.isPinProtected) "4-Digit PIN Protected" else "No PIN Lock",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Button(onClick = onOpenProfiles) {
                                Text("Switch / Edit")
                            }
                        }
                        SettingsToggleRow(
                            title = "Show 'Who's Watching?' on App Open",
                            subtitle = "Always open the profile selector screen when launching LuminaStream",
                            checked = askProfileOnLaunch,
                            onCheckedChange = onToggleAskProfileOnLaunch
                        )
                    }
                }
            }

            // 2. Theme & Appearance
            if (show(SettingsCategory.THEME)) {
                item(key = "cat_theme") {
                    AnimatedSettingsCard(title = "Theme & Appearance") {
                        Text("Theme Mode", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        SettingsToggleRow(
                            title = "Dynamic Color (Material You)",
                            subtitle = "Adapt app colors to your Android wallpaper",
                            checked = settings.useDynamicColor,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(useDynamicColor = enabled) } }
                        )
                        SettingsToggleRow(
                            title = "AMOLED Pure Black",
                            subtitle = "True #000000 background in dark mode",
                            checked = settings.amoledPureBlack,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(amoledPureBlack = enabled) } }
                        )
                        Text("Accent Color Palette", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AccentPalette.entries) { palette ->
                                FilterChip(
                                    selected = settings.accentPalette == palette && !settings.useDynamicColor,
                                    onClick = { onUpdateSettings { it.copy(accentPalette = palette, useDynamicColor = false) } },
                                    label = { Text(palette.label) }
                                )
                            }
                        }
                        Text("Interface Density", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UiDensity.entries.forEach { density ->
                                FilterChip(
                                    selected = settings.uiDensity == density,
                                    onClick = { onUpdateSettings { it.copy(uiDensity = density) } },
                                    label = { Text(density.label) }
                                )
                            }
                        }
                    }
                }
            }

            // 3. UI & Layout Customization
            if (show(SettingsCategory.UI)) {
                item(key = "cat_ui") {
                    val ui = settings.uiLayout
                    AnimatedSettingsCard(title = "UI, Layout & Animations") {
                        Text("Hero Banner Style", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(HeroBannerStyle.entries) { style ->
                                FilterChip(
                                    selected = ui.heroStyle == style,
                                    onClick = { onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(heroStyle = style)) } },
                                    label = { Text(style.label) }
                                )
                            }
                        }
                        SettingsToggleRow(
                            title = "Auto-Scroll Hero Spotlight",
                            subtitle = "Smoothly cycle through featured movies & series",
                            checked = ui.heroAutoScroll,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(heroAutoScroll = v)) } }
                        )
                        Text("Poster Card Layout", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PosterCardStyle.entries) { cardStyle ->
                                FilterChip(
                                    selected = ui.posterCardStyle == cardStyle,
                                    onClick = { onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(posterCardStyle = cardStyle)) } },
                                    label = { Text(cardStyle.label) }
                                )
                            }
                        }
                        Text("Grid Columns (${if (ui.gridColumns == 0) "Auto" else "${ui.gridColumns} Columns"})", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Auto", 2 to "2", 3 to "3", 4 to "4").forEach { (cols, label) ->
                                FilterChip(
                                    selected = ui.gridColumns == cols,
                                    onClick = { onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(gridColumns = cols)) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Text("Poster Corner Radius (${ui.posterCornerRadiusDp}dp)", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = ui.posterCornerRadiusDp.toFloat(),
                            onValueChange = { r ->
                                onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(posterCornerRadiusDp = r.toInt())) }
                            },
                            valueRange = 4f..28f
                        )
                        Text("Animation Feel", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AnimationStyle.entries) { anim ->
                                FilterChip(
                                    selected = ui.animationStyle == anim,
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(
                                                reduceAnimations = anim == AnimationStyle.REDUCED,
                                                uiLayout = it.uiLayout.copy(animationStyle = anim)
                                            )
                                        }
                                    },
                                    label = { Text(anim.label) }
                                )
                            }
                        }
                        Text("Card & Glass Depth", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardElevationLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = ui.cardElevationLevel == level,
                                    onClick = { onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(cardElevationLevel = level)) } },
                                    label = { Text(level.label) }
                                )
                            }
                        }
                        HorizontalDivider()
                        SettingsToggleRow(
                            title = "Floating Glass Navigation Bar",
                            subtitle = "Rounded floating pill bottom bar",
                            checked = ui.floatingGlassNavBar,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(floatingGlassNavBar = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Always Show Nav Labels",
                            subtitle = "Display text under every tab icon in the navigation bar",
                            checked = ui.alwaysShowNavLabels,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(alwaysShowNavLabels = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Show Rating Badges on Posters",
                            subtitle = "Display star score overlay on cards",
                            checked = ui.showRatingsOnCards,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showRatingsOnCards = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Show Movie / Series Type Badge",
                            subtitle = "Label Movie or Series on cards",
                            checked = ui.showTypeBadgeOnCards,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showTypeBadgeOnCards = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Show Watched Checkmarks",
                            subtitle = "Display watched icon badge on completed posters",
                            checked = ui.showWatchedBadgeOnCards,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showWatchedBadgeOnCards = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Show Titles Below Posters",
                            subtitle = "Turn off for a pure edge-to-edge poster wall",
                            checked = ui.showTitlesBelowPosters,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showTitlesBelowPosters = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Show Continue Watching Row",
                            subtitle = "Display resume cards on Home",
                            checked = ui.showContinueWatchingRow,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showContinueWatchingRow = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Show AI Recommended Row on Home",
                            subtitle = "Display personalized AI picks carousel on Home",
                            checked = ui.showAiRecommendedRow,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showAiRecommendedRow = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Show Instant Play Open Cinema",
                            subtitle = "Include built-in open-source movies on Home",
                            checked = ui.showOpenCinemaRow,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showOpenCinemaRow = v)) } }
                        )
                    }
                }
            }

            // 4. Player & Gestures Customization
            if (show(SettingsCategory.PLAYER)) {
                item(key = "cat_player") {
                    AnimatedSettingsCard(title = "Video Player & Gestures") {
                        Text("Default Aspect Ratio", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlayerAspectMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.defaultAspectMode == mode,
                                    onClick = { onUpdateSettings { it.copy(defaultAspectMode = mode) } },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        Text("Default Playback Speed", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                                FilterChip(
                                    selected = settings.defaultPlaybackSpeed == spd,
                                    onClick = { onUpdateSettings { it.copy(defaultPlaybackSpeed = spd) } },
                                    label = { Text("${spd}x") }
                                )
                            }
                        }
                        Text("Double-Tap Skip Interval", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                FilterChip(
                                    selected = settings.doubleTapSeekSeconds == sec,
                                    onClick = { onUpdateSettings { it.copy(doubleTapSeekSeconds = sec) } },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }
                        Text("Hold-to-Speed Multiplier", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                                FilterChip(
                                    selected = settings.holdSpeedMultiplier == spd,
                                    onClick = { onUpdateSettings { it.copy(holdSpeedMultiplier = spd) } },
                                    label = { Text("${spd}x") }
                                )
                            }
                        }
                        Text("Auto-Hide Controls Delay (${settings.controlsAutoHideSeconds}s)", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 4, 6, 8).forEach { sec ->
                                FilterChip(
                                    selected = settings.controlsAutoHideSeconds == sec,
                                    onClick = { onUpdateSettings { it.copy(controlsAutoHideSeconds = sec) } },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }
                        HorizontalDivider()
                        SettingsToggleRow(
                            title = "Brightness & Volume Vertical Swipes",
                            subtitle = "Swipe left side up/down for brightness, right side for volume",
                            checked = settings.enableBrightnessVolumeSwipes,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(enableBrightnessVolumeSwipes = v) } }
                        )
                        SettingsToggleRow(
                            title = "Horizontal Swipe to Seek",
                            subtitle = "Drag horizontally across video to scrub timeline",
                            checked = settings.enableHorizontalSeekSwipe,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(enableHorizontalSeekSwipe = v) } }
                        )
                        SettingsToggleRow(
                            title = "Show Torrent Stats HUD in Player",
                            subtitle = "Display P2P speed, peers & buffer progress during magnet playback",
                            checked = settings.showTorrentHudInPlayer,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showTorrentHudInPlayer = v) } }
                        )
                        SettingsToggleRow(
                            title = "Auto-Play Next Episode",
                            subtitle = "Automatically advance when a series episode finishes",
                            checked = settings.autoPlayNextEpisode,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoPlayNextEpisode = v) } }
                        )
                        Text("Buffer & Startup Profile", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BufferPreset.entries) { preset ->
                                FilterChip(
                                    selected = settings.bufferPreset == preset,
                                    onClick = { onUpdateSettings { it.copy(bufferPreset = preset) } },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        SettingsToggleRow(
                            title = "Pre-warm Top Stream Connection",
                            subtitle = "Opens DNS/TLS socket before you tap Play for fast startup",
                            checked = settings.prewarmTopStream,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(prewarmTopStream = enabled) } }
                        )
                        FilledTonalButton(onClick = onClearVideoCache) {
                            Text("Clear Local Video Cache")
                        }
                    }
                }
            }

            // 5. Torrent Engine & Privacy
            if (show(SettingsCategory.TORRENT)) {
                item(key = "cat_torrent") {
                    val t = settings.torrentSettings
                    AnimatedSettingsCard(title = "Built-in Torrent Player & Privacy") {
                        Text(
                            text = "VPN Status: ${privacyStatus.summary}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (privacyStatus.vpnActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(onClick = onRefreshPrivacy) {
                            Text("Re-check VPN Status")
                        }
                        HorizontalDivider()
                        Text("Max Download Speed", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(0 to "Unlimited", 2048 to "2 MB/s", 5120 to "5 MB/s", 10240 to "10 MB/s")) { (kbps, label) ->
                                FilterChip(
                                    selected = t.maxDownloadKbps == kbps,
                                    onClick = { onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(maxDownloadKbps = kbps)) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Text("Max Upload Speed", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(256 to "256 KB/s", 512 to "512 KB/s", 1024 to "1 MB/s", 0 to "Unlimited")) { (kbps, label) ->
                                FilterChip(
                                    selected = t.maxUploadKbps == kbps,
                                    onClick = { onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(maxUploadKbps = kbps)) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Text("Max Peer Connections (${t.maxConnections})", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(60, 120, 200, 300).forEach { conns ->
                                FilterChip(
                                    selected = t.maxConnections == conns,
                                    onClick = { onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(maxConnections = conns)) } },
                                    label = { Text("$conns") }
                                )
                            }
                        }
                        SettingsToggleRow(
                            title = "Auto-Clean Torrent Files After Playback",
                            subtitle = "Removes temporary downloaded video pieces when exiting the player",
                            checked = t.autoCleanCacheOnExit,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(autoCleanCacheOnExit = v)) } }
                        )
                        SettingsToggleRow(
                            title = "Warn Before P2P Magnet Without VPN",
                            subtitle = "Show an IP leak confirmation prompt if no VPN is active",
                            checked = settings.requireVpnForP2p,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(requireVpnForP2p = enabled) } }
                        )
                        SettingsToggleRow(
                            title = "Prioritize Direct HTTPS / Debrid Streams",
                            subtitle = "Lists HTTPS & HLS streams above P2P magnets",
                            checked = settings.preferDirectHttpsStreams,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(preferDirectHttpsStreams = enabled) } }
                        )
                        FilledTonalButton(onClick = onClearTorrentCache) {
                            Text("Clear Torrent Stream Cache")
                        }
                    }
                }
            }

            // 6. Subtitles Customization
            if (show(SettingsCategory.SUBTITLES)) {
                item(key = "cat_subtitles") {
                    val sub = settings.subtitleStyle
                    AnimatedSettingsCard(title = "Subtitles Style & Defaults") {
                        SettingsToggleRow(
                            title = "Enable Subtitles by Default",
                            subtitle = "Automatically show subtitles when available",
                            checked = sub.enabledByDefault,
                            onCheckedChange = { v ->
                                onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(enabledByDefault = v)) }
                            }
                        )
                        Text("Preferred Language", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("eng" to "English", "hin" to "Hindi", "spa" to "Spanish", "fre" to "French", "ger" to "German", "jpn" to "Japanese", "kor" to "Korean")) { (code, label) ->
                                FilterChip(
                                    selected = sub.preferredLanguage == code,
                                    onClick = { onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(preferredLanguage = code)) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Text("Font Size (${sub.fontSizeSp.toInt()}sp)", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = sub.fontSizeSp,
                            onValueChange = { size ->
                                onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(fontSizeSp = size)) }
                            },
                            valueRange = 14f..34f
                        )
                        Text("Text Color", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(SubtitleTextColor.entries) { colorOpt ->
                                FilterChip(
                                    selected = sub.textColor == colorOpt,
                                    onClick = {
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(textColor = colorOpt)) }
                                    },
                                    label = { Text(colorOpt.label) }
                                )
                            }
                        }
                        Text("Edge Style", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SubtitleEdgeStyle.entries.forEach { edge ->
                                FilterChip(
                                    selected = sub.edgeStyle == edge,
                                    onClick = {
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(edgeStyle = edge)) }
                                    },
                                    label = { Text(edge.label) }
                                )
                            }
                        }
                        Text("Background Opacity (${(sub.backgroundOpacity * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = sub.backgroundOpacity,
                            onValueChange = { op ->
                                onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(backgroundOpacity = op)) }
                            },
                            valueRange = 0f..0.9f
                        )
                        Text("Bottom Position (${(sub.bottomPaddingFraction * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = sub.bottomPaddingFraction,
                            onValueChange = { pad ->
                                onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(bottomPaddingFraction = pad)) }
                            },
                            valueRange = 0.03f..0.25f
                        )
                    }
                }
            }

            // 7. AI & Catalogs
            if (show(SettingsCategory.AI)) {
                item(key = "cat_ai") {
                    AnimatedSettingsCard(title = "AI Recommendations & Catalogs") {
                        Text("Default AI Mood", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AiMoodCatalog.presets) { preset ->
                                FilterChip(
                                    selected = settings.preferredAiMood == preset.id,
                                    onClick = { onUpdateSettings { it.copy(preferredAiMood = preset.id) } },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        HorizontalDivider()
                        Text(
                            text = "Optional: Add a free Google Gemini API key to power AI Picks with live natural-language recommendations. Works offline/without a key too.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = geminiInput,
                            onValueChange = { geminiInput = it },
                            label = { Text("Gemini API Key (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            onUpdateSettings { it.copy(geminiApiKey = geminiInput.trim()) }
                            onShowMessage("Gemini AI key saved")
                        }) {
                            Text("Save Gemini Key")
                        }
                        HorizontalDivider()
                        Text(
                            text = "Optional: Add your free TMDB v3 API key to enable TMDB Trending, Popular, Search, and Season/Episode info.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = tmdbInput,
                            onValueChange = { tmdbInput = it },
                            label = { Text("TMDB API Key (v3)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            onUpdateSettings { it.copy(tmdbApiKey = tmdbInput.trim()) }
                            onShowMessage("TMDB API key saved. Refresh Home to load TMDB catalogs.")
                        }) {
                            Text("Save TMDB Key")
                        }
                    }
                }
            }

            // 8. Low-End & Device Performance
            if (show(SettingsCategory.PERFORMANCE)) {
                item(key = "cat_perf") {
                    AnimatedSettingsCard(title = "Device Performance & Cache") {
                        Text(
                            text = "Tuned for smooth playback on any Android device, including 2GB RAM phones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingsToggleRow(
                            title = "Low-End Lite Mode (2GB RAM)",
                            subtitle = "Uses 8MB ExoPlayer RAM cap, lower-res posters, and zero shadow overdraw",
                            checked = settings.lowEndLiteMode,
                            onCheckedChange = { enabled ->
                                onUpdateSettings {
                                    it.copy(
                                        lowEndLiteMode = enabled,
                                        reduceAnimations = enabled,
                                        capAdaptiveTo720p = enabled,
                                        bufferPreset = if (enabled) BufferPreset.LOW_RAM_LITE else BufferPreset.ULTRA_FAST,
                                        uiLayout = it.uiLayout.copy(
                                            animationStyle = if (enabled) AnimationStyle.REDUCED else AnimationStyle.FLUID
                                        )
                                    )
                                }
                            }
                        )
                        SettingsToggleRow(
                            title = "Cap Adaptive Streams to 720p",
                            subtitle = "Prevents budget GPUs from stuttering on 4K/1080p60 HLS/DASH",
                            checked = settings.capAdaptiveTo720p,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(capAdaptiveTo720p = enabled) } }
                        )
                        SettingsToggleRow(
                            title = "Reduce Screen Transitions",
                            subtitle = "Instant tab & screen switching with minimal motion",
                            checked = settings.reduceAnimations,
                            onCheckedChange = { enabled ->
                                onUpdateSettings {
                                    it.copy(
                                        reduceAnimations = enabled,
                                        uiLayout = it.uiLayout.copy(
                                            animationStyle = if (enabled) AnimationStyle.REDUCED else AnimationStyle.FLUID
                                        )
                                    )
                                }
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(onClick = onClearImageCache, modifier = Modifier.weight(1f)) {
                                Text("Clear Poster Cache")
                            }
                            FilledTonalButton(onClick = onClearVideoCache, modifier = Modifier.weight(1f)) {
                                Text("Clear Video Cache")
                            }
                        }
                    }
                }
            }

            // 9. Profile Backup & Watch History Import
            if (show(SettingsCategory.BACKUP)) {
                item(key = "cat_backup") {
                    AnimatedSettingsCard(title = "Profile Backup & Import") {
                        OutlinedTextField(
                            value = profileNameInput,
                            onValueChange = { profileNameInput = it },
                            label = { Text("Profile Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilledTonalButton(onClick = {
                            onUpdateSettings { it.copy(profileName = profileNameInput.ifBlank { "Guest" }) }
                            onShowMessage("Profile name updated")
                        }) {
                            Text("Save Name")
                        }
                        HorizontalDivider()
                        Text(
                            text = "Export your profile JSON to sync across devices, or import a LuminaStream / Stremio / Trakt watch-history JSON export.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    onExportProfile { exported ->
                                        clipboard.setText(AnnotatedString(exported))
                                        onShowMessage("Profile JSON copied to clipboard")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Copy Backup JSON")
                            }
                            Button(
                                onClick = { showImportDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Import History")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Profile or Watch History") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste LuminaStream profile JSON or a Stremio / Trakt watch-history JSON array.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = importJsonInput,
                        onValueChange = { importJsonInput = it },
                        minLines = 4,
                        maxLines = 8,
                        label = { Text("JSON Data") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (importJsonInput.isNotBlank()) {
                            onImportProfile(importJsonInput)
                            importJsonInput = ""
                            showImportDialog = false
                        }
                    }
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AnimatedSettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                content()
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
