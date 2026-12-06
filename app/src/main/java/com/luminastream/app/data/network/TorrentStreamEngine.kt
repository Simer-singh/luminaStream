package com.luminastream.app.data.network

import android.content.Context
import android.util.Log
import com.luminastream.app.data.model.TorrentSettings
import kotlinx.coroutines.CoroutineExceptionHandler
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
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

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

/**
 * Pure Kotlin immutable snapshot of file/piece geometry copied off native libtorrent4j
 * SWIG objects so HTTP Range threads never touch native TorrentInfo/FileStorage pointers.
 */
private data class TorrentFilePlan(
    val generation: Long,
    val fileIdx: Int,
    val fileName: String,
    val targetFile: File,
    val fileSize: Long,
    val fileOffsetInTorrent: Long,
    val pieceLength: Long,
    val firstPiece: Int,
    val lastPiece: Int,
    val numPieces: Int
)

class TorrentStreamEngine(private val context: Context) {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Torrent coroutine error", throwable)
        _state.value = _state.value.copy(
            phase = TorrentPhase.ERROR,
            errorMessage = throwable.localizedMessage ?: "Torrent engine encountered an unexpected error."
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val _state = MutableStateFlow(TorrentStreamState())
    val state: StateFlow<TorrentStreamState> = _state.asStateFlow()

    private val sessionLock = Any()
    private val handleLock = Any()

    @Volatile
    private var sessionManager: SessionManager? = null

    @Volatile
    private var activeHandle: TorrentHandle? = null

    @Volatile
    private var activeSaveDir: File? = null

    @Volatile
    private var activeTorrentSettings: TorrentSettings = TorrentSettings()

    @Volatile
    private var requestedFileIdx: Int? = null

    private var statsJob: Job? = null
    private var startJob: Job? = null

    @Volatile
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    private val isShuttingDown = AtomicBoolean(false)
    private val sessionGeneration = AtomicLong(0L)

    private val cacheRoot: File
        get() = File(context.cacheDir, "torrent_streams").apply { mkdirs() }

    companion object {
        private const val TAG = "TorrentStreamEngine"

        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "flv", "3gp", "wmv", "mpg", "mpeg"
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
            // Validate btih hash presence
            if (!base.contains("xt=urn:btih:", ignoreCase = true) && !base.contains("xt=urn:btmh:", ignoreCase = true)) {
                return null
            }
            val sb = StringBuilder(base)
            DEFAULT_TRACKERS.forEach { tr ->
                val encoded = URLEncoder.encode(tr, "UTF-8")
                if (!base.contains(tr, ignoreCase = true) && !base.contains(encoded, ignoreCase = true)) {
                    sb.append("&tr=").append(encoded)
                }
            }
            return sb.toString()
        }

        fun extractDisplayTitle(magnetOrRaw: String): String {
            val dnRegex = Regex("[?&]dn=([^&]+)")
            val match = dnRegex.find(magnetOrRaw)
            if (match != null) {
                return runCatching {
                    URLDecoder.decode(match.groupValues[1], "UTF-8")
                }.getOrDefault("Magnet Stream")
            }
            val hashRegex = Regex("btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE)
            val hash = hashRegex.find(magnetOrRaw)?.groupValues?.getOrNull(1)
            return if (!hash.isNullOrBlank()) "Torrent (${hash.take(8)}...)" else "Magnet Stream"
        }
    }

    private fun createAlertListener(): AlertListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.ADD_TORRENT.swig(),
            AlertType.METADATA_RECEIVED.swig(),
            AlertType.TORRENT_ERROR.swig()
        )

