package com.luminastream.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.luminastream.app.data.model.AnimationStyle
import com.luminastream.app.data.model.CardElevationLevel
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.ui.MainViewModel
import com.luminastream.app.ui.components.PosterQuickActionsSheet
import com.luminastream.app.ui.screens.AddonsScreen
import com.luminastream.app.ui.screens.AiRecommendationsScreen
import com.luminastream.app.ui.screens.DetailScreen
import com.luminastream.app.ui.screens.HomeScreen
import com.luminastream.app.ui.screens.LibraryScreen
import com.luminastream.app.ui.screens.PlayerScreen
import com.luminastream.app.ui.screens.ProfilesScreen
import com.luminastream.app.ui.screens.SearchScreen
import com.luminastream.app.ui.screens.SettingsScreen
import com.luminastream.app.ui.theme.LuminaTheme

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab("home", "Home", Icons.Rounded.Home),
    BottomNavTab("ai_picks", "For You", Icons.Rounded.AutoAwesome),
    BottomNavTab("search", "Search", Icons.Rounded.Search),
    BottomNavTab("library", "Library", Icons.Rounded.Bookmark),
    BottomNavTab("addons", "Sources", Icons.Rounded.Extension),
    BottomNavTab("settings", "Settings", Icons.Rounded.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LuminaAppRoot()
        }
    }
}

