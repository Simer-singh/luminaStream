package com.luminastream.app.data.network

import android.content.Context
import com.luminastream.app.data.model.TorrentSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.libtorrent4j.AlertListener
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionHandle
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.TorrentStatus
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.TorrentErrorAlert
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

enum class TorrentPhase(val label: String) {
    IDLE("Idle"),
    STARTING_SESSION("Starting P2P Engine"),
    FETCHING_METADATA("Fetching Magnet Metadata"),
    BUFFERING("Buffering Video Pieces"),
    STREAMING("Streaming"),
    ERROR("Torrent Error")
}

data class TorrentVideoFile(
    val index: Int,
    val name: String,
    val relativePath: String,
    val sizeBytes: Long
)

data class TorrentStreamState(
    val phase: TorrentPhase = TorrentPhase.IDLE,
    val title: String = "",
    val magnetUri: String = "",
    val downloadSpeedBytes: Int = 0,
    val uploadSpeedBytes: Int = 0,
    val peers: Int = 0,
    val seeds: Int = 0,
    val progressPercent: Float = 0f,
    val bufferedPercent: Float = 0f,
    val selectedFileIndex: Int = -1,
    val selectedFileName: String = "",
    val selectedFileSizeBytes: Long = 0L,
    val videoFiles: List<TorrentVideoFile> = emptyList(),
    val localStreamUrl: String? = null,
    val errorMessage: String? = null
)

class TorrentStreamEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(TorrentStreamState())
    val state: StateFlow<TorrentStreamState> = _state.asStateFlow()

    private val sessionLock = Any()
    private var sessionManager: SessionManager? = null
    private var activeHandle: TorrentHandle? = null
    private var activeSaveDir: File? = null
    private var activeTorrentSettings: TorrentSettings = TorrentSettings()
    private var requestedFileIdx: Int? = null
    private var statsJob: Job? = null

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val isShuttingDown = AtomicBoolean(false)

    private val cacheRoot: File
        get() = File(context.cacheDir, "torrent_streams").apply { mkdirs() }

    companion object {
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "flv", "3gp"
        )
        private val DEFAULT_TRACKERS = listOf(
            "udp://tracker.opentrackr.org:1337/announce",
            "udp://open.stealth.si:80/announce",
            "udp://tracker.torrent.eu.org:451/announce",
            "udp://exodus.desync.com:6969/announce",
            "udp://tracker.moeking.me:6969/announce",
            "https://tracker.tamersunion.org:443/announce"
        )

        fun normalizeMagnet(raw: String, fallbackName: String? = null): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            val base = when {
                trimmed.startsWith("magnet:?", ignoreCase = true) -> trimmed
                trimmed.matches(Regex("^[a-fA-F0-9]{40}$")) || trimmed.matches(Regex("^[a-zA-Z2-7]{32}$")) -> {
                    val dn = fallbackName?.takeIf { it.isNotBlank() }?.let {
                        "&dn=${URLEncoder.encode(it, "UTF-8")}"
                    }.orEmpty()
                    "magnet:?xt=urn:btih:$trimmed$dn"
                }
                else -> return null
            }
            val sb = StringBuilder(base)
            DEFAULT_TRACKERS.forEach { tr ->
                if (!base.contains(tr, ignoreCase = true)) {
                    sb.append("&tr=").append(URLEncoder.encode(tr, "UTF-8"))
                }
            }
            return sb.toString()
        }

        fun extractDisplayTitle(magnetOrRaw: String): String {
            val dnRegex = Regex("[?&]dn=([^&]+)")
            val match = dnRegex.find(magnetOrRaw)
            if (match != null) {
                return runCatching {
                    java.net.URLDecoder.decode(match.groupValues[1], "UTF-8")
                }.getOrDefault("Magnet Stream")
            }
            val hashRegex = Regex("btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE)
            val hash = hashRegex.find(magnetOrRaw)?.groupValues?.getOrNull(1)
            return if (!hash.isNullOrBlank()) "Torrent (${hash.take(8)}...)" else "Magnet Stream"
        }
    }

    private val alertListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.ADD_TORRENT.swig(),
            AlertType.METADATA_RECEIVED.swig(),
            AlertType.TORRENT_ERROR.swig()
        )

        override fun alert(alert: Alert<*>) {
            when (alert.type()) {
                AlertType.ADD_TORRENT -> {
                    val addAlert = alert as? AddTorrentAlert ?: return
                    val err = addAlert.error()
                    if (err != null && err.isError) {
                        _state.value = _state.value.copy(
                            phase = TorrentPhase.ERROR,
                            errorMessage = "Could not add magnet: ${err.getMessage()}"
                        )
                        return
                    }
                    val handle = addAlert.handle()
                    activeHandle = handle
                    if (handle.torrentFile() != null) {
                        onMetadataReady(handle)
                    }
                }
                AlertType.METADATA_RECEIVED -> {
                    val metaAlert = alert as? MetadataReceivedAlert ?: return
                    onMetadataReady(metaAlert.handle())
                }
                AlertType.TORRENT_ERROR -> {
                    val errAlert = alert as? TorrentErrorAlert ?: return
                    val msg = errAlert.error()?.getMessage() ?: "Torrent I/O error"
                    _state.value = _state.value.copy(
                        phase = TorrentPhase.ERROR,
                        errorMessage = msg
                    )
                }
                else -> Unit
            }
        }
    }

    fun startMagnetStream(
        magnetOrHash: String,
        title: String? = null,
        preferredFileIdx: Int? = null,
        settings: TorrentSettings = TorrentSettings()
    ) {
        val normalized = normalizeMagnet(magnetOrHash, title)
        if (normalized == null) {
            _state.value = TorrentStreamState(
                phase = TorrentPhase.ERROR,
                errorMessage = "Invalid magnet link or infoHash. Paste a valid magnet:?xt=urn:btih:... link."
            )
            return
        }

        stopCurrentStream(clearFiles = settings.autoCleanCacheOnExit)
        isShuttingDown.set(false)
        activeTorrentSettings = settings
        requestedFileIdx = preferredFileIdx

        val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: extractDisplayTitle(normalized)
        _state.value = TorrentStreamState(
            phase = TorrentPhase.STARTING_SESSION,
            title = resolvedTitle,
            magnetUri = normalized
        )

        scope.launch {
            runCatching {
                ensureSessionStarted(settings)
                val sm = sessionManager ?: throw IllegalStateException("Libtorrent session failed to start")

                val dirName = "t_${System.currentTimeMillis()}"
                val saveDir = File(cacheRoot, dirName).apply { mkdirs() }
                activeSaveDir = saveDir

                _state.value = _state.value.copy(phase = TorrentPhase.FETCHING_METADATA)
                sm.download(normalized, saveDir, TorrentFlags.SEQUENTIAL_DOWNLOAD)
                startStatsPolling()
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    phase = TorrentPhase.ERROR,
                    errorMessage = err.message ?: "Failed to start torrent stream"
                )
            }
        }
    }

    fun selectVideoFile(fileIndex: Int) {
        val handle = activeHandle ?: return
        val info = handle.torrentFile() ?: return
        if (fileIndex < 0 || fileIndex >= info.numFiles()) return
        requestedFileIdx = fileIndex
        scope.launch {
            configureFileAndServer(handle, info, fileIndex)
        }
    }

    fun stopCurrentStream(clearFiles: Boolean = activeTorrentSettings.autoCleanCacheOnExit) {
        isShuttingDown.set(true)
        statsJob?.cancel()
        statsJob = null

        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null

        val handle = activeHandle
        activeHandle = null
        val sm = sessionManager
        if (handle != null && sm != null && handle.isValid) {
            runCatching {
                if (clearFiles) {
                    sm.remove(handle, SessionHandle.DELETE_FILES)
                } else {
                    sm.remove(handle)
                }
            }
        }
        if (clearFiles) {
            runCatching { activeSaveDir?.deleteRecursively() }
        }
        activeSaveDir = null
        _state.value = TorrentStreamState(phase = TorrentPhase.IDLE)
    }

    fun clearAllCachedTorrents() {
        stopCurrentStream(clearFiles = true)
        runCatching {
            cacheRoot.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    private fun ensureSessionStarted(settings: TorrentSettings) {
        synchronized(sessionLock) {
            val existing = sessionManager
            val pack = SettingsPack().apply {
                setEnableDht(true)
                setEnableLsd(true)
                downloadRateLimit(if (settings.maxDownloadKbps > 0) settings.maxDownloadKbps * 1024 else 0)
                uploadRateLimit(if (settings.maxUploadKbps > 0) settings.maxUploadKbps * 1024 else 0)
                connectionsLimit(settings.maxConnections.coerceIn(30, 400))
            }
            if (existing != null && existing.isRunning) {
                existing.applySettings(pack)
                return
            }
            val sm = SessionManager()
            sm.addListener(alertListener)
            sm.start(SessionParams(pack))
            sessionManager = sm
        }
    }

    private fun onMetadataReady(handle: TorrentHandle) {
        val info = handle.torrentFile() ?: return
        val files = info.files()
        val numFiles = files.numFiles()
        if (numFiles <= 0) return

        val videoFiles = (0 until numFiles).mapNotNull { idx ->
            val name = files.fileName(idx)
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            val size = files.fileSize(idx)
            if (VIDEO_EXTENSIONS.contains(ext) && size > 0L) {
                TorrentVideoFile(
                    index = idx,
                    name = name,
                    relativePath = files.filePath(idx),
                    sizeBytes = size
                )
            } else {
                null
            }
        }

        val chosenIdx = when {
            requestedFileIdx != null && requestedFileIdx!! in 0 until numFiles -> requestedFileIdx!!
            videoFiles.isNotEmpty() -> {
                // Prefer largest non-sample video file
                val nonSamples = videoFiles.filterNot {
                    it.name.contains("sample", ignoreCase = true) && it.sizeBytes < 80L * 1024L * 1024L
                }
                (nonSamples.ifEmpty { videoFiles }).maxByOrNull { it.sizeBytes }!!.index
            }
            else -> (0 until numFiles).maxByOrNull { files.fileSize(it) } ?: 0
        }

        _state.value = _state.value.copy(
            title = info.name().ifBlank { _state.value.title },
            videoFiles = videoFiles
        )

        configureFileAndServer(handle, info, chosenIdx)
    }

    private fun configureFileAndServer(handle: TorrentHandle, info: TorrentInfo, fileIdx: Int) {
        val files = info.files()
        val numFiles = files.numFiles()

        val priorities = Array(numFiles) { idx ->
            if (idx == fileIdx) Priority.DEFAULT else Priority.IGNORE
        }
        handle.prioritizeFiles(priorities)
        handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)

        val firstPiece = files.pieceIndexAtFile(fileIdx)
        val lastPiece = files.lastPieceIndexAtFile(fileIdx).coerceAtLeast(firstPiece)
        val totalFilePieces = (lastPiece - firstPiece + 1).coerceAtLeast(1)

        // Prioritize header pieces (moov atom / EBML header) and tail pieces (MP4 faststart=0 / MKV cues)
        val headCount = (totalFilePieces * 0.02).toInt().coerceIn(3, 20)
        val tailCount = (totalFilePieces * 0.01).toInt().coerceIn(2, 10)
        for (p in firstPiece..(firstPiece + headCount).coerceAtMost(lastPiece)) {
            handle.piecePriority(p, Priority.TOP_PRIORITY)
            handle.setPieceDeadline(p, (p - firstPiece) * 150)
        }
        for (p in (lastPiece - tailCount).coerceAtLeast(firstPiece)..lastPiece) {
            handle.piecePriority(p, Priority.TOP_PRIORITY)
            handle.setPieceDeadline(p, 500)
        }

        val saveDir = activeSaveDir ?: return
        val targetFile = File(saveDir, files.filePath(fileIdx))
        val fileSize = files.fileSize(fileIdx)
        val fileName = files.fileName(fileIdx)

        val streamUrl = startOrRestartHttpServer(
            handle = handle,
            info = info,
            fileIdx = fileIdx,
            targetFile = targetFile,
            fileSize = fileSize,
            fileName = fileName
        )

        _state.value = _state.value.copy(
            phase = TorrentPhase.BUFFERING,
            selectedFileIndex = fileIdx,
            selectedFileName = fileName,
            selectedFileSizeBytes = fileSize,
            localStreamUrl = streamUrl
        )
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && !isShuttingDown.get()) {
                val handle = activeHandle
                if (handle != null && handle.isValid) {
                    val status = runCatching { handle.status() }.getOrNull()
                    if (status != null) {
                        val currentPhase = _state.value.phase
                        val nextPhase = when {
                            currentPhase == TorrentPhase.ERROR -> TorrentPhase.ERROR
                            !status.hasMetadata() -> TorrentPhase.FETCHING_METADATA
                            _state.value.localStreamUrl != null &&
                                (status.progress() > 0.015f || status.state() == TorrentStatus.State.SEEDING || status.state() == TorrentStatus.State.FINISHED) ->
                                TorrentPhase.STREAMING
                            _state.value.localStreamUrl != null -> TorrentPhase.BUFFERING
                            else -> currentPhase
                        }
                        val pct = (status.progress() * 100f).coerceIn(0f, 100f)
                        _state.value = _state.value.copy(
                            phase = nextPhase,
                            downloadSpeedBytes = status.downloadPayloadRate(),
                            uploadSpeedBytes = status.uploadPayloadRate(),
                            peers = status.numPeers(),
                            seeds = status.numSeeds(),
                            progressPercent = pct,
                            bufferedPercent = (pct * 5f).coerceIn(0f, 100f)
                        )
                    }
                }
                delay(750)
            }
        }
    }

    private fun startOrRestartHttpServer(
        handle: TorrentHandle,
        info: TorrentInfo,
        fileIdx: Int,
        targetFile: File,
        fileSize: Long,
        fileName: String
    ): String {
        serverJob?.cancel()
        runCatching { serverSocket?.close() }

        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = server
        val port = server.localPort

        serverJob = scope.launch {
            while (isActive && !isShuttingDown.get() && !server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                launch {
                    handleHttpClient(client, handle, info, fileIdx, targetFile, fileSize, fileName)
                }
            }
        }

        val safeName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        return "http://127.0.0.1:$port/$safeName"
    }

    private fun handleHttpClient(
        socket: Socket,
        handle: TorrentHandle,
        info: TorrentInfo,
        fileIdx: Int,
        targetFile: File,
        fileSize: Long,
        fileName: String
    ) {
        socket.use { client ->
            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase(Locale.US) ?: "GET"

            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(":").trim()
                }
            }

            var start = 0L
            var end = (fileSize - 1L).coerceAtLeast(0L)
            var isPartial = false

            if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true)) {
                val spec = rangeHeader.substringAfter("=").substringBefore(",").trim()
                val bounds = spec.split("-")
                val rawStart = bounds.getOrNull(0)?.toLongOrNull()
                val rawEnd = bounds.getOrNull(1)?.toLongOrNull()
                if (rawStart != null) {
                    start = rawStart.coerceIn(0L, (fileSize - 1L).coerceAtLeast(0L))
                    end = (rawEnd ?: (fileSize - 1L)).coerceIn(start, (fileSize - 1L).coerceAtLeast(start))
                    isPartial = true
                }
            }

            val contentLength = (end - start + 1L).coerceAtLeast(0L)
            val mimeType = guessVideoMime(fileName)
            val out = BufferedOutputStream(client.getOutputStream())

            val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
            val headers = buildString {
                append("$statusLine\r\n")
                append("Content-Type: $mimeType\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: $contentLength\r\n")
                if (isPartial) {
                    append("Content-Range: bytes $start-$end/$fileSize\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            out.write(headers.toByteArray(Charsets.US_ASCII))
            out.flush()

            if (method == "HEAD" || contentLength <= 0L) return

            val files = info.files()
            val fileOffsetInTorrent = files.fileOffset(fileIdx)
            val pieceLen = info.pieceLength().toLong().coerceAtLeast(1L)
            val lastFilePiece = files.lastPieceIndexAtFile(fileIdx)

            // Wait for file to be created on disk by libtorrent
            var waitTries = 0
            while (!targetFile.exists() && !isShuttingDown.get() && waitTries < 120) {
                Thread.sleep(250)
                waitTries++
            }
            if (!targetFile.exists() || isShuttingDown.get()) return

            RandomAccessFile(targetFile, "r").use { raf ->
                val buffer = ByteArray(64 * 1024)
                var pos = start
                var lastPrioritizedPiece = -1

                while (pos <= end && !isShuttingDown.get()) {
                    val globalByte = fileOffsetInTorrent + pos
                    val neededPiece = (globalByte / pieceLen).toInt().coerceAtMost(lastFilePiece)

                    if (neededPiece != lastPrioritizedPiece) {
                        lastPrioritizedPiece = neededPiece
                        for (ahead in 0..8) {
                            val p = neededPiece + ahead
                            if (p <= lastFilePiece && !handle.havePiece(p)) {
                                handle.piecePriority(p, if (ahead <= 2) Priority.TOP_PRIORITY else Priority.SIX)
                                handle.setPieceDeadline(p, ahead * 120)
                            }
                        }
                    }

                    // Wait for neededPiece to arrive
                    var pieceWait = 0
                    while (!handle.havePiece(neededPiece) && !isShuttingDown.get() && handle.isValid) {
                        if (pieceWait > 400) break // ~60s max stall safeguard
                        Thread.sleep(150)
                        pieceWait++
                    }
                    if (!handle.havePiece(neededPiece) || isShuttingDown.get()) break

                    val pieceEndFilePos = (((neededPiece + 1L) * pieceLen) - fileOffsetInTorrent - 1L).coerceAtMost(end)
                    val chunkMax = ((pieceEndFilePos - pos + 1L).coerceAtMost(buffer.size.toLong())).toInt()
                    if (chunkMax <= 0) break

                    raf.seek(pos)
                    val read = raf.read(buffer, 0, chunkMax)
                    if (read <= 0) {
                        Thread.sleep(50)
                        continue
                    }
                    runCatching {
                        out.write(buffer, 0, read)
                        out.flush()
                    }.onFailure {
                        return
                    }
                    pos += read
                }
            }
        }
    }

    private fun guessVideoMime(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "ts" -> "video/mp2t"
            else -> "video/mp4"
        }
    }
}
