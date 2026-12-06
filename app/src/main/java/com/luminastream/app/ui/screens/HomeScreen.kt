package com.luminastream.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luminastream.app.data.model.AiRecommendation
import com.luminastream.app.data.model.AnimationStyle
import com.luminastream.app.data.model.HeroBannerStyle
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.UserProfile
import com.luminastream.app.data.model.UserProfileState
import com.luminastream.app.data.network.PrivacyStatus
import com.luminastream.app.data.repository.HomeCatalogData
import com.luminastream.app.ui.components.ContinueWatchingCard
import com.luminastream.app.ui.components.MediaCarouselRow
import com.luminastream.app.ui.components.PosterCard
import com.luminastream.app.ui.components.ProfileAvatarBadge
import com.luminastream.app.ui.components.SectionHeader
import com.luminastream.app.ui.components.SmartPosterImage
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue

@Composable
fun HomeScreen(
    catalog: HomeCatalogData,
    aiRecommendations: List<AiRecommendation>,
    profile: UserProfileState,
    activeUserProfile: UserProfile,
    privacyStatus: PrivacyStatus,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenMagnetPlayer: () -> Unit,
    onOpenAiPicks: () -> Unit,
    onToggleLibrary: (MediaItem) -> Unit,
    onMediaClick: (MediaItem) -> Unit,
    onMediaLongClick: (MediaItem) -> Unit
) {
    val ui = profile.settings.uiLayout
    val animate = !profile.settings.reduceAnimations && ui.animationStyle != AnimationStyle.REDUCED
    val watchedIds = profile.watchHistory.filter { it.watched }.map { it.mediaId }.toSet()
    val libraryIds = profile.library.map { it.id }.toSet()
    val continueWatching = profile.watchHistory.filter { !it.watched && it.positionMs > 0L }.take(10)

    var homeFilter by remember { mutableStateOf<MediaType?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = if (ui.floatingGlassNavBar) 104.dp else 24.dp)
    ) {
        if (ui.heroStyle == HeroBannerStyle.FULL_BLEED && catalog.featured.isNotEmpty()) {
            item {
                FullBleedHeroCarousel(
                    items = catalog.featured,
                    activeUserProfile = activeUserProfile,
                    privacyStatus = privacyStatus,
                    libraryIds = libraryIds,
                    autoScroll = ui.heroAutoScroll,
                    animate = animate,
                    onRefresh = onRefresh,
                    onOpenProfiles = onOpenProfiles,
                    onOpenMagnetPlayer = onOpenMagnetPlayer,
                    onToggleLibrary = onToggleLibrary,
                    onMediaClick = onMediaClick
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        } else {
            item {
                TopHeaderBar(
                    activeUserProfile = activeUserProfile,
                    privacyStatus = privacyStatus,
                    onRefresh = onRefresh,
                    onOpenProfiles = onOpenProfiles,
                    onOpenMagnetPlayer = onOpenMagnetPlayer
                )
            }
            if (ui.heroStyle == HeroBannerStyle.COMPACT_CARD && catalog.featured.isNotEmpty()) {
                val hero = catalog.featured.first()
                item {
                    CompactHeroCard(
                        media = hero,
                        inLibrary = libraryIds.contains(hero.id),
                        onToggleLibrary = { onToggleLibrary(hero) },
                        onOpen = { onMediaClick(hero) }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        // Clean Category Filter Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = homeFilter == null,
                    onClick = { homeFilter = null },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = homeFilter == MediaType.MOVIE,
                    onClick = { homeFilter = MediaType.MOVIE },
                    label = { Text("Movies") }
                )
                FilterChip(
                    selected = homeFilter == MediaType.SERIES,
                    onClick = { homeFilter = MediaType.SERIES },
                    label = { Text("Web Series") }
                )
            }
        }

        if (isLoading && catalog.trendingMovies.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }

        if (ui.showContinueWatchingRow && continueWatching.isNotEmpty()) {
            val filteredContinue = if (homeFilter == null) continueWatching else continueWatching.filter { it.type == homeFilter }
            if (filteredContinue.isNotEmpty()) {
                item {
                    SectionHeader(title = "Continue Watching", subtitle = "Hold any card for quick actions")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredContinue, key = { "${it.mediaId}_${it.episodeId}" }) { entry ->
                            val mediaItem = MediaItem(
                                id = entry.mediaId,
                                title = entry.title,
                                type = entry.type,
                                posterUrl = entry.posterUrl,
                                backdropUrl = entry.backdropUrl,
                                imdbId = entry.mediaId.takeIf { it.startsWith("tt") }
                            )
                            ContinueWatchingCard(
                                entry = entry,
                                cornerRadiusDp = ui.posterCornerRadiusDp,
                                onClick = { onMediaClick(mediaItem) },
                                onLongClick = { onMediaLongClick(mediaItem) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        if (ui.showAiRecommendedRow && aiRecommendations.isNotEmpty()) {
            val filteredAi = if (homeFilter == null) aiRecommendations else aiRecommendations.filter { it.media.type == homeFilter }
            if (filteredAi.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "AI Recommended For You",
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                        TextButton(onClick = onOpenAiPicks) {
                            Text("Explore")
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredAi.take(10), key = { "ai_${it.media.type}_${it.media.id}" }) { rec ->
                            PosterCard(
                                media = rec.media,
                                isWatched = watchedIds.contains(rec.media.id),
                                uiSettings = ui,
                                animateScale = animate,
                                onClick = { onMediaClick(rec.media) },
                                onLongClick = { onMediaLongClick(rec.media) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        if (homeFilter == null || homeFilter == MediaType.MOVIE) {
            item {
                MediaCarouselRow(
                    title = "Trending Movies",
                    items = catalog.trendingMovies,
                    watchedIds = watchedIds,
                    uiSettings = ui,
                    animateScale = animate,
                    onItemClick = onMediaClick,
                    onItemLongClick = onMediaLongClick
                )
            }
        }

        if (homeFilter == null || homeFilter == MediaType.SERIES) {
            item {
                MediaCarouselRow(
                    title = "Trending Web Series",
                    items = catalog.trendingSeries,
                    watchedIds = watchedIds,
                    uiSettings = ui,
                    animateScale = animate,
                    onItemClick = onMediaClick,
                    onItemLongClick = onMediaLongClick
                )
            }
        }

        if (ui.showOpenCinemaRow && (homeFilter == null || homeFilter == MediaType.MOVIE)) {
            item {
                MediaCarouselRow(
                    title = "Instant Play • Open Cinema",
                    items = catalog.openCinema,
                    watchedIds = watchedIds,
                    uiSettings = ui,
                    animateScale = animate,
                    onItemClick = onMediaClick,
                    onItemLongClick = onMediaLongClick
                )
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    activeUserProfile: UserProfile,
    privacyStatus: PrivacyStatus,
    onRefresh: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenMagnetPlayer: () -> Unit,
    overlayOnHero: Boolean = false
) {
    val contentTint = if (overlayOnHero) Color.White else MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Lumina",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = if (overlayOnHero) Color.White else MaterialTheme.colorScheme.primary
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                color = if (privacyStatus.vpnActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                else Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "VPN Status",
                        modifier = Modifier.size(14.dp),
                        tint = if (privacyStatus.vpnActive) MaterialTheme.colorScheme.primary else Color.White
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (privacyStatus.vpnActive) "VPN" else "HTTPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (privacyStatus.vpnActive) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
                    )
                }
            }
            IconButton(onClick = onOpenMagnetPlayer) {
                Icon(imageVector = Icons.Rounded.Link, contentDescription = "Stream Magnet Link", tint = contentTint)
            }
            IconButton(onClick = onRefresh) {
                Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "Refresh", tint = contentTint)
            }
            ProfileAvatarBadge(
                avatarId = activeUserProfile.avatarId,
                size = 36.dp,
                isLocked = activeUserProfile.isPinProtected,
                circular = true,
                modifier = Modifier.clickable(onClick = onOpenProfiles)
            )
        }
    }
}

@Composable
private fun FullBleedHeroCarousel(
    items: List<MediaItem>,
    activeUserProfile: UserProfile,
    privacyStatus: PrivacyStatus,
    libraryIds: Set<String>,
    autoScroll: Boolean,
    animate: Boolean,
    onRefresh: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenMagnetPlayer: () -> Unit,
    onToggleLibrary: (MediaItem) -> Unit,
    onMediaClick: (MediaItem) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    val bgColor = MaterialTheme.colorScheme.background

    LaunchedEffect(autoScroll, items.size) {
        if (autoScroll && items.size > 1) {
            while (true) {
                delay(5_500)
                if (!pagerState.isScrollInProgress) {
                    val next = (pagerState.currentPage + 1) % items.size
                    pagerState.animateScrollToPage(next)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(430.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val media = items[page]
            val inLibrary = libraryIds.contains(media.id)
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
            val heroAlpha = if (animate) (1f - (pageOffset * 0.45f)).coerceIn(0.45f, 1f) else 1f
            val heroScale = if (animate) (1f - (pageOffset * 0.05f)).coerceIn(0.95f, 1f) else 1f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = heroAlpha
                        scaleX = heroScale
                        scaleY = heroScale
                    }
            ) {
                SmartPosterImage(
                    media = media,
                    preferBackdrop = true,
                    targetWidth = 840,
                    targetHeight = 480,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.55f),
                                0.35f to Color.Transparent,
                                0.72f to bgColor.copy(alpha = 0.74f),
                                1.0f to bgColor
                            )
                        )
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp)
                ) {
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (media.year.isNotBlank()) {
                            Text(media.year, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                        }
                        Text("•", color = Color.White.copy(alpha = 0.5f))
                        Text(media.type.label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                        if (media.rating > 0.0) {
                            Text("•", color = Color.White.copy(alpha = 0.5f))
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFCC934), modifier = Modifier.size(14.dp))
                            Text(String.format("%.1f", media.rating), style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                    if (media.overview.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = media.overview,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onMediaClick(media) },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Watch Now")
                        }
                        FilledTonalButton(
                            onClick = { onToggleLibrary(media) },
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(
                                imageVector = if (inLibrary) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (inLibrary) "Saved" else "My List")
                        }
                    }
                }
            }
        }

        TopHeaderBar(
            activeUserProfile = activeUserProfile,
            privacyStatus = privacyStatus,
            onRefresh = onRefresh,
            onOpenProfiles = onOpenProfiles,
            onOpenMagnetPlayer = onOpenMagnetPlayer,
            overlayOnHero = true
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        ) {
            repeat(items.size) { index ->
                val selected = pagerState.currentPage == index
                val dotWidth by animateDpAsState(
                    targetValue = if (selected) 22.dp else 6.dp,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "dotWidth"
                )
                val dotColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.35f),
                    label = "dotColor"
                )
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(dotWidth)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

@Composable
private fun CompactHeroCard(
    media: MediaItem,
    inLibrary: Boolean,
    onToggleLibrary: () -> Unit,
    onOpen: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(230.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        SmartPosterImage(
            media = media,
            preferBackdrop = true,
            targetWidth = 780,
            targetHeight = 440,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp)
        ) {
            Text(media.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onOpen, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Watch")
                }
                FilledTonalButton(onClick = onToggleLibrary, shape = RoundedCornerShape(50)) {
                    Text(if (inLibrary) "Saved" else "My List")
                }
            }
        }
    }
}