@Composable
private fun LuminaAppRoot(viewModel: MainViewModel = viewModel()) {
    val accountStore by viewModel.accountStore.collectAsStateWithLifecycle()
    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val homeCatalog by viewModel.homeCatalog.collectAsStateWithLifecycle()
    val isHomeLoading by viewModel.isHomeLoading.collectAsStateWithLifecycle()
    val aiRecommendations by viewModel.aiRecommendations.collectAsStateWithLifecycle()
    val isAiLoading by viewModel.isAiLoading.collectAsStateWithLifecycle()
    val selectedAiMood by viewModel.selectedAiMood.collectAsStateWithLifecycle()
    val aiCustomPrompt by viewModel.aiCustomPrompt.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val selectedMedia by viewModel.selectedMedia.collectAsStateWithLifecycle()
    val isDetailLoading by viewModel.isDetailLoading.collectAsStateWithLifecycle()
    val streams by viewModel.streams.collectAsStateWithLifecycle()
    val isStreamsLoading by viewModel.isStreamsLoading.collectAsStateWithLifecycle()
    val activePlayback by viewModel.activePlayback.collectAsStateWithLifecycle()
    val torrentState by viewModel.torrentState.collectAsStateWithLifecycle()
    val remoteSubtitles by viewModel.remoteSubtitles.collectAsStateWithLifecycle()
    val isSubtitlesLoading by viewModel.isSubtitlesLoading.collectAsStateWithLifecycle()
    val activeExternalSubtitle by viewModel.activeExternalSubtitle.collectAsStateWithLifecycle()
    val privacyStatus by viewModel.privacyStatus.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "home"
    val showBottomBar = bottomTabs.any { it.route == currentRoute }
    val ui = profile.settings.uiLayout
    val useFloatingBar = ui.floatingGlassNavBar
    val reduceMotion = profile.settings.reduceAnimations ||
        profile.settings.lowEndLiteMode ||
        ui.animationStyle == AnimationStyle.REDUCED

    var hasUnlockedSession by rememberSaveable { mutableStateOf(false) }
    var showProfilesOverlay by rememberSaveable { mutableStateOf(false) }
    var holdSheetMedia by remember { mutableStateOf<MediaItem?>(null) }

    val mustShowPicker = !hasUnlockedSession && (
        accountStore.activeProfile.isPinProtected ||
            accountStore.askProfileOnLaunch ||
            accountStore.profiles.size > 1
        )

    fun navigateToTab(route: String) {
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo("home") { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LuminaTheme(settings = profile.settings) {
        if (mustShowPicker || showProfilesOverlay) {
            ProfilesScreen(
                profiles = accountStore.profiles,
                activeProfileId = accountStore.activeProfile.id,
                canDismiss = hasUnlockedSession && !mustShowPicker,
                onSelectUnlockedProfile = { chosen ->
                    viewModel.selectProfile(chosen)
                    hasUnlockedSession = true
                    showProfilesOverlay = false
                },
                onVerifyPin = viewModel::verifyProfilePin,
                onCreateProfile = viewModel::createProfile,
                onEditProfile = viewModel::editProfile,
                onDeleteProfile = viewModel::deleteProfile,
                onDismiss = { showProfilesOverlay = false }
            )
            return@LuminaTheme
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar && !useFloatingBar) {
                    NavigationBar {
                        bottomTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateToTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                alwaysShowLabel = ui.alwaysShowNavLabels
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            val contentModifier = if (currentRoute == "player" || (currentRoute == "home" && useFloatingBar)) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            }

            Box(modifier = contentModifier) {
                val animDuration = when {
                    reduceMotion -> 0
                    ui.animationStyle == AnimationStyle.SNAPPY -> 180
                    else -> 280
                }
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = {
                        if (reduceMotion) EnterTransition.None
                        else fadeIn(tween(animDuration)) + scaleIn(
                            initialScale = 0.96f,
                            animationSpec = tween(animDuration)
                        )
                    },
                    exitTransition = {
                        if (reduceMotion) ExitTransition.None
                        else fadeOut(tween(animDuration)) + scaleOut(
                            targetScale = 0.98f,
                            animationSpec = tween(animDuration)
                        )
                    }
                ) {
                    composable("home") {
                        HomeScreen(
                            catalog = homeCatalog,
                            aiRecommendations = aiRecommendations,
                            profile = profile,
                            activeUserProfile = accountStore.activeProfile,
                            privacyStatus = privacyStatus,
                            isLoading = isHomeLoading,
                            onRefresh = {
                                viewModel.refreshPrivacyStatus()
                                viewModel.refreshHome()
                            },
                            onOpenProfiles = { showProfilesOverlay = true },
                            onOpenMagnetPlayer = { navigateToTab("addons") },
                            onOpenAiPicks = { navigateToTab("ai_picks") },
                            onToggleLibrary = viewModel::toggleLibrary,
                            onMediaClick = { media ->
                                viewModel.openMediaDetail(media)
                                navController.navigate("detail")
                            },
                            onMediaLongClick = { media -> holdSheetMedia = media }
                        )
                    }

                    composable("ai_picks") {
                        val watchedIds = profile.watchHistory.filter { it.watched }.map { it.mediaId }.toSet()
                        AiRecommendationsScreen(
                            recommendations = aiRecommendations,
                            isLoading = isAiLoading,
                            selectedMoodId = selectedAiMood,
                            customPrompt = aiCustomPrompt,
                            watchedIds = watchedIds,
                            uiSettings = ui,
                            hasGeminiKey = profile.settings.geminiApiKey.isNotBlank(),
                            onSelectMood = { mood -> viewModel.refreshAiRecommendations(moodId = mood) },
                            onAskPrompt = { prompt -> viewModel.refreshAiRecommendations(customPrompt = prompt) },
                            onRefresh = { viewModel.refreshAiRecommendations() },
                            onMediaClick = { media ->
                                viewModel.openMediaDetail(media)
                                navController.navigate("detail")
                            },
                            onMediaLongClick = { media -> holdSheetMedia = media }
                        )
                    }

                    composable("search") {
                        val watchedIds = profile.watchHistory.filter { it.watched }.map { it.mediaId }.toSet()
                        SearchScreen(
                            query = searchQuery,
                            results = searchResults,
                            watchedIds = watchedIds,
                            uiSettings = ui,
                            isSearching = isSearching,
                            onQueryChange = viewModel::onSearchQueryChanged,
                            onMediaClick = { media ->
                                viewModel.openMediaDetail(media)
                                navController.navigate("detail")
                            },
                            onMediaLongClick = { media -> holdSheetMedia = media }
                        )
                    }

                    composable("library") {
                        LibraryScreen(
                            profile = profile,
                            onMediaClick = { media ->
                                viewModel.openMediaDetail(media)
                                navController.navigate("detail")
                            },
                            onMediaLongClick = { media -> holdSheetMedia = media }
                        )
                    }

                    composable("addons") {
                        AddonsScreen(
                            addons = profile.addons,
                            savedMagnets = profile.savedMagnets,
                            floatingGlassNavBar = useFloatingBar,
                            onInstallAddon = viewModel::installAddon,
                            onToggleAddon = viewModel::toggleAddon,
                            onRemoveAddon = viewModel::removeAddon,
                            onStreamMagnet = { magnet, title ->
                                if (viewModel.startDirectMagnetPlayback(magnet, title)) {
                                    navController.navigate("player")
                                }
                            },
                            onSaveMagnet = { title, magnet ->
                                viewModel.saveMagnetOnly(title, magnet)
                            },
                            onRemoveSavedMagnet = viewModel::removeSavedMagnet
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            settings = profile.settings,
                            activeUserProfile = accountStore.activeProfile,
                            askProfileOnLaunch = accountStore.askProfileOnLaunch,
                            onOpenProfiles = { showProfilesOverlay = true },
                            onToggleAskProfileOnLaunch = viewModel::setAskProfileOnLaunch,
                            onClearVideoCache = viewModel::clearVideoCache,
                            onClearTorrentCache = viewModel::clearTorrentCache,
                            onClearImageCache = viewModel::clearImageCache,
                            privacyStatus = privacyStatus,
                            onUpdateSettings = viewModel::updateSettings,
                            onRefreshPrivacy = viewModel::refreshPrivacyStatus,
                            onExportProfile = viewModel::exportProfileJson,
                            onImportProfile = viewModel::importProfileJson,
                            onShowMessage = viewModel::showMessage
                        )
                    }

                    composable("detail") {
                        val media = selectedMedia
                        if (media != null) {
                            DetailScreen(
                                media = media,
                                profile = profile,
                                streams = streams,
                                privacyStatus = privacyStatus,
                                isDetailLoading = isDetailLoading,
                                isStreamsLoading = isStreamsLoading,
                                onBack = { navController.popBackStack() },
                                onToggleLibrary = { viewModel.toggleLibrary(media) },
                                onToggleWatched = { ep -> viewModel.toggleWatched(media, ep) },
                                onLoadStreamsForEpisode = { ep -> viewModel.loadStreamsFor(media, ep) },
                                onPlayStream = { ep, stream ->
                                    if (viewModel.startPlayback(media, ep, stream)) {
                                        navController.navigate("player")
                                    }
                                },
                                onPlayCustomMagnet = { ep, magnet ->
                                    val ok = viewModel.startDirectMagnetPlayback(
                                        rawMagnetOrHash = magnet,
                                        customTitle = ep?.let { "${media.title} • S${it.season}E${it.episode}" } ?: media.title,
                                        attachMedia = media,
                                        episode = ep
                                    )
                                    if (ok) {
                                        navController.navigate("player")
                                    }
                                    ok
                                },
                                onShowMessage = viewModel::showMessage
                            )
                        }
                    }

                    composable("player") {
                        val session = activePlayback
                        if (session != null) {
                            PlayerScreen(
                                session = session,
                                settings = profile.settings,
                                torrentState = torrentState,
                                remoteSubtitles = remoteSubtitles,
                                isSubtitlesLoading = isSubtitlesLoading,
                                activeExternalSubtitle = activeExternalSubtitle,
                                onSearchSubtitles = viewModel::searchSubtitlesForActiveSession,
                                onDownloadSubtitle = viewModel::downloadAndApplySubtitle,
                                onImportLocalSubtitle = viewModel::importLocalSubtitle,
                                onAdjustSubtitleOffset = viewModel::adjustSubtitleOffset,
                                onResetSubtitleOffset = viewModel::resetSubtitleOffset,
                                onClearExternalSubtitle = viewModel::clearExternalSubtitle,
                                onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
                                onSelectTorrentFile = viewModel::selectTorrentVideoFile,
                                onStopTorrent = viewModel::stopActiveTorrentIfNeeded,
                                onSaveProgress = viewModel::savePlaybackProgress,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }

                // Floating Glass Pill Navigation Bar
                if (showBottomBar && useFloatingBar) {
                    val tonalElev = when {
                        profile.settings.lowEndLiteMode -> 2.dp
                        ui.cardElevationLevel == CardElevationLevel.FLAT -> 0.dp
                        ui.cardElevationLevel == CardElevationLevel.RICH_DEPTH -> 12.dp
                        else -> 8.dp
                    }
                    val shadowElev = when {
                        profile.settings.lowEndLiteMode -> 0.dp
                        ui.cardElevationLevel == CardElevationLevel.FLAT -> 0.dp
                        ui.cardElevationLevel == CardElevationLevel.RICH_DEPTH -> 18.dp
                        else -> 12.dp
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
                        tonalElevation = tonalElev,
                        shadowElevation = shadowElev,
                        shape = RoundedCornerShape(32.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            bottomTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                val pillColor by animateColorAsState(
                                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
                                    label = "navPillColor"
                                )
                                val iconScale by animateFloatAsState(
                                    targetValue = if (selected && !reduceMotion) 1.08f else 1f,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                    label = "navIconScale"
                                )
                                Surface(
                                    color = pillColor,
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(24.dp))
                                        .animateContentSize()
                                        .clickable { navigateToTab(tab.route) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(21.dp)
                                                .graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                        )
                                        AnimatedVisibility(visible = selected || ui.alwaysShowNavLabels) {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Long-press Poster Quick Actions Sheet
        holdSheetMedia?.let { held ->
            val isWatched = profile.watchHistory.any { it.mediaId == held.id && it.episodeId == null && it.watched }
            val inLibrary = profile.library.any { it.id == held.id }
            PosterQuickActionsSheet(
                media = held,
                isWatched = isWatched,
                inLibrary = inLibrary,
                onDismiss = { holdSheetMedia = null },
                onOpenDetails = {
                    viewModel.openMediaDetail(held)
                    navController.navigate("detail")
                },
                onToggleWatched = {
                    viewModel.toggleWatched(held, null)
                    viewModel.showMessage(if (isWatched) "Marked as unwatched" else "Marked as watched")
                },
                onToggleLibrary = {
                    viewModel.toggleLibrary(held)
                    viewModel.showMessage(if (inLibrary) "Removed from library" else "Added to library")
                },
                onFindSimilarAi = {
                    viewModel.askAiSimilarTo(held)
                    navigateToTab("ai_picks")
                }
            )
        }
    }
}
