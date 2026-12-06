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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.UiLayoutSettings
import com.luminastream.app.ui.components.PosterCard

@Composable
fun SearchScreen(
    query: String,
    results: List<MediaItem>,
    watchedIds: Set<String>,
    uiSettings: UiLayoutSettings,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onMediaClick: (MediaItem) -> Unit,
    onMediaLongClick: (MediaItem) -> Unit
) {
    var selectedFilter by remember { mutableStateOf<MediaType?>(null) }
    val filtered = if (selectedFilter == null) results else results.filter { it.type == selectedFilter }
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
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            singleLine = true,
            placeholder = { Text("Search movies, web series, TMDB & addons...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            }
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedFilter == null,
                onClick = { selectedFilter = null },
                label = { Text("All") }
            )
            FilterChip(
                selected = selectedFilter == MediaType.MOVIE,
                onClick = { selectedFilter = MediaType.MOVIE },
                label = { Text("Movies") }
            )
            FilterChip(
                selected = selectedFilter == MediaType.SERIES,
                onClick = { selectedFilter = MediaType.SERIES },
                label = { Text("Web Series") }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            query.isBlank() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Search across Cinemeta, TMDB, and your installed addons.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            filtered.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No results found for \"$query\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = columns,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = if (uiSettings.floatingGlassNavBar) 104.dp else 24.dp)
                ) {
                    items(filtered, key = { "${it.type}_${it.id}" }) { media ->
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
}
