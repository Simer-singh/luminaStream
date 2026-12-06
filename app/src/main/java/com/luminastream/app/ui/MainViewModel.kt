package com.luminastream.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.luminastream.app.LuminaApplication
import com.luminastream.app.data.model.AiRecommendation
import com.luminastream.app.data.model.AppAccountStore
import com.luminastream.app.data.model.AppSettings
import com.luminastream.app.data.model.EpisodeItem
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.RemoteSubtitle
import com.luminastream.app.data.model.StreamSource
import com.luminastream.app.data.model.StreamTransport
import com.luminastream.app.data.model.SubtitleStyleSettings
import com.luminastream.app.data.model.UserProfile
import com.luminastream.app.data.model.UserProfileState
import com.luminastream.app.data.network.PrivacyStatus
import com.luminastream.app.data.network.TorrentStreamEngine
import com.luminastream.app.data.network.TorrentStreamState
import com.luminastream.app.data.repository.HomeCatalogData
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class ActivePlaybackSession(
    val media: MediaItem,
    val episode: EpisodeItem? = null,
    val stream: StreamSource,
    val startPositionMs: Long = 0L
)

data class ActiveExternalSubtitle(
    val baseFile: File,
    val activeFile: File,
    val label: String,
    val lang: String,
    val offsetMs: Long = 0L
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LuminaApplication
    private val profileRepo = app.profileRepository
    private val streamRepo = app.streamRepository
    private val privacyGuard = app.privacyGuard
    private val subtitleManager = app.subtitleManager
    private val streamPrewarmer = app.streamPrewarmer
    private val torrentEngine = app.torrentStreamEngine
    private val aiEngine = app.aiRecommendationEngine

    val accountStore: StateFlow<AppAccountStore> = profileRepo.accountStore.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppAccountStore()
    )

    val profileState: StateFlow<UserProfileState> = profileRepo.profileState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserProfileState()
    )

    val torrentState: StateFlow<TorrentStreamState> = torrentEngine.state

    private val _homeCatalog = MutableStateFlow(HomeCatalogData())
    val homeCatalog: StateFlow<HomeCatalogData> = _homeCatalog.asStateFlow()

    private val _isHomeLoading = MutableStateFlow(false)
    val isHomeLoading: StateFlow<Boolean> = _isHomeLoading.asStateFlow()

    private val _aiRecommendations = MutableStateFlow<List<AiRecommendation>>(emptyList())
    val aiRecommendations: StateFlow<List<AiRecommendation>> = _aiRecommendations.asStateFlow()

    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

    private val _selectedAiMood = MutableStateFlow("Balanced")
    val selectedAiMood: StateFlow<String> = _selectedAiMood.asStateFlow()

    private val _aiCustomPrompt = MutableStateFlow("")
    val aiCustomPrompt: StateFlow<String> = _aiCustomPrompt.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _selectedMedia = MutableStateFlow<MediaItem?>(null)
    val selectedMedia: StateFlow<MediaItem?> = _selectedMedia.asStateFlow()

    private val _isDetailLoading = MutableStateFlow(false)
    val isDetailLoading: StateFlow<Boolean> = _isDetailLoading.asStateFlow()

    private val _streams = MutableStateFlow<List<StreamSource>>(emptyList())
    val streams: StateFlow<List<StreamSource>> = _streams.asStateFlow()

    private val _isStreamsLoading = MutableStateFlow(false)
    val isStreamsLoading: StateFlow<Boolean> = _isStreamsLoading.asStateFlow()

    private val _activePlayback = MutableStateFlow<ActivePlaybackSession?>(null)
    val activePlayback: StateFlow<ActivePlaybackSession?> = _activePlayback.asStateFlow()

    private val _remoteSubtitles = MutableStateFlow<List<RemoteSubtitle>>(emptyList())
    val remoteSubtitles: StateFlow<List<RemoteSubtitle>> = _remoteSubtitles.asStateFlow()

    private val _isSubtitlesLoading = MutableStateFlow(false)
    val isSubtitlesLoading: StateFlow<Boolean> = _isSubtitlesLoading.asStateFlow()

    private val _activeExternalSubtitle = MutableStateFlow<ActiveExternalSubtitle?>(null)
    val activeExternalSubtitle: StateFlow<ActiveExternalSubtitle?> = _activeExternalSubtitle.asStateFlow()

    private val _privacyStatus = MutableStateFlow(privacyGuard.checkStatus())
    val privacyStatus: StateFlow<PrivacyStatus> = _privacyStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var searchJob: Job? = null

    init {
        refreshHome()
    }

    fun selectProfile(profile: UserProfile) {
        viewModelScope.launch {
            profileRepo.selectProfile(profile.id)
            refreshHome()
        }
    }

    fun verifyProfilePin(profile: UserProfile, enteredPin: String): Boolean {
        return profileRepo.verifyPin(profile, enteredPin)
    }

    fun createProfile(name: String, avatarId: String, pin: String?) {
        viewModelScope.launch {
            profileRepo.createProfile(name, avatarId, pin)
            _statusMessage.value = "Created profile: $name"
        }
    }

    fun editProfile(profileId: String, name: String, avatarId: String, newPin: String?, clearPin: Boolean) {
        viewModelScope.launch {
            profileRepo.editProfile(profileId, name, avatarId, newPin, clearPin)
            _statusMessage.value = "Updated profile: $name"
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            profileRepo.deleteProfile(profileId)
            _statusMessage.value = "Profile deleted"
        }
    }

    fun setAskProfileOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            profileRepo.setAskProfileOnLaunch(enabled)
        }
    }

    fun refreshPrivacyStatus() {
        _privacyStatus.value = privacyGuard.checkStatus()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun refreshHome() {
        viewModelScope.launch {
            _isHomeLoading.value = true
            val state = profileRepo.profileState.first()
            _selectedAiMood.value = state.settings.preferredAiMood
            val catalog = streamRepo.loadHomeCatalog(state.addons, state.settings.tmdbApiKey)
            _homeCatalog.value = catalog
            _isHomeLoading.value = false
            refreshAiRecommendations(
                moodId = _selectedAiMood.value,
                customPrompt = _aiCustomPrompt.value
            )
        }
    }

    fun refreshAiRecommendations(
        moodId: String = _selectedAiMood.value,
        customPrompt: String = _aiCustomPrompt.value
    ) {
        _selectedAiMood.value = moodId
        _aiCustomPrompt.value = customPrompt
        viewModelScope.launch {
            _isAiLoading.value = true
            val state = profileRepo.profileState.first()
            val catalog = _homeCatalog.value
            val pool = catalog.trendingMovies + catalog.trendingSeries
            _aiRecommendations.value = aiEngine.generateRecommendations(
                profile = state,
                catalogItems = pool,
                moodId = moodId,
                customPrompt = customPrompt,
                addons = state.addons,
                tmdbApiKey = state.settings.tmdbApiKey,
                geminiApiKey = state.settings.geminiApiKey
            )
            _isAiLoading.value = false
        }
    }

    fun askAiSimilarTo(media: MediaItem) {
        val genrePart = media.genres.take(2).joinToString(" ")
        val prompt = "${media.title} $genrePart ${media.type.label}".trim()
        refreshAiRecommendations(moodId = _selectedAiMood.value, customPrompt = prompt)
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(300)
            _isSearching.value = true
            val state = profileState.value
            _searchResults.value = streamRepo.search(query, state.addons, state.settings.tmdbApiKey)
            _isSearching.value = false
        }
    }

    fun openMediaDetail(item: MediaItem) {
        _selectedMedia.value = item
        _streams.value = emptyList()
        viewModelScope.launch {
            _isDetailLoading.value = true
            val state = profileState.value
            val detailed = streamRepo.loadDetails(item, state.addons, state.settings.tmdbApiKey)
            _selectedMedia.value = detailed
            _isDetailLoading.value = false
            if (detailed.type == MediaType.MOVIE) {
                loadStreamsFor(detailed, null)
            }
        }
    }

    fun loadStreamsFor(item: MediaItem, episode: EpisodeItem?) {
        viewModelScope.launch {
            _isStreamsLoading.value = true
            refreshPrivacyStatus()
            val state = profileState.value
            val targetId = episode?.id ?: item.stremioId
            val fetched = streamRepo.fetchStreams(
                type = item.type,
                stremioId = targetId,
                addons = state.addons,
                preferDirectHttps = state.settings.preferDirectHttpsStreams
            )
            _streams.value = fetched
            _isStreamsLoading.value = false
            if (state.settings.prewarmTopStream) {
                fetched.firstOrNull { !it.url.isNullOrBlank() }?.let { topStream ->
                    launch { streamPrewarmer.prewarm(topStream) }
                }
            }
        }
    }

    fun startPlayback(media: MediaItem, episode: EpisodeItem?, stream: StreamSource): Boolean {
        val history = profileState.value.watchHistory.firstOrNull {
            it.mediaId == media.id && it.episodeId == episode?.id
        }
        val resumePos = if (history != null && !history.watched && history.positionMs > 5_000L) {
            history.positionMs
        } else {
            0L
        }
        _remoteSubtitles.value = emptyList()
        _activeExternalSubtitle.value = null

        if (stream.transport == StreamTransport.P2P_MAGNET) {
            val magnet = stream.magnetUri
            if (magnet.isNullOrBlank()) {
                _statusMessage.value = "Invalid torrent/magnet source"
                return false
            }
            val torrentSettings = profileState.value.settings.torrentSettings
            val started = runCatching {
                torrentEngine.startMagnetStream(
                    magnetOrHash = magnet,
                    title = stream.title.ifBlank { media.title },
                    preferredFileIdx = stream.fileIdx,
                    settings = torrentSettings
                )
            }
            if (started.isFailure) {
                _statusMessage.value = "Could not start torrent engine: ${started.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
                return false
            }
        } else {
            torrentEngine.stopCurrentStream(clearFiles = profileState.value.settings.torrentSettings.autoCleanCacheOnExit)
        }

        _activePlayback.value = ActivePlaybackSession(
            media = media,
            episode = episode,
            stream = stream,
            startPositionMs = resumePos
        )
        return true
    }

    fun startDirectMagnetPlayback(
        rawMagnetOrHash: String,
        customTitle: String = "",
        attachMedia: MediaItem? = null,
        episode: EpisodeItem? = null
    ): Boolean {
        val normalized = TorrentStreamEngine.normalizeMagnet(rawMagnetOrHash, customTitle.ifBlank { attachMedia?.title })
        if (normalized == null) {
            _statusMessage.value = "Please enter a valid magnet:?xt=urn:btih:... link or 40-char infoHash."
            return false
        }
        val title = customTitle.trim().ifBlank {
            attachMedia?.title ?: TorrentStreamEngine.extractDisplayTitle(normalized)
        }
        viewModelScope.launch {
            profileRepo.saveMagnetSource(title = title, magnetUri = normalized)
        }
        val targetMedia = attachMedia ?: MediaItem(
            id = "magnet_${normalized.hashCode()}",
            title = title,
            type = MediaType.MOVIE,
            overview = "Direct P2P Magnet Stream"
        )
        val source = StreamSource(
            id = "magnet_${UUID.randomUUID()}",
            addonName = "Direct Magnet",
            title = title,
            qualityTag = "P2P",
            rawMagnetUri = normalized,
            transport = StreamTransport.P2P_MAGNET,
            sizeOrMeta = "Built-in Torrent Streamer"
        )
        startPlayback(targetMedia, episode, source)
        return true
    }

    fun saveMagnetOnly(title: String, rawMagnetOrHash: String): Boolean {
        val normalized = TorrentStreamEngine.normalizeMagnet(rawMagnetOrHash, title)
        if (normalized == null) {
            _statusMessage.value = "Invalid magnet link or infoHash."
            return false
        }
        val cleanTitle = title.trim().ifBlank { TorrentStreamEngine.extractDisplayTitle(normalized) }
        viewModelScope.launch {
            profileRepo.saveMagnetSource(cleanTitle, normalized)
            _statusMessage.value = "Saved magnet source: $cleanTitle"
        }
        return true
    }

    fun removeSavedMagnet(id: String) {
        viewModelScope.launch {
            profileRepo.removeMagnetSource(id)
        }
    }

    fun selectTorrentVideoFile(fileIndex: Int) {
        torrentEngine.selectVideoFile(fileIndex)
    }

    fun stopActiveTorrentIfNeeded() {
        val autoClean = profileState.value.settings.torrentSettings.autoCleanCacheOnExit
        torrentEngine.stopCurrentStream(clearFiles = autoClean)
    }

    fun clearTorrentCache() {
        torrentEngine.clearAllCachedTorrents()
        _statusMessage.value = "Torrent stream cache cleared"
    }

    fun searchSubtitlesForActiveSession() {
        val session = _activePlayback.value ?: return
        viewModelScope.launch {
            _isSubtitlesLoading.value = true
            val state = profileState.value
            val targetId = session.episode?.id ?: session.media.stremioId
            val found = subtitleManager.searchSubtitles(state.addons, session.media.type, targetId)
            val prefLang = state.settings.subtitleStyle.preferredLanguage.lowercase()
            _remoteSubtitles.value = found.sortedBy { if (it.lang.lowercase().startsWith(prefLang)) 0 else 1 }
            _isSubtitlesLoading.value = false
        }
    }

    fun downloadAndApplySubtitle(remote: RemoteSubtitle) {
        viewModelScope.launch {
            _isSubtitlesLoading.value = true
            subtitleManager.downloadSubtitle(remote).onSuccess { file ->
                _activeExternalSubtitle.value = ActiveExternalSubtitle(
                    baseFile = file,
                    activeFile = file,
                    label = remote.label,
                    lang = remote.lang,
                    offsetMs = 0L
                )
                _statusMessage.value = "Subtitle downloaded: ${remote.label}"
            }.onFailure { err ->
                _statusMessage.value = "Subtitle download failed: ${err.message}"
            }
            _isSubtitlesLoading.value = false
        }
    }

    fun importLocalSubtitle(uri: Uri) {
        viewModelScope.launch {
            subtitleManager.importLocalSubtitle(uri).onSuccess { (file, name) ->
                _activeExternalSubtitle.value = ActiveExternalSubtitle(
                    baseFile = file,
                    activeFile = file,
                    label = name,
                    lang = "local",
                    offsetMs = 0L
                )
                _statusMessage.value = "Loaded local subtitle: $name"
            }.onFailure { err ->
                _statusMessage.value = "Could not load subtitle: ${err.message}"
            }
        }
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        val current = _activeExternalSubtitle.value ?: run {
            _statusMessage.value = "Download or load an external subtitle first to adjust sync offset."
            return
        }
        val nextOffset = (current.offsetMs + deltaMs).coerceIn(-30_000L, 30_000L)
        applySubtitleOffset(current, nextOffset)
    }

    fun resetSubtitleOffset() {
        val current = _activeExternalSubtitle.value ?: return
        applySubtitleOffset(current, 0L)
    }

    private fun applySubtitleOffset(current: ActiveExternalSubtitle, targetOffsetMs: Long) {
        viewModelScope.launch {
            subtitleManager.createSyncedSubtitleFile(current.baseFile, targetOffsetMs).onSuccess { shifted ->
                _activeExternalSubtitle.value = current.copy(
                    activeFile = shifted,
                    offsetMs = targetOffsetMs
                )
            }.onFailure { err ->
                _statusMessage.value = "Sync failed: ${err.message}"
            }
        }
    }

    fun clearVideoCache() {
        app.clearVideoCache()
        _statusMessage.value = "Video stream cache cleared"
    }

    fun clearImageCache() {
        app.clearImageCache()
        _statusMessage.value = "Poster image cache cleared"
    }

    fun clearExternalSubtitle() {
        _activeExternalSubtitle.value = null
    }

    fun updateSubtitleStyle(transform: (SubtitleStyleSettings) -> SubtitleStyleSettings) {
        updateSettings { it.copy(subtitleStyle = transform(it.subtitleStyle)) }
    }

    fun savePlaybackProgress(positionMs: Long, durationMs: Long) {
        val session = _activePlayback.value ?: return
        if (session.media.id.startsWith("magnet_")) return
        viewModelScope.launch {
            val epLabel = session.episode?.let { "S${it.season}E${it.episode} • ${it.title}" }
            profileRepo.savePlaybackProgress(
                item = session.media,
                episodeId = session.episode?.id,
                episodeLabel = epLabel,
                positionMs = positionMs,
                durationMs = durationMs
            )
        }
    }

    fun toggleLibrary(item: MediaItem) {
        viewModelScope.launch {
            profileRepo.toggleLibraryItem(item)
        }
    }

    fun toggleWatched(item: MediaItem, episode: EpisodeItem? = null) {
        viewModelScope.launch {
            val epLabel = episode?.let { "S${it.season}E${it.episode} • ${it.title}" }
            profileRepo.toggleWatched(item, episode?.id, epLabel)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            profileRepo.updateSettings(transform)
        }
    }

    fun installAddon(url: String) {
        viewModelScope.launch {
            val result = streamRepo.installAddon(url)
            result.onSuccess { addon ->
                profileRepo.addAddon(addon)
                _statusMessage.value = "Installed addon: ${addon.name}"
                refreshHome()
            }.onFailure { err ->
                _statusMessage.value = "Failed to install addon: ${err.message ?: "Invalid manifest"}"
            }
        }
    }

    fun toggleAddon(addonId: String) {
        viewModelScope.launch {
            profileRepo.toggleAddon(addonId)
        }
    }

    fun removeAddon(addonId: String) {
        viewModelScope.launch {
            profileRepo.removeAddon(addonId)
        }
    }

    fun exportProfileJson(onReady: (String) -> Unit) {
        viewModelScope.launch {
            onReady(profileRepo.exportProfileJson())
        }
    }

    fun importProfileJson(rawJson: String) {
        viewModelScope.launch {
            val res = profileRepo.importProfileOrWatchHistory(rawJson)
            res.onSuccess { count ->
                _statusMessage.value = "Imported $count items into your profile"
            }.onFailure { err ->
                _statusMessage.value = "Import failed: ${err.message}"
            }
        }
    }
}
