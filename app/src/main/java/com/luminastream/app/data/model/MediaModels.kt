package com.luminastream.app.data.model

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.util.UUID

@Serializable
enum class MediaType(val stremioType: String, val label: String) {
    MOVIE("movie", "Movie"),
    SERIES("series", "Series");

    companion object {
        fun fromString(value: String?): MediaType {
            return when (value?.lowercase()) {
                "series", "tv", "show" -> SERIES
                else -> MOVIE
            }
        }
    }
}

@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val type: MediaType = MediaType.MOVIE,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val overview: String = "",
    val year: String = "",
    val rating: Double = 0.0,
    val genres: List<String> = emptyList(),
    val runtime: String = "",
    val tmdbId: Int? = null,
    val imdbId: String? = null,
    val episodes: List<EpisodeItem> = emptyList()
) {
    val stremioId: String
        get() = imdbId?.takeIf { it.isNotBlank() } ?: id
}

@Serializable
data class EpisodeItem(
    val id: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val overview: String = "",
    val thumbnailUrl: String = "",
    val released: String = ""
)

@Serializable
enum class StreamTransport {
    HTTPS_DIRECT,
    HLS_OR_DASH,
    P2P_MAGNET
}

@Serializable
data class StreamSource(
    val id: String,
    val addonName: String,
    val title: String,
    val qualityTag: String = "HD",
    val url: String? = null,
    val infoHash: String? = null,
    val rawMagnetUri: String? = null,
    val fileIdx: Int? = null,
    val headers: Map<String, String> = emptyMap(),
    val transport: StreamTransport = StreamTransport.HTTPS_DIRECT,
    val sizeOrMeta: String = "",
    val audioTags: List<String> = emptyList(),
    val videoTags: List<String> = emptyList(),
    val seeders: Int? = null,
    val isCachedDebrid: Boolean = false,
    val fileSizeLabel: String = ""
) {
    val magnetUri: String?
        get() = rawMagnetUri?.takeIf { it.isNotBlank() }
            ?: infoHash?.takeIf { it.isNotBlank() }?.let {
                "magnet:?xt=urn:btih:$it&dn=${java.net.URLEncoder.encode(title, "UTF-8")}"
            }
}

