package com.luminastream.app.data.network

import com.luminastream.app.data.model.EpisodeItem
import com.luminastream.app.data.model.InstalledAddon
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.StreamSource
import com.luminastream.app.data.model.StreamTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

class StremioAddonClient(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    fun normalizeManifestUrl(raw: String): String {
        var trimmed = raw.trim()
        if (trimmed.startsWith("stremio://")) {
            trimmed = "https://" + trimmed.removePrefix("stremio://")
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://") && !trimmed.startsWith("local://")) {
            trimmed = "https://$trimmed"
        }
        if (!trimmed.endsWith("manifest.json") && !trimmed.startsWith("local://")) {
            trimmed = trimmed.trimEnd('/') + "/manifest.json"
        }
        return trimmed
    }

    private fun baseUrl(manifestUrl: String): String {
        return manifestUrl.removeSuffix("/manifest.json").trimEnd('/')
    }

    suspend fun fetchManifest(rawUrl: String): Result<InstalledAddon> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeManifestUrl(rawUrl)
            val body = getString(normalized)
            val obj = json.parseToJsonElement(body).jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: normalized
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Custom Addon"
            val description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val version = obj["version"]?.jsonPrimitive?.contentOrNull ?: "1.0.0"
            val types = obj["types"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?.takeIf { it.isNotEmpty() } ?: listOf("movie", "series")
            val resources = obj["resources"]?.jsonArray?.mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull
                    is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull
                    else -> null
                }
            }?.takeIf { it.isNotEmpty() } ?: listOf("stream")

            InstalledAddon(
                id = id,
                name = name,
                manifestUrl = normalized,
                description = description,
                version = version,
                types = types,
                resources = resources,
                enabled = true,
                isBuiltIn = false
            )
        }
    }

    suspend fun fetchCatalog(
        addon: InstalledAddon,
        type: MediaType,
        catalogId: String = "top",
        searchQuery: String? = null
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        if (addon.manifestUrl.startsWith("local://")) {
            return@withContext BuiltInOpenCinema.catalog(searchQuery)
        }
        runCatching {
            val base = baseUrl(addon.manifestUrl)
            val url = if (!searchQuery.isNullOrBlank()) {
                val encoded = URLEncoder.encode(searchQuery.trim(), "UTF-8")
                "$base/catalog/${type.stremioType}/$catalogId/search=$encoded.json"
            } else {
                "$base/catalog/${type.stremioType}/$catalogId.json"
            }
            val body = getString(url)
            val root = json.parseToJsonElement(body).jsonObject
            val metas = root["metas"]?.jsonArray ?: JsonArray(emptyList())
            metas.mapNotNull { parseMeta(it.jsonObject, type) }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchMeta(
        addon: InstalledAddon,
        type: MediaType,
        id: String
    ): MediaItem? = withContext(Dispatchers.IO) {
        if (id.startsWith("open_")) {
            return@withContext BuiltInOpenCinema.findById(id)
        }
        if (addon.manifestUrl.startsWith("local://")) return@withContext null
        runCatching {
            val base = baseUrl(addon.manifestUrl)
            val encodedId = URLEncoder.encode(id, "UTF-8")
            val url = "$base/meta/${type.stremioType}/$encodedId.json"
            val body = getString(url)
            val root = json.parseToJsonElement(body).jsonObject
            val metaObj = root["meta"]?.jsonObject ?: return@runCatching null
            parseMeta(metaObj, type)
        }.getOrNull()
    }

    suspend fun fetchStreams(
        addon: InstalledAddon,
        type: MediaType,
        stremioId: String
    ): List<StreamSource> = withContext(Dispatchers.IO) {
        if (addon.manifestUrl.startsWith("local://")) {
            return@withContext BuiltInOpenCinema.streamsFor(stremioId)
        }
        if (!addon.enabled || !addon.resources.contains("stream")) {
            return@withContext emptyList()
        }
        runCatching {
            val base = baseUrl(addon.manifestUrl)
            val encodedId = URLEncoder.encode(stremioId, "UTF-8")
            val url = "$base/stream/${type.stremioType}/$encodedId.json"
            val body = getString(url)
            val root = json.parseToJsonElement(body).jsonObject
            val streams = root["streams"]?.jsonArray ?: JsonArray(emptyList())
            streams.mapIndexedNotNull { index, el ->
                val obj = el.jsonObject
                val directUrl = obj["url"]?.jsonPrimitive?.contentOrNull
                val infoHash = obj["infoHash"]?.jsonPrimitive?.contentOrNull
                if (directUrl.isNullOrBlank() && infoHash.isNullOrBlank()) return@mapIndexedNotNull null

                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val title = obj["title"]?.jsonPrimitive?.contentOrNull
                    ?: obj["description"]?.jsonPrimitive?.contentOrNull
                    ?: name.ifBlank { "Stream #${index + 1}" }

                val transport = when {
                    !directUrl.isNullOrBlank() && (directUrl.contains(".m3u8", true) || directUrl.contains(".mpd", true)) ->
                        StreamTransport.HLS_OR_DASH
                    !directUrl.isNullOrBlank() -> StreamTransport.HTTPS_DIRECT
                    else -> StreamTransport.P2P_MAGNET
                }

                val headers = mutableMapOf<String, String>()
                val behaviorHints = obj["behaviorHints"]?.jsonObject
                val proxyHeaders = behaviorHints?.get("proxyHeaders")?.jsonObject
                val requestHeaders = proxyHeaders?.get("request")?.jsonObject
                requestHeaders?.forEach { (k, v) ->
                    v.jsonPrimitive.contentOrNull?.let { headers[k] = it }
                }

                val combinedText = "$name $title"
                val qualityTag = when {
                    combinedText.contains("2160", true) || combinedText.contains("4k", true) || combinedText.contains("uhd", true) -> "4K"
                    combinedText.contains("1080", true) -> "1080p"
                    combinedText.contains("720", true) -> "720p"
                    combinedText.contains("480", true) || combinedText.contains("360", true) || combinedText.contains("cam", true) -> "SD"
                    else -> "HD"
                }

                val videoTags = buildList {
                    if (combinedText.contains("remux", true)) add("REMUX")
                    if (combinedText.contains("dolby vision", true) || Regex("\\bDV\\b").containsMatchIn(combinedText)) add("DV")
                    if (combinedText.contains("hdr10+", true)) add("HDR10+")
                    else if (combinedText.contains("hdr", true)) add("HDR")
                    if (combinedText.contains("hevc", true) || combinedText.contains("x265", true) || combinedText.contains("h265", true) || combinedText.contains("h.265", true)) add("HEVC")
                    else if (combinedText.contains("av1", true)) add("AV1")
                    else if (combinedText.contains("x264", true) || combinedText.contains("h264", true) || combinedText.contains("h.264", true)) add("H.264")
                }

                val audioTags = buildList {
                    if (combinedText.contains("atmos", true)) add("Atmos")
                    if (combinedText.contains("truehd", true)) add("TrueHD")
                    if (combinedText.contains("ddp", true) || combinedText.contains("dd+", true) || combinedText.contains("eac3", true)) add("DD+")
                    else if (combinedText.contains("ac3", true) || combinedText.contains("dd5", true)) add("AC3")
                    if (combinedText.contains("dts", true)) add("DTS")
                    if (combinedText.contains("7.1", true)) add("7.1")
                    else if (combinedText.contains("5.1", true)) add("5.1")
                    else if (combinedText.contains("aac", true)) add("AAC")
                }

                val isCachedDebrid = transport != StreamTransport.P2P_MAGNET && (
                    combinedText.contains("[RD+]", true) ||
                        combinedText.contains("[AD+]", true) ||
                        combinedText.contains("[PM+]", true) ||
                        combinedText.contains("[TB+]", true) ||
                        combinedText.contains("[DL+]", true) ||
                        combinedText.contains("⚡") ||
                        combinedText.contains("cached", true) ||
                        combinedText.contains("debrid", true)
                    )

                val seeders = Regex("(?:👤|seed(?:er)?s?[:\\s]*|S:)\\s*(\\d+)", RegexOption.IGNORE_CASE)
                    .find(combinedText)?.groupValues?.getOrNull(1)?.toIntOrNull()

                val sizeMatch = Regex("(\\d+(?:\\.\\d+)?\\s*(?:GB|MB|GiB|MiB))", RegexOption.IGNORE_CASE)
                    .find(combinedText)?.groupValues?.getOrNull(1)
                val hintBytes = behaviorHints?.get("videoSize")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                val fileSizeLabel = sizeMatch ?: hintBytes?.let { bytes ->
                    val mb = bytes / (1024.0 * 1024.0)
                    if (mb >= 1024.0) String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
                    else String.format(java.util.Locale.US, "%.0f MB", mb)
                }.orEmpty()

                StreamSource(
                    id = "${addon.id}_${index}_${directUrl ?: infoHash}",
                    addonName = addon.name,
                    title = title.replace("\n", " • ").trim(),
                    qualityTag = qualityTag,
                    url = directUrl,
                    infoHash = infoHash,
                    fileIdx = obj["fileIdx"]?.jsonPrimitive?.intOrNull,
                    headers = headers,
                    transport = transport,
                    sizeOrMeta = name.replace("\n", " ").trim(),
                    audioTags = audioTags,
                    videoTags = videoTags,
                    seeders = seeders,
                    isCachedDebrid = isCachedDebrid,
                    fileSizeLabel = fileSizeLabel
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun normalizeImageUrl(raw: String?, imdbId: String? = null, isBackdrop: Boolean = false): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isNotBlank()) {
            return when {
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("http://image.tmdb.org") -> trimmed.replaceFirst("http://", "https://")
                trimmed.startsWith("http://images.metahub.space") -> trimmed.replaceFirst("http://", "https://")
                else -> trimmed
            }
        }
        val tt = imdbId?.takeIf { it.startsWith("tt") } ?: return ""
        return if (isBackdrop) {
            "https://images.metahub.space/background/medium/$tt/img"
        } else {
            "https://images.metahub.space/poster/medium/$tt/img"
        }
    }

    private fun parseMeta(obj: JsonObject, fallbackType: MediaType): MediaItem? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return null
        val type = MediaType.fromString(obj["type"]?.jsonPrimitive?.contentOrNull ?: fallbackType.stremioType)
        val imdbId = id.takeIf { it.startsWith("tt") }
            ?: obj["imdb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
        val poster = normalizeImageUrl(
            obj["poster"]?.jsonPrimitive?.contentOrNull,
            imdbId = imdbId,
            isBackdrop = false
        )
        val background = normalizeImageUrl(
            obj["background"]?.jsonPrimitive?.contentOrNull,
            imdbId = imdbId,
            isBackdrop = true
        ).ifBlank { poster }
        val description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val year = obj["releaseInfo"]?.jsonPrimitive?.contentOrNull
            ?: obj["year"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val rating = obj["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: obj["imdbRating"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val genres = obj["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val runtime = obj["runtime"]?.jsonPrimitive?.contentOrNull.orEmpty()

        val videos = obj["videos"]?.jsonArray?.mapNotNull { vEl ->
            val v = vEl.jsonObject
            val epId = v["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val season = v["season"]?.jsonPrimitive?.intOrNull ?: 1
            val episode = v["episode"]?.jsonPrimitive?.intOrNull ?: 1
            val epTitle = v["title"]?.jsonPrimitive?.contentOrNull
                ?: v["name"]?.jsonPrimitive?.contentOrNull
                ?: "Episode $episode"
            EpisodeItem(
                id = epId,
                season = season,
                episode = episode,
                title = epTitle,
                overview = v["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                thumbnailUrl = v["thumbnail"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                released = v["released"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10)
            )
        }?.sortedWith(compareBy<EpisodeItem> { it.season }.thenBy { it.episode }) ?: emptyList()

        return MediaItem(
            id = id,
            title = name,
            type = type,
            posterUrl = poster,
            backdropUrl = background,
            overview = description,
            year = year,
            rating = rating,
            genres = genres,
            runtime = runtime,
            imdbId = imdbId,
            episodes = videos
        )
    }

    private fun getString(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "LuminaStream/1.0 (Android)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} for $url")
            }
            return response.body?.string().orEmpty()
        }
    }
}

object BuiltInOpenCinema {
    private val items = listOf(
        MediaItem(
            id = "open_big_buck_bunny",
            title = "Big Buck Bunny",
            type = MediaType.MOVIE,
            posterUrl = "https://upload.wikimedia.org/wikipedia/commons/c/c5/Big_buck_bunny_poster_big.jpg",
            backdropUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg?x11217",
            overview = "A giant, gentle rabbit deals with three mischievous rodents in this open-source animated short film by the Blender Institute.",
            year = "2008",
            rating = 8.1,
            genres = listOf("Animation", "Comedy", "Open Cinema"),
            runtime = "10 min"
        ),
        MediaItem(
            id = "open_sintel",
            title = "Sintel",
            type = MediaType.MOVIE,
            posterUrl = "https://upload.wikimedia.org/wikipedia/commons/8/8f/Sintel_poster.jpg",
            backdropUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
            overview = "A lonely young woman searches for a baby dragon she befriended in this critically acclaimed Blender Open Movie.",
            year = "2010",
            rating = 8.4,
            genres = listOf("Animation", "Fantasy", "Open Cinema"),
            runtime = "15 min"
        ),
        MediaItem(
            id = "open_tears_of_steel",
            title = "Tears of Steel",
            type = MediaType.MOVIE,
            posterUrl = "https://upload.wikimedia.org/wikipedia/commons/7/70/Tears_of_Steel_poster.jpg",
            backdropUrl = "https://mango.blender.org/wp-content/uploads/2012/09/02_thom_celia_bridge.jpg",
            overview = "In an apocalyptic Amsterdam, a group of warriors and scientists gather to stage a crucial event from the past.",
            year = "2012",
            rating = 7.6,
            genres = listOf("Sci-Fi", "Action", "Open Cinema"),
            runtime = "12 min"
        )
    )

    fun catalog(query: String? = null): List<MediaItem> {
        if (query.isNullOrBlank()) return items
        return items.filter { it.title.contains(query, ignoreCase = true) }
    }

    fun findById(id: String): MediaItem? = items.firstOrNull { it.id == id }

    fun streamsFor(id: String): List<StreamSource> = when (id) {
        "open_big_buck_bunny" -> listOf(
            StreamSource(
                id = "open_bbb_1080",
                addonName = "Open Cinema",
                title = "Big Buck Bunny • Direct HTTPS MP4 (Fast Start)",
                qualityTag = "1080p",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                transport = StreamTransport.HTTPS_DIRECT,
                sizeOrMeta = "158 MB • H.264"
            )
        )
        "open_sintel" -> listOf(
            StreamSource(
                id = "open_sintel_1080",
                addonName = "Open Cinema",
                title = "Sintel • Direct HTTPS MP4 (Fast Start)",
                qualityTag = "1080p",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                transport = StreamTransport.HTTPS_DIRECT,
                sizeOrMeta = "190 MB • H.264"
            )
        )
        "open_tears_of_steel" -> listOf(
            StreamSource(
                id = "open_tos_1080",
                addonName = "Open Cinema",
                title = "Tears of Steel • Direct HTTPS MP4 (Fast Start)",
                qualityTag = "1080p",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                transport = StreamTransport.HTTPS_DIRECT,
                sizeOrMeta = "185 MB • H.264"
            )
        )
        else -> emptyList()
    }
}
