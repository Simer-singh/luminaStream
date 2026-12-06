package com.luminastream.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.luminastream.app.data.model.AppAccountStore
import com.luminastream.app.data.model.AppSettings
import com.luminastream.app.data.model.InstalledAddon
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.SavedMagnetSource
import com.luminastream.app.data.model.UserProfile
import com.luminastream.app.data.model.UserProfileState
import com.luminastream.app.data.model.WatchHistoryEntry
import com.luminastream.app.data.model.hashProfilePin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

private val Context.profileDataStore by preferencesDataStore(name = "luminastream_profile")

class ProfileRepository(
    private val context: Context,
    private val json: Json
) {
    private val storeKey = stringPreferencesKey("account_store_v2_json")

    val accountStore: Flow<AppAccountStore> = context.profileDataStore.data.map { prefs ->
        val raw = prefs[storeKey]
        if (raw.isNullOrBlank()) {
            AppAccountStore()
        } else {
            runCatching { json.decodeFromString<AppAccountStore>(raw) }
                .getOrDefault(AppAccountStore())
        }
    }

    val profileState: Flow<UserProfileState> = accountStore.map { store ->
        val active = store.activeProfile
        UserProfileState(
            settings = active.settings.copy(profileName = active.name),
            addons = store.addons,
            library = active.library,
            watchHistory = active.watchHistory,
            savedMagnets = active.savedMagnets
        )
    }

    private suspend fun updateStore(transform: (AppAccountStore) -> AppAccountStore) {
        context.profileDataStore.edit { prefs ->
            val current = prefs[storeKey]?.let {
                runCatching { json.decodeFromString<AppAccountStore>(it) }.getOrNull()
            } ?: AppAccountStore()
            val updated = transform(current)
            prefs[storeKey] = json.encodeToString(updated)
        }
    }

    private suspend fun updateActiveProfile(transform: (UserProfile) -> UserProfile) {
        updateStore { store ->
            val nextProfiles = store.profiles.map { profile ->
                if (profile.id == store.activeProfile.id) transform(profile) else profile
            }
            store.copy(profiles = nextProfiles)
        }
    }

    suspend fun selectProfile(profileId: String) {
        updateStore { store ->
            if (store.profiles.any { it.id == profileId }) {
                store.copy(activeProfileId = profileId)
            } else {
                store
            }
        }
    }

    suspend fun createProfile(name: String, avatarId: String, pin: String?) {
        val cleanName = name.trim().ifBlank { "Profile" }
        val cleanPin = pin?.trim()?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        val newProfile = UserProfile(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            avatarId = avatarId,
            pinHash = cleanPin?.let(::hashProfilePin),
            settings = AppSettings(profileName = cleanName)
        )
        updateStore { store ->
            store.copy(
                profiles = store.profiles + newProfile,
                askProfileOnLaunch = true
            )
        }
    }

    suspend fun editProfile(profileId: String, name: String, avatarId: String, newPin: String?, clearPin: Boolean) {
        val cleanName = name.trim().ifBlank { "Profile" }
        val cleanPin = newPin?.trim()?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        updateStore { store ->
            val updated = store.profiles.map { profile ->
                if (profile.id == profileId) {
                    val nextPinHash = when {
                        clearPin -> null
                        cleanPin != null -> hashProfilePin(cleanPin)
                        else -> profile.pinHash
                    }
                    profile.copy(
                        name = cleanName,
                        avatarId = avatarId,
                        pinHash = nextPinHash,
                        settings = profile.settings.copy(profileName = cleanName)
                    )
                } else {
                    profile
                }
            }
            store.copy(profiles = updated)
        }
    }

    suspend fun deleteProfile(profileId: String) {
        updateStore { store ->
            if (store.profiles.size <= 1) return@updateStore store
            val remaining = store.profiles.filterNot { it.id == profileId }
            val nextActive = if (store.activeProfileId == profileId) remaining.first().id else store.activeProfileId
            store.copy(profiles = remaining, activeProfileId = nextActive)
        }
    }

    suspend fun setAskProfileOnLaunch(enabled: Boolean) {
        updateStore { it.copy(askProfileOnLaunch = enabled) }
    }

    fun verifyPin(profile: UserProfile, enteredPin: String): Boolean {
        val expected = profile.pinHash ?: return true
        return hashProfilePin(enteredPin) == expected
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        updateActiveProfile { profile ->
            val nextSettings = transform(profile.settings)
            profile.copy(
                name = nextSettings.profileName.ifBlank { profile.name },
                settings = nextSettings
            )
        }
    }

    suspend fun toggleLibraryItem(item: MediaItem) {
        updateActiveProfile { profile ->
            val exists = profile.library.any { it.id == item.id && it.type == item.type }
            val next = if (exists) {
                profile.library.filterNot { it.id == item.id && it.type == item.type }
            } else {
                listOf(item) + profile.library
            }
            profile.copy(library = next)
        }
    }

    suspend fun savePlaybackProgress(
        item: MediaItem,
        episodeId: String?,
        episodeLabel: String?,
        positionMs: Long,
        durationMs: Long
    ) {
        updateActiveProfile { profile ->
            val completed = durationMs > 0L && (positionMs.toFloat() / durationMs.toFloat()) >= 0.90f
            val existing = profile.watchHistory.firstOrNull {
                it.mediaId == item.id && it.episodeId == episodeId
            }
            val entry = WatchHistoryEntry(
                mediaId = item.id,
                type = item.type,
                title = item.title,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                episodeId = episodeId,
                episodeLabel = episodeLabel,
                positionMs = positionMs,
                durationMs = durationMs,
                watched = completed || (existing?.watched == true),
                updatedAtEpochMs = System.currentTimeMillis()
            )
            val filtered = profile.watchHistory.filterNot {
                it.mediaId == item.id && it.episodeId == episodeId
            }
            profile.copy(watchHistory = (listOf(entry) + filtered).take(200))
        }
    }

    suspend fun toggleWatched(item: MediaItem, episodeId: String? = null, episodeLabel: String? = null) {
        updateActiveProfile { profile ->
            val existing = profile.watchHistory.firstOrNull {
                it.mediaId == item.id && it.episodeId == episodeId
            }
            val nextWatched = !(existing?.watched ?: false)
            val entry = (existing ?: WatchHistoryEntry(
                mediaId = item.id,
                type = item.type,
                title = item.title,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                episodeId = episodeId,
                episodeLabel = episodeLabel
            )).copy(
                watched = nextWatched,
                updatedAtEpochMs = System.currentTimeMillis()
            )
            val filtered = profile.watchHistory.filterNot {
                it.mediaId == item.id && it.episodeId == episodeId
            }
            profile.copy(watchHistory = listOf(entry) + filtered)
        }
    }

    suspend fun addAddon(addon: InstalledAddon) {
        updateStore { store ->
            val filtered = store.addons.filterNot { it.id == addon.id || it.manifestUrl == addon.manifestUrl }
            store.copy(addons = filtered + addon)
        }
    }

    suspend fun toggleAddon(addonId: String) {
        updateStore { store ->
            store.copy(addons = store.addons.map {
                if (it.id == addonId) it.copy(enabled = !it.enabled) else it
            })
        }
    }

    suspend fun removeAddon(addonId: String) {
        updateStore { store ->
            store.copy(addons = store.addons.filterNot { it.id == addonId && !it.isBuiltIn })
        }
    }

    suspend fun saveMagnetSource(title: String, magnetUri: String) {
        val cleanMagnet = magnetUri.trim()
        if (cleanMagnet.isBlank()) return
        val cleanTitle = title.trim().ifBlank { "Magnet Stream" }
        updateActiveProfile { profile ->
            val filtered = profile.savedMagnets.filterNot { it.magnetUri.equals(cleanMagnet, ignoreCase = true) }
            val entry = SavedMagnetSource(title = cleanTitle, magnetUri = cleanMagnet)
            profile.copy(savedMagnets = (listOf(entry) + filtered).take(30))
        }
    }

    suspend fun removeMagnetSource(id: String) {
        updateActiveProfile { profile ->
            profile.copy(savedMagnets = profile.savedMagnets.filterNot { it.id == id })
        }
    }

    suspend fun exportProfileJson(): String {
        val current = profileState.first()
        return json.encodeToString(current)
    }

    suspend fun importProfileOrWatchHistory(rawJson: String): Result<Int> = runCatching {
        val trimmed = rawJson.trim()
        val parsedProfile = runCatching { json.decodeFromString<UserProfileState>(trimmed) }.getOrNull()
        if (parsedProfile != null && (parsedProfile.library.isNotEmpty() || parsedProfile.watchHistory.isNotEmpty() || parsedProfile.addons.isNotEmpty())) {
            updateStore { store ->
                val mergedAddons = (store.addons + parsedProfile.addons).distinctBy { it.manifestUrl }
                val updatedProfiles = store.profiles.map { profile ->
                    if (profile.id == store.activeProfile.id) {
                        profile.copy(
                            settings = parsedProfile.settings.copy(profileName = profile.name),
                            library = (parsedProfile.library + profile.library).distinctBy { it.id },
                            watchHistory = (parsedProfile.watchHistory + profile.watchHistory).distinctBy { "${it.mediaId}_${it.episodeId}" }
                        )
                    } else profile
                }
                store.copy(addons = mergedAddons, profiles = updatedProfiles)
            }
            return@runCatching parsedProfile.watchHistory.size + parsedProfile.library.size
        }

        val element = json.parseToJsonElement(trimmed)
        val array: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> element["watchHistory"]?.jsonArray
                ?: element["history"]?.jsonArray
                ?: element["items"]?.jsonArray
                ?: element["library"]?.jsonArray
                ?: throw IllegalArgumentException("Unrecognized JSON structure")
            else -> throw IllegalArgumentException("Expected JSON object or array")
        }

        val importedEntries = array.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["mediaId"]?.jsonPrimitive?.contentOrNull
                ?: obj["imdb_id"]?.jsonPrimitive?.contentOrNull
                ?: obj["imdbId"]?.jsonPrimitive?.contentOrNull
                ?: obj["id"]?.jsonPrimitive?.contentOrNull
                ?: obj["tmdb_id"]?.jsonPrimitive?.contentOrNull?.let { "tmdb:$it" }
                ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull
                ?: obj["name"]?.jsonPrimitive?.contentOrNull
                ?: id
            val type = MediaType.fromString(obj["type"]?.jsonPrimitive?.contentOrNull)
            val poster = obj["posterUrl"]?.jsonPrimitive?.contentOrNull
                ?: obj["poster"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val watched = obj["watched"]?.jsonPrimitive?.booleanOrNull ?: true
            val pos = obj["positionMs"]?.jsonPrimitive?.longOrNull ?: 0L
            val dur = obj["durationMs"]?.jsonPrimitive?.longOrNull ?: 0L
            WatchHistoryEntry(
                mediaId = id,
                type = type,
                title = title,
                posterUrl = poster,
                positionMs = pos,
                durationMs = dur,
                watched = watched
            )
        }

        updateActiveProfile { profile ->
            val merged = (importedEntries + profile.watchHistory).distinctBy { "${it.mediaId}_${it.episodeId}" }
            profile.copy(watchHistory = merged)
        }
        importedEntries.size
    }
}
