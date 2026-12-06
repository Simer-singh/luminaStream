package com.luminastream.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.luminastream.app.data.model.AnimationStyle
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.PosterCardStyle
import com.luminastream.app.data.model.UiLayoutSettings
import com.luminastream.app.data.model.WatchHistoryEntry

@Composable
fun SmartPosterImage(
    media: MediaItem,
    preferBackdrop: Boolean = false,
    targetWidth: Int = 340,
    targetHeight: Int = 510,
    modifier: Modifier = Modifier
) {
    val candidates = remember(media.id, media.posterUrl, media.backdropUrl, media.imdbId, preferBackdrop) {
        buildList {
            if (preferBackdrop) {
                if (media.backdropUrl.isNotBlank()) add(media.backdropUrl)
                if (media.posterUrl.isNotBlank()) add(media.posterUrl)
            } else {
                if (media.posterUrl.isNotBlank()) add(media.posterUrl)
                if (media.backdropUrl.isNotBlank()) add(media.backdropUrl)
            }
            val tt = media.imdbId?.takeIf { it.startsWith("tt") }
                ?: media.id.takeIf { it.startsWith("tt") }
            if (tt != null) {
                if (preferBackdrop) {
                    add("https://images.metahub.space/background/medium/$tt/img")
                    add("https://live.metahub.space/background/medium/$tt/img")
                }
                add("https://images.metahub.space/poster/medium/$tt/img")
                add("https://live.metahub.space/poster/medium/$tt/img")
            }
        }.distinct()
    }

    var attemptIndex by remember(candidates) { mutableIntStateOf(0) }
    val currentUrl = candidates.getOrNull(attemptIndex)

    if (currentUrl == null) {
        FallbackPosterArt(media = media, modifier = modifier)
        return
    }

    val context = LocalContext.current
    val request = remember(currentUrl, targetWidth, targetHeight) {
        ImageRequest.Builder(context)
            .data(currentUrl)
            .size(targetWidth, targetHeight)
            .precision(Precision.INEXACT)
            .crossfade(true)
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        contentDescription = media.title,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    )
            )
        },
        error = {
            if (attemptIndex + 1 < candidates.size) {
                attemptIndex++
            } else {
                FallbackPosterArt(media = media, modifier = Modifier.fillMaxSize())
            }
        }
    )
}

