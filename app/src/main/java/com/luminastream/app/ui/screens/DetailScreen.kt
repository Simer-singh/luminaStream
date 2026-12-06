package com.luminastream.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luminastream.app.data.model.EpisodeItem
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.StreamSource
import com.luminastream.app.data.model.StreamTransport
import com.luminastream.app.data.model.UserProfileState
import com.luminastream.app.data.network.PrivacyStatus
import com.luminastream.app.ui.components.SmartPosterImage

private enum class StreamSourceCategory(val label: String, val icon: ImageVector) {
    ALL("All", Icons.Rounded.PlayArrow),
    DIRECT("Direct / Debrid", Icons.Rounded.CloudDone),
    ADAPTIVE("HLS / DASH", Icons.Rounded.Hd),
    TORRENT("Torrent P2P", Icons.Rounded.Hub)
}

@Composable
fun DetailScreen(
    media: MediaItem,
    profile: UserProfileState,
    streams: List<StreamSource>,
    privacyStatus: PrivacyStatus,
    isDetailLoading: Boolean,
    isStreamsLoading: Boolean,
    onBack: () -> Unit,
    onToggleLibrary: () -> Unit,
    onToggleWatched: (EpisodeItem?) -> Unit,
    onLoadStreamsForEpisode: (EpisodeItem) -> Unit,
    onPlayStream: (EpisodeItem?, StreamSource) -> Unit,
    onPlayCustomMagnet: (EpisodeItem?, String) -> Boolean,
    onShowMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val inLibrary = profile.library.any { it.id == media.id }
    val isWatched = profile.watchHistory.any { it.mediaId == media.id && it.episodeId == null && it.watched }

    val seasons = media.episodes.map { it.season }.distinct().sorted()
    var selectedSeason by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    var selectedEpisode by remember(media.id) { mutableStateOf<EpisodeItem?>(null) }
    var warnMagnetStream by remember { mutableStateOf<StreamSource?>(null) }
    var showMagnetInputDialog by remember { mutableStateOf(false) }
    var customMagnetInput by remember { mutableStateOf("") }

    // Stream categorization filter state
    var selectedCategory by remember(media.id, selectedEpisode?.id) { mutableStateOf(StreamSourceCategory.ALL) }
    var selectedQuality by remember(media.id, selectedEpisode?.id) { mutableStateOf("All") }
    var selectedAddon by remember(media.id, selectedEpisode?.id) { mutableStateOf("All") }

    val directStreams = remember(streams) { streams.filter { it.transport == StreamTransport.HTTPS_DIRECT } }
    val adaptiveStreams = remember(streams) { streams.filter { it.transport == StreamTransport.HLS_OR_DASH } }
    val torrentStreams = remember(streams) { streams.filter { it.transport == StreamTransport.P2P_MAGNET } }

    val availableQualities = remember(streams) {
        val order = listOf("4K", "1080p", "720p", "HD", "SD")
        val found = streams.map { it.qualityTag }.distinct()
        listOf("All") + order.filter { it in found } + found.filter { it !in order }
    }
    val availableAddons = remember(streams) {
        val names = streams.map { it.addonName }.distinct()
        if (names.size > 1) listOf("All") + names else emptyList()
    }

    val filteredStreams = remember(streams, selectedCategory, selectedQuality, selectedAddon) {
        streams.filter { source ->
            val catMatch = when (selectedCategory) {
                StreamSourceCategory.ALL -> true
                StreamSourceCategory.DIRECT -> source.transport == StreamTransport.HTTPS_DIRECT
                StreamSourceCategory.ADAPTIVE -> source.transport == StreamTransport.HLS_OR_DASH
                StreamSourceCategory.TORRENT -> source.transport == StreamTransport.P2P_MAGNET
            }
            val qualMatch = selectedQuality == "All" || source.qualityTag.equals(selectedQuality, ignoreCase = true)
            val addonMatch = selectedAddon == "All" || source.addonName == selectedAddon
            catMatch && qualMatch && addonMatch
        }
    }

    fun handleStreamClick(source: StreamSource) {
        if (source.transport == StreamTransport.P2P_MAGNET &&
            profile.settings.requireVpnForP2p &&
            !privacyStatus.vpnActive
        ) {
            warnMagnetStream = source
        } else {
            onPlayStream(selectedEpisode, source)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) {
                SmartPosterImage(
                    media = media,
                    preferBackdrop = true,
                    targetWidth = 900,
                    targetHeight = 520,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.headlineLarge
                    )
                    val metaLine = listOfNotNull(
                        media.year.takeIf { it.isNotBlank() },
                        media.type.label,
                        media.runtime.takeIf { it.isNotBlank() },
                        media.rating.takeIf { it > 0.0 }?.let { "★ ${String.format("%.1f", it)}" }
                    ).joinToString(" • ")
                    if (metaLine.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onToggleLibrary,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (inLibrary) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (inLibrary) "In Library" else "Add to Library")
                }
                FilledTonalButton(
                    onClick = { onToggleWatched(null) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isWatched) "Watched" else "Mark Watched")
                }
            }
        }

        if (media.overview.isNotBlank()) {
            item {
                Text(
                    text = media.overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        if (media.genres.isNotEmpty()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(media.genres) { genre ->
                        AssistChip(onClick = {}, label = { Text(genre) })
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (isDetailLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        if (media.type == MediaType.SERIES && seasons.isNotEmpty()) {
            item {
                Text(
                    text = "Episodes",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(seasons) { seasonNum ->
                        FilterChip(
                            selected = selectedSeason == seasonNum,
                            onClick = { selectedSeason = seasonNum },
                            label = { Text("Season $seasonNum") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            val seasonEpisodes = media.episodes.filter { it.season == selectedSeason }
            items(seasonEpisodes, key = { it.id }) { ep ->
                val epWatched = profile.watchHistory.any { it.mediaId == media.id && it.episodeId == ep.id && it.watched }
                Card(
                    onClick = {
                        selectedEpisode = ep
                        onLoadStreamsForEpisode(ep)
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedEpisode?.id == ep.id) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .animateContentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "E${ep.episode} • ${ep.title}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (ep.overview.isNotBlank()) {
                                Text(
                                    text = ep.overview,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { onToggleWatched(ep) }) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Toggle watched",
                                tint = if (epWatched) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }

        // Streams Header + Magnet / VPN Actions
        item {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedEpisode?.let { "Streams • S${it.season}E${it.episode}" } ?: "Stream Sources",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (streams.isNotEmpty()) {
                        Text(
                            text = "${streams.size} source${if (streams.size == 1) "" else "s"} available",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showMagnetInputDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Magnet")
                    }
                    Surface(
                        color = if (privacyStatus.vpnActive) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (privacyStatus.vpnActive) "VPN" else "No VPN",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        // Categorized Source / Quality / Addon Filter Bar
        if (streams.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val categories = listOf(
                        Triple(StreamSourceCategory.ALL, "All", streams.size),
                        Triple(StreamSourceCategory.DIRECT, "Direct", directStreams.size),
                        Triple(StreamSourceCategory.ADAPTIVE, "HLS / DASH", adaptiveStreams.size),
                        Triple(StreamSourceCategory.TORRENT, "Torrent P2P", torrentStreams.size)
                    ).filter { it.first == StreamSourceCategory.ALL || it.third > 0 }

                    items(categories) { (cat, label, count) ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            leadingIcon = {
                                Icon(cat.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("$label ($count)") }
                        )
                    }
                }

                if (availableQualities.size > 2 || availableAddons.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (availableQualities.size > 2) {
                            items(availableQualities) { quality ->
                                FilterChip(
                                    selected = selectedQuality == quality,
                                    onClick = { selectedQuality = quality },
                                    label = { Text(if (quality == "All") "Any Quality" else quality) }
                                )
                            }
                        }
                        if (availableAddons.isNotEmpty()) {
                            items(availableAddons) { addon ->
                                FilterChip(
                                    selected = selectedAddon == addon,
                                    onClick = { selectedAddon = addon },
                                    label = { Text(if (addon == "All") "All Addons" else addon) }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        if (isStreamsLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (streams.isEmpty()) {
            item {
                Text(
                    text = if (media.type == MediaType.SERIES && selectedEpisode == null) {
                        "Select an episode above to load streams, or tap Magnet to stream directly from a magnet link."
                    } else {
                        "No streams returned by enabled addons. Tap Magnet above to paste a magnet link, or add a Stremio stream addon in Sources."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        } else if (filteredStreams.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No streams match the selected category or quality filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(onClick = {
                        selectedCategory = StreamSourceCategory.ALL
                        selectedQuality = "All"
                        selectedAddon = "All"
                    }) {
                        Text("Reset Filters")
                    }
                }
            }
        } else if (selectedCategory == StreamSourceCategory.ALL) {
            val groupedDirect = filteredStreams.filter { it.transport == StreamTransport.HTTPS_DIRECT }
            val groupedAdaptive = filteredStreams.filter { it.transport == StreamTransport.HLS_OR_DASH }
            val groupedTorrent = filteredStreams.filter { it.transport == StreamTransport.P2P_MAGNET }

            if (groupedDirect.isNotEmpty()) {
                item(key = "hdr_direct") {
                    StreamCategoryHeader(
                        icon = Icons.Rounded.CloudDone,
                        title = "Direct & Debrid Streams",
                        subtitle = "Fast HTTPS playback • IP safe",
                        count = groupedDirect.size
                    )
                }
                items(groupedDirect, key = { it.id }) { source ->
                    StreamRowCard(source = source, onClick = { handleStreamClick(source) })
                }
            }

            if (groupedAdaptive.isNotEmpty()) {
                item(key = "hdr_adaptive") {
                    StreamCategoryHeader(
                        icon = Icons.Rounded.Hd,
                        title = "Adaptive Streams (HLS / DASH)",
                        subtitle = "Auto bitrate switching • IP safe",
                        count = groupedAdaptive.size
                    )
                }
                items(groupedAdaptive, key = { it.id }) { source ->
                    StreamRowCard(source = source, onClick = { handleStreamClick(source) })
                }
            }

            if (groupedTorrent.isNotEmpty()) {
                item(key = "hdr_torrent") {
                    StreamCategoryHeader(
                        icon = Icons.Rounded.Hub,
                        title = "Torrent / P2P Streams",
                        subtitle = "Built-in sequential torrent engine",
                        count = groupedTorrent.size
                    )
                }
                items(groupedTorrent, key = { it.id }) { source ->
                    StreamRowCard(source = source, onClick = { handleStreamClick(source) })
                }
            }
        } else {
            items(filteredStreams, key = { it.id }) { source ->
                StreamRowCard(source = source, onClick = { handleStreamClick(source) })
            }
        }
    }

    warnMagnetStream?.let { source ->
        AlertDialog(
            onDismissRequest = { warnMagnetStream = null },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null) },
            title = { Text("No VPN Detected for P2P Magnet") },
            text = {
                Text(
                    "Streaming a BitTorrent magnet connects directly to peers, which exposes your IP address if no VPN is active. Do you want to stream anyway?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    warnMagnetStream = null
                    onPlayStream(selectedEpisode, source)
                }) {
                    Text("Stream Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { warnMagnetStream = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMagnetInputDialog) {
        AlertDialog(
            onDismissRequest = { showMagnetInputDialog = false },
            title = { Text("Stream from Magnet Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a magnet:?xt=urn:btih:... link or infoHash to stream directly in LuminaStream's built-in torrent player.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = customMagnetInput,
                        onValueChange = { customMagnetInput = it },
                        label = { Text("Magnet Link") },
                        placeholder = { Text("magnet:?xt=urn:btih:...") },
                        minLines = 2,
                        maxLines = 4,
                        trailingIcon = {
                            IconButton(onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty().trim()
                                if (pasted.isNotEmpty()) customMagnetInput = pasted
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onPlayCustomMagnet(selectedEpisode, customMagnetInput)) {
                            customMagnetInput = ""
                            showMagnetInputDialog = false
                        }
                    },
                    enabled = customMagnetInput.isNotBlank()
                ) {
                    Text("Stream")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showMagnetInputDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StreamCategoryHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(6.dp)
                    .size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun StreamRowCard(
    source: StreamSource,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = source.qualityTag,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                if (source.isCachedDebrid) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Cached",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = source.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val metaBadges = buildList {
                    if (source.fileSizeLabel.isNotBlank()) add(source.fileSizeLabel)
                    if (source.seeders != null) add("${source.seeders} seeds")
                    addAll(source.videoTags.take(2))
                    addAll(source.audioTags.take(2))
                }
                if (metaBadges.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        metaBadges.take(4).forEach { tag ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                val transportLabel = when (source.transport) {
                    StreamTransport.HTTPS_DIRECT -> if (source.isCachedDebrid) "Debrid Direct" else "HTTPS Direct"
                    StreamTransport.HLS_OR_DASH -> "Adaptive HLS/DASH"
                    StreamTransport.P2P_MAGNET -> "Torrent P2P"
                }
                Text(
                    text = "${source.addonName} • $transportLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