        override fun alert(alert: Alert<*>) {
            // Never let an uncaught exception escape back into libtorrent4j's native alert loop!
            runCatching {
                val gen = sessionGeneration.get()
                if (isShuttingDown.get()) return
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
                        if (handle == null || !handle.isValid) return
                        synchronized(handleLock) {
                            if (gen != sessionGeneration.get()) return
                            activeHandle = handle
                        }
                        val hasMeta = runCatching { handle.torrentFile() != null }.getOrDefault(false)
                        if (hasMeta) {
                            scope.launch {
                                onMetadataReady(handle, gen)
                            }
                        }
                    }

                    AlertType.METADATA_RECEIVED -> {
                        val metaAlert = alert as? MetadataReceivedAlert ?: return
                        val handle = metaAlert.handle()
                        if (handle == null || !handle.isValid) return
                        synchronized(handleLock) {
                            if (gen != sessionGeneration.get()) return
                            activeHandle = handle
                        }
                        scope.launch {
                            onMetadataReady(handle, gen)
                        }
                    }

                    AlertType.TORRENT_ERROR -> {
                        val errAlert = alert as? TorrentErrorAlert ?: return
                        val msg = errAlert.error()?.getMessage() ?: "Torrent I/O error"
                        if (gen == sessionGeneration.get()) {
                            _state.value = _state.value.copy(
                                phase = TorrentPhase.ERROR,
                                errorMessage = msg
                            )
                        }
                    }

                    else -> Unit
                }
            }.onFailure { err ->
                Log.e(TAG, "Error handling torrent alert", err)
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

        val myGen = sessionGeneration.incrementAndGet()
        isShuttingDown.set(false)
        activeTorrentSettings = settings
        requestedFileIdx = preferredFileIdx

        val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: extractDisplayTitle(normalized)
        _state.value = TorrentStreamState(
            phase = TorrentPhase.STARTING_SESSION,
            title = resolvedTitle,
            magnetUri = normalized
        )

        startJob?.cancel()
        startJob = scope.launch {
            try {
                cleanupPreviousInternal(clearFiles = settings.autoCleanCacheOnExit)
                if (myGen != sessionGeneration.get() || isShuttingDown.get()) return@launch

                ensureSessionStarted(settings)
                val sm = sessionManager ?: throw IllegalStateException("P2P engine failed to initialize")

                val dirName = "t_${System.currentTimeMillis()}_$myGen"
                val saveDir = File(cacheRoot, dirName).apply { mkdirs() }
                activeSaveDir = saveDir

                if (myGen != sessionGeneration.get() || isShuttingDown.get()) return@launch

                _state.value = _state.value.copy(phase = TorrentPhase.FETCHING_METADATA)

                // Guard native download call carefully
                sm.download(normalized, saveDir, TorrentFlags.SEQUENTIAL_DOWNLOAD)
                startStatsPolling(myGen)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start torrent stream", t)
                if (myGen == sessionGeneration.get()) {
                    val friendly = when (t) {
                        is UnsatisfiedLinkError -> "Native P2P library unavailable on this device ABI (${android.os.Build.SUPPORTED_ABIS.joinToString()})."
                        else -> t.localizedMessage ?: "Failed to start torrent stream."
                    }
                    _state.value = _state.value.copy(
                        phase = TorrentPhase.ERROR,
                        errorMessage = friendly
                    )
                }
            }
        }
    }

    fun selectVideoFile(fileIndex: Int) {
        val gen = sessionGeneration.get()
        requestedFileIdx = fileIndex
        scope.launch {
            runCatching {
                val handle = synchronized(handleLock) { activeHandle } ?: return@runCatching
                if (!isHandleUsable(handle, gen)) return@runCatching
                configureFileAndServer(handle, fileIndex, gen)
            }.onFailure { err ->
                Log.e(TAG, "Failed selecting torrent video file", err)
                _state.value = _state.value.copy(
                    phase = TorrentPhase.ERROR,
                    errorMessage = err.localizedMessage ?: "Could not switch torrent file."
                )
            }
        }
    }

    fun stopCurrentStream(clearFiles: Boolean = activeTorrentSettings.autoCleanCacheOnExit) {
        sessionGeneration.incrementAndGet()
        isShuttingDown.set(true)
        startJob?.cancel()
        startJob = null
        statsJob?.cancel()
        statsJob = null
        serverJob?.cancel()
        serverJob = null
        _state.value = TorrentStreamState(phase = TorrentPhase.IDLE)

        // Close sockets, remove handles, and delete files off the main thread to prevent ANR/crashes
        scope.launch {
            cleanupPreviousInternal(clearFiles = clearFiles)
        }
    }

    fun clearAllCachedTorrents() {
        stopCurrentStream(clearFiles = true)
        scope.launch {
            runCatching {
                cacheRoot.listFiles()?.forEach { it.deleteRecursively() }
            }
        }
    }

    private fun cleanupPreviousInternal(clearFiles: Boolean) {
        statsJob?.cancel()
        statsJob = null

        serverJob?.cancel()
        serverJob = null
        val sock = serverSocket
        serverSocket = null
        runCatching { sock?.close() }

        val handleToRemove = synchronized(handleLock) {
            val h = activeHandle
            activeHandle = null
            h
        }

        val sm = sessionManager
        if (handleToRemove != null && sm != null) {
            runCatching {
                if (handleToRemove.isValid) {
                    if (clearFiles) {
                        sm.remove(handleToRemove, SessionHandle.DELETE_FILES)
                    } else {
                        sm.remove(handleToRemove)
                    }
                }
            }.onFailure { Log.w(TAG, "Error removing previous torrent handle", it) }
        }

        val dirToClean = activeSaveDir
        activeSaveDir = null
        if (clearFiles && dirToClean != null) {
            runCatching { dirToClean.deleteRecursively() }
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
                connectionsLimit(settings.maxConnections.coerceIn(30, 300))
            }
            if (existing != null && existing.isRunning) {
                runCatching { existing.applySettings(pack) }
                return
            }
            val sm = SessionManager()
            sm.addListener(createAlertListener())
            sm.start(SessionParams(pack))
            sessionManager = sm
        }
    }

    private fun isHandleUsable(handle: TorrentHandle?, gen: Long): Boolean {
        if (handle == null || isShuttingDown.get() || gen != sessionGeneration.get()) return false
        return runCatching { handle.isValid }.getOrDefault(false)
    }

    private fun onMetadataReady(handle: TorrentHandle, gen: Long) {
        runCatching {
            if (!isHandleUsable(handle, gen)) return

            var torrentName = ""
            var numFiles = 0
            val videoFiles = mutableListOf<TorrentVideoFile>()
            var largestAnyIdx = 0
            var largestAnySize = -1L

            synchronized(handleLock) {
                if (!isHandleUsable(handle, gen)) return
                val info = handle.torrentFile() ?: return
                val files = info.files()
                numFiles = files.numFiles()
                if (numFiles <= 0) return
                torrentName = runCatching { info.name() }.getOrDefault("")

                for (idx in 0 until numFiles) {
                    val name = runCatching { files.fileName(idx) }.getOrDefault("file_$idx")
                    val relPath = runCatching { files.filePath(idx) }.getOrDefault(name)
                    val size = runCatching { files.fileSize(idx) }.getOrDefault(0L)
                    if (size > largestAnySize) {
                        largestAnySize = size
                        largestAnyIdx = idx
                    }
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    if (VIDEO_EXTENSIONS.contains(ext) && size > 0L) {
                        videoFiles += TorrentVideoFile(
                            index = idx,
                            name = name,
                            relativePath = relPath,
                            sizeBytes = size
                        )
                    }
                }
            }

            if (numFiles <= 0 || gen != sessionGeneration.get()) return

            val reqIdx = requestedFileIdx
            val chosenIdx = when {
                reqIdx != null && reqIdx in 0 until numFiles -> reqIdx
                videoFiles.isNotEmpty() -> {
                    val nonSamples = videoFiles.filterNot {
                        it.name.contains("sample", ignoreCase = true) && it.sizeBytes < 80L * 1024L * 1024L
                    }
                    (nonSamples.ifEmpty { videoFiles }).maxByOrNull { it.sizeBytes }?.index ?: largestAnyIdx
                }
                else -> largestAnyIdx
            }

            _state.value = _state.value.copy(
                title = torrentName.ifBlank { _state.value.title },
                videoFiles = videoFiles
            )

            configureFileAndServer(handle, chosenIdx, gen)
        }.onFailure { err ->
            Log.e(TAG, "Metadata handling failed", err)
            if (gen == sessionGeneration.get()) {
                _state.value = _state.value.copy(
                    phase = TorrentPhase.ERROR,
                    errorMessage = err.localizedMessage ?: "Failed to parse torrent metadata."
                )
            }
        }
    }

    private fun configureFileAndServer(handle: TorrentHandle, fileIdx: Int, gen: Long) {
        val plan = synchronized(handleLock) {
            if (!isHandleUsable(handle, gen)) return
            val info = handle.torrentFile() ?: return
            val files = info.files()
            val numFiles = files.numFiles()
            if (numFiles <= 0 || fileIdx !in 0 until numFiles) return

            val priorities = Array(numFiles) { idx ->
                if (idx == fileIdx) Priority.DEFAULT else Priority.IGNORE
            }
            runCatching { handle.prioritizeFiles(priorities) }
            runCatching { handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD) }

            val saveDir = activeSaveDir ?: return
            val filePath = files.filePath(fileIdx)
            val fileName = files.fileName(fileIdx)
            val fileSize = files.fileSize(fileIdx).coerceAtLeast(1L)
            val fileOffset = files.fileOffset(fileIdx).coerceAtLeast(0L)
            val pieceLen = info.pieceLength().toLong().coerceAtLeast(1L)
            val numPieces = info.numPieces().coerceAtLeast(1)

            val firstPiece = (fileOffset / pieceLen).toInt().coerceIn(0, numPieces - 1)
            val lastPiece = ((fileOffset + fileSize - 1L) / pieceLen).toInt().coerceIn(firstPiece, numPieces - 1)
            val totalFilePieces = (lastPiece - firstPiece + 1).coerceAtLeast(1)

            // Prioritize header pieces (MP4 moov / MKV EBML header) and tail pieces (index/cues)
            val headCount = (totalFilePieces * 0.02).toInt().coerceIn(2, 16)
            val tailCount = (totalFilePieces * 0.01).toInt().coerceIn(1, 8)
            for (p in firstPiece..(firstPiece + headCount).coerceAtMost(lastPiece)) {
                runCatching {
                    handle.piecePriority(p, Priority.TOP_PRIORITY)
                    handle.setPieceDeadline(p, (p - firstPiece) * 150)
                }
            }
            for (p in (lastPiece - tailCount).coerceAtLeast(firstPiece)..lastPiece) {
                runCatching {
                    handle.piecePriority(p, Priority.TOP_PRIORITY)
                    handle.setPieceDeadline(p, 500)
                }
            }

            TorrentFilePlan(
                generation = gen,
                fileIdx = fileIdx,
                fileName = fileName,
                targetFile = File(saveDir, filePath),
                fileSize = fileSize,
                fileOffsetInTorrent = fileOffset,
                pieceLength = pieceLen,
                firstPiece = firstPiece,
                lastPiece = lastPiece,
                numPieces = numPieces
            )
        }

        val streamUrl = startOrRestartHttpServer(handle, plan)

        if (gen == sessionGeneration.get() && !isShuttingDown.get()) {
            _state.value = _state.value.copy(
                phase = TorrentPhase.BUFFERING,
                selectedFileIndex = plan.fileIdx,
                selectedFileName = plan.fileName,
                selectedFileSizeBytes = plan.fileSize,
                localStreamUrl = streamUrl
            )
        }
    }

    private fun startStatsPolling(gen: Long) {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && !isShuttingDown.get() && gen == sessionGeneration.get()) {
                runCatching {
                    val status = synchronized(handleLock) {
                        val h = activeHandle
                        if (isHandleUsable(h, gen)) h?.status() else null
                    }
                    if (status != null && gen == sessionGeneration.get()) {
                        val currentPhase = _state.value.phase
                        val hasMeta = status.hasMetadata()
                        val progress = status.progress()
                        val stateVal = status.state()
                        val nextPhase = when {
                            currentPhase == TorrentPhase.ERROR -> TorrentPhase.ERROR
                            !hasMeta -> TorrentPhase.FETCHING_METADATA
                            _state.value.localStreamUrl != null &&
                                (progress > 0.012f || stateVal == TorrentStatus.State.SEEDING || stateVal == TorrentStatus.State.FINISHED) ->
                                TorrentPhase.STREAMING
                            _state.value.localStreamUrl != null -> TorrentPhase.BUFFERING
                            else -> currentPhase
                        }
                        val pct = (progress * 100f).coerceIn(0f, 100f)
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
        plan: TorrentFilePlan
    ): String {
        serverJob?.cancel()
        runCatching { serverSocket?.close() }

        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = server
        val port = server.localPort

        serverJob = scope.launch {
            while (isActive && !isShuttingDown.get() && plan.generation == sessionGeneration.get() && !server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                launch {
                    runCatching {
                        handleHttpClient(client, handle, plan)
                    }.onFailure { err ->
                        // Broken pipe / connection reset is normal when ExoPlayer probes or seeks
                        Log.d(TAG, "HTTP client session ended: ${err.message}")
                    }
                }
            }
        }

        val safeName = URLEncoder.encode(plan.fileName, "UTF-8").replace("+", "%20")
        return "http://127.0.0.1:$port/$safeName"
    }

    private fun safeHavePiece(handle: TorrentHandle, piece: Int, gen: Long): Boolean {
        return synchronized(handleLock) {
            if (!isHandleUsable(handle, gen)) false
            else runCatching { handle.havePiece(piece) }.getOrDefault(false)
        }
    }

    private fun safePrioritizeWindow(handle: TorrentHandle, neededPiece: Int, plan: TorrentFilePlan) {
        synchronized(handleLock) {
            if (!isHandleUsable(handle, plan.generation)) return
            for (ahead in 0..8) {
                val p = neededPiece + ahead
                if (p <= plan.lastPiece && p < plan.numPieces) {
                    val hasIt = runCatching { handle.havePiece(p) }.getOrDefault(false)
                    if (!hasIt) {
                        runCatching {
                            handle.piecePriority(p, if (ahead <= 2) Priority.TOP_PRIORITY else Priority.SIX)
                            handle.setPieceDeadline(p, ahead * 120)
                        }
                    }
                }
            }
        }
    }

    private fun handleHttpClient(
        socket: Socket,
        handle: TorrentHandle,
        plan: TorrentFilePlan
    ) {
        socket.use { client ->
            client.soTimeout = 30_000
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

            val maxIndex = (plan.fileSize - 1L).coerceAtLeast(0L)
            var start = 0L
            var end = maxIndex
            var isPartial = false

            if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true)) {
                val spec = rangeHeader.substringAfter("=").substringBefore(",").trim()
                val bounds = spec.split("-")
                val rawStart = bounds.getOrNull(0)?.trim()?.toLongOrNull()
                val rawEnd = bounds.getOrNull(1)?.trim()?.toLongOrNull()
                if (rawStart != null) {
                    start = rawStart.coerceIn(0L, maxIndex)
                    end = (rawEnd ?: maxIndex).coerceIn(start, maxIndex)
                    isPartial = true
                } else if (rawEnd != null && rawEnd > 0L) {
                    // Suffix range: bytes=-N (last N bytes)
                    start = (plan.fileSize - rawEnd).coerceIn(0L, maxIndex)
                    end = maxIndex
                    isPartial = true
                }
            }

            val contentLength = (end - start + 1L).coerceAtLeast(0L)
            val mimeType = guessVideoMime(plan.fileName)
            val out = BufferedOutputStream(client.getOutputStream(), 64 * 1024)

            val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
            val headers = buildString {
                append("$statusLine\r\n")
                append("Content-Type: $mimeType\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: $contentLength\r\n")
                if (isPartial) {
                    append("Content-Range: bytes $start-$end/${plan.fileSize}\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            out.write(headers.toByteArray(Charsets.US_ASCII))
            out.flush()

            if (method == "HEAD" || contentLength <= 0L) return

            // Prioritize starting piece immediately before waiting for disk creation
            val startPiece = ((plan.fileOffsetInTorrent + start) / plan.pieceLength)
                .toInt()
                .coerceIn(plan.firstPiece, plan.lastPiece)
            safePrioritizeWindow(handle, startPiece, plan)

            // Wait for file to be created on disk by libtorrent
            var waitTries = 0
            while (!plan.targetFile.exists() &&
                !isShuttingDown.get() &&
                plan.generation == sessionGeneration.get() &&
                waitTries < 200
            ) {
                Thread.sleep(200)
                waitTries++
            }
            if (!plan.targetFile.exists() || isShuttingDown.get() || plan.generation != sessionGeneration.get()) {
                return
            }

            RandomAccessFile(plan.targetFile, "r").use { raf ->
                val buffer = ByteArray(64 * 1024)
                var pos = start
                var lastPrioritizedPiece = -1

                while (pos <= end && !isShuttingDown.get() && plan.generation == sessionGeneration.get()) {
                    val globalByte = plan.fileOffsetInTorrent + pos
                    val neededPiece = (globalByte / plan.pieceLength)
                        .toInt()
                        .coerceIn(plan.firstPiece, plan.lastPiece)

                    if (neededPiece != lastPrioritizedPiece) {
                        lastPrioritizedPiece = neededPiece
                        safePrioritizeWindow(handle, neededPiece, plan)
                    }

                    // Wait for neededPiece to arrive
                    var pieceWait = 0
                    while (!safeHavePiece(handle, neededPiece, plan.generation) &&
                        !isShuttingDown.get() &&
                        plan.generation == sessionGeneration.get()
                    ) {
                        if (pieceWait > 400) break // ~60s safeguard
                        Thread.sleep(150)
                        pieceWait++
                    }
                    if (!safeHavePiece(handle, neededPiece, plan.generation) ||
                        isShuttingDown.get() ||
                        plan.generation != sessionGeneration.get()
                    ) {
                        break
                    }

                    val pieceEndFilePos = (((neededPiece + 1L) * plan.pieceLength) - plan.fileOffsetInTorrent - 1L)
                        .coerceAtMost(end)
                    val chunkMax = ((pieceEndFilePos - pos + 1L).coerceAtMost(buffer.size.toLong())).toInt()
                    if (chunkMax <= 0) break

                    // Wait briefly if OS filesystem hasn't flushed sparse file length yet
                    var eofRetries = 0
                    var read = -1
                    while (eofRetries < 20 && !isShuttingDown.get() && plan.generation == sessionGeneration.get()) {
                        if (raf.length() > pos) {
                            raf.seek(pos)
                            read = raf.read(buffer, 0, chunkMax)
                            if (read > 0) break
                        }
                        Thread.sleep(50)
                        eofRetries++
                    }
                    if (read <= 0) break

                    out.write(buffer, 0, read)
                    out.flush()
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
