package com.luminastream.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.roundToInt

private enum class SettingsRoute(val title: String, val breadcrumb: String?) {
    ROOT("Settings", null),

    // Level 2 — Feature Categories
    APPEARANCE("Appearance & UI", "Settings"),
    PLAYER("Playback & Player", "Settings"),
    TORRENT("Torrent & Privacy", "Settings"),
    SUBTITLES("Subtitles", "Settings"),
    AI_CATALOGS("AI & Catalogs", "Settings"),
    PERFORMANCE("Performance & Storage", "Settings"),
    PROFILES_BACKUP("Profiles & Backup", "Settings"),

    // Level 3 — Nested Sub-Settings
    APPEARANCE_COLORS("Colors & Density", "Settings › Appearance"),
    APPEARANCE_LAYOUT("Home & Card Layout", "Settings › Appearance"),
    APPEARANCE_MOTION("Navigation & Motion", "Settings › Appearance"),
    PLAYER_AUDIO("Audio & Buffering", "Settings › Playback"),
    PLAYER_GESTURES("Gestures & Controls", "Settings › Playback"),
    TORRENT_NETWORK("Bandwidth & Peers", "Settings › Torrent"),
    TORRENT_CACHE("Cache & Cleanup", "Settings › Torrent"),
    SUBTITLES_STYLE("Typography & Style", "Settings › Subtitles"),
    AI_KEYS("API Keys & Catalogs", "Settings › AI & Catalogs"),
    PERFORMANCE_CACHE("Storage & Cache", "Settings › Performance"),
    BACKUP_SYNC("Backup & History Sync", "Settings › Profiles")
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
    val routeStack = remember { mutableStateListOf(SettingsRoute.ROOT) }
    var navigatingForward by remember { mutableStateOf(true) }

    var tmdbInput by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
    var geminiInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var profileNameInput by remember(settings.profileName) { mutableStateOf(settings.profileName) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }

    val currentRoute = routeStack.lastOrNull() ?: SettingsRoute.ROOT

    fun push(route: SettingsRoute) {
        navigatingForward = true
        routeStack.add(route)
    }

    fun pop() {
        if (routeStack.size > 1) {
            navigatingForward = false
            routeStack.removeAt(routeStack.lastIndex)
        }
    }

    BackHandler(enabled = routeStack.size > 1) {
        pop()
    }

    val bottomPadding = if (settings.uiLayout.floatingGlassNavBar) 104.dp else 28.dp

