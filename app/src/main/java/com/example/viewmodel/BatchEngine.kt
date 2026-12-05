package com.example.viewmodel

import com.example.audio.AudioPlayerController
import com.example.data.AppPreferencesRepository
import com.example.model.BatchFragment
import com.example.model.BatchFragmentStatus
import com.example.model.ClipboardCopyProgress
import com.example.model.HistoryItem
import com.example.tts.EdgeTtsClient
import com.example.utils.DialogueParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Coordinates Batch Fragments A/B/C splitting, Speaker conversion with undo,
 * reverse staggered clipboard copying, and parallel 4-worker batch MP3 synthesis.
 */
class BatchEngine(
    private val scope: CoroutineScope,
    private val ttsClient: EdgeTtsClient,
    private val repo: AppPreferencesRepository,
    private val player: AudioPlayerController,
    private val copyToClipboard: (String) -> Unit,
    private val onAddHistory: (HistoryItem) -> Unit,
    private val readState: () -> MultiTtsUiState,
    private val updateState: ((MultiTtsUiState) -> MultiTtsUiState) -> Unit
) {
    private var batchJob: Job? = null
    private var staggeredCopyJob: Job? = null
    private var speakerUndoSnapshot: Pair<String, List<Pair<String, String>>>? = null
    private var clearAllUndoSnapshot: List<BatchFragment>? = null

    fun addFragment() {
        updateState { s ->
            val nextIdx = s.batchFragments.size
            val newFrag = BatchFragment(
                id = "frag-${System.currentTimeMillis()}-$nextIdx",
                label = DialogueParser.getFragmentLabel(nextIdx),
                text = ""
            )
            val updated = s.batchFragments + newFrag
            scope.launch { repo.saveBatchFragments(updated) }
            s.copy(batchFragments = updated)
        }
    }

    fun removeFragment(index: Int) {
        val state = readState()
        if (state.isBatchRunning || index !in state.batchFragments.indices) return
        val updated = state.batchFragments
            .filterIndexed { i, _ -> i != index }
            .mapIndexed { i, f -> f.copy(label = DialogueParser.getFragmentLabel(i)) }
        updateState { it.copy(batchFragments = updated) }
        scope.launch { repo.saveBatchFragments(updated) }
    }

    fun updateFragmentText(index: Int, rawText: String) {
        val hasImage = DialogueParser.containsImageTags(rawText)
        var cleaned = DialogueParser.cleanPastedOrEnteredText(rawText)
        var replacedCount = 0
        if (readState().replaceTagsWithSpeaker) {
            val (conv, cnt) = DialogueParser.replaceDialogueTagsWithSpeakers(cleaned)
            cleaned = conv
            replacedCount = cnt
        }

        val noticeParts = buildList {
            if (hasImage) add("Etiqueta [IMAGEN: ...] eliminada")
            if (replacedCount > 0) add("$replacedCount etiqueta(s) -> Speaker N:")
        }
        val notice = noticeParts.joinToString(" • ").ifEmpty { null }

        updateState { s ->
            val updated = s.batchFragments.mapIndexed { i, f ->
                if (i != index) f else f.copy(
                    text = cleaned,
                    status = if (f.status == BatchFragmentStatus.COMPLETED) BatchFragmentStatus.IDLE else f.status,
                    cleanNotice = notice
                )
            }
            scope.launch { repo.saveBatchFragments(updated) }
            s.copy(batchFragments = updated)
        }

        if (notice != null) {
            scope.launch {
                delay(3200L)
                updateState { s ->
                    s.copy(
                        batchFragments = s.batchFragments.mapIndexed { i, f ->
                            if (i == index) f.copy(cleanNotice = null) else f
                        }
                    )
                }
            }
        }
    }

    fun clearFragmentText(index: Int) {
        if (readState().isBatchRunning) return
        updateState { s ->
            val updated = s.batchFragments.mapIndexed { i, f ->
                if (i != index) f else f.copy(
                    text = "",
                    status = BatchFragmentStatus.IDLE,
                    progressText = null,
                    errorMessage = null,
                    audioFilePath = null
                )
            }
            scope.launch { repo.saveBatchFragments(updated) }
            s.copy(batchFragments = updated)
        }
    }

    fun clearAllFragments() {
        val state = readState()
        if (state.isBatchRunning || state.isCopyingStaggered) return
        player.stop()

        val hadContent = state.batchFragments.any { it.text.isNotBlank() } ||
            state.batchFragments.size > 2 ||
            state.masterText.isNotBlank()

        if (hadContent) {
            clearAllUndoSnapshot = state.batchFragments.map {
                it.copy(status = BatchFragmentStatus.IDLE, progressText = null, errorMessage = null, audioFilePath = null)
            }
        }

        val fresh = listOf(
            BatchFragment(id = "frag-${System.currentTimeMillis()}-0", label = "A", text = ""),
            BatchFragment(id = "frag-${System.currentTimeMillis()}-1", label = "B", text = "")
        )
        speakerUndoSnapshot = null
        updateState {
            it.copy(
                batchFragments = fresh,
                masterText = "",
                splitNotice = null,
                copyNotice = null,
                speakerReplaceNotice = null,
                canUndoSpeakerReplace = false,
                canUndoClearBatch = clearAllUndoSnapshot != null,
                isKeyStepMode = false,
                keyStepQueueIds = emptyList(),
                keyStepIndex = 0,
                copiedFragmentIds = emptySet(),
                activeBatchPlayingId = null,
                batchAutoSaveNotice = null
            )
        }
        scope.launch {
            repo.saveBatchFragments(fresh)
            repo.saveMasterText("")
        }
    }

    fun undoClearAll() {
        val snap = clearAllUndoSnapshot ?: return
        val state = readState()
        if (state.isBatchRunning || state.isCopyingStaggered) return
        clearAllUndoSnapshot = null
        updateState { it.copy(batchFragments = snap, canUndoClearBatch = false) }
        scope.launch { repo.saveBatchFragments(snap) }
    }

    fun updateMasterText(text: String) {
        updateState { it.copy(masterText = text) }
        scope.launch { repo.saveMasterText(text) }
    }

    fun setStripParteLine(enabled: Boolean) {
        updateState { it.copy(stripParteLine = enabled) }
    }

    fun distributeMasterText() {
        val state = readState()
        if (state.isBatchRunning || state.isCopyingStaggered) return
        val parts = DialogueParser.splitTextByUppercaseParte(state.masterText, state.stripParteLine)
        if (parts.isEmpty()) {
            updateState { it.copy(apiError = "Pega un texto en el cuadro principal antes de dividirlo en fragmentos.") }
            return
        }

        val now = System.currentTimeMillis()
        val next = parts.mapIndexed { idx, chunk ->
            val finalText = if (state.replaceTagsWithSpeaker) {
                DialogueParser.replaceDialogueTagsWithSpeakers(chunk).first
            } else chunk
            BatchFragment(
                id = "frag-$now-$idx",
                label = DialogueParser.getFragmentLabel(idx),
                text = finalText
            )
        }.toMutableList()

        if (next.size == 1) {
            next.add(BatchFragment(id = "frag-$now-1", label = "B", text = ""))
        }

        val lastLabel = DialogueParser.getFragmentLabel(parts.size - 1)
        val msg = if (parts.size == 1) {
            "Texto distribuido en 1 fragmento (A)."
        } else {
            "Texto distribuido en ${parts.size} fragmentos (A -> $lastLabel)."
        }

        updateState {
            it.copy(
                apiError = null,
                batchFragments = next,
                splitNotice = msg,
                copyNotice = null,
                copiedFragmentIds = emptySet(),
                isKeyStepMode = false,
                keyStepQueueIds = emptyList(),
                batchAutoSaveNotice = null
            )
        }
        scope.launch { repo.saveBatchFragments(next) }
    }

    fun toggleReplaceTagsWithSpeaker(enabled: Boolean) {
        val state = readState()
        if (state.isBatchRunning || state.isCopyingStaggered) return

        if (!enabled) {
            speakerUndoSnapshot = null
            updateState {
                it.copy(
                    replaceTagsWithSpeaker = false,
                    speakerReplaceNotice = null,
                    canUndoSpeakerReplace = false
                )
            }
            scope.launch { repo.saveReplaceWithSpeaker(false) }
            return
        }

        val origPairs = state.batchFragments.map { it.id to it.text }
        speakerUndoSnapshot = state.masterText to origPairs

        val (newMaster, masterCount) = DialogueParser.replaceDialogueTagsWithSpeakers(state.masterText)
        var totalReplaced = masterCount
        val newFrags = state.batchFragments.map { frag ->
            val (conv, cnt) = DialogueParser.replaceDialogueTagsWithSpeakers(frag.text)
            totalReplaced += cnt
            if (cnt == 0) frag else frag.copy(
                text = conv,
                status = if (frag.status == BatchFragmentStatus.COMPLETED) BatchFragmentStatus.IDLE else frag.status
            )
        }

        val notice = if (totalReplaced > 0) {
            "Se reemplazaron $totalReplaced etiquetas ({{@dlgN}}) por Speaker N:"
        } else {
            speakerUndoSnapshot = null
            "Modo activo: al pegar o escribir {{@dlgN}}, se convertirá automáticamente a Speaker N:"
        }

        updateState {
            it.copy(
                replaceTagsWithSpeaker = true,
                masterText = if (masterCount > 0) newMaster else it.masterText,
                batchFragments = newFrags,
                speakerReplaceNotice = notice,
                canUndoSpeakerReplace = speakerUndoSnapshot != null
            )
        }
        scope.launch {
            repo.saveReplaceWithSpeaker(true)
            repo.saveBatchFragments(newFrags)
            if (masterCount > 0) repo.saveMasterText(newMaster)
        }
    }

    fun undoSpeakerReplacement() {
        val snap = speakerUndoSnapshot ?: return
        val state = readState()
        if (state.isBatchRunning || state.isCopyingStaggered) return

        val (origMaster, origMapList) = snap
        val origMap = origMapList.toMap()
        val restoredFrags = state.batchFragments.map { frag ->
            origMap[frag.id]?.let { orig -> frag.copy(text = orig) } ?: frag
        }
        speakerUndoSnapshot = null
        updateState {
            it.copy(
                replaceTagsWithSpeaker = false,
                masterText = origMaster,
                batchFragments = restoredFrags,
                speakerReplaceNotice = null,
                canUndoSpeakerReplace = false
            )
        }
        scope.launch {
            repo.saveReplaceWithSpeaker(false)
            repo.saveMasterText(origMaster)
            repo.saveBatchFragments(restoredFrags)
        }
    }

    fun setCopyIntervalMs(ms: Int) {
        updateState { it.copy(copyIntervalMs = ms) }
    }

    fun startStaggeredReverseCopy() {
        val state = readState()
        if (state.isBatchRunning || state.isCopyingStaggered) return
        val filled = state.batchFragments.filter { it.text.isNotBlank() }
        if (filled.isEmpty()) {
            updateState { it.copy(apiError = "No hay fragmentos con texto para copiar al portapapeles.") }
            return
        }

        val reversed = filled.reversed()
        val sequenceText = reversed.joinToString(" -> ") { it.label }
        val delayMs = state.copyIntervalMs

        staggeredCopyJob?.cancel()
        staggeredCopyJob = scope.launch {
            updateState {
                it.copy(
                    apiError = null,
                    copyNotice = null,
                    isKeyStepMode = false,
                    copiedFragmentIds = emptySet(),
                    isCopyingStaggered = true
                )
            }
            var copiedCount = 0
            for (i in reversed.indices) {
                val frag = reversed[i]
                updateState {
                    it.copy(
                        activeCopyingFragId = frag.id,
                        copyProgress = ClipboardCopyProgress(i + 1, reversed.size, frag.label, sequenceText, delayMs)
                    )
                }
                copyToClipboard(frag.text.trim())
                copiedCount++
                updateState { it.copy(copiedFragmentIds = it.copiedFragmentIds + frag.id) }
                if (i < reversed.lastIndex) {
                    delay(delayMs.toLong())
                }
            }
            val finalLabel = reversed.last().label
            updateState {
                it.copy(
                    isCopyingStaggered = false,
                    activeCopyingFragId = null,
                    copyProgress = null,
                    copyNotice = true to "Copiados ($sequenceText). El Fragmento $finalLabel quedó listo para pegar primero."
                )
            }
        }
    }

    fun cancelStaggeredCopy() {
        staggeredCopyJob?.cancel()
        updateState {
            it.copy(
                isCopyingStaggered = false,
                activeCopyingFragId = null,
                copyProgress = null,
                copyNotice = false to "Copia escalonada detenida."
            )
        }
    }

    fun startStepByStepCopy() {
        val state = readState()
        if (state.isBatchRunning || state.isCopyingStaggered) return
        val reversedIds = state.batchFragments.filter { it.text.isNotBlank() }.reversed().map { it.id }
        if (reversedIds.isEmpty()) return
        updateState {
            it.copy(
                isKeyStepMode = true,
                keyStepQueueIds = reversedIds,
                keyStepIndex = 0,
                copiedFragmentIds = emptySet(),
                copyNotice = null
            )
        }
    }

    fun copyNextInStepMode() {
        val state = readState()
        if (!state.isKeyStepMode || state.keyStepIndex !in state.keyStepQueueIds.indices) return
        val targetId = state.keyStepQueueIds[state.keyStepIndex]
        val frag = state.batchFragments.find { it.id == targetId } ?: return
        copyToClipboard(frag.text.trim())

        val nextIdx = state.keyStepIndex + 1
        val newCopied = state.copiedFragmentIds + frag.id
        if (nextIdx >= state.keyStepQueueIds.size) {
            val sequence = state.keyStepQueueIds.mapNotNull { id -> state.batchFragments.find { it.id == id }?.label }
                .joinToString(" -> ")
            updateState {
                it.copy(
                    copiedFragmentIds = newCopied,
                    isKeyStepMode = false,
                    keyStepQueueIds = emptyList(),
                    keyStepIndex = 0,
                    copyNotice = true to "Copiados ($sequence). El Fragmento A quedó arriba en tu portapapeles."
                )
            }
        } else {
            updateState { it.copy(copiedFragmentIds = newCopied, keyStepIndex = nextIdx) }
        }
    }

    fun cancelStepMode() {
        updateState { it.copy(isKeyStepMode = false, keyStepQueueIds = emptyList(), keyStepIndex = 0) }
    }

    fun synthesizeSingle(index: Int) {
        val state = readState()
        if (state.isBatchRunning || index !in state.batchFragments.indices) return
        val frag = state.batchFragments[index]
        if (frag.text.isBlank()) return

        batchJob?.cancel()
        batchJob = scope.launch {
            updateState { it.copy(apiError = null, isBatchRunning = true) }
            try {
                synthesizeFragmentInternal(frag, index)
            } finally {
                updateState { it.copy(isBatchRunning = false, batchOverallProgress = null) }
            }
        }
    }

    fun startFullBatchSynthesis() {
        val state = readState()
        if (state.isBatchRunning) return
        val filledIndices = state.batchFragments.mapIndexedNotNull { idx, f -> if (f.text.isNotBlank()) idx else null }
        if (filledIndices.isEmpty()) {
            updateState { it.copy(apiError = "Ingresa al menos un fragmento con texto para iniciar la síntesis.") }
            return
        }

        batchJob?.cancel()
        batchJob = scope.launch {
            updateState {
                it.copy(
                    apiError = null,
                    isBatchRunning = true,
                    batchOverallProgress = 1 to filledIndices.size
                )
            }
            try {
                for ((pos, fragIdx) in filledIndices.withIndex()) {
                    updateState { it.copy(batchOverallProgress = (pos + 1) to filledIndices.size) }
                    val latestFrag = readState().batchFragments.getOrNull(fragIdx) ?: continue
                    synthesizeFragmentInternal(latestFrag, fragIdx)
                }
            } finally {
                updateState { it.copy(isBatchRunning = false, batchOverallProgress = null) }
            }
        }
    }

    fun cancelBatchSynthesis() {
        batchJob?.cancel()
        updateState {
            it.copy(
                isBatchRunning = false,
                batchOverallProgress = null,
                batchFragments = it.batchFragments.map { f ->
                    if (f.status == BatchFragmentStatus.SYNTHESIZING) {
                        f.copy(status = BatchFragmentStatus.IDLE, progressText = null)
                    } else f
                }
            )
        }
    }

    private suspend fun synthesizeFragmentInternal(frag: BatchFragment, index: Int) {
        val state = readState()
        val segments = DialogueParser.parseDialogueSegmentsForSynthesis(
            text = frag.text.trim(),
            voices = state.voices,
            defaultVoice = state.selectedVoice,
            omitParenthesesAndSymbols = state.omitParenthesesAndSymbols,
            customTagMap = state.customTagMap,
            characterNames = state.characterNames
        )

        if (segments.isEmpty()) {
            updateFragmentAt(index) {
                it.copy(
                    status = BatchFragmentStatus.ERROR,
                    errorMessage = "El texto no contiene oraciones válidas para sintetizar.",
                    progressText = null
                )
            }
            return
        }

        updateFragmentAt(index) {
            it.copy(
                status = BatchFragmentStatus.SYNTHESIZING,
                progressText = "Sintetizando 0/${segments.size}...",
                errorMessage = null
            )
        }

        try {
            val partPaths = arrayOfNulls<String>(segments.size)
            val completed = AtomicInteger(0)
            val nextSeg = AtomicInteger(0)
            val stateMutex = Mutex()
            val workerCount = minOf(4, segments.size)

            coroutineScopeWorkers(workerCount) {
                while (true) {
                    val segIdx = nextSeg.getAndIncrement()
                    if (segIdx >= segments.size) break
                    val seg = segments[segIdx]
                    val bytes = ttsClient.synthesize(
                        rawText = seg.text,
                        voiceCode = seg.voiceCode,
                        rateMultiplier = state.rate,
                        pitchHz = state.pitch,
                        retries = 4
                    )
                    val partPath = repo.writeTempAudioFile("batch_${frag.label}_${System.currentTimeMillis()}_$segIdx.mp3", bytes)
                    partPaths[segIdx] = partPath
                    val doneCount = completed.incrementAndGet()
                    stateMutex.withLock {
                        updateFragmentAt(index) { f ->
                            f.copy(progressText = "Sintetizando $doneCount/${segments.size} (${seg.voiceName})...")
                        }
                    }
                }
            }

            val validPaths = partPaths.filterNotNull()
            val mergedPath = repo.mergeAudioFiles(validPaths, "Fragmento_${frag.label}_${System.currentTimeMillis()}.mp3")
            val latestState = readState()
            var progressLabel = "Listo (${frag.label}.mp3)"
            var autoSaveNoticeUpdate: String? = null
            var autoSaveErrorUpdate: String? = null

            val folderUri = latestState.batchOutputFolderUri
            if (latestState.batchAutoDownloadEnabled && !folderUri.isNullOrBlank()) {
                val targetName = "Fragmento_${frag.label}.mp3"
                val saveRes = repo.saveFileToTreeFolder(folderUri, mergedPath, targetName)
                if (saveRes.isSuccess) {
                    progressLabel = "Guardado en carpeta ($targetName)"
                    autoSaveNoticeUpdate = "Descargado en ${latestState.batchOutputFolderName ?: "carpeta"}: $targetName"
                } else {
                    autoSaveErrorUpdate = "Fragmento ${frag.label} listo, pero no se pudo guardar en carpeta: ${saveRes.exceptionOrNull()?.message}"
                }
            }

            updateFragmentAt(index) {
                it.copy(
                    status = BatchFragmentStatus.COMPLETED,
                    progressText = progressLabel,
                    audioFilePath = mergedPath,
                    errorMessage = null
                )
            }
            if (autoSaveNoticeUpdate != null || autoSaveErrorUpdate != null) {
                updateState { s ->
                    s.copy(
                        batchAutoSaveNotice = autoSaveNoticeUpdate ?: s.batchAutoSaveNotice,
                        apiError = autoSaveErrorUpdate ?: s.apiError
                    )
                }
            }
            repo.saveBatchFragments(readState().batchFragments)

            onAddHistory(
                HistoryItem(
                    id = "batch-${frag.label}-${System.currentTimeMillis()}",
                    title = "Fragmento ${frag.label}",
                    text = frag.text,
                    voiceCode = state.selectedVoice.code,
                    voiceName = state.selectedVoice.name,
                    country = state.selectedVoice.country,
                    gender = state.selectedVoice.gender,
                    timestamp = System.currentTimeMillis(),
                    rate = state.rate,
                    pitch = state.pitch,
                    cachedFilePath = mergedPath
                )
            )
        } catch (t: Throwable) {
            updateFragmentAt(index) {
                it.copy(
                    status = BatchFragmentStatus.ERROR,
                    errorMessage = t.message ?: "Error al sintetizar este fragmento",
                    progressText = null
                )
            }
        }
    }

    private suspend fun coroutineScopeWorkers(count: Int, block: suspend () -> Unit) {
        kotlinx.coroutines.coroutineScope {
            (0 until count).map { async { block() } }.awaitAll()
        }
    }

    private fun updateFragmentAt(index: Int, transform: (BatchFragment) -> BatchFragment) {
        updateState { s ->
            s.copy(
                batchFragments = s.batchFragments.mapIndexed { i, f ->
                    if (i == index) transform(f) else f
                }
            )
        }
    }

    fun togglePlayFragment(frag: BatchFragment) {
        val state = readState()
        if (state.activeBatchPlayingId == frag.id) {
            player.stop()
            updateState { it.copy(activeBatchPlayingId = null) }
            return
        }
        val path = frag.audioFilePath ?: return
        if (!File(path).exists()) {
            updateState { it.copy(apiError = "El audio temporal expiró. Vuelve a sintetizar el fragmento ${frag.label}.") }
            return
        }

        val vol = if (state.isMuted) 0f else state.volume
        updateState { it.copy(activeBatchPlayingId = frag.id) }
        player.playFile(
            filePath = path,
            speed = 1.0f,
            volume = vol,
            onCompletion = { updateState { it.copy(activeBatchPlayingId = null) } },
            onError = { updateState { it.copy(activeBatchPlayingId = null) } }
        )
    }

    fun saveAllCompletedToFolder() {
        val state = readState()
        val folderUri = state.batchOutputFolderUri
        if (folderUri.isNullOrBlank()) {
            updateState { it.copy(apiError = "Primero asigna una carpeta de destino para los lotes.") }
            return
        }
        val readyFragments = state.batchFragments.filter {
            it.status == BatchFragmentStatus.COMPLETED && it.audioFilePath != null && File(it.audioFilePath).exists()
        }
        if (readyFragments.isEmpty()) {
            updateState { it.copy(apiError = "No hay fragmentos ya sintetizados para guardar.") }
            return
        }

        scope.launch {
            var savedCount = 0
            var lastError: String? = null
            for (frag in readyFragments) {
                val path = frag.audioFilePath ?: continue
                val targetName = "Fragmento_${frag.label}.mp3"
                val res = repo.saveFileToTreeFolder(folderUri, path, targetName)
                if (res.isSuccess) {
                    savedCount++
                    val idx = readState().batchFragments.indexOfFirst { it.id == frag.id }
                    if (idx >= 0) {
                        updateFragmentAt(idx) { it.copy(progressText = "Guardado en carpeta ($targetName)") }
                    }
                } else {
                    lastError = res.exceptionOrNull()?.message
                }
            }
            repo.saveBatchFragments(readState().batchFragments)
            updateState { s ->
                s.copy(
                    batchAutoSaveNotice = if (savedCount > 0) {
                        "Se guardaron $savedCount archivo(s) MP3 en ${s.batchOutputFolderName ?: "la carpeta asignada"}."
                    } else s.batchAutoSaveNotice,
                    apiError = if (savedCount == 0) {
                        lastError ?: "No se pudieron guardar los fragmentos en la carpeta seleccionada."
                    } else s.apiError
                )
            }
        }
    }
}