@Composable
private fun FallbackPosterArt(media: MediaItem, modifier: Modifier = Modifier) {
    val palette = remember(media.title) {
        val hash = media.title.hashCode()
        val tones = listOf(
            Color(0xFF1A237E) to Color(0xFF0D47A1),
            Color(0xFF311B92) to Color(0xFF6A1B9A),
            Color(0xFF004D40) to Color(0xFF00695C),
            Color(0xFF4A148C) to Color(0xFF880E4F),
            Color(0xFF263238) to Color(0xFF37474F)
        )
        tones[kotlin.math.abs(hash) % tones.size]
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(palette.first, palette.second))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(10.dp)
        ) {
            Icon(
                imageVector = if (media.type == MediaType.SERIES) Icons.Rounded.Tv else Icons.Rounded.Movie,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = media.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MediaCarouselRow(
    title: String,
    items: List<MediaItem>,
    watchedIds: Set<String>,
    uiSettings: UiLayoutSettings = UiLayoutSettings(),
    animateScale: Boolean = true,
    onItemClick: (MediaItem) -> Unit,
    onItemLongClick: ((MediaItem) -> Unit)? = null
) {
    if (items.isEmpty()) return
    SectionHeader(title = title)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { "${it.type}_${it.id}" }, contentType = { "poster_card" }) { media ->
            PosterCard(
                media = media,
                isWatched = watchedIds.contains(media.id),
                uiSettings = uiSettings,
                animateScale = animateScale,
                onClick = { onItemClick(media) },
                onLongClick = onItemLongClick?.let { cb -> { cb(media) } }
            )
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    media: MediaItem,
    isWatched: Boolean,
    uiSettings: UiLayoutSettings = UiLayoutSettings(),
    animateScale: Boolean = true,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && animateScale && uiSettings.animationStyle != AnimationStyle.REDUCED) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "posterPressScale"
    )

    val radius = uiSettings.posterCornerRadiusDp.dp
    val cardWidth = when (uiSettings.posterCardStyle) {
        PosterCardStyle.POSTER -> 128.dp
        PosterCardStyle.LANDSCAPE -> 212.dp
        PosterCardStyle.COMPACT -> 104.dp
    }
    val ratio = when (uiSettings.posterCardStyle) {
        PosterCardStyle.LANDSCAPE -> 16f / 9f
        else -> 2f / 3f
    }
    val preferBackdrop = uiSettings.posterCardStyle == PosterCardStyle.LANDSCAPE
    val targetW = if (preferBackdrop) 420 else 280
    val targetH = if (preferBackdrop) 236 else 420

    Column(
        modifier = modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(radius))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    if (onLongClick != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(radius))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            SmartPosterImage(
                media = media,
                preferBackdrop = preferBackdrop,
                targetWidth = targetW,
                targetHeight = targetH,
                modifier = Modifier.fillMaxSize()
            )
            if (uiSettings.showRatingsOnCards && media.rating > 0.0) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = Color(0xFFFCC934),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = String.format("%.1f", media.rating),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
            if (uiSettings.showTypeBadgeOnCards && !uiSettings.showTitlesBelowPosters) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = media.type.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (isWatched && uiSettings.showWatchedBadgeOnCards) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Watched",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(18.dp)
                    )
                }
            }
        }
        if (uiSettings.showTitlesBelowPosters) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = media.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (media.year.isNotBlank() || uiSettings.showTypeBadgeOnCards) {
                val metaText = listOfNotNull(
                    media.year.takeIf { it.isNotBlank() },
                    if (uiSettings.showTypeBadgeOnCards) media.type.label else null
                ).joinToString(" • ")
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    cornerRadiusDp: Int = 18,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val progress by animateFloatAsState(targetValue = entry.progressFraction, label = "progress")
    val fallbackMedia = remember(entry) {
        MediaItem(
            id = entry.mediaId,
            title = entry.title,
            type = entry.type,
            posterUrl = entry.posterUrl,
            backdropUrl = entry.backdropUrl,
            imdbId = entry.mediaId.takeIf { it.startsWith("tt") }
        )
    }

    Card(
        shape = RoundedCornerShape(cornerRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(cornerRadiusDp.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    if (onLongClick != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                }
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                SmartPosterImage(
                    media = fallbackMedia,
                    preferBackdrop = true,
                    targetWidth = 480,
                    targetHeight = 270,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Resume",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .height(4.dp)
                )
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.episodeLabel ?: "${(progress * 100).toInt()}% watched",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosterQuickActionsSheet(
    media: MediaItem,
    isWatched: Boolean,
    inLibrary: Boolean,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit,
    onToggleWatched: () -> Unit,
    onToggleLibrary: () -> Unit,
    onFindSimilarAi: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    SmartPosterImage(media = media, modifier = Modifier.fillMaxSize())
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        media.type.label,
                        media.year.takeIf { it.isNotBlank() },
                        media.rating.takeIf { it > 0.0 }?.let { "★ ${String.format("%.1f", it)}" }
                    ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (media.overview.isNotBlank()) {
                        Text(
                            text = media.overview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider()

            Button(
                onClick = {
                    onDismiss()
                    onOpenDetails()
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("View Details & Streams")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = {
                        onToggleWatched()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isWatched) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isWatched) "Watched" else "Mark Watched")
                }

                FilledTonalButton(
                    onClick = {
                        onToggleLibrary()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (inLibrary) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (inLibrary) "Saved" else "My List")
                }
            }

            FilledTonalButton(
                onClick = {
                    onDismiss()
                    onFindSimilarAi()
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ask AI for Similar Titles")
            }
        }
    }
}
