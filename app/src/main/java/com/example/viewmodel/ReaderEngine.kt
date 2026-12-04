package com.example.viewmodel

import com.example.audio.AudioPlayerController
import com.example.data.AppPreferencesRepository
import com.example.model.ChunkAudioState
import com.example.model.ChunkLoadStatus
import com.example.model.DialogueChunk
import com.example.model.DownloadProgress
import com.example.model.PlaybackState
import com.example.tts.EdgeTtsClient
import com.example.utils.TitleUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates background staggered synthesis, chunk caching, and gapless playback
 * for the Real-Time Teleprompter Reader.
 */
class ReaderEngine(
    private val scope: CoroutineScope,
    private val ttsClient: EdgeTtsClient,
    private val repo: AppPreferencesRepository,
    private val player: AudioPlayerController,
    private val readState: () -> MultiTtsUiState,
    private val updateState: ((MultiTtsUiState) -> MultiTtsUiState) -> Unit
) {
    private val inFlight = ConcurrentHashMap<Int, Deferred<ChunkAudioState>>()
    private val workerMutex = Mutex()
    private var backgroundWorkerJob: Job? = null
    private var pauseTimerJob: Job? = null
    private var epoch = 0L

    fun rebuildChunksAndRestart(autoPlay: Boolean = false) {
        stopPlayback()
        pauseTimerJob?.cancel()
        backgroundWorkerJob?.cancel()
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
        epoch++

        val state = readState()
        val chunks = com.example.utils.DialogueParser.parseDialogueChunks(
            text = state.text,
            voices = state.voices,
            defaultVoice = state.selectedVoice,
            sentencesPerChunk = state.sentencesPerChunk,
            omitParenthesesAndSymbols = state.omitParenthesesAndSymbols,
            customTagMap = state.customTagMap,
            characterNames = state.characterNames
        )

        updateState {
            it.copy(
                readerChunks = chunks,
                chunkAudios = emptyMap(),
                currentChunkIndex = 0,
                allReadyBanner = false,
                isLoadingActiveChunk = false
            )
        }

        if (chunks.isEmpty()) return

        if (autoPlay) {
            playChunk(0)
        }
        startBackgroundSynthesisWorker()
    }

    private fun startBackgroundSynthesisWorker() {
        backgroundWorkerJob?.cancel()
        val capturedEpoch = epoch
        backgroundWorkerJob = scope.launch {
            while (isActive && capturedEpoch == epoch) {
                val state = readState()
                val chunks = state.readerChunks
                if (chunks.isEmpty()) break

                val nextIdx = pickNextPriorityIndex(chunks, state.currentChunkIndex, state.chunkAudios)
                if (nextIdx == null) {
                    val allDone = chunks.indices.all { i ->
                        state.chunkAudios[i]?.status == ChunkLoadStatus.READY
                    }
                    if (allDone && !state.allReadyBanner) {
                        updateState { it.copy(allReadyBanner = true) }
                    }
                    break
                }

                workerMutex.withLock {
                    fetchChunk(nextIdx, capturedEpoch, forceRetry = false)
                }

                val isUrgent = nextIdx <= state.currentChunkIndex + 1
                delay(if (isUrgent) 30L else 60L)
            }
        }
    }

    private fun pickNextPriorityIndex(
        chunks: List<DialogueChunk>,
        cur: Int,
        chunkAudios: Map<Int, ChunkAudioState>
    ): Int? {
        val candidates = mutableListOf<Int>()
        for (i in 0..3) {
            val idx = cur + i
            if (idx in chunks.indices) candidates.add(idx)
        }
        for (i in (cur + 4) until chunks.size) candidates.add(i)
        for (i in 0 until cur) candidates.add(i)

        return candidates.firstOrNull { idx ->
            val st = chunkAudios[idx]?.status
            st == null || st == ChunkLoadStatus.IDLE
        }
    }

    private suspend fun fetchChunk(index: Int, capturedEpoch: Long, forceRetry: Boolean): ChunkAudioState? {
        val state = readState()
        val chunk = state.readerChunks.getOrNull(index) ?: return null

        if (!forceRetry) {
            val existing = state.chunkAudios[index]
            if (existing != null && (existing.status == ChunkLoadStatus.READY || existing.status == ChunkLoadStatus.LOADING)) {
                return existing
            }
            inFlight[index]?.let { return it.await() }
        }

        val loading = ChunkAudioState(status = ChunkLoadStatus.LOADING)
        if (capturedEpoch == epoch) {
            updateState { s -> s.copy(chunkAudios = s.chunkAudios + (index to loading)) }
        }

        val deferred = scope.async {
            try {
                val bytes = ttsClient.synthesize(
                    rawText = chunk.text,
                    voiceCode = chunk.voice.code,
                    rateMultiplier = state.rate,
                    pitchHz = state.pitch,
                    retries = 4
                )
                val path = repo.writeTempAudioFile("reader_${capturedEpoch}_$index.mp3", bytes)
                val ready = ChunkAudioState(status = ChunkLoadStatus.READY, filePath = path)
                if (capturedEpoch == epoch) {
                    updateState { s ->
                        val updated = s.chunkAudios + (index to ready)
                        val done = s.readerChunks.isNotEmpty() && s.readerChunks.indices.all { i ->
                            updated[i]?.status == ChunkLoadStatus.READY
                        }
                        s.copy(chunkAudios = updated, allReadyBanner = s.allReadyBanner || done)
                    }
                }
                ready
            } catch (t: Throwable) {
                val err = ChunkAudioState(status = ChunkLoadStatus.ERROR, errorMessage = t.message)
                if (capturedEpoch == epoch) {
                    updateState { s -> s.copy(chunkAudios = s.chunkAudios + (index to err)) }
                }
                err
            } finally {
                inFlight.remove(index)
            }
        }

        inFlight[index] = deferred
        return deferred.await()
    }

    fun playChunk(index: Int) {
        pauseTimerJob?.cancel()
        val state = readState()
        if (index !in state.readerChunks.indices) {
            stopPlayback()
            return
        }

        val capturedEpoch = epoch
        updateState {
            it.copy(
                currentChunkIndex = index,
                playbackState = PlaybackState.PLAYING,
                apiError = null
            )
        }

        // Prefetch immediate next chunk concurrently
        if (index + 1 in state.readerChunks.indices) {
            scope.launch { fetchChunk(index + 1, capturedEpoch, forceRetry = false) }
        }

        val existing = state.chunkAudios[index]
        if (existing?.status == ChunkLoadStatus.READY && existing.filePath != null && File(existing.filePath).exists()) {
            startPlayingReadyChunk(index, existing.filePath, capturedEpoch)
        } else {
            updateState { it.copy(isLoadingActiveChunk = true) }
            scope.launch {
                val result = fetchChunk(index, capturedEpoch, forceRetry = existing?.status == ChunkLoadStatus.ERROR)
                if (capturedEpoch != epoch || readState().playbackState != PlaybackState.PLAYING) return@launch
                if (result?.status == ChunkLoadStatus.READY && result.filePath != null) {
                    updateState { it.copy(isLoadingActiveChunk = false) }
                    startPlayingReadyChunk(index, result.filePath, capturedEpoch)
                } else {
                    updateState {
                        it.copy(
                            isLoadingActiveChunk = false,
                            playbackState = PlaybackState.PAUSED,
                            apiError = "No se pudo cargar el audio para el fragmento ${index + 1}"
                        )
                    }
                }
            }
        }
    }

    private fun startPlayingReadyChunk(index: Int, filePath: String, capturedEpoch: Long) {
        val state = readState()
        val vol = if (state.isMuted) 0f else state.volume
        player.playFile(
            filePath = filePath,
            speed = state.playbackRate,
            volume = vol,
            onCompletion = {
                if (capturedEpoch != epoch || readState().playbackState != PlaybackState.PLAYING) return@playFile
                val latest = readState()
                if (index + 1 < latest.readerChunks.size) {
                    val pauseMatch = Regex("\\{\\{@~(\\d+)\\}\\}").find(latest.readerChunks[index].text)
                    val pauseMs = pauseMatch?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    if (pauseMs > 0L) {
                        pauseTimerJob?.cancel()
                        pauseTimerJob = scope.launch {
                            delay(pauseMs)
                            if (capturedEpoch == epoch && readState().playbackState == PlaybackState.PLAYING) {
                                playChunk(index + 1)
                            }
                        }
                    } else {
                        playChunk(index + 1)
                    }
                } else {
                    stopPlayback()
                }
            },
            onError = { msg ->
                updateState {
                    it.copy(
                        isLoadingActiveChunk = false,
                        playbackState = PlaybackState.PAUSED,
                        apiError = msg
                    )
                }
            }
        )
    }

    fun togglePlayPause() {
        val state = readState()
        when (state.playbackState) {
            PlaybackState.IDLE -> playChunk(0)
            PlaybackState.PLAYING -> pausePlayback()
            PlaybackState.PAUSED -> {
                updateState { it.copy(playbackState = PlaybackState.PLAYING) }
                player.resume(onError = { playChunk(state.currentChunkIndex) })
            }
        }
    }

    fun pausePlayback() {
        pauseTimerJob?.cancel()
        player.pause()
        updateState { it.copy(playbackState = PlaybackState.PAUSED) }
    }

    fun stopPlayback() {
        pauseTimerJob?.cancel()
        player.stop()
        updateState {
            it.copy(
                playbackState = PlaybackState.IDLE,
                isLoadingActiveChunk = false,
                readerPositionMs = 0,
                readerDurationMs = 100
            )
        }
    }

    fun retryChunk(index: Int) {
        val capturedEpoch = epoch
        scope.launch {
            fetchChunk(index, capturedEpoch, forceRetry = true)
        }
    }

    suspend fun prepareFullMergedMp3(): Pair<String, String>? {
        val state = readState()
        val chunks = state.readerChunks
        if (chunks.isEmpty()) return null
        val capturedEpoch = epoch

        val paths = mutableListOf<String>()
        for (i in chunks.indices) {
            updateState {
                it.copy(downloadProgress = DownloadProgress(i + 1, chunks.size, "Sintetizando fragmentos"))
            }
            var chunkState = readState().chunkAudios[i]
            if (chunkState?.status != ChunkLoadStatus.READY || chunkState.filePath == null) {
                chunkState = fetchChunk(i, capturedEpoch, forceRetry = true)
            }
            val path = chunkState?.filePath
            if (path == null || !File(path).exists()) {
                updateState {
                    it.copy(
                        downloadProgress = null,
                        apiError = "No se pudo obtener el audio del fragmento ${i + 1}"
                    )
                }
                return null
            }
            paths.add(path)
        }

        updateState { it.copy(downloadProgress = DownloadProgress(chunks.size, chunks.size, "Uniendo audio MP3")) }
        val resolvedTitle = state.readerTitleInput.trim()
            .ifBlank { state.customFileName.trim() }
            .ifBlank {
                val topic = TitleUtils.extractTopicFromContent(state.text)
                when {
                    state.text.contains("{{@dlg1}}") && state.text.contains("{{@dlg2}}") ->
                        TitleUtils.formatDebateTitle(topic.ifBlank { "Discusión" })
                    state.text.contains("{{@dlg3}}") ->
                        TitleUtils.formatPodcastTitle(topic.ifBlank { "Enseñanza" })
                    topic.isNotBlank() -> "Audio - $topic"
                    else -> "Audio_Completo"
                }
            }
        val safeName = TitleUtils.sanitizeFileName(resolvedTitle, "Audio_Completo")
        val mergedPath = repo.mergeAudioFiles(paths, "${safeName}_${System.currentTimeMillis()}.mp3")
        updateState { it.copy(downloadProgress = null) }
        return mergedPath to "$safeName.mp3"
    }
}
