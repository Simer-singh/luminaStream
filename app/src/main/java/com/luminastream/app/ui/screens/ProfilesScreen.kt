package com.luminastream.app.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luminastream.app.data.model.AvatarCategory
import com.luminastream.app.data.model.ProfileAvatarCatalog
import com.luminastream.app.data.model.UserProfile
import com.luminastream.app.ui.components.ProfileAvatarBadge

@Composable
fun ProfilesScreen(
    profiles: List<UserProfile>,
    activeProfileId: String,
    canDismiss: Boolean,
    onSelectUnlockedProfile: (UserProfile) -> Unit,
    onVerifyPin: (UserProfile, String) -> Boolean,
    onCreateProfile: (name: String, avatarId: String, pin: String?) -> Unit,
    onEditProfile: (profileId: String, name: String, avatarId: String, newPin: String?, clearPin: Boolean) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var manageMode by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<UserProfile?>(null) }
    var creatingNew by remember { mutableStateOf(false) }
    var pinPromptProfile by remember { mutableStateOf<UserProfile?>(null) }
    var enteredScreen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        enteredScreen = true
    }

    val contentScale by animateFloatAsState(
        targetValue = if (enteredScreen) 1f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "whoWatchingEntrance"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (enteredScreen) 1f else 0f,
        label = "whoWatchingAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = contentScale
                    scaleY = contentScale
                    alpha = contentAlpha
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LuminaStream",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { manageMode = !manageMode }) {
                        Icon(
                            imageVector = if (manageMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (manageMode) "Done" else "Manage")
                    }
                    if (canDismiss) {
                        TextButton(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = if (manageMode) "Manage Profiles" else "Who's Watching?",
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (manageMode) "Tap any profile to edit name, icon, or 4-digit PIN lock"
                else "Each profile keeps its own library, watch history & custom theme",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(profiles, key = { it.id }) { profile ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                if (manageMode) {
                                    editingProfile = profile
                                } else if (profile.isPinProtected) {
                                    pinPromptProfile = profile
                                } else {
                                    onSelectUnlockedProfile(profile)
                                }
                            }
                            .padding(8.dp)
                    ) {
                        Box {
                            ProfileAvatarBadge(
                                avatarId = profile.avatarId,
                                size = 86.dp,
                                isLocked = profile.isPinProtected,
                                isSelected = profile.id == activeProfileId && !manageMode
                            )
                            if (manageMode) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { creatingNew = true }
                            .padding(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.size(86.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add Profile",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Add Profile",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (creatingNew) {
        ProfileEditorDialog(
            existing = null,
            canDelete = false,
            onDismiss = { creatingNew = false },
            onSave = { name, avatarId, pin, _ ->
                onCreateProfile(name, avatarId, pin)
                creatingNew = false
            },
            onDelete = {}
        )
    }

    editingProfile?.let { target ->
        ProfileEditorDialog(
            existing = target,
            canDelete = profiles.size > 1,
            onDismiss = { editingProfile = null },
            onSave = { name, avatarId, newPin, clearPin ->
                onEditProfile(target.id, name, avatarId, newPin, clearPin)
                editingProfile = null
            },
            onDelete = {
                onDeleteProfile(target.id)
                editingProfile = null
            }
        )
    }

    pinPromptProfile?.let { lockedProfile ->
        PinUnlockDialog(
            profile = lockedProfile,
            onDismiss = { pinPromptProfile = null },
            onVerify = { pin ->
                if (onVerifyPin(lockedProfile, pin)) {
                    pinPromptProfile = null
                    onSelectUnlockedProfile(lockedProfile)
                    true
                } else {
                    false
                }
            }
        )
    }
}

@Composable
private fun ProfileEditorDialog(
    existing: UserProfile?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, avatarId: String, newPin: String?, clearPin: Boolean) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var selectedAvatarId by remember { mutableStateOf(existing?.avatarId ?: ProfileAvatarCatalog.all.first().id) }
    var selectedCategory by remember { mutableStateOf(AvatarCategory.MOVIES) }
    var pinInput by remember { mutableStateOf("") }
    var clearPin by remember { mutableStateOf(false) }

    val categoryAvatars = ProfileAvatarCatalog.all.filter { it.category == selectedCategory }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Profile" else "Edit Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileAvatarBadge(avatarId = selectedAvatarId, size = 56.dp, isLocked = (existing?.isPinProtected == true && !clearPin) || pinInput.length == 4)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(20) },
                        label = { Text("Profile Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Choose Icon", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AvatarCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(categoryAvatars, key = { it.id }) { spec ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedAvatarId = spec.id }
                                .padding(4.dp)
                        ) {
                            ProfileAvatarBadge(
                                avatarId = spec.id,
                                size = 54.dp,
                                isSelected = selectedAvatarId == spec.id
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = spec.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }

                Text("4-Digit PIN Lock (Optional)", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(4)
                        pinInput = digits
                        if (digits.isNotEmpty()) clearPin = false
                    },
                    label = {
                        Text(
                            when {
                                existing?.isPinProtected == true && !clearPin -> "Enter new 4-digit PIN to change"
                                else -> "Set 4-digit PIN"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing?.isPinProtected == true) {
                    OutlinedButton(
                        onClick = {
                            clearPin = !clearPin
                            if (clearPin) pinInput = ""
                        }
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (clearPin) "PIN Will Be Removed" else "Remove Current PIN")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val validPin = pinInput.takeIf { it.length == 4 }
                    onSave(name.ifBlank { "Profile" }, selectedAvatarId, validPin, clearPin)
                },
                enabled = pinInput.isEmpty() || pinInput.length == 4
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete Profile", tint = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun PinUnlockDialog(
    profile: UserProfile,
    onDismiss: () -> Unit,
    onVerify: (String) -> Boolean
) {
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun pushDigit(d: String) {
        if (entered.length >= 4) return
        val next = entered + d
        entered = next
        errorMsg = null
        if (next.length == 4) {
            if (!onVerify(next)) {
                errorMsg = "Incorrect PIN. Try again."
                entered = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                ProfileAvatarBadge(avatarId = profile.avatarId, size = 56.dp, isLocked = true)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Unlock ${profile.name}", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < entered.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("", "0", "DEL")
                )
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEach { key ->
                            if (key.isEmpty()) {
                                Spacer(modifier = Modifier.weight(1f))
                            } else if (key == "DEL") {
                                FilledTonalButton(
                                    onClick = { if (entered.isNotEmpty()) entered = entered.dropLast(1) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace")
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { pushDigit(key) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(key, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
