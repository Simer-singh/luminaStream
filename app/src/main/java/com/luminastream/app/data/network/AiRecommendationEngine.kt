package com.luminastream.app.data.network

import com.luminastream.app.data.model.AiRecommendation
import com.luminastream.app.data.model.InstalledAddon
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.UserProfileState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale

data class AiMoodPreset(
    val id: String,
    val label: String,
    val keywords: List<String>
)

object AiMoodCatalog {
    val presets = listOf(
        AiMoodPreset("Balanced", "For You", listOf("drama", "sci-fi", "thriller", "action", "comedy")),
        AiMoodPreset("Mind-Bending", "Mind-Bending", listOf("sci-fi", "mystery", "psychological", "time", "space")),
        AiMoodPreset("Dark Thrillers", "Dark Thrillers", listOf("thriller", "crime", "mystery", "dark", "noir")),
        AiMoodPreset("Binge Series", "Binge Series", listOf("series", "drama", "fantasy", "crime", "sci-fi")),
        AiMoodPreset("Action & Epic", "Action & Epic", listOf("action", "adventure", "war", "superhero", "fantasy")),
        AiMoodPreset("Feel-Good", "Feel-Good", listOf("comedy", "animation", "family", "romance", "music")),
        AiMoodPreset("Top Rated", "Critics' Choice", listOf("biography", "history", "drama", "masterpiece"))
    )
}

private data class CuratedPick(
    val imdbId: String,
    val title: String,
    val type: MediaType,
    val year: String,
    val rating: Double,
    val genres: List<String>,
    val tags: List<String>,
    val blurb: String
)