    Column(modifier = Modifier.fillMaxSize()) {
        // Clean Top Bar with Back + Breadcrumb for nested levels
        SettingsHeaderBar(
            route = currentRoute,
            canGoBack = routeStack.size > 1,
            onBack = { pop() }
        )

        AnimatedContent(
            targetState = currentRoute,
            transitionSpec = {
                if (navigatingForward) {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 6 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 6 } + fadeOut())
                }
            },
            label = "settingsHierarchy"
        ) { route ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (route) {
                    SettingsRoute.ROOT -> {
                        // Active Profile Hero Card
                        item(key = "root_profile_card") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable { push(SettingsRoute.PROFILES_BACKUP) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        ProfileAvatarBadge(
                                            avatarId = activeUserProfile.avatarId,
                                            size = 50.dp,
                                            isLocked = activeUserProfile.isPinProtected
                                        )
                                        Column {
                                            Text(
                                                text = activeUserProfile.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (activeUserProfile.isPinProtected) "PIN Protected • Tap for backup" else "Active Profile • Tap for backup",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = onOpenProfiles,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text("Switch")
                                    }
                                }
                            }
                        }

                        // Group 1: Experience & Playback
                        item(key = "root_group_experience") {
                            SettingsSectionLabel("Experience & Media")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Palette,
                                    title = "Appearance & UI",
                                    subtitle = "${settings.themeMode.label} • ${if (settings.useDynamicColor) "Material You" else settings.accentPalette.label} • ${settings.uiLayout.posterCardStyle.label}",
                                    onClick = { push(SettingsRoute.APPEARANCE) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.PlayCircle,
                                    title = "Playback & Player",
                                    subtitle = "${settings.defaultAspectMode.label} • ${settings.defaultPlaybackSpeed}x • ${if (settings.preferSoftwareAudioDecoder) "FFmpeg Audio On" else "System Audio"}",
                                    onClick = { push(SettingsRoute.PLAYER) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Subtitles,
                                    title = "Subtitles",
                                    subtitle = "${settings.subtitleStyle.preferredLanguage.uppercase()} • ${settings.subtitleStyle.fontSizeSp.toInt()}sp • ${settings.subtitleStyle.textColor.label}",
                                    onClick = { push(SettingsRoute.SUBTITLES) }
                                )
                            }
                        }

                        // Group 2: Network, AI & System
                        item(key = "root_group_system") {
                            SettingsSectionLabel("Streaming, AI & System")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Hub,
                                    title = "Torrent & Privacy",
                                    subtitle = "${if (privacyStatus.vpnActive) "VPN Active" else "No VPN"} • ${settings.torrentSettings.maxConnections} max peers",
                                    onClick = { push(SettingsRoute.TORRENT) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = "AI & Catalogs",
                                    subtitle = "Mood: ${settings.preferredAiMood} • ${if (settings.tmdbApiKey.isNotBlank()) "TMDB Ready" else "Cinemeta"}",
                                    onClick = { push(SettingsRoute.AI_CATALOGS) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Speed,
                                    title = "Performance & Storage",
                                    subtitle = if (settings.lowEndLiteMode) "2GB RAM Lite Mode Active" else "Standard Performance • Cache Tools",
                                    onClick = { push(SettingsRoute.PERFORMANCE) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Person,
                                    title = "Profiles & Backup",
                                    subtitle = "Profile lock, JSON backup & watch history import",
                                    onClick = { push(SettingsRoute.PROFILES_BACKUP) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 2: APPEARANCE ====================
                    SettingsRoute.APPEARANCE -> {
                        item(key = "app_quick") {
                            SettingsSectionLabel("Theme")
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Theme Mode",
                                    options = ThemeMode.entries,
                                    selected = settings.themeMode,
                                    labelFor = { it.label },
                                    onSelect = { mode -> onUpdateSettings { it.copy(themeMode = mode) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "AMOLED Pure Black",
                                    subtitle = "True #000000 canvas in dark mode",
                                    checked = settings.amoledPureBlack,
                                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(amoledPureBlack = enabled) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Dynamic Color (Material You)",
                                    subtitle = "Match Android wallpaper colors",
                                    checked = settings.useDynamicColor,
                                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(useDynamicColor = enabled) } }
                                )
                            }
                        }
                        item(key = "app_more") {
                            SettingsSectionLabel("More Customization")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.ColorLens,
                                    title = "Colors & Density",
                                    subtitle = "${settings.accentPalette.label} • ${settings.uiDensity.label}",
                                    onClick = { push(SettingsRoute.APPEARANCE_COLORS) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.DashboardCustomize,
                                    title = "Home & Card Layout",
                                    subtitle = "${settings.uiLayout.heroStyle.label} • ${settings.uiLayout.posterCardStyle.label} • ${settings.uiLayout.posterCornerRadiusDp}dp corners",
                                    onClick = { push(SettingsRoute.APPEARANCE_LAYOUT) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Tune,
                                    title = "Navigation & Motion",
                                    subtitle = "${if (settings.uiLayout.floatingGlassNavBar) "Floating Bar" else "Docked Bar"} • ${settings.uiLayout.animationStyle.label}",
                                    onClick = { push(SettingsRoute.APPEARANCE_MOTION) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 3: APPEARANCE SUB-PAGES ====================
                    SettingsRoute.APPEARANCE_COLORS -> {
                        item(key = "app_colors_card") {
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Accent Color Palette",
                                    options = AccentPalette.entries,
                                    selected = if (!settings.useDynamicColor) settings.accentPalette else null,
                                    labelFor = { it.label },
                                    onSelect = { palette ->
                                        onUpdateSettings { it.copy(accentPalette = palette, useDynamicColor = false) }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Interface Density",
                                    options = UiDensity.entries,
                                    selected = settings.uiDensity,
                                    labelFor = { it.label },
                                    onSelect = { density -> onUpdateSettings { it.copy(uiDensity = density) } }
                                )
                            }
                        }
                    }

                    SettingsRoute.APPEARANCE_LAYOUT -> {
                        val ui = settings.uiLayout
                        item(key = "app_layout_hero") {
                            SettingsSectionLabel("Hero & Poster Style")
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Hero Banner Style",
                                    options = HeroBannerStyle.entries,
                                    selected = ui.heroStyle,
                                    labelFor = { it.label },
                                    onSelect = { style -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(heroStyle = style)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Auto-Scroll Hero Spotlight",
                                    subtitle = "Cycle featured movies & series automatically",
                                    checked = ui.heroAutoScroll,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(heroAutoScroll = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Poster Card Layout",
                                    options = PosterCardStyle.entries,
                                    selected = ui.posterCardStyle,
                                    labelFor = { it.label },
                                    onSelect = { style -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(posterCardStyle = style)) } }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Grid Columns",
                                    options = listOf(0, 2, 3, 4),
                                    selected = ui.gridColumns,
                                    labelFor = { if (it == 0) "Auto" else "$it Cols" },
                                    onSelect = { cols -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(gridColumns = cols)) } }
                                )
                                SettingsRowDivider()
                                SettingsSliderRow(
                                    title = "Poster Corner Radius",
                                    valueLabel = "${ui.posterCornerRadiusDp}dp",
                                    value = ui.posterCornerRadiusDp.toFloat(),
                                    valueRange = 4f..28f,
                                    onValueChange = { r -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(posterCornerRadiusDp = r.roundToInt())) } }
                                )
                            }
                        }
                        item(key = "app_layout_badges") {
                            SettingsSectionLabel("Card Details & Home Rows")
                            SettingsGroupContainer {
                                SettingsToggleRow(
                                    title = "Rating Badges",
                                    subtitle = "Show star score on posters",
                                    checked = ui.showRatingsOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showRatingsOnCards = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Movie / Series Tag",
                                    subtitle = "Label media type on cards",
                                    checked = ui.showTypeBadgeOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showTypeBadgeOnCards = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Watched Checkmarks",
                                    subtitle = "Show completed badge on watched titles",
                                    checked = ui.showWatchedBadgeOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showWatchedBadgeOnCards = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Titles Below Posters",
                                    subtitle = "Hide for a minimal poster-only wall",
                                    checked = ui.showTitlesBelowPosters,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showTitlesBelowPosters = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Continue Watching Row",
                                    subtitle = "Show resume cards on Home",
                                    checked = ui.showContinueWatchingRow,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showContinueWatchingRow = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "AI Recommended Row",
                                    subtitle = "Show personalized picks on Home",
                                    checked = ui.showAiRecommendedRow,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showAiRecommendedRow = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Open Cinema Row",
                                    subtitle = "Show built-in open-source films on Home",
                                    checked = ui.showOpenCinemaRow,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(showOpenCinemaRow = v)) } }
                                )
                            }
                        }
                    }

                    SettingsRoute.APPEARANCE_MOTION -> {
                        val ui = settings.uiLayout
                        item(key = "app_motion_card") {
                            SettingsGroupContainer {
                                SettingsToggleRow(
                                    title = "Floating Glass Navigation Bar",
                                    subtitle = "Rounded floating bottom navigation pill",
                                    checked = ui.floatingGlassNavBar,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(floatingGlassNavBar = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Always Show Nav Labels",
                                    subtitle = "Show tab labels under every icon",
                                    checked = ui.alwaysShowNavLabels,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(alwaysShowNavLabels = v)) } }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Animation Feel",
                                    options = AnimationStyle.entries,
                                    selected = ui.animationStyle,
                                    labelFor = { it.label },
                                    onSelect = { anim ->
                                        onUpdateSettings {
                                            it.copy(
                                                reduceAnimations = anim == AnimationStyle.REDUCED,
                                                uiLayout = it.uiLayout.copy(animationStyle = anim)
                                            )
                                        }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Card & Glass Depth",
                                    options = CardElevationLevel.entries,
                                    selected = ui.cardElevationLevel,
                                    labelFor = { it.label },
                                    onSelect = { level -> onUpdateSettings { it.copy(uiLayout = it.uiLayout.copy(cardElevationLevel = level)) } }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 2: PLAYBACK & PLAYER ====================
                    SettingsRoute.PLAYER -> {
                        item(key = "player_basics") {
                            SettingsSectionLabel("Defaults")
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Default Aspect Ratio",
                                    options = PlayerAspectMode.entries,
                                    selected = settings.defaultAspectMode,
                                    labelFor = { it.label },
                                    onSelect = { mode -> onUpdateSettings { it.copy(defaultAspectMode = mode) } }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Default Playback Speed",
                                    options = listOf(0.75f, 1.0f, 1.25f, 1.5f),
                                    selected = settings.defaultPlaybackSpeed,
                                    labelFor = { "${it}x" },
                                    onSelect = { spd -> onUpdateSettings { it.copy(defaultPlaybackSpeed = spd) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Auto-Play Next Episode",
                                    subtitle = "Advance automatically when an episode finishes",
                                    checked = settings.autoPlayNextEpisode,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoPlayNextEpisode = v) } }
                                )
                            }
                        }
                        item(key = "player_sub") {
                            SettingsSectionLabel("More Player Features")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Audiotrack,
                                    title = "Audio & Buffering",
                                    subtitle = "${if (settings.preferSoftwareAudioDecoder) "FFmpeg Audio" else "System"} • ${settings.bufferPreset.label}",
                                    onClick = { push(SettingsRoute.PLAYER_AUDIO) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.TouchApp,
                                    title = "Gestures & Controls",
                                    subtitle = "Double-tap ${settings.doubleTapSeekSeconds}s • Hold ${settings.holdSpeedMultiplier}x",
                                    onClick = { push(SettingsRoute.PLAYER_GESTURES) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 3: PLAYER SUB-PAGES ====================
                    SettingsRoute.PLAYER_AUDIO -> {
                        item(key = "player_audio_engine") {
                            SettingsSectionLabel("Audio Decoding & Boost")
                            SettingsGroupContainer {
                                SettingsToggleRow(
                                    title = "FFmpeg Universal Audio Decoder",
                                    subtitle = "Fixes silent video on AC-3, E-AC-3, DTS, TrueHD & MKV surround tracks",
                                    checked = settings.preferSoftwareAudioDecoder,
                                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(preferSoftwareAudioDecoder = enabled) } }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Preferred Audio Language",
                                    options = listOf("auto" to "Auto", "eng" to "English", "hin" to "Hindi", "spa" to "Spanish", "jpn" to "Japanese", "kor" to "Korean"),
                                    selected = listOf("auto" to "Auto", "eng" to "English", "hin" to "Hindi", "spa" to "Spanish", "jpn" to "Japanese", "kor" to "Korean")
                                        .firstOrNull { it.first == settings.preferredAudioLanguage },
                                    labelFor = { it.second },
                                    onSelect = { (code, _) -> onUpdateSettings { it.copy(preferredAudioLanguage = code) } }
                                )
                                SettingsRowDivider()
                                SettingsSliderRow(
                                    title = "Default Volume Boost",
                                    valueLabel = "+${settings.audioBoostPercent}%",
                                    value = settings.audioBoostPercent.toFloat(),
                                    valueRange = 0f..100f,
                                    onValueChange = { pct -> onUpdateSettings { it.copy(audioBoostPercent = pct.roundToInt()) } }
                                )
                            }
                        }
                        item(key = "player_buffering") {
                            SettingsSectionLabel("Buffering & Pre-warm")
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Buffer & Startup Profile",
                                    options = BufferPreset.entries,
                                    selected = settings.bufferPreset,
                                    labelFor = { it.label },
                                    onSelect = { preset -> onUpdateSettings { it.copy(bufferPreset = preset) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Pre-warm Top Stream Connection",
                                    subtitle = "Opens DNS/TLS socket before you tap Play",
                                    checked = settings.prewarmTopStream,
                                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(prewarmTopStream = enabled) } }
                                )
                                SettingsRowDivider()
                                Box(modifier = Modifier.padding(14.dp)) {
                                    FilledTonalButton(onClick = onClearVideoCache, modifier = Modifier.fillMaxWidth()) {
                                        Text("Clear Local Video Cache")
                                    }
                                }
                            }
                        }
                    }

                    SettingsRoute.PLAYER_GESTURES -> {
                        item(key = "player_gestures_card") {
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Double-Tap Skip Interval",
                                    options = listOf(5, 10, 15, 30),
                                    selected = settings.doubleTapSeekSeconds,
                                    labelFor = { "${it}s" },
                                    onSelect = { sec -> onUpdateSettings { it.copy(doubleTapSeekSeconds = sec) } }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Hold-to-Speed Multiplier",
                                    options = listOf(1.5f, 2.0f, 2.5f, 3.0f),
                                    selected = settings.holdSpeedMultiplier,
                                    labelFor = { "${it}x" },
                                    onSelect = { spd -> onUpdateSettings { it.copy(holdSpeedMultiplier = spd) } }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Auto-Hide Controls Delay",
                                    options = listOf(2, 4, 6, 8),
                                    selected = settings.controlsAutoHideSeconds,
                                    labelFor = { "${it}s" },
                                    onSelect = { sec -> onUpdateSettings { it.copy(controlsAutoHideSeconds = sec) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Brightness & Volume Swipes",
                                    subtitle = "Left vertical swipe for brightness, right for volume",
                                    checked = settings.enableBrightnessVolumeSwipes,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(enableBrightnessVolumeSwipes = v) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Horizontal Swipe to Seek",
                                    subtitle = "Drag left or right across video to scrub",
                                    checked = settings.enableHorizontalSeekSwipe,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(enableHorizontalSeekSwipe = v) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Torrent Stats HUD in Player",
                                    subtitle = "Show live P2P speed, peers & buffer percentage",
                                    checked = settings.showTorrentHudInPlayer,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showTorrentHudInPlayer = v) } }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 2: TORRENT & PRIVACY ====================
                    SettingsRoute.TORRENT -> {
                        val t = settings.torrentSettings
                        item(key = "torrent_vpn_banner") {
                            Surface(
                                color = if (privacyStatus.vpnActive) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = if (privacyStatus.vpnActive) "VPN Protected" else "No VPN Detected",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = privacyStatus.summary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    FilledTonalButton(onClick = onRefreshPrivacy) {
                                        Text("Check")
                                    }
                                }
                            }
                        }
                        item(key = "torrent_privacy_toggles") {
                            SettingsSectionLabel("Privacy & Source Priority")
                            SettingsGroupContainer {
                                SettingsToggleRow(
                                    title = "Warn Before P2P Without VPN",
                                    subtitle = "Ask before connecting to BitTorrent peers without VPN",
                                    checked = settings.requireVpnForP2p,
                                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(requireVpnForP2p = enabled) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Prioritize Direct HTTPS / Debrid",
                                    subtitle = "List direct streams above P2P torrents",
                                    checked = settings.preferDirectHttpsStreams,
                                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(preferDirectHttpsStreams = enabled) } }
                                )
                            }
                        }
                        item(key = "torrent_more") {
                            SettingsSectionLabel("Engine Sub-Settings")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Hub,
                                    title = "Bandwidth & Peers",
                                    subtitle = "Down: ${if (t.maxDownloadKbps == 0) "Unlimited" else "${t.maxDownloadKbps / 1024} MB/s"} • ${t.maxConnections} peers",
                                    onClick = { push(SettingsRoute.TORRENT_NETWORK) }
                                )
                                SettingsRowDivider()
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.CleaningServices,
                                    title = "Cache & Cleanup",
                                    subtitle = if (t.autoCleanCacheOnExit) "Auto-clean after playback" else "Keep downloaded pieces",
                                    onClick = { push(SettingsRoute.TORRENT_CACHE) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 3: TORRENT SUB-PAGES ====================
                    SettingsRoute.TORRENT_NETWORK -> {
                        val t = settings.torrentSettings
                        item(key = "torrent_net_card") {
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Max Download Speed",
                                    options = listOf(0 to "Unlimited", 2048 to "2 MB/s", 5120 to "5 MB/s", 10240 to "10 MB/s"),
                                    selected = listOf(0 to "Unlimited", 2048 to "2 MB/s", 5120 to "5 MB/s", 10240 to "10 MB/s")
                                        .firstOrNull { it.first == t.maxDownloadKbps },
                                    labelFor = { it.second },
                                    onSelect = { (kbps, _) ->
                                        onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(maxDownloadKbps = kbps)) }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Max Upload Speed",
                                    options = listOf(256 to "256 KB/s", 512 to "512 KB/s", 1024 to "1 MB/s", 0 to "Unlimited"),
                                    selected = listOf(256 to "256 KB/s", 512 to "512 KB/s", 1024 to "1 MB/s", 0 to "Unlimited")
                                        .firstOrNull { it.first == t.maxUploadKbps },
                                    labelFor = { it.second },
                                    onSelect = { (kbps, _) ->
                                        onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(maxUploadKbps = kbps)) }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Max Peer Connections",
                                    options = listOf(60, 120, 200, 300),
                                    selected = t.maxConnections,
                                    labelFor = { "$it peers" },
                                    onSelect = { conns ->
                                        onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(maxConnections = conns)) }
                                    }
                                )
                            }
                        }
                    }

                    SettingsRoute.TORRENT_CACHE -> {
                        val t = settings.torrentSettings
                        item(key = "torrent_cache_card") {
                            SettingsGroupContainer {
                                SettingsToggleRow(
                                    title = "Auto-Clean Files After Playback",
                                    subtitle = "Deletes temporary downloaded video pieces when exiting the player",
                                    checked = t.autoCleanCacheOnExit,
                                    onCheckedChange = { v ->
                                        onUpdateSettings { it.copy(torrentSettings = it.torrentSettings.copy(autoCleanCacheOnExit = v)) }
                                    }
                                )
                                SettingsRowDivider()
                                Box(modifier = Modifier.padding(14.dp)) {
                                    FilledTonalButton(onClick = onClearTorrentCache, modifier = Modifier.fillMaxWidth()) {
                                        Text("Clear All Cached Torrent Files")
                                    }
                                }
                            }
                        }
                    }

                    // ==================== LEVEL 2: SUBTITLES ====================
                    SettingsRoute.SUBTITLES -> {
                        val sub = settings.subtitleStyle
                        item(key = "sub_preview") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF0E1117)),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Surface(
                                    color = Color.Black.copy(alpha = sub.backgroundOpacity.coerceIn(0f, 0.9f)),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.padding(bottom = (sub.bottomPaddingFraction * 90f).dp.coerceIn(8.dp, 28.dp))
                                ) {
                                    Text(
                                        text = "Live subtitle preview text",
                                        color = Color(sub.textColor.argb),
                                        fontSize = sub.fontSizeSp.coerceIn(14f, 26f).sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        item(key = "sub_defaults") {
                            SettingsSectionLabel("Defaults")
                            SettingsGroupContainer {
                                SettingsToggleRow(
                                    title = "Enable Subtitles by Default",
                                    subtitle = "Automatically display captions when available",
                                    checked = sub.enabledByDefault,
                                    onCheckedChange = { v ->
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(enabledByDefault = v)) }
                                    }
                                )
                                SettingsRowDivider()
                                val langs = listOf("eng" to "English", "hin" to "Hindi", "spa" to "Spanish", "fre" to "French", "ger" to "German", "jpn" to "Japanese", "kor" to "Korean")
                                SettingsChipSelectorRow(
                                    title = "Preferred Language",
                                    options = langs,
                                    selected = langs.firstOrNull { it.first == sub.preferredLanguage },
                                    labelFor = { it.second },
                                    onSelect = { (code, _) ->
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(preferredLanguage = code)) }
                                    }
                                )
                            }
                        }
                        item(key = "sub_more") {
                            SettingsSectionLabel("Appearance")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.TextFields,
                                    title = "Typography & Style",
                                    subtitle = "${sub.fontSizeSp.toInt()}sp • ${sub.textColor.label} • ${sub.edgeStyle.label}",
                                    onClick = { push(SettingsRoute.SUBTITLES_STYLE) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 3: SUBTITLES STYLE ====================
                    SettingsRoute.SUBTITLES_STYLE -> {
                        val sub = settings.subtitleStyle
                        item(key = "sub_style_card") {
                            SettingsGroupContainer {
                                SettingsSliderRow(
                                    title = "Font Size",
                                    valueLabel = "${sub.fontSizeSp.toInt()}sp",
                                    value = sub.fontSizeSp,
                                    valueRange = 14f..34f,
                                    onValueChange = { size ->
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(fontSizeSp = size)) }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Text Color",
                                    options = SubtitleTextColor.entries,
                                    selected = sub.textColor,
                                    labelFor = { it.label },
                                    onSelect = { colorOpt ->
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(textColor = colorOpt)) }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsChipSelectorRow(
                                    title = "Edge Style",
                                    options = SubtitleEdgeStyle.entries,
                                    selected = sub.edgeStyle,
                                    labelFor = { it.label },
                                    onSelect = { edge ->
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(edgeStyle = edge)) }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsSliderRow(
                                    title = "Background Opacity",
                                    valueLabel = "${(sub.backgroundOpacity * 100).roundToInt()}%",
                                    value = sub.backgroundOpacity,
                                    valueRange = 0f..0.9f,
                                    onValueChange = { op ->
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(backgroundOpacity = op)) }
                                    }
                                )
                                SettingsRowDivider()
                                SettingsSliderRow(
                                    title = "Bottom Position",
                                    valueLabel = "${(sub.bottomPaddingFraction * 100).roundToInt()}%",
                                    value = sub.bottomPaddingFraction,
                                    valueRange = 0.03f..0.25f,
                                    onValueChange = { pad ->
                                        onUpdateSettings { it.copy(subtitleStyle = it.subtitleStyle.copy(bottomPaddingFraction = pad)) }
                                    }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 2: AI & CATALOGS ====================
                    SettingsRoute.AI_CATALOGS -> {
                        item(key = "ai_mood_card") {
                            SettingsSectionLabel("Recommendations")
                            SettingsGroupContainer {
                                SettingsChipSelectorRow(
                                    title = "Default AI Mood",
                                    options = AiMoodCatalog.presets,
                                    selected = AiMoodCatalog.presets.firstOrNull { it.id == settings.preferredAiMood },
                                    labelFor = { it.label },
                                    onSelect = { preset -> onUpdateSettings { it.copy(preferredAiMood = preset.id) } }
                                )
                            }
                        }
                        item(key = "ai_more") {
                            SettingsSectionLabel("Integrations")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Key,
                                    title = "API Keys & Catalogs",
                                    subtitle = "Gemini: ${if (settings.geminiApiKey.isNotBlank()) "Configured" else "Optional"} • TMDB: ${if (settings.tmdbApiKey.isNotBlank()) "Configured" else "Optional"}",
                                    onClick = { push(SettingsRoute.AI_KEYS) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 3: AI & TMDB KEYS ====================
                    SettingsRoute.AI_KEYS -> {
                        item(key = "ai_keys_gemini") {
                            SettingsSectionLabel("Gemini AI (Optional)")
                            SettingsGroupContainer {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Add a Google Gemini API key for natural-language AI recommendations. Works offline without a key too.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = geminiInput,
                                        onValueChange = { geminiInput = it },
                                        label = { Text("Gemini API Key") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            onUpdateSettings { it.copy(geminiApiKey = geminiInput.trim()) }
                                            onShowMessage("Gemini AI key saved")
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Save Gemini Key")
                                    }
                                }
                            }
                        }
                        item(key = "ai_keys_tmdb") {
                            SettingsSectionLabel("TMDB Catalogs (Optional)")
                            SettingsGroupContainer {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Add a free TMDB v3 API key to unlock TMDB Trending, Popular, Multi-Search, and full Season/Episode info.",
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
                                    Button(
                                        onClick = {
                                            onUpdateSettings { it.copy(tmdbApiKey = tmdbInput.trim()) }
                                            onShowMessage("TMDB API key saved. Refresh Home to load TMDB catalogs.")
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Save TMDB Key")
                                    }
                                }
                            }
                        }
                    }

                    // ==================== LEVEL 2: PERFORMANCE & STORAGE ====================
                    SettingsRoute.PERFORMANCE -> {
                        item(key = "perf_toggles") {
                            SettingsSectionLabel("Optimization")
                            SettingsGroupContainer {
                                SettingsToggleRow(
                                    title = "Low-End Lite Mode (2GB RAM)",
                                    subtitle = "8MB player RAM cap, lower-res posters, minimal overdraw",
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
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Cap Adaptive Streams to 720p",
                                    subtitle = "Prevents budget GPUs from stuttering on 4K/1080p60 HLS/DASH",
                                    checked = settings.capAdaptiveTo720p,
                                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(capAdaptiveTo720p = enabled) } }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Reduce Screen Transitions",
                                    subtitle = "Instant screen switching with minimal motion",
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
                            }
                        }
                        item(key = "perf_more") {
                            SettingsSectionLabel("Storage")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.CleaningServices,
                                    title = "Storage & Cache Manager",
                                    subtitle = "Clear poster images, video chunks, or torrent cache",
                                    onClick = { push(SettingsRoute.PERFORMANCE_CACHE) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 3: STORAGE & CACHE ====================
                    SettingsRoute.PERFORMANCE_CACHE -> {
                        item(key = "perf_cache_actions") {
                            SettingsGroupContainer {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Free up temporary disk space without losing your library, watch history, or addons.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FilledTonalButton(onClick = onClearImageCache, modifier = Modifier.fillMaxWidth()) {
                                        Text("Clear Poster Image Cache")
                                    }
                                    FilledTonalButton(onClick = onClearVideoCache, modifier = Modifier.fillMaxWidth()) {
                                        Text("Clear Local Video Cache")
                                    }
                                    FilledTonalButton(onClick = onClearTorrentCache, modifier = Modifier.fillMaxWidth()) {
                                        Text("Clear Torrent Stream Cache")
                                    }
                                }
                            }
                        }
                    }

                    // ==================== LEVEL 2: PROFILES & BACKUP ====================
                    SettingsRoute.PROFILES_BACKUP -> {
                        item(key = "prof_manage") {
                            SettingsSectionLabel("Active Profile")
                            SettingsGroupContainer {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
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
                                                size = 46.dp,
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
                                    OutlinedTextField(
                                        value = profileNameInput,
                                        onValueChange = { profileNameInput = it },
                                        label = { Text("Display Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            onUpdateSettings { it.copy(profileName = profileNameInput.ifBlank { "Guest" }) }
                                            onShowMessage("Profile name updated")
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Save Display Name")
                                    }
                                }
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    title = "Show 'Who's Watching?' on Launch",
                                    subtitle = "Open profile picker whenever LuminaStream starts",
                                    checked = askProfileOnLaunch,
                                    onCheckedChange = onToggleAskProfileOnLaunch
                                )
                            }
                        }
                        item(key = "prof_more") {
                            SettingsSectionLabel("Data & Sync")
                            SettingsGroupContainer {
                                SettingsDrillDownRow(
                                    icon = Icons.Rounded.Backup,
                                    title = "Backup & Watch History Sync",
                                    subtitle = "Export JSON backup or import Stremio / Trakt history",
                                    onClick = { push(SettingsRoute.BACKUP_SYNC) }
                                )
                            }
                        }
                    }

                    // ==================== LEVEL 3: BACKUP & SYNC ====================
                    SettingsRoute.BACKUP_SYNC -> {
                        item(key = "backup_sync_card") {
                            SettingsGroupContainer {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Export your complete LuminaStream profile JSON to move across devices, or import a LuminaStream / Stremio / Trakt watch-history JSON export.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            onExportProfile { exported ->
                                                clipboard.setText(AnnotatedString(exported))
                                                onShowMessage("Profile JSON copied to clipboard")
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Copy Backup JSON to Clipboard")
                                    }
                                    Button(
                                        onClick = { showImportDialog = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Import Profile or Watch History")
                                    }
                                }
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
private fun SettingsHeaderBar(
    route: SettingsRoute,
    canGoBack: Boolean,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (canGoBack) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
        } else {
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            route.breadcrumb?.let { crumb ->
                Text(
                    text = crumb,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = route.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsGroupContainer(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
    )
}

@Composable
private fun SettingsDrillDownRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            shape = CircleShape,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> SettingsChipSelectorRow(
    title: String,
    options: List<T>,
    selected: T?,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options) { item ->
                FilterChip(
                    selected = selected == item,
                    onClick = { onSelect(item) },
                    label = { Text(labelFor(item)) }
                )
            }
        }
    }
}

@Composable
private fun SettingsSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
