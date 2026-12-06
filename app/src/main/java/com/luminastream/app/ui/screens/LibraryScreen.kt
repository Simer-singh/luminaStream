package com.luminastream.app.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.UserProfileState
import com.luminastream.app.ui.components.PosterCard

@Composable
fun LibraryScreen(
    profile: UserProfileState,
    onMediaClick: (MediaItem) -> Unit,
    onMediaLongClick: (MediaItem) -> Unit
) {
    val uiSettings = profile.settings.uiLayout
    var selectedTab by remember { mutableIntStateOf(0) }
    var typeFilter by remember { mutableStateOf<MediaType?>(null) }

    val watchedEntries = profile.watchHistory.filter { it.watched }
    val watchedIds = watchedEntries.map { it.mediaId }.toSet()

    val rawItems: List<MediaItem> = when (selectedTab) {
        0 -> profile.library
        1 -> watchedEntries.map {
            MediaItem(
                id = it.mediaId,
                title = it.title,
                type = it.type,
                posterUrl = it.posterUrl,
                backdropUrl = it.backdropUrl,
                imdbId = it.mediaId.takeIf { id -> id.startsWith("tt") }
            )
        }.distinctBy { it.id }
        else -> profile.watchHistory.filter { !it.watched && it.positionMs > 0L }.map {
            MediaItem(
                id = it.mediaId,
                title = it.title,
                type = it.type,
                posterUrl = it.posterUrl,
                backdropUrl = it.backdropUrl,
                imdbId = it.mediaId.takeIf { id -> id.startsWith("tt") }
            )
        }.distinctBy { it.id }
    }

    val displayedItems = if (typeFilter == null) rawItems else rawItems.filter { it.type == typeFilter }
    val columns = if (uiSettings.gridColumns in 2..4) {
        GridCells.Fixed(uiSettings.gridColumns)
    } else {
        GridCells.Adaptive(minSize = 115.dp)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = "My Library",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "Hold any poster to mark watched or view details",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                label = { Text("Saved (${profile.library.size})") }
            )
            FilterChip(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                label = { Text("Watched (${watchedEntries.size})") }
            )
            FilterChip(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                label = { Text("In Progress") }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = typeFilter == null,
                onClick = { typeFilter = null },
                label = { Text("All") }
            )
            FilterChip(
                selected = typeFilter == MediaType.MOVIE,
                onClick = { typeFilter = MediaType.MOVIE },
                label = { Text("Movies") }
            )
            FilterChip(
                selected = typeFilter == MediaType.SERIES,
                onClick = { typeFilter = MediaType.SERIES },
                label = { Text("Web Series") }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (displayedItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = when (selectedTab) {
                        0 -> "Your library is empty. Open or hold any title to add it."
                        1 -> "Nothing marked as watched yet."
                        else -> "No titles in progress."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = columns,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = if (uiSettings.floatingGlassNavBar) 104.dp else 24.dp)
            ) {
                items(displayedItems, key = { "${it.type}_${it.id}" }) { media ->
                    PosterCard(
                        media = media,
                        isWatched = watchedIds.contains(media.id),
                        uiSettings = uiSettings,
                        onClick = { onMediaClick(media) },
                        onLongClick = { onMediaLongClick(media) }
                    )
                }
            }
        }
    }
}