class AiRecommendationEngine(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val stremioClient: StremioAddonClient,
    private val tmdbClient: TmdbClient
) {
    private val curatedMasterpieces = listOf(
        CuratedPick("tt0816692", "Interstellar", MediaType.MOVIE, "2014", 8.7, listOf("Sci-Fi", "Drama", "Adventure"), listOf("space", "time", "emotional", "mind-bending"), "Cosmic exploration with deeply human stakes and Zimmer's iconic score."),
        CuratedPick("tt5753856", "Dark", MediaType.SERIES, "2017", 8.7, listOf("Mystery", "Sci-Fi", "Thriller"), listOf("time", "dark", "mind-bending", "series"), "Intricate multi-generational time puzzle where every clue connects."),
        CuratedPick("tt0903747", "Breaking Bad", MediaType.SERIES, "2008", 9.5, listOf("Crime", "Drama", "Thriller"), listOf("dark", "series", "masterpiece", "crime"), "Unmatched character transformation and razor-sharp suspense."),
        CuratedPick("tt1375666", "Inception", MediaType.MOVIE, "2010", 8.8, listOf("Action", "Sci-Fi", "Thriller"), listOf("mind-bending", "heist", "action", "dream"), "Layered dream-heist thriller with relentless momentum."),
        CuratedPick("tt7366338", "Chernobyl", MediaType.SERIES, "2019", 9.3, listOf("Drama", "History", "Thriller"), listOf("dark", "series", "masterpiece", "history"), "Gripping, atmospheric miniseries told with surgical precision."),
        CuratedPick("tt11280740", "Severance", MediaType.SERIES, "2022", 8.7, listOf("Drama", "Mystery", "Sci-Fi", "Thriller"), listOf("mind-bending", "series", "psychological", "mystery"), "Eerie workplace sci-fi mystery that hooks you from episode one."),
        CuratedPick("tt6751668", "Parasite", MediaType.MOVIE, "2019", 8.5, listOf("Drama", "Thriller", "Comedy"), listOf("dark", "twist", "masterpiece", "thriller"), "Genre-bending social thriller packed with razor-sharp twists."),
        CuratedPick("tt3581920", "The Last of Us", MediaType.SERIES, "2023", 8.7, listOf("Action", "Adventure", "Drama"), listOf("series", "post-apocalyptic", "emotional", "action"), "Prestige survival drama driven by unforgettable characters."),
        CuratedPick("tt0468569", "The Dark Knight", MediaType.MOVIE, "2008", 9.0, listOf("Action", "Crime", "Drama"), listOf("action", "dark", "superhero", "masterpiece"), "Relentless crime saga that redefined modern action cinema."),
        CuratedPick("tt4158110", "Mr. Robot", MediaType.SERIES, "2015", 8.5, listOf("Crime", "Drama", "Thriller"), listOf("psychological", "mind-bending", "dark", "cyber"), "Stylish psychological cyber-thriller with jaw-dropping reveals."),
        CuratedPick("tt1190634", "The Boys", MediaType.SERIES, "2019", 8.7, listOf("Action", "Comedy", "Crime"), listOf("action", "dark", "satire", "superhero", "series"), "Subversive, high-octane take on celebrity superheroes."),
        CuratedPick("tt4633694", "Spider-Man: Into the Spider-Verse", MediaType.MOVIE, "2018", 8.4, listOf("Animation", "Action", "Adventure"), listOf("animation", "feel-good", "superhero", "action"), "Dazzling visual animation bursting with heart and energy."),
        CuratedPick("tt10919420", "Squid Game", MediaType.SERIES, "2021", 8.0, listOf("Action", "Drama", "Mystery"), listOf("thriller", "dark", "series", "survival"), "High-stakes survival thriller impossible to stop watching."),
        CuratedPick("tt2560140", "Attack on Titan", MediaType.SERIES, "2013", 9.1, listOf("Animation", "Action", "Adventure"), listOf("animation", "dark", "epic", "series"), "Monumental animated saga full of shocking plot turns."),
        CuratedPick("tt0133093", "The Matrix", MediaType.MOVIE, "1999", 8.7, listOf("Action", "Sci-Fi"), listOf("mind-bending", "action", "cyber", "sci-fi"), "Visionary cyberpunk action classic that bends reality."),
        CuratedPick("tt1475582", "Sherlock", MediaType.SERIES, "2010", 9.1, listOf("Crime", "Drama", "Mystery"), listOf("mystery", "clever", "series", "crime"), "Fast-talking modern detective mysteries with electric chemistry."),
        CuratedPick("tt11126994", "Arcane", MediaType.SERIES, "2021", 9.0, listOf("Animation", "Action", "Adventure"), listOf("animation", "fantasy", "masterpiece", "series"), "Painterly animated masterpiece with intense emotional weight."),
        CuratedPick("tt0386676", "The Office", MediaType.SERIES, "2005", 9.0, listOf("Comedy"), listOf("feel-good", "comedy", "comfort", "series"), "Warm, endlessly rewatchable workplace comedy."),
        CuratedPick("tt10986410", "Ted Lasso", MediaType.SERIES, "2020", 8.8, listOf("Comedy", "Drama", "Sport"), listOf("feel-good", "comedy", "heartwarming", "series"), "Pure optimism and sharp humor with surprising depth."),
        CuratedPick("tt1160419", "Dune", MediaType.MOVIE, "2021", 8.0, listOf("Action", "Adventure", "Sci-Fi"), listOf("epic", "space", "sci-fi", "adventure"), "Awe-inspiring sci-fi spectacle with monumental world-building."),
        CuratedPick("tt15239678", "Dune: Part Two", MediaType.MOVIE, "2024", 8.5, listOf("Action", "Adventure", "Drama", "Sci-Fi"), listOf("epic", "space", "sci-fi", "action"), "Grand-scale sci-fi action firing on every cinematic cylinder."),
        CuratedPick("tt13443470", "Wednesday", MediaType.SERIES, "2022", 8.1, listOf("Comedy", "Crime", "Fantasy"), listOf("mystery", "dark", "fantasy", "series"), "Witty gothic mystery with standout style and charm."),
        CuratedPick("tt2278388", "The Grand Budapest Hotel", MediaType.MOVIE, "2014", 8.1, listOf("Adventure", "Comedy", "Crime"), listOf("feel-good", "comedy", "stylish", "whimsical"), "Playful, pastel-toned caper bursting with charm."),
        CuratedPick("tt5052448", "Get Out", MediaType.MOVIE, "2017", 7.8, listOf("Horror", "Mystery", "Thriller"), listOf("thriller", "mystery", "psychological", "twist"), "Taut, clever psychological thriller that keeps you guessing."),
        CuratedPick("tt14539740", "Fallout", MediaType.SERIES, "2024", 8.3, listOf("Action", "Adventure", "Sci-Fi"), listOf("sci-fi", "action", "adventure", "series"), "Darkly funny retro-futuristic wasteland adventure."),
        CuratedPick("tt12637874", "Shogun", MediaType.SERIES, "2024", 8.6, listOf("Adventure", "Drama", "History"), listOf("epic", "history", "drama", "series"), "Lush historical drama of strategy, honor, and intrigue.")
    )

    suspend fun generateRecommendations(
        profile: UserProfileState,
        catalogItems: List<MediaItem>,
        moodId: String,
        customPrompt: String,
        addons: List<InstalledAddon>,
        tmdbApiKey: String,
        geminiApiKey: String
    ): List<AiRecommendation> = withContext(Dispatchers.IO) {
        val watchedIds = profile.watchHistory.filter { it.watched }.map { it.mediaId }.toSet()
        val tasteGenres = extractTasteGenres(profile)

        // 1. Optional live Gemini AI Curator when user provides a Gemini API key
        if (geminiApiKey.isNotBlank()) {
            val geminiPicks = runCatching {
                fetchGeminiSuggestions(
                    apiKey = geminiApiKey.trim(),
                    profile = profile,
                    tasteGenres = tasteGenres,
                    moodId = moodId,
                    customPrompt = customPrompt
                )
            }.getOrDefault(emptyList())

            if (geminiPicks.isNotEmpty()) {
                val resolved = resolveGeminiPicks(geminiPicks, addons, tmdbApiKey)
                if (resolved.isNotEmpty()) {
                    return@withContext resolved
                }
            }
        }

        // 2. Smart Hybrid Local + Live Metadata Curator (100% free & works offline/online)
        val moodPreset = AiMoodCatalog.presets.firstOrNull { it.id == moodId } ?: AiMoodCatalog.presets.first()
        val promptTokens = customPrompt
            .lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }

        val metaAddon = addons.firstOrNull {
            it.enabled && it.resources.contains("meta") && !it.manifestUrl.startsWith("local://")
        }

        val scoredCurated = curatedMasterpieces
            .filterNot { watchedIds.contains(it.imdbId) }
            .map { pick ->
                var score = 72
                val matchedReasons = mutableListOf<String>()

                val genreHits = pick.genres.count { g -> tasteGenres.contains(g.lowercase(Locale.US)) }
                if (genreHits > 0) {
                    score += genreHits * 7
                    matchedReasons += "Matches your ${pick.genres.first { tasteGenres.contains(it.lowercase(Locale.US)) }} taste"
                }

                val moodHits = moodPreset.keywords.count { kw ->
                    pick.genres.any { it.contains(kw, true) } ||
                        pick.tags.any { it.contains(kw, true) } ||
                        (kw == "series" && pick.type == MediaType.SERIES)
                }
                if (moodHits > 0) {
                    score += moodHits * 6
                }

                if (promptTokens.isNotEmpty()) {
                    val haystack = "${pick.title} ${pick.genres.joinToString(" ")} ${pick.tags.joinToString(" ")} ${pick.blurb} ${pick.type.label}".lowercase(Locale.US)
                    val promptHits = promptTokens.count { haystack.contains(it) }
                    score += promptHits * 12
                    if (promptHits > 0) {
                        matchedReasons += "Tailored to \"$customPrompt\""
                    }
                }

                if (pick.rating >= 8.7) score += 5
                val reason = when {
                    matchedReasons.isNotEmpty() -> "${matchedReasons.first()} • ${pick.blurb}"
                    else -> pick.blurb
                }
                Triple(pick, score.coerceIn(74, 99), reason)
            }
            .sortedByDescending { it.second }
            .take(12)

        // Hydrate posters & full metadata in parallel from Cinemeta/metahub
        val hydratedCurated = coroutineScope {
            scoredCurated.map { (pick, score, reason) ->
                async {
                    val fetched = if (metaAddon != null) {
                        stremioClient.fetchMeta(metaAddon, pick.type, pick.imdbId)
                    } else null

                    val fallbackPoster = "https://images.metahub.space/poster/medium/${pick.imdbId}/img"
                    val fallbackBg = "https://images.metahub.space/background/medium/${pick.imdbId}/img"
                    val media = fetched?.copy(
                        posterUrl = fetched.posterUrl.ifBlank { fallbackPoster },
                        backdropUrl = fetched.backdropUrl.ifBlank { fallbackBg }
                    ) ?: MediaItem(
                        id = pick.imdbId,
                        title = pick.title,
                        type = pick.type,
                        posterUrl = fallbackPoster,
                        backdropUrl = fallbackBg,
                        overview = pick.blurb,
                        year = pick.year,
                        rating = pick.rating,
                        genres = pick.genres,
                        imdbId = pick.imdbId
                    )
                    AiRecommendation(
                        media = media,
                        matchScore = score,
                        reason = reason,
                        moodTag = moodPreset.label
                    )
                }
            }.awaitAll()
        }

        // Also blend top live trending items that match prompt/taste if not already in curated list
        val seenIds = hydratedCurated.map { it.media.id }.toMutableSet()
        val liveExtras = catalogItems
            .asSequence()
            .filterNot { watchedIds.contains(it.id) || seenIds.contains(it.id) }
            .filter { item ->
                if (promptTokens.isEmpty()) true
                else {
                    val text = "${item.title} ${item.overview} ${item.genres.joinToString(" ")} ${item.type.label}".lowercase(Locale.US)
                    promptTokens.any { text.contains(it) }
                }
            }
            .sortedByDescending { it.rating }
            .take(4)
            .map { item ->
                seenIds += item.id
                AiRecommendation(
                    media = item,
                    matchScore = (82 + (item.rating.toInt().coerceAtMost(9))).coerceAtMost(96),
                    reason = if (tasteGenres.isNotEmpty()) {
                        "Trending ${item.type.label} aligned with your watchlist"
                    } else {
                        "Highly rated trending ${item.type.label.lowercase(Locale.US)} right now"
                    },
                    moodTag = moodPreset.label
                )
            }
            .toList()

        return@withContext (hydratedCurated + liveExtras).sortedByDescending { it.matchScore }
    }

    private fun extractTasteGenres(profile: UserProfileState): Set<String> {
        val fromLibrary = profile.library.flatMap { it.genres }
        val fromHistoryIds = profile.watchHistory.map { it.mediaId }.toSet()
        val fromCuratedMatches = curatedMasterpieces
            .filter { fromHistoryIds.contains(it.imdbId) }
            .flatMap { it.genres }
        return (fromLibrary + fromCuratedMatches)
            .map { it.lowercase(Locale.US) }
            .toSet()
    }

    private data class GeminiRawSuggestion(
        val title: String,
        val type: MediaType,
        val year: String,
        val reason: String,
        val matchScore: Int
    )

    private fun fetchGeminiSuggestions(
        apiKey: String,
        profile: UserProfileState,
        tasteGenres: Set<String>,
        moodId: String,
        customPrompt: String
    ): List<GeminiRawSuggestion> {
        val recentTitles = (profile.library.map { it.title } + profile.watchHistory.map { it.title })
            .distinct()
            .take(10)
            .joinToString(", ")
            .ifBlank { "None yet" }

        val userPrompt = buildString {
            append("Recommend 10 great movies and web series for a streaming app user. ")
            append("User's favorite/recent titles: $recentTitles. ")
            if (tasteGenres.isNotEmpty()) append("Preferred genres: ${tasteGenres.joinToString(", ")}. ")
            append("Selected mood: $moodId. ")
            if (customPrompt.isNotBlank()) append("Specific user request: \"$customPrompt\". ")
            append("Return ONLY valid JSON array of objects with fields: title (string), type (\"movie\" or \"series\"), year (string), matchScore (integer 80-99), reason (short 1-sentence reason).")
        }

        val payload = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject {
                            put("text", userPrompt)
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
            })
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val body = httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            res.body?.string().orEmpty()
        }
        val root = json.parseToJsonElement(body).jsonObject
        val text = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.contentOrNull
            ?: return emptyList()

        val arr = json.parseToJsonElement(text.trim()).jsonArray
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val type = MediaType.fromString(obj["type"]?.jsonPrimitive?.contentOrNull)
            val year = obj["year"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val reason = obj["reason"]?.jsonPrimitive?.contentOrNull ?: "Recommended by Gemini AI"
            val score = (obj["matchScore"]?.jsonPrimitive?.intOrNull ?: 92).coerceIn(75, 99)
            GeminiRawSuggestion(title, type, year, reason, score)
        }
    }

    private suspend fun resolveGeminiPicks(
        picks: List<GeminiRawSuggestion>,
        addons: List<InstalledAddon>,
        tmdbApiKey: String
    ): List<AiRecommendation> = coroutineScope {
        val catalogAddon = addons.firstOrNull {
            it.enabled && it.resources.contains("catalog") && !it.manifestUrl.startsWith("local://")
        }
        picks.map { pick ->
            async {
                val tmdbHit = if (tmdbApiKey.isNotBlank()) {
                    tmdbClient.searchMulti(tmdbApiKey, pick.title).firstOrNull()
                } else null
                val addonHit = tmdbHit ?: if (catalogAddon != null) {
                    stremioClient.fetchCatalog(catalogAddon, pick.type, "top", pick.title).firstOrNull()
                } else null

                addonHit?.let { media ->
                    AiRecommendation(
                        media = media,
                        matchScore = pick.matchScore,
                        reason = pick.reason,
                        moodTag = "Gemini AI"
                    )
                }
            }
        }.awaitAll().filterNotNull()
    }
}
