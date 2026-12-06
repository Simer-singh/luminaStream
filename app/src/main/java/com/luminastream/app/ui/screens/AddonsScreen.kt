package com.luminastream.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luminastream.app.data.model.InstalledAddon
import com.luminastream.app.data.model.SavedMagnetSource

private enum class SourceHubTab(val label: String) {
    ALL("All"),
    STREAMS("Streams"),
    CATALOGS("Catalogs"),
    SUBTITLES("Subtitles"),
    MAGNETS("Torrent / Magnets")
}

@Composable
fun AddonsScreen(
    addons: List<InstalledAddon>,
    savedMagnets: List<SavedMagnetSource>,
    floatingGlassNavBar: Boolean,
    onInstallAddon: (String) -> Unit,
    onToggleAddon: (String) -> Unit,
    onRemoveAddon: (String) -> Unit,
    onStreamMagnet: (magnetUri: String, title: String) -> Unit,
    onSaveMagnet: (title: String, magnetUri: String) -> Unit,
    onRemoveSavedMagnet: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableStateOf(SourceHubTab.ALL) }
    var showInstallDialog by remember { mutableStateOf(false) }
    var manifestUrlInput by remember { mutableStateOf("") }

    var magnetTitleInput by remember { mutableStateOf("") }
    var magnetLinkInput by remember { mutableStateOf("") }

    val streamAddons = remember(addons) { addons.filter { it.resources.contains("stream") } }
    val catalogAddons = remember(addons) {
        addons.filter { (it.resources.contains("catalog") || it.resources.contains("meta")) && !it.resources.contains("stream") }
    }
    val subtitleAddons = remember(addons) {
        addons.filter { it.resources.contains("subtitles") && !it.resources.contains("stream") && !it.resources.contains("catalog") }
    }
    val otherAddons = remember(addons) {
        val groupedIds = (streamAddons + catalogAddons + subtitleAddons).map { it.id }.toSet()
        addons.filter { it.id !in groupedIds }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sources", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "Organized stream providers, catalogs, subtitles & magnets",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = { showInstallDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Install")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SourceHubTab.entries) { tab ->
                val count = when (tab) {
                    SourceHubTab.ALL -> addons.size
                    SourceHubTab.STREAMS -> streamAddons.size
                    SourceHubTab.CATALOGS -> catalogAddons.size
                    SourceHubTab.SUBTITLES -> subtitleAddons.size
                    SourceHubTab.MAGNETS -> savedMagnets.size
                }
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = {
                        Text(if (count > 0 && tab != SourceHubTab.ALL) "${tab.label} ($count)" else tab.label)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = if (floatingGlassNavBar) 104.dp else 24.dp)
        ) {
            // Stream Providers Category
            if (selectedTab == SourceHubTab.ALL || selectedTab == SourceHubTab.STREAMS) {
                item(key = "cat_streams_hdr") {
                    SourceCategoryBanner(
                        icon = Icons.Rounded.PlayCircle,
                        title = "Stream Providers",
                        subtitle = "Addons that return playable video & torrent links",
                        count = streamAddons.size
                    )
                }
                if (streamAddons.isEmpty()) {
                    item(key = "cat_streams_empty") {
                        EmptySourceCard("No stream provider addons installed yet. Tap Install to add a Stremio stream addon.")
                    }
                } else {
                    items(streamAddons, key = { "stream_${it.id}" }) { addon ->
                        AddonSourceCard(addon = addon, onToggle = onToggleAddon, onRemove = onRemoveAddon)
                    }
                }
            }

            // Catalog & Metadata Providers Category
            if (selectedTab == SourceHubTab.ALL || selectedTab == SourceHubTab.CATALOGS) {
                item(key = "cat_catalogs_hdr") {
                    SourceCategoryBanner(
                        icon = Icons.Rounded.Movie,
                        title = "Catalog & Metadata",
                        subtitle = "Discovery rows, search & episode metadata",
                        count = catalogAddons.size
                    )
                }
                if (catalogAddons.isEmpty()) {
                    item(key = "cat_catalogs_empty") {
                        EmptySourceCard("No catalog addons installed.")
                    }
                } else {
                    items(catalogAddons, key = { "cat_${it.id}" }) { addon ->
                        AddonSourceCard(addon = addon, onToggle = onToggleAddon, onRemove = onRemoveAddon)
                    }
                }
            }

            // Subtitle Providers Category
            if (selectedTab == SourceHubTab.ALL || selectedTab == SourceHubTab.SUBTITLES) {
                item(key = "cat_subs_hdr") {
                    SourceCategoryBanner(
                        icon = Icons.Rounded.Subtitles,
                        title = "Subtitle Providers",
                        subtitle = "Online subtitle search & download addons",
                        count = subtitleAddons.size
                    )
                }
                if (subtitleAddons.isEmpty()) {
                    item(key = "cat_subs_empty") {
                        EmptySourceCard("No subtitle addons installed.")
                    }
                } else {
                    items(subtitleAddons, key = { "sub_${it.id}" }) { addon ->
                        AddonSourceCard(addon = addon, onToggle = onToggleAddon, onRemove = onRemoveAddon)
                    }
                }
            }

            if (selectedTab == SourceHubTab.ALL && otherAddons.isNotEmpty()) {
                item(key = "cat_other_hdr") {
                    SourceCategoryBanner(
                        icon = Icons.Rounded.Extension,
                        title = "Other Addons",
                        subtitle = "Utility and custom protocol addons",
                        count = otherAddons.size
                    )
                }
                items(otherAddons, key = { "other_${it.id}" }) { addon ->
                    AddonSourceCard(addon = addon, onToggle = onToggleAddon, onRemove = onRemoveAddon)
                }
            }

            // Torrent / Direct Magnet Player Category
            if (selectedTab == SourceHubTab.ALL || selectedTab == SourceHubTab.MAGNETS) {
                item(key = "cat_magnets_hdr") {
                    SourceCategoryBanner(
                        icon = Icons.Rounded.Hub,
                        title = "Torrent / Magnet Streamer",
                        subtitle = "Paste any magnet:? link or 40-char infoHash to play",
                        count = savedMagnets.size
                    )
                }
                item(key = "magnet_source_card") {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = magnetTitleInput,
                                onValueChange = { magnetTitleInput = it },
                                label = { Text("Title (Optional)") },
                                placeholder = { Text("Auto-detected from magnet if blank") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = magnetLinkInput,
                                onValueChange = { magnetLinkInput = it },
                                label = { Text("Magnet Link or InfoHash") },
                                placeholder = { Text("magnet:?xt=urn:btih:...") },
                                minLines = 2,
                                maxLines = 4,
                                trailingIcon = {
                                    IconButton(onClick = {
                                        val pasted = clipboard.getText()?.text.orEmpty().trim()
                                        if (pasted.isNotEmpty()) {
                                            magnetLinkInput = pasted
                                        }
                                    }) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste Magnet")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        if (magnetLinkInput.isNotBlank()) {
                                            onSaveMagnet(magnetTitleInput, magnetLinkInput)
                                        }
                                    },
                                    enabled = magnetLinkInput.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save")
                                }
                                Button(
                                    onClick = {
                                        if (magnetLinkInput.isNotBlank()) {
                                            onStreamMagnet(magnetLinkInput, magnetTitleInput)
                                        }
                                    },
                                    enabled = magnetLinkInput.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Stream")
                                }
                            }
                        }
                    }
                }

                if (savedMagnets.isNotEmpty()) {
                    items(savedMagnets, key = { "mag_${it.id}" }) { item ->
                        Card(
                            onClick = { onStreamMagnet(item.magnetUri, item.title) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(8.dp).size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.magnetUri,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onStreamMagnet(item.magnetUri, item.title) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Play")
                                }
                                IconButton(onClick = { onRemoveSavedMagnet(item.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove Magnet")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInstallDialog) {
        AlertDialog(
            onDismissRequest = { showInstallDialog = false },
            title = { Text("Install Stremio Addon") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste any Stremio addon manifest URL (https://.../manifest.json or stremio://...).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = manifestUrlInput,
                        onValueChange = { manifestUrlInput = it },
                        singleLine = true,
                        label = { Text("Manifest URL") },
                        placeholder = { Text("https://example.com/manifest.json") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (manifestUrlInput.isNotBlank()) {
                            onInstallAddon(manifestUrlInput.trim())
                            manifestUrlInput = ""
                            showInstallDialog = false
                        }
                    }
                ) {
                    Text("Install")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInstallDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SourceCategoryBanner(
    icon: ImageVector,
    title: String,
    subtitle: String,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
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
                modifier = Modifier.padding(6.dp).size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun EmptySourceCard(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun AddonSourceCard(
    addon: InstalledAddon,
    onToggle: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = if (addon.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column {
                        Text(addon.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "v${addon.version} • ${addon.types.joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = addon.enabled,
                        onCheckedChange = { onToggle(addon.id) }
                    )
                    if (!addon.isBuiltIn) {
                        IconButton(onClick = { onRemove(addon.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove")
                        }
                    }
                }
            }
            if (addon.description.isNotBlank()) {
                Text(
                    text = addon.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