@Serializable
data class SavedMagnetSource(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val magnetUri: String,
    val addedAtEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class AiRecommendation(
    val media: MediaItem,
    val matchScore: Int,
    val reason: String,
    val moodTag: String
)

@Serializable
data class RemoteSubtitle(
    val id: String,
    val url: String,
    val lang: String,
    val label: String,
    val addonName: String,
    val format: String = "srt"
)

@Serializable
enum class SubtitleEdgeStyle(val label: String) {
    OUTLINE("Outline"),
    DROP_SHADOW("Shadow"),
    NONE("None")
}

@Serializable
enum class SubtitleTextColor(val label: String, val argb: Long) {
    WHITE("White", 0xFFFFFFFF),
    YELLOW("Yellow", 0xFFFFEB3B),
    CYAN("Cyan", 0xFF80DEEA),
    GREEN("Green", 0xFFA5D6A7),
    SILVER("Soft Silver", 0xFFD5D9E0)
}

@Serializable
data class SubtitleStyleSettings(
    val enabledByDefault: Boolean = true,
    val preferredLanguage: String = "eng",
    val fontSizeSp: Float = 20f,
    val textColor: SubtitleTextColor = SubtitleTextColor.WHITE,
    val backgroundOpacity: Float = 0.45f,
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    val bottomPaddingFraction: Float = 0.08f
)

@Serializable
data class InstalledAddon(
    val id: String,
    val name: String,
    val manifestUrl: String,
    val description: String = "",
    val version: String = "1.0.0",
    val types: List<String> = listOf("movie", "series"),
    val resources: List<String> = listOf("catalog", "meta", "stream"),
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false
)

@Serializable
data class WatchHistoryEntry(
    val mediaId: String,
    val type: MediaType,
    val title: String,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val episodeId: String? = null,
    val episodeLabel: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watched: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

@Serializable
enum class AccentPalette(val label: String) {
    GOOGLE_BLUE("Lumina Blue"),
    EMERALD("Emerald"),
    CRIMSON("Cinema Red"),
    VIOLET("Violet Dusk"),
    AMBER("Warm Amber"),
    CYBER_TEAL("Cyber Teal"),
    ROSE_GOLD("Rose Gold"),
    MIDNIGHT_INDIGO("Midnight Indigo")
}

@Serializable
enum class UiDensity(val label: String) {
    COMPACT("Compact"),
    STANDARD("Standard"),
    COMFORTABLE("Comfortable")
}

@Serializable
enum class BufferPreset(
    val label: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackBufferMs: Int,
    val rebufferMs: Int,
    val backBufferMs: Int,
    val targetBufferBytes: Int
) {
    INSTANT_ZERO_BUFFER("Instant Start (0.5s)", 12_000, 35_000, 500, 1_200, 5_000, 18 * 1024 * 1024),
    LOW_RAM_LITE("2GB RAM Lite (8MB)", 7_000, 18_000, 650, 1_400, 3_000, 8 * 1024 * 1024),
    ULTRA_FAST("Ultra-Fast Start", 10_000, 28_000, 900, 1_800, 5_000, 16 * 1024 * 1024),
    BALANCED("Anti-Buffer Max", 20_000, 55_000, 1_000, 2_000, 8_000, 32 * 1024 * 1024),
    HIGH_BITRATE("High-Bitrate / 4K", 25_000, 65_000, 1_500, 3_000, 10_000, 48 * 1024 * 1024)
}

@Serializable
enum class HeroBannerStyle(val label: String) {
    FULL_BLEED("Full-Bleed Cinema"),
    COMPACT_CARD("Compact Card"),
    HIDDEN("Hidden")
}

@Serializable
enum class PosterCardStyle(val label: String) {
    POSTER("Cinema Poster"),
    LANDSCAPE("Wide Backdrop"),
    COMPACT("Compact")
}

@Serializable
enum class AnimationStyle(val label: String) {
    FLUID("Fluid Springs"),
    SNAPPY("Snappy"),
    REDUCED("Reduced / Off")
}

@Serializable
enum class CardElevationLevel(val label: String) {
    FLAT("Crisp Flat"),
    SOFT_GLASS("Soft Glass"),
    RICH_DEPTH("Rich Depth")
}

@Serializable
enum class PlayerAspectMode(val label: String) {
    FIT("Fit"),
    ZOOM("Zoom / Crop"),
    FILL("Stretch Fill")
}

@Serializable
data class UiLayoutSettings(
    val heroStyle: HeroBannerStyle = HeroBannerStyle.FULL_BLEED,
    val heroAutoScroll: Boolean = true,
    val posterCardStyle: PosterCardStyle = PosterCardStyle.POSTER,
    val posterCornerRadiusDp: Int = 16,
    val gridColumns: Int = 0,
    val floatingGlassNavBar: Boolean = true,
    val alwaysShowNavLabels: Boolean = false,
    val showRatingsOnCards: Boolean = true,
    val showTitlesBelowPosters: Boolean = true,
    val showTypeBadgeOnCards: Boolean = true,
    val showWatchedBadgeOnCards: Boolean = true,
    val showContinueWatchingRow: Boolean = true,
    val showAiRecommendedRow: Boolean = true,
    val showOpenCinemaRow: Boolean = true,
    val animationStyle: AnimationStyle = AnimationStyle.FLUID,
    val cardElevationLevel: CardElevationLevel = CardElevationLevel.SOFT_GLASS
)

@Serializable
data class TorrentSettings(
    val maxDownloadKbps: Int = 0,
    val maxUploadKbps: Int = 512,
    val maxConnections: Int = 120,
    val autoCleanCacheOnExit: Boolean = true
)

@Serializable
data class AppSettings(
    val profileName: String = "Main",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val useDynamicColor: Boolean = false,
    val amoledPureBlack: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.GOOGLE_BLUE,
    val uiDensity: UiDensity = UiDensity.STANDARD,
    val uiLayout: UiLayoutSettings = UiLayoutSettings(),
    val doubleTapSeekSeconds: Int = 10,
    val holdSpeedMultiplier: Float = 2.0f,
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultAspectMode: PlayerAspectMode = PlayerAspectMode.FIT,
    val preferredAudioLanguage: String = "eng",
    val preferSoftwareAudioDecoder: Boolean = true,
    val audioBoostPercent: Int = 0,
    val enableBrightnessVolumeSwipes: Boolean = true,
    val enableHorizontalSeekSwipe: Boolean = true,
    val controlsAutoHideSeconds: Int = 4,
    val autoPlayNextEpisode: Boolean = true,
    val showTorrentHudInPlayer: Boolean = true,
    val bufferPreset: BufferPreset = BufferPreset.INSTANT_ZERO_BUFFER,
    val prewarmTopStream: Boolean = true,
    val lowEndLiteMode: Boolean = false,
    val capAdaptiveTo720p: Boolean = false,
    val reduceAnimations: Boolean = false,
    val subtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings(),
    val torrentSettings: TorrentSettings = TorrentSettings(),
    val requireVpnForP2p: Boolean = false,
    val preferDirectHttpsStreams: Boolean = true,
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val tmdbApiKey: String = "",
    val geminiApiKey: String = "",
    val preferredAiMood: String = "Balanced",
    val syncEndpointUrl: String = ""
)

enum class AvatarCategory(val label: String) {
    MOVIES("Movies"),
    SERIES("Web Series"),
    CARTOONS("Cartoons"),
    FUN("Fun")
}

data class ProfileAvatarSpec(
    val id: String,
    val label: String,
    val glyph: String,
    val category: AvatarCategory,
    val startColorHex: Long,
    val endColorHex: Long
)

object ProfileAvatarCatalog {
    val all: List<ProfileAvatarSpec> = listOf(
        // Movies
        ProfileAvatarSpec("mov_bat", "Dark Knight", "🦇", AvatarCategory.MOVIES, 0xFF1F2430, 0xFF3E4C6B),
        ProfileAvatarSpec("mov_spider", "Web Slinger", "🕷️", AvatarCategory.MOVIES, 0xFFB71C1C, 0xFF1A237E),
        ProfileAvatarSpec("mov_space", "Interstellar", "🚀", AvatarCategory.MOVIES, 0xFF0D1B2A, 0xFF1B4965),
        ProfileAvatarSpec("mov_wizard", "Wizard", "⚡", AvatarCategory.MOVIES, 0xFF4A148C, 0xFFF9A825),
        ProfileAvatarSpec("mov_dino", "Jurassic", "🦖", AvatarCategory.MOVIES, 0xFF1B5E20, 0xFF558B2F),
        ProfileAvatarSpec("mov_cyber", "Matrix", "🕶️", AvatarCategory.MOVIES, 0xFF002B1F, 0xFF00C853),
        // Web Series
        ProfileAvatarSpec("ser_dragon", "Dragon House", "🐉", AvatarCategory.SERIES, 0xFF7F0000, 0xFFE65100),
        ProfileAvatarSpec("ser_chem", "Lab Master", "🧪", AvatarCategory.SERIES, 0xFF1B5E20, 0xFFFBC02D),
        ProfileAvatarSpec("ser_heist", "Red Mask", "🎭", AvatarCategory.SERIES, 0xFFC62828, 0xFF212121),
        ProfileAvatarSpec("ser_upside", "Upside Down", "🔦", AvatarCategory.SERIES, 0xFF311B92, 0xFFD50000),
        ProfileAvatarSpec("ser_pirate", "Grand Line", "🏴‍☠️", AvatarCategory.SERIES, 0xFF01579B, 0xFFE65100),
        ProfileAvatarSpec("ser_detective", "Baker St", "🔍", AvatarCategory.SERIES, 0xFF263238, 0xFF546E7A),
        // Cartoons
        ProfileAvatarSpec("car_fox", "Nine Tails", "🦊", AvatarCategory.CARTOONS, 0xFFE65100, 0xFFFFB300),
        ProfileAvatarSpec("car_bolt", "Pika Spark", "⚡", AvatarCategory.CARTOONS, 0xFFF57F17, 0xFFFFEA00),
        ProfileAvatarSpec("car_sponge", "Ocean Buddy", "🧽", AvatarCategory.CARTOONS, 0xFF0288D1, 0xFFFDD835),
        ProfileAvatarSpec("car_cat", "Cosmic Cat", "🐱", AvatarCategory.CARTOONS, 0xFF1565C0, 0xFF4FC3F7),
        ProfileAvatarSpec("car_panda", "Dragon Warrior", "🐼", AvatarCategory.CARTOONS, 0xFF2E7D32, 0xFF1B1B1B),
        ProfileAvatarSpec("car_bot", "Mecha Hero", "🤖", AvatarCategory.CARTOONS, 0xFF37474F, 0xFF00B0FF),
        // Fun
        ProfileAvatarSpec("fun_alien", "Cosmic Vibe", "👾", AvatarCategory.FUN, 0xFF6A1B9A, 0xFF00E5FF),
        ProfileAvatarSpec("fun_popcorn", "Binge Mode", "🍿", AvatarCategory.FUN, 0xFFD84315, 0xFFFFCA28),
        ProfileAvatarSpec("fun_ghost", "Night Owl", "👻", AvatarCategory.FUN, 0xFF283593, 0xFF7986CB),
        ProfileAvatarSpec("fun_crown", "VIP Cinema", "👑", AvatarCategory.FUN, 0xFF4E342E, 0xFFFFD54F),
        ProfileAvatarSpec("fun_ninja", "Stealth", "🥷", AvatarCategory.FUN, 0xFF121212, 0xFF455A64),
        ProfileAvatarSpec("fun_unicorn", "Neon Dream", "🦄", AvatarCategory.FUN, 0xFFAD1457, 0xFF7C4DFF)
    )

    fun findById(id: String): ProfileAvatarSpec {
        return all.firstOrNull { it.id == id } ?: all.first()
    }
}

fun hashProfilePin(pin: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest("lumina_pin_v1:$pin".toByteArray())
    return digest.joinToString("") { "%02x".format(it) }
}

@Serializable
data class UserProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Main",
    val avatarId: String = "mov_space",
    val pinHash: String? = null,
    val settings: AppSettings = AppSettings(profileName = "Main"),
    val library: List<MediaItem> = emptyList(),
    val watchHistory: List<WatchHistoryEntry> = emptyList(),
    val savedMagnets: List<SavedMagnetSource> = emptyList()
) {
    val isPinProtected: Boolean
        get() = !pinHash.isNullOrBlank()
}

@Serializable
data class AppAccountStore(
    val profiles: List<UserProfile> = listOf(UserProfile(id = "default_main", name = "Main", avatarId = "mov_space")),
    val activeProfileId: String = "default_main",
    val addons: List<InstalledAddon> = defaultAddons(),
    val askProfileOnLaunch: Boolean = true
) {
    val activeProfile: UserProfile
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()
}

@Serializable
data class UserProfileState(
    val settings: AppSettings = AppSettings(),
    val addons: List<InstalledAddon> = defaultAddons(),
    val library: List<MediaItem> = emptyList(),
    val watchHistory: List<WatchHistoryEntry> = emptyList(),
    val savedMagnets: List<SavedMagnetSource> = emptyList()
)

fun defaultAddons(): List<InstalledAddon> = listOf(
    InstalledAddon(
        id = "com.linvo.cinemeta",
        name = "Cinemeta",
        manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
        description = "Official Stremio metadata and catalogs for movies and series.",
        version = "3.0.13",
        types = listOf("movie", "series"),
        resources = listOf("catalog", "meta"),
        enabled = true,
        isBuiltIn = true
    ),
    InstalledAddon(
        id = "org.stremio.opensubtitlesv3",
        name = "OpenSubtitles v3",
        manifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
        description = "Download multi-language subtitles for movies and series via Stremio Subtitle Protocol.",
        version = "1.0.0",
        types = listOf("movie", "series"),
        resources = listOf("subtitles"),
        enabled = true,
        isBuiltIn = true
    ),
    InstalledAddon(
        id = "com.luminastream.opencinema",
        name = "Open Cinema (Built-in)",
        manifestUrl = "local://open-cinema/manifest.json",
        description = "Fast, legal HTTPS open-source films (Blender Foundation) for instant playback testing.",
        version = "1.0.0",
        types = listOf("movie"),
        resources = listOf("catalog", "meta", "stream"),
        enabled = true,
        isBuiltIn = true
    )
)
