package com.luminastream.app.data.network

import android.content.Context
import android.net.Uri
import com.luminastream.app.data.model.InstalledAddon
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.RemoteSubtitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.Locale

class SubtitleManager(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val subtitlesDir: File
        get() = File(context.filesDir, "subtitles").apply { mkdirs() }

    suspend fun searchSubtitles(
        addons: List<InstalledAddon>,
        type: MediaType,
        stremioId: String
    ): List<RemoteSubtitle> = coroutineScope {
        val subAddons = addons.filter {
            it.enabled && it.resources.contains("subtitles") && !it.manifestUrl.startsWith("local://")
        }
        val jobs = subAddons.map { addon ->
            async(Dispatchers.IO) {
                fetchFromAddon(addon, type, stremioId)
            }
        }
        jobs.awaitAll().flatten().distinctBy { it.url }
    }

    private fun fetchFromAddon(
        addon: InstalledAddon,
        type: MediaType,
        stremioId: String
    ): List<RemoteSubtitle> = runCatching {
        val base = addon.manifestUrl.removeSuffix("/manifest.json").trimEnd('/')
        val encodedId = URLEncoder.encode(stremioId, "UTF-8")
        val url = "$base/subtitles/${type.stremioType}/$encodedId.json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "LuminaStream/1.0 (Android)")
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@runCatching emptyList()
            val body = res.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val list = root["subtitles"]?.jsonArray ?: JsonArray(emptyList())
            list.mapIndexedNotNull { idx, el ->
                val obj = el.jsonObject
                val subUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
                val lang = obj["lang"]?.jsonPrimitive?.contentOrNull ?: "und"
                val subId = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${addon.id}_$idx"
                val format = if (subUrl.contains(".vtt", ignoreCase = true)) "vtt" else "srt"
                val displayLang = Locale.forLanguageTag(lang).displayLanguage
                    .takeIf { it.isNotBlank() && it != lang } ?: lang.uppercase()
                RemoteSubtitle(
                    id = subId,
                    url = subUrl,
                    lang = lang,
                    label = "$displayLang • ${addon.name} #${idx + 1}",
                    addonName = addon.name,
                    format = format
                )
            }
        }
    }.getOrDefault(emptyList())

    suspend fun downloadSubtitle(remote: RemoteSubtitle): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(remote.url)
                .header("User-Agent", "LuminaStream/1.0 (Android)")
                .build()
            val bytes = httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw IllegalStateException("Subtitle HTTP ${res.code}")
                res.body?.bytes() ?: throw IllegalStateException("Empty subtitle response")
            }
            val safeName = remote.id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48)
            val ext = if (remote.format.equals("vtt", true) || String(bytes.take(32).toByteArray()).contains("WEBVTT")) {
                "vtt"
            } else {
                "srt"
            }
            val outFile = File(subtitlesDir, "sub_${safeName}_${System.currentTimeMillis()}.$ext")
            outFile.writeBytes(bytes)
            outFile
        }
    }

    suspend fun importLocalSubtitle(uri: Uri): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read selected file")
            val header = String(rawBytes.take(40).toByteArray())
            val ext = if (header.contains("WEBVTT", ignoreCase = true)) "vtt" else "srt"
            val outFile = File(subtitlesDir, "local_${System.currentTimeMillis()}.$ext")
            outFile.writeBytes(rawBytes)
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Local Subtitle.$ext"
            outFile to name
        }
    }

    /**
     * Shifts all SRT or WebVTT cue timestamps by [offsetMs] (positive delays subtitles,
     * negative advances them) and writes a synced copy for ExoPlayer.
     */
    suspend fun createSyncedSubtitleFile(sourceFile: File, offsetMs: Long): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (offsetMs == 0L) return@runCatching sourceFile
            val rawText = sourceFile.readText(Charsets.UTF_8)
            val isVtt = sourceFile.extension.equals("vtt", true) || rawText.trimStart().startsWith("WEBVTT")
            val sep = if (isVtt) '.' else ','

            val regex = Regex("(\\d{1,2}:)?(\\d{2}):(\\d{2})([,.])(\\d{3})\\s*-->\\s*(\\d{1,2}:)?(\\d{2}):(\\d{2})([,.])(\\d{3})")
            val shifted = regex.replace(rawText) { match ->
                val startH = match.groupValues[1].removeSuffix(":").toLongOrNull() ?: 0L
                val startM = match.groupValues[2].toLong()
                val startS = match.groupValues[3].toLong()
                val startMs = match.groupValues[5].toLong()

                val endH = match.groupValues[6].removeSuffix(":").toLongOrNull() ?: 0L
                val endM = match.groupValues[7].toLong()
                val endS = match.groupValues[8].toLong()
                val endMs = match.groupValues[10].toLong()

                val newStart = (toMillis(startH, startM, startS, startMs) + offsetMs).coerceAtLeast(0L)
                val newEnd = (toMillis(endH, endM, endS, endMs) + offsetMs).coerceAtLeast(newStart + 200L)

                "${formatTimestamp(newStart, sep)} --> ${formatTimestamp(newEnd, sep)}"
            }

            val ext = if (isVtt) "vtt" else "srt"
            val syncedFile = File(subtitlesDir, "synced_${sourceFile.nameWithoutExtension}_${offsetMs}.$ext")
            syncedFile.writeText(shifted, Charsets.UTF_8)
            syncedFile
        }
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long {
        return (((h * 60L) + m) * 60L + s) * 1000L + ms
    }

    private fun formatTimestamp(totalMs: Long, decimalSep: Char): String {
        val clamped = totalMs.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", hours, minutes, seconds, decimalSep, millis)
    }
}
