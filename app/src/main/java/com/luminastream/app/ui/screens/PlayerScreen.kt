package com.luminastream.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.luminastream.app.LuminaApplication
import com.luminastream.app.data.model.AppSettings
import com.luminastream.app.data.model.PlayerAspectMode
import com.luminastream.app.data.model.RemoteSubtitle
import com.luminastream.app.data.model.StreamTransport
import com.luminastream.app.data.model.SubtitleEdgeStyle
import com.luminastream.app.data.model.SubtitleStyleSettings
import com.luminastream.app.data.model.SubtitleTextColor
import com.luminastream.app.data.network.TorrentPhase
import com.luminastream.app.data.network.TorrentStreamState
import com.luminastream.app.ui.ActiveExternalSubtitle
import com.luminastream.app.ui.ActivePlaybackSession
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private data class EmbeddedTextTrack(
    val group: Tracks.Group,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean
)

private data class EmbeddedAudioTrack(
    val group: Tracks.Group,
    val trackIndex: Int,
    val label: String,
    val detail: String,
    val supported: Boolean,
    val selected: Boolean
)

private enum class DragMode {
    NONE, BRIGHTNESS, VOLUME, SEEK
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    session: ActivePlaybackSession,
    settings: AppSettings,
    torrentState: TorrentStreamState,
    remoteSubtitles: List<RemoteSubtitle>,
    isSubtitlesLoading: Boolean,
    activeExternalSubtitle: ActiveExternalSubtitle?,
    onSearchSubtitles: () -> Unit,
    onDownloadSubtitle: (RemoteSubtitle) -> Unit,
    onImportLocalSubtitle: (Uri) -> Unit,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    onClearExternalSubtitle: () -> Unit,
    onUpdateSubtitleStyle: ((SubtitleStyleSettings) -> SubtitleStyleSettings) -> Unit,
    onSelectTorrentFile: (Int) -> Unit,
    onStopTorrent: () -> Unit,
    onSaveProgress: (Long, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val app = context.applicationContext as LuminaApplication
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val isTorrentStream = session.stream.transport == StreamTransport.P2P_MAGNET
    val activeMediaUrl = if (isTorrentStream) torrentState.localStreamUrl.orEmpty() else session.stream.url.orEmpty()

    var showControls by remember { mutableStateOf(true) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showTorrentFilesSheet by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(session.startPositionMs) }
    var bufferedAheadSec by remember { mutableIntStateOf(0) }
    var retryCount by remember { mutableIntStateOf(0) }
    var reconnectingText by remember { mutableStateOf<String?>(null) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var baseSpeed by remember { mutableFloatStateOf(settings.defaultPlaybackSpeed) }
    var isHoldBoosted by remember { mutableStateOf(false) }
    var seekOverlayText by remember { mutableStateOf<String?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var gestureHudIsBrightness by remember { mutableStateOf(false) }
    var currentResizeMode by remember {
        mutableIntStateOf(
            when (settings.defaultAspectMode) {
                PlayerAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                PlayerAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                PlayerAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
        )
    }
    var containerWidthPx by remember { mutableIntStateOf(1) }
    var containerHeightPx by remember { mutableIntStateOf(1) }
    var embeddedTracks by remember { mutableStateOf<List<EmbeddedTextTrack>>(emptyList()) }
    var embeddedAudioTracks by remember { mutableStateOf<List<EmbeddedAudioTrack>>(emptyList()) }
    var audioBoostPercent by remember { mutableIntStateOf(settings.audioBoostPercent.coerceIn(0, 100)) }
    var audioSessionId by remember { mutableIntStateOf(C.AUDIO_SESSION_ID_UNSET) }
    var isSystemMuted by remember { mutableStateOf(false) }
    var subtitlesDisabled by remember { mutableStateOf(!settings.subtitleStyle.enabledByDefault) }

    val localSubtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportLocalSubtitle(uri)
        }
    }

    val exoPlayer = remember(session.stream.id) {
        app.trimImageMemoryForPlayback()

        val isLite = settings.lowEndLiteMode || app.hardwareTier.isLowRamDevice
        val preset = if (isLite && (settings.bufferPreset == com.luminastream.app.data.model.BufferPreset.HIGH_BITRATE ||
                settings.bufferPreset == com.luminastream.app.data.model.BufferPreset.ULTRA_FAST)
        ) {
            com.luminastream.app.data.model.BufferPreset.LOW_RAM_LITE
        } else {
            settings.bufferPreset
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                preset.minBufferMs,
                preset.maxBufferMs,
                preset.playbackBufferMs,
                preset.rebufferMs
            )
            .setBackBuffer(preset.backBufferMs, true)
            .setTargetBufferBytes(preset.targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(!isLite)
            .build()

        // Prefer FFmpeg software extension audio decoder so AC-3, E-AC-3, DTS, TrueHD,
        // FLAC, Opus, and multi-channel MKV audio play cleanly instead of silently failing.
        val extensionMode = if (settings.preferSoftwareAudioDecoder) {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        } else {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(extensionMode)

        val trackSelector = DefaultTrackSelector(context).apply {
            val builder = buildUponParameters()
                .setForceLowestBitrate(false)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .setExceedAudioConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedChannelCountAdaptiveness(true)
                .setAllowAudioMixedSampleRateAdaptiveness(true)
            if (settings.preferredAudioLanguage.isNotBlank() && settings.preferredAudioLanguage != "auto") {
                builder.setPreferredAudioLanguage(settings.preferredAudioLanguage)
            }
            if (settings.capAdaptiveTo720p || isLite) {
                builder.setMaxVideoSize(1280, 720)
                builder.setMaxVideoBitrate(3_500_000)
            }
            setParameters(builder)
        }

        val dataSourceFactory = if (isTorrentStream) {
            // Dedicated HTTP/1.1 localhost data source with generous read timeout for P2P piece waits
            DefaultHttpDataSource.Factory()
                .setUserAgent("LuminaStream/1.2 (Android)")
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(60_000)
                .setAllowCrossProtocolRedirects(true)
        } else {
            val upstreamFactory = OkHttpDataSource.Factory(app.streamingOkHttpClient).apply {
                setUserAgent("LuminaStream/1.2 (Android)")
                if (session.stream.headers.isNotEmpty()) {
                    setDefaultRequestProperties(session.stream.headers)
                }
            }
            CacheDataSource.Factory()
                .setCache(app.mediaCache)
                .setUpstreamDataSourceFactory(upstreamFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        }

        val mediaSourceFactory = if (!isTorrentStream && session.stream.url.orEmpty().contains(".m3u8", ignoreCase = true)) {
            HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
        } else {
            DefaultMediaSourceFactory(dataSourceFactory)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setBandwidthMeter(app.bandwidthMeter)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                volume = 1.0f
                playbackParameters = PlaybackParameters(settings.defaultPlaybackSpeed)
                if (!isTorrentStream && !session.stream.url.isNullOrBlank()) {
                    val mediaItem = MediaItem.fromUri(session.stream.url)
                    setMediaItem(mediaItem)
                    prepare()
                    if (session.startPositionMs > 0L) {
                        seekTo(session.startPositionMs)
                    }
                    playWhenReady = true
                }
            }
    }

    // Optional hardware LoudnessEnhancer for quiet dialogue / surround downmixes
    val loudnessEnhancer = remember(audioSessionId) {
        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
            runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        } else {
            null
        }
    }

    LaunchedEffect(loudnessEnhancer, audioBoostPercent) {
        runCatching {
            val enhancer = loudnessEnhancer ?: return@LaunchedEffect
            if (audioBoostPercent > 0) {
                // Up to +1500 mB (+15 dB) safe gain boost
                enhancer.setTargetGain(audioBoostPercent * 15)
                enhancer.enabled = true
            } else {
                enhancer.setTargetGain(0)
                enhancer.enabled = false
            }
        }
    }

    DisposableEffect(loudnessEnhancer) {
        onDispose {
            runCatching { loudnessEnhancer?.release() }
        }
    }

    // Load local HTTP Range torrent stream URL once metadata is fetched
    LaunchedEffect(activeMediaUrl) {
        if (isTorrentStream && activeMediaUrl.isNotBlank()) {
            val mediaItem = MediaItem.fromUri(activeMediaUrl)
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.volume = 1.0f
            exoPlayer.prepare()
            if (session.startPositionMs > 0L) {
                exoPlayer.seekTo(session.startPositionMs)
            }
            exoPlayer.playWhenReady = true
        }
    }

    // Re-attach external or time-shifted subtitle seamlessly while preserving exact playback position
    LaunchedEffect(activeExternalSubtitle?.activeFile?.absolutePath, activeMediaUrl) {
        val extSub = activeExternalSubtitle ?: return@LaunchedEffect
        if (activeMediaUrl.isBlank()) return@LaunchedEffect
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = exoPlayer.playWhenReady
        val mime = if (extSub.activeFile.extension.equals("vtt", true)) {
            MimeTypes.TEXT_VTT
        } else {
            MimeTypes.APPLICATION_SUBRIP
        }
        val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(extSub.activeFile))
            .setMimeType(mime)
            .setLanguage(extSub.lang)
            .setLabel(extSub.label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()

        val updatedItem = MediaItem.Builder()
            .setUri(activeMediaUrl)
            .setSubtitleConfigurations(listOf(subConfig))
            .build()

        subtitlesDisabled = false
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        exoPlayer.setMediaItem(updatedItem, resumePos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying
    }

    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        // Ensure hardware volume buttons always adjust media audio during playback
        activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    exoPlayer.volume = 1.0f
                    val sid = exoPlayer.audioSessionId
                    if (sid != C.AUDIO_SESSION_ID_UNSET && sid > 0) {
                        audioSessionId = sid
                    }
                }
            }

            override fun onAudioSessionIdChanged(newAudioSessionId: Int) {
                if (newAudioSessionId != C.AUDIO_SESSION_ID_UNSET && newAudioSessionId > 0) {
                    audioSessionId = newAudioSessionId
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    retryCount = 0
                    reconnectingText = null
                    exoPlayer.volume = 1.0f
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (retryCount < 3) {
                    retryCount++
                    reconnectingText = "Reconnecting stream (attempt $retryCount/3)..."
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(0L)
                    exoPlayer.seekTo(resumeAt)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    reconnectingText = "Stream error: ${error.errorCodeName}"
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val foundText = mutableListOf<EmbeddedTextTrack>()
                val foundAudio = mutableListOf<EmbeddedAudioTrack>()

                for (group in tracks.groups) {
                    when (group.type) {
                        C.TRACK_TYPE_TEXT -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                val label = fmt.label
                                    ?: fmt.language?.let { Locale.forLanguageTag(it).displayLanguage }
                                    ?: "Subtitle Track ${foundText.size + 1}"
                                foundText += EmbeddedTextTrack(
                                    group = group,
                                    trackIndex = i,
                                    label = label,
                                    selected = group.isTrackSelected(i)
                                )
                            }
                        }

                        C.TRACK_TYPE_AUDIO -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                val langName = fmt.language?.takeIf { it.isNotBlank() && it != "und" }
                                    ?.let { Locale.forLanguageTag(it).displayLanguage.replaceFirstChar { c -> c.uppercase() } }
                                val label = fmt.label?.takeIf { it.isNotBlank() }
                                    ?: langName
                                    ?: "Audio Track ${foundAudio.size + 1}"
                                val codecLabel = friendlyAudioCodec(fmt.sampleMimeType, fmt.codecs)
                                val chLabel = when (fmt.channelCount) {
                                    1 -> "Mono"
                                    2 -> "Stereo 2.0"
                                    6 -> "5.1 Surround"
                                    8 -> "7.1 Surround"
                                    else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
                                }
                                val detail = listOf(codecLabel, chLabel)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • ")
                                foundAudio += EmbeddedAudioTrack(
                                    group = group,
                                    trackIndex = i,
                                    label = label,
                                    detail = detail,
                                    supported = group.isTrackSupported(i),
                                    selected = group.isTrackSelected(i)
                                )
                            }
                        }
                    }
                }

                embeddedTracks = foundText
                embeddedAudioTracks = foundAudio

                // Auto-recover if video has audio tracks but none is currently selected
                if (foundAudio.isNotEmpty() && foundAudio.none { it.selected }) {
                    val fallback = foundAudio.firstOrNull { it.supported } ?: foundAudio.first()
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                        .setOverrideForType(
                            TrackSelectionOverride(fallback.group.mediaTrackGroup, fallback.trackIndex)
                        )
                        .build()
                }
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            onSaveProgress(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            if (isTorrentStream) {
                onStopTorrent()
            }
            activity?.volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            bufferedAheadSec = ((exoPlayer.bufferedPosition - currentPositionMs) / 1000L).coerceAtLeast(0L).toInt()
            val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1
            isSystemMuted = curVol == 0
            tick++
            if (tick % 10 == 0 && durationMs > 0L) {
                onSaveProgress(currentPositionMs, durationMs)
            }
            delay(if (showControls) 500 else 1_000)
        }
    }

    LaunchedEffect(seekOverlayText) {
        if (seekOverlayText != null) {
            delay(750)
            seekOverlayText = null
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(900)
            gestureHudText = null
        }
    }

    val anySheetOpen = showSubtitleSheet || showAudioSheet || showTorrentFilesSheet

    LaunchedEffect(showControls, isPlaying, isLocked, anySheetOpen) {
        if (showControls && isPlaying && !isLocked && !anySheetOpen) {
            delay(settings.controlsAutoHideSeconds.coerceIn(2, 10) * 1_000L)
            showControls = false
        }
    }

    val skipMs = settings.doubleTapSeekSeconds * 1_000L
    val subStyle = settings.subtitleStyle

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                containerWidthPx = it.width.coerceAtLeast(1)
                containerHeightPx = it.height.coerceAtLeast(1)
            }
            .pointerInput(isLocked, skipMs, baseSpeed, settings.holdSpeedMultiplier, anySheetOpen) {
                detectTapGestures(
                    onTap = {
                        if (!anySheetOpen) {
                            showControls = !showControls
                        }
                    },
                    onDoubleTap = { offset ->
                        if (isLocked || anySheetOpen) return@detectTapGestures
                        val isLeft = offset.x < containerWidthPx / 2f
                        val target = if (isLeft) {
                            (exoPlayer.currentPosition - skipMs).coerceAtLeast(0L)
                        } else {
                            (exoPlayer.currentPosition + skipMs).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L))
                        }
                        exoPlayer.seekTo(target)
                        seekOverlayText = if (isLeft) "-${settings.doubleTapSeekSeconds}s" else "+${settings.doubleTapSeekSeconds}s"
                    },
                    onLongPress = {
                        if (isLocked || anySheetOpen) return@detectTapGestures
                        isHoldBoosted = true
                        exoPlayer.playbackParameters = PlaybackParameters(settings.holdSpeedMultiplier)
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (isHoldBoosted) {
                            isHoldBoosted = false
                            exoPlayer.playbackParameters = PlaybackParameters(baseSpeed)
                        }
                    }
                )
            }
    ) {
        // Gesture drag overlay for Brightness, Volume, and Horizontal Seek
        var dragMode by remember { mutableStateOf(DragMode.NONE) }
        var dragStartIsLeft by remember { mutableStateOf(true) }
        var dragStartVal by remember { mutableFloatStateOf(0f) }
        var dragSeekTargetMs by remember { mutableLongStateOf(0L) }
        var dragAccumX by remember { mutableFloatStateOf(0f) }
        var dragAccumY by remember { mutableFloatStateOf(0f) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(
                    isLocked,
                    anySheetOpen,
                    settings.enableBrightnessVolumeSwipes,
                    settings.enableHorizontalSeekSwipe
                ) {
                    if (isLocked || anySheetOpen) return@pointerInput
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            dragMode = DragMode.NONE
                            dragAccumX = 0f
                            dragAccumY = 0f
                            dragStartIsLeft = startOffset.x < containerWidthPx / 2f
                            dragStartVal = if (dragStartIsLeft) {
                                val cur = activity?.window?.attributes?.screenBrightness ?: 0.5f
                                if (cur < 0f) 0.5f else cur
                            } else {
                                val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                                val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
                                curVol.toFloat() / maxVol.toFloat()
                            }
                            dragSeekTargetMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumX += dragAmount.x
                            dragAccumY += dragAmount.y
                            if (dragMode == DragMode.NONE && (abs(dragAccumX) > 18f || abs(dragAccumY) > 18f)) {
                                dragMode = if (abs(dragAccumX) > abs(dragAccumY) && settings.enableHorizontalSeekSwipe) {
                                    DragMode.SEEK
                                } else if (settings.enableBrightnessVolumeSwipes) {
                                    if (dragStartIsLeft) DragMode.BRIGHTNESS else DragMode.VOLUME
                                } else {
                                    DragMode.NONE
                                }
                            }
                            when (dragMode) {
                                DragMode.BRIGHTNESS -> {
                                    val delta = -dragAccumY / (containerHeightPx * 0.7f)
                                    val next = (dragStartVal + delta).coerceIn(0.05f, 1.0f)
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = next
                                        win.attributes = lp
                                    }
                                    gestureHudIsBrightness = true
                                    gestureHudText = "Brightness ${(next * 100).roundToInt()}%"
                                }

                                DragMode.VOLUME -> {
                                    val delta = -dragAccumY / (containerHeightPx * 0.7f)
                                    val next = (dragStartVal + delta).coerceIn(0f, 1f)
                                    audioManager?.let { am ->
                                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val targetIdx = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
                                        isSystemMuted = targetIdx == 0
                                    }
                                    gestureHudIsBrightness = false
                                    gestureHudText = "Volume ${(next * 100).roundToInt()}%"
                                }

                                DragMode.SEEK -> {
                                    val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                                    if (maxDur > 0L) {
                                        val deltaMs = ((dragAccumX / containerWidthPx) * 90_000f).toLong()
                                        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, maxDur)
                                        dragSeekTargetMs = target
                                        val prefix = if (deltaMs >= 0) "+" else ""
                                        seekOverlayText = "$prefix${deltaMs / 1000L}s • ${formatTime(target)}"
                                    }
                                }

                                DragMode.NONE -> Unit
                            }
                        },
                        onDragEnd = {
                            if (dragMode == DragMode.SEEK && exoPlayer.duration > 0L) {
                                exoPlayer.seekTo(dragSeekTargetMs)
                            }
                            dragMode = DragMode.NONE
                        },
                        onDragCancel = {
                            dragMode = DragMode.NONE
                        }
                    )
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = currentResizeMode
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        applySubtitleStyleToView(this, subStyle)
                    }
                },
                update = { view ->
                    view.resizeMode = currentResizeMode
                    applySubtitleStyleToView(view, subStyle)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle Unmute Banner when device media volume is at 0%
        AnimatedVisibility(
            visible = isSystemMuted && !anySheetOpen && !(isTorrentStream && activeMediaUrl.isBlank()),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 68.dp)
        ) {
            Surface(
                onClick = {
                    audioManager?.let { am ->
                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val target = (maxVol * 0.65f).roundToInt().coerceAtLeast(1)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                        isSystemMuted = false
                    }
                    exoPlayer.volume = 1.0f
                },
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Device volume is muted • Tap to unmute",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        // Torrent Connection / Metadata Buffering Overlay (before video starts)
        if (isTorrentStream && activeMediaUrl.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.84f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (torrentState.phase == TorrentPhase.ERROR) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(40.dp)
                            )
                            Text("Torrent Stream Failed", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = torrentState.errorMessage ?: "Could not connect to peers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onBack) {
                                Text("Go Back")
                            }
                        } else {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = torrentState.phase.label,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = torrentState.title.ifBlank { session.media.title },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${torrentState.peers} peers • ${torrentState.seeds} seeds • ${formatSpeed(torrentState.downloadSpeedBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FilledTonalButton(onClick = onBack) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        } else if (isBuffering) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Hold-to-2x Pill Indicator
        AnimatedVisibility(
            visible = isHoldBoosted,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${settings.holdSpeedMultiplier}x Speed",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Brightness / Volume Swipe HUD Pill
        AnimatedVisibility(
            visible = gestureHudText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (gestureHudIsBrightness) Icons.Rounded.BrightnessHigh else Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = gestureHudText.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }

        // Double-Tap / Drag Seek Badge
        AnimatedVisibility(
            visible = seekOverlayText != null && gestureHudText == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.75f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = seekOverlayText.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                )
            }
        }

        // Controls Overlay
        AnimatedVisibility(
            visible = showControls && !anySheetOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(18.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = session.media.title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subTitleLine = session.episode?.let { ep -> "S${ep.season}E${ep.episode} • ${ep.title}" }
                                ?: torrentState.selectedFileName.takeIf { isTorrentStream && it.isNotBlank() }
                            subTitleLine?.let { line ->
                                Text(
                                    text = line,
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isLocked) {
                            if (isTorrentStream && settings.showTorrentHudInPlayer) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text(
                                        text = "${formatSpeed(torrentState.downloadSpeedBytes)} • ${torrentState.peers}P • ${torrentState.progressPercent.toInt()}%",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            if (isTorrentStream && torrentState.videoFiles.size > 1) {
                                IconButton(onClick = { showTorrentFilesSheet = true }) {
                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = "Torrent Files", tint = Color.White)
                                }
                            }
                            IconButton(onClick = { showAudioSheet = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.Audiotrack,
                                    contentDescription = "Audio Tracks & Boost",
                                    tint = if (audioBoostPercent > 0) MaterialTheme.colorScheme.primary else Color.White
                                )
                            }
                            IconButton(onClick = {
                                showSubtitleSheet = true
                                if (remoteSubtitles.isEmpty()) {
                                    onSearchSubtitles()
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Subtitles,
                                    contentDescription = "Subtitles & Sync",
                                    tint = if (!subtitlesDisabled) MaterialTheme.colorScheme.primary else Color.White
                                )
                            }
                            IconButton(onClick = {
                                val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                val next = speeds[(speeds.indexOf(baseSpeed) + 1) % speeds.size]
                                baseSpeed = next
                                exoPlayer.playbackParameters = PlaybackParameters(next)
                            }) {
                                Icon(Icons.Rounded.Speed, contentDescription = "Playback speed", tint = Color.White)
                            }
                            Text(
                                text = "${baseSpeed}x",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                            IconButton(onClick = {
                                currentResizeMode = when (currentResizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            }) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect Ratio", tint = Color.White)
                            }
                        }
                        IconButton(onClick = { isLocked = !isLocked }) {
                            Icon(
                                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = "Lock controls",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Center Play/Pause & Skip Controls
                if (!isLocked) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            exoPlayer.seekTo((exoPlayer.currentPosition - skipMs).coerceAtLeast(0L))
                            seekOverlayText = "-${settings.doubleTapSeekSeconds}s"
                        }) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Rewind", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                        Surface(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play or Pause",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        IconButton(onClick = {
                            exoPlayer.seekTo((exoPlayer.currentPosition + skipMs).coerceAtMost(durationMs))
                            seekOverlayText = "+${settings.doubleTapSeekSeconds}s"
                        }) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Forward", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }

                    // Bottom Scrubber
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        Slider(
                            value = if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            onValueChange = { fraction ->
                                if (durationMs > 0L) {
                                    exoPlayer.seekTo((fraction * durationMs).toLong())
                                }
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatTime(currentPositionMs),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                            val centerStatus = reconnectingText ?: if (isTorrentStream) {
                                "P2P ${formatSpeed(torrentState.downloadSpeedBytes)} • ${torrentState.peers} peers • +${bufferedAheadSec}s"
                            } else {
                                "+${bufferedAheadSec}s buffered • Hold ${settings.holdSpeedMultiplier}x"
                            }
                            Text(
                                text = centerStatus,
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = formatTime(durationMs),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        // Torrent Multi-File Picker Sheet (for Season Packs / multi-video magnets)
        AnimatedVisibility(
            visible = showTorrentFilesSheet,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                modifier = Modifier
                    .fillMaxHeight()
                    .width(360.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Torrent Video Files", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { showTorrentFilesSheet = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(torrentState.videoFiles, key = { it.index }) { file ->
                            val selected = file.index == torrentState.selectedFileIndex
                            Card(
                                onClick = {
                                    onSelectTorrentFile(file.index)
                                    showTorrentFilesSheet = false
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatFileSize(file.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // In-Player Audio Tracks & Sound Boost Panel
        AnimatedVisibility(
            visible = showAudioSheet,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            AudioControlPanel(
                audioTracks = embeddedAudioTracks,
                audioBoostPercent = audioBoostPercent,
                isSystemMuted = isSystemMuted,
                onClose = { showAudioSheet = false },
                onSelectAudioTrack = { track ->
                    exoPlayer.volume = 1.0f
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                        .setOverrideForType(
                            TrackSelectionOverride(track.group.mediaTrackGroup, track.trackIndex)
                        )
                        .build()
                },
                onBoostChange = { pct -> audioBoostPercent = pct },
                onUnmuteDevice = {
                    audioManager?.let { am ->
                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, (maxVol * 0.7f).roundToInt().coerceAtLeast(1), 0)
                        isSystemMuted = false
                    }
                    exoPlayer.volume = 1.0f
                }
            )
        }

        // In-Player Subtitle Options, Download, Audio Sync & Customization Panel
        AnimatedVisibility(
            visible = showSubtitleSheet,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            SubtitleControlPanel(
                embeddedTracks = embeddedTracks,
                subtitlesDisabled = subtitlesDisabled,
                remoteSubtitles = remoteSubtitles,
                isSubtitlesLoading = isSubtitlesLoading,
                activeExternalSubtitle = activeExternalSubtitle,
                subtitleStyle = subStyle,
                onClose = { showSubtitleSheet = false },
                onDisableSubtitles = {
                    subtitlesDisabled = true
                    onClearExternalSubtitle()
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                },
                onSelectEmbeddedTrack = { track ->
                    subtitlesDisabled = false
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, track.trackIndex))
                        .build()
                },
                onSearchSubtitles = onSearchSubtitles,
                onDownloadSubtitle = onDownloadSubtitle,
                onPickLocalFile = {
                    localSubtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                },
                onAdjustOffset = onAdjustSubtitleOffset,
                onResetOffset = onResetSubtitleOffset,
                onUpdateStyle = onUpdateSubtitleStyle
            )
        }
    }
}

@Composable
private fun AudioControlPanel(
    audioTracks: List<EmbeddedAudioTrack>,
    audioBoostPercent: Int,
    isSystemMuted: Boolean,
    onClose: () -> Unit,
    onSelectAudioTrack: (EmbeddedAudioTrack) -> Unit,
    onBoostChange: (Int) -> Unit,
    onUnmuteDevice: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
        modifier = Modifier
            .fillMaxHeight()
            .width(360.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Audio & Sound", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (isSystemMuted) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Media volume is 0%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Button(onClick = onUnmuteDevice) {
                            Text("Unmute")
                        }
                    }
                }
            }

            Text(
                text = "Volume Boost (+${audioBoostPercent}%)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Slider(
                value = audioBoostPercent.toFloat(),
                onValueChange = { onBoostChange(it.roundToInt()) },
                valueRange = 0f..100f
            )

            HorizontalDivider()

            Text("Audio Tracks (${audioTracks.size})", style = MaterialTheme.typography.labelLarge)

            if (audioTracks.isEmpty()) {
                Text(
                    text = "No embedded audio tracks detected yet. Wait for stream buffering or try another source.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(audioTracks) { track ->
                        Card(
                            onClick = { onSelectAudioTrack(track) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (track.selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.label, style = MaterialTheme.typography.bodyMedium)
                                    val meta = buildString {
                                        if (track.detail.isNotBlank()) append(track.detail)
                                        if (!track.supported) {
                                            if (isNotEmpty()) append(" • ")
                                            append("Fallback Decoder")
                                        }
                                    }
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (track.selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun friendlyAudioCodec(mime: String?, codecs: String?): String {
    val raw = (mime ?: codecs).orEmpty().lowercase(Locale.US)
    return when {
        raw.contains("eac3") || raw.contains("ec-3") -> "Dolby Digital+"
        raw.contains("ac3") || raw.contains("ac-3") -> "Dolby AC-3"
        raw.contains("truehd") || raw.contains("mlp") -> "TrueHD"
        raw.contains("dts") -> "DTS"
        raw.contains("opus") -> "Opus"
        raw.contains("flac") -> "FLAC"
        raw.contains("vorbis") -> "Vorbis"
        raw.contains("mp4a") || raw.contains("aac") -> "AAC"
        raw.contains("mpeg") || raw.contains("mp3") -> "MP3"
        else -> mime?.substringAfter('/')?.uppercase(Locale.US).orEmpty()
    }
}

@OptIn(UnstableApi::class)
private fun applySubtitleStyleToView(playerView: PlayerView, style: SubtitleStyleSettings) {
    val subView = playerView.subtitleView ?: return
    val bgAlpha = (style.backgroundOpacity.coerceIn(0f, 1f) * 255).toInt()
    val bgColor = AndroidColor.argb(bgAlpha, 0, 0, 0)
    val fgColor = style.textColor.argb.toInt()
    val edgeType = when (style.edgeStyle) {
        SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        SubtitleEdgeStyle.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
    }
    val captionStyle = CaptionStyleCompat(
        fgColor,
        bgColor,
        AndroidColor.TRANSPARENT,
        edgeType,
        AndroidColor.BLACK,
        Typeface.SANS_SERIF
    )
    subView.setApplyEmbeddedStyles(false)
    subView.setApplyEmbeddedFontSizes(false)
    subView.setStyle(captionStyle)
    subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.fontSizeSp)
    subView.setBottomPaddingFraction(style.bottomPaddingFraction.coerceIn(0.02f, 0.30f))
}

@Composable
private fun SubtitleControlPanel(
    embeddedTracks: List<EmbeddedTextTrack>,
    subtitlesDisabled: Boolean,
    remoteSubtitles: List<RemoteSubtitle>,
    isSubtitlesLoading: Boolean,
    activeExternalSubtitle: ActiveExternalSubtitle?,
    subtitleStyle: SubtitleStyleSettings,
    onClose: () -> Unit,
    onDisableSubtitles: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedTextTrack) -> Unit,
    onSearchSubtitles: () -> Unit,
    onDownloadSubtitle: (RemoteSubtitle) -> Unit,
    onPickLocalFile: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onUpdateStyle: ((SubtitleStyleSettings) -> SubtitleStyleSettings) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
        modifier = Modifier
            .fillMaxHeight()
            .width(380.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Subtitles & Sync", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0 }, label = { Text("Tracks") })
                FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1 }, label = { Text("Download") })
                FilterChip(selected = selectedTab == 2, onClick = { selectedTab = 2 }, label = { Text("Sync & Style") })
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (selectedTab) {
                0 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Card(
                                onClick = onDisableSubtitles,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (subtitlesDisabled) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Subtitles Off", style = MaterialTheme.typography.bodyMedium)
                                    if (subtitlesDisabled) Icon(Icons.Rounded.Check, contentDescription = null)
                                }
                            }
                        }

                        if (activeExternalSubtitle != null) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(activeExternalSubtitle.label, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = "Active External • Offset ${formatOffset(activeExternalSubtitle.offsetMs)}",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                    }
                                }
                            }
                        }

                        items(embeddedTracks) { track ->
                            Card(
                                onClick = { onSelectEmbeddedTrack(track) },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (!subtitlesDisabled && track.selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(track.label, style = MaterialTheme.typography.bodyMedium)
                                    if (!subtitlesDisabled && track.selected) Icon(Icons.Rounded.Check, contentDescription = null)
                                }
                            }
                        }

                        if (embeddedTracks.isEmpty() && activeExternalSubtitle == null) {
                            item {
                                Text(
                                    text = "No embedded subtitles found in this stream. Use the Download tab or load a local .SRT/.VTT file.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = onPickLocalFile, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Local File")
                                }
                                Button(
                                    onClick = {
                                        selectedTab = 1
                                        onSearchSubtitles()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download")
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("OpenSubtitles & Addons", style = MaterialTheme.typography.labelLarge)
                            FilledTonalButton(onClick = onSearchSubtitles) {
                                Text("Refresh")
                            }
                        }
                        if (isSubtitlesLoading) {
                            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (remoteSubtitles.isEmpty()) {
                            Text(
                                text = "No online subtitles found for this ID. Make sure OpenSubtitles v3 or another subtitle addon is enabled, or load a local .SRT/.VTT file from the Tracks tab.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(remoteSubtitles, key = { it.url }) { sub ->
                                    Card(
                                        onClick = { onDownloadSubtitle(sub) },
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(sub.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${sub.lang.uppercase()} • ${sub.format.uppercase()}", style = MaterialTheme.typography.labelSmall)
                                            }
                                            Icon(Icons.Rounded.CloudDownload, contentDescription = "Download", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Text("Subtitle Audio Sync", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (activeExternalSubtitle != null) {
                                    "Current offset: ${formatOffset(activeExternalSubtitle.offsetMs)} (positive delays text, negative advances)"
                                } else {
                                    "Download or load an external subtitle to enable millisecond audio sync shifting."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilledTonalButton(onClick = { onAdjustOffset(-500L) }, modifier = Modifier.weight(1f)) { Text("-0.5s") }
                                FilledTonalButton(onClick = { onAdjustOffset(-100L) }, modifier = Modifier.weight(1f)) { Text("-0.1s") }
                                FilledTonalButton(onClick = onResetOffset, modifier = Modifier.weight(1f)) { Text("0s") }
                                FilledTonalButton(onClick = { onAdjustOffset(100L) }, modifier = Modifier.weight(1f)) { Text("+0.1s") }
                                FilledTonalButton(onClick = { onAdjustOffset(500L) }, modifier = Modifier.weight(1f)) { Text("+0.5s") }
                            }
                        }

                        item { HorizontalDivider() }

                        item {
                            Text("Font Size (${subtitleStyle.fontSizeSp.toInt()}sp)", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = subtitleStyle.fontSizeSp,
                                onValueChange = { size -> onUpdateStyle { it.copy(fontSizeSp = size) } },
                                valueRange = 14f..34f
                            )
                        }

                        item {
                            Text("Text Color", style = MaterialTheme.typography.labelMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(SubtitleTextColor.entries) { colorOpt ->
                                    FilterChip(
                                        selected = subtitleStyle.textColor == colorOpt,
                                        onClick = { onUpdateStyle { it.copy(textColor = colorOpt) } },
                                        label = { Text(colorOpt.label) }
                                    )
                                }
                            }
                        }

                        item {
                            Text("Edge Style", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SubtitleEdgeStyle.entries.forEach { edge ->
                                    FilterChip(
                                        selected = subtitleStyle.edgeStyle == edge,
                                        onClick = { onUpdateStyle { it.copy(edgeStyle = edge) } },
                                        label = { Text(edge.label) }
                                    )
                                }
                            }
                        }

                        item {
                            Text("Background Opacity (${(subtitleStyle.backgroundOpacity * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = subtitleStyle.backgroundOpacity,
                                onValueChange = { op -> onUpdateStyle { it.copy(backgroundOpacity = op) } },
                                valueRange = 0f..0.9f
                            )
                        }

                        item {
                            Text("Bottom Position (${(subtitleStyle.bottomPaddingFraction * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = subtitleStyle.bottomPaddingFraction,
                                onValueChange = { pad -> onUpdateStyle { it.copy(bottomPaddingFraction = pad) } },
                                valueRange = 0.03f..0.25f
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatOffset(offsetMs: Long): String {
    val sec = offsetMs / 1000.0
    return if (offsetMs >= 0) String.format(Locale.US, "+%.1fs", sec) else String.format(Locale.US, "%.1fs", sec)
}

private fun formatSpeed(bytesPerSec: Int): String {
    if (bytesPerSec <= 0) return "0 KB/s"
    val kb = bytesPerSec / 1024.0
    return if (kb >= 1024.0) {
        String.format(Locale.US, "%.1f MB/s", kb / 1024.0)
    } else {
        String.format(Locale.US, "%.0f KB/s", kb)
    }
}

private fun formatFileSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.0f MB", mb)
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
