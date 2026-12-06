package com.luminastream.app

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.luminastream.app.data.network.AiRecommendationEngine
import com.luminastream.app.data.network.DeviceHardwareTier
import com.luminastream.app.data.network.DevicePerformanceProfile
import com.luminastream.app.data.network.NetworkPrivacyGuard
import com.luminastream.app.data.network.StreamPrewarmer
import com.luminastream.app.data.network.StremioAddonClient
import com.luminastream.app.data.network.SubtitleManager
import com.luminastream.app.data.network.TmdbClient
import com.luminastream.app.data.network.TorrentStreamEngine
import com.luminastream.app.data.repository.ProfileRepository
import com.luminastream.app.data.repository.StreamRepository
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.File
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class LuminaApplication : Application(), ImageLoaderFactory {

    lateinit var hardwareTier: DeviceHardwareTier
        private set
    lateinit var json: Json
        private set
    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var imageOkHttpClient: OkHttpClient
        private set
    lateinit var streamingOkHttpClient: OkHttpClient
        private set
    lateinit var mediaCache: SimpleCache
        private set
    lateinit var bandwidthMeter: DefaultBandwidthMeter
        private set
    lateinit var streamPrewarmer: StreamPrewarmer
        private set
    lateinit var profileRepository: ProfileRepository
        private set
    lateinit var privacyGuard: NetworkPrivacyGuard
        private set
    lateinit var streamRepository: StreamRepository
        private set
    lateinit var subtitleManager: SubtitleManager
        private set
    lateinit var torrentStreamEngine: TorrentStreamEngine
        private set
    lateinit var aiRecommendationEngine: AiRecommendationEngine
        private set

    private var cachedImageLoader: ImageLoader? = null

    override fun onCreate() {
        super.onCreate()
        hardwareTier = DevicePerformanceProfile.inspect(this)

        json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            encodeDefaults = true
            prettyPrint = false
        }

        // UI / API client (throttled on low-RAM devices so posters/addons never starve CPU)
        val uiDispatcher = Dispatcher().apply {
            maxRequests = if (hardwareTier.isLowRamDevice) 12 else 32
            maxRequestsPerHost = if (hardwareTier.isLowRamDevice) 4 else 8
        }
        val httpCacheBytes = if (hardwareTier.isLowRamDevice) 16L * 1024L * 1024L else 48L * 1024L * 1024L
        okHttpClient = OkHttpClient.Builder()
            .dispatcher(uiDispatcher)
            .cache(Cache(File(cacheDir, "http_cache"), httpCacheBytes))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        // Dedicated Image OkHttpClient with compliant User-Agent & Accept headers so Wikimedia/Metahub/TMDB CDNs never 403
        imageOkHttpClient = okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(req)
            }
            .build()

        // Dedicated high-priority video streaming client: warm keep-alive pool, HTTP/2, fast connect
        streamingOkHttpClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        // Local LRU video chunk cache for instant seeks & zero re-buffering on brief network drops
        val videoCacheBytes = if (hardwareTier.isLowRamDevice) 64L * 1024L * 1024L else 150L * 1024L * 1024L
        val videoCacheDir = File(cacheDir, "media3_video_cache")
        mediaCache = SimpleCache(
            videoCacheDir,
            LeastRecentlyUsedCacheEvictor(videoCacheBytes),
            StandaloneDatabaseProvider(this)
        )

        // Shared bandwidth meter remembers real throughput across videos so ExoPlayer avoids initial stalls
        bandwidthMeter = DefaultBandwidthMeter.Builder(this)
            .setResetOnNetworkTypeChange(true)
            .build()

        streamPrewarmer = StreamPrewarmer(streamingOkHttpClient)
        profileRepository = ProfileRepository(this, json)
        privacyGuard = NetworkPrivacyGuard(this)

        val stremioClient = StremioAddonClient(okHttpClient, json)
        val tmdbClient = TmdbClient(okHttpClient, json, lowRamImages = hardwareTier.isLowRamDevice)
        streamRepository = StreamRepository(stremioClient, tmdbClient)
        subtitleManager = SubtitleManager(this, okHttpClient, json)
        torrentStreamEngine = TorrentStreamEngine(this)
        aiRecommendationEngine = AiRecommendationEngine(okHttpClient, json, stremioClient, tmdbClient)
    }

    fun clearVideoCache() {
        runCatching {
            mediaCache.keys.toList().forEach { key ->
                mediaCache.removeResource(key)
            }
        }
    }

    fun clearImageCache() {
        runCatching {
            cachedImageLoader?.memoryCache?.clear()
            cachedImageLoader?.diskCache?.clear()
        }
    }

    override fun newImageLoader(): ImageLoader {
        val lowRam = hardwareTier.isLowRamDevice
        return ImageLoader.Builder(this)
            .okHttpClient(imageOkHttpClient)
            .allowRgb565(true)
            .crossfade(!lowRam)
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (lowRam) 0.12 else 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(if (lowRam) 45L * 1024L * 1024L else 100L * 1024L * 1024L)
                    .build()
            }
            .build()
            .also { cachedImageLoader = it }
    }

    fun trimImageMemoryForPlayback() {
        cachedImageLoader?.memoryCache?.clear()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            cachedImageLoader?.memoryCache?.clear()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        cachedImageLoader?.memoryCache?.clear()
    }
}
