package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiTitleRepository
import com.example.ai.HeuristicPlaceholderAiTitleRepository
import com.example.audio.AudioPlayerController
import com.example.audio.MediaNotificationState
import com.example.audio.MediaPlaybackService
import com.example.audio.PlaybackNotificationBridge
import com.example.data.AppPreferencesRepository
import com.example.model.AppTab
import com.example.model.AppThemeMode
import com.example.model.BatchFragment
import com.example.model.ContentFormatType
import com.example.model.HistoryItem
import com.example.model.LoadedDocument
import com.example.model.PlaybackState
import com.example.model.ReaderFontSize
import com.example.model.Voice
import com.example.tts.EdgeTtsClient
import com.example.tts.SpanishVoicesCatalog
import com.example.utils.DialogueParser
import com.example.utils.DocumentParsers
import com.example.utils.TitleUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class MultiTtsViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AppPreferencesRepository(application.applicationContext)
    private val ttsClient = EdgeTtsClient()
    private val aiTitleRepository: AiTitleRepository = HeuristicPlaceholderAiTitleRepository()
    private val player = AudioPlayerController(application.applicationContext, viewModelScope)

    private val _uiState = MutableStateFlow(MultiTtsUiState())
    val uiState: StateFlow<MultiTtsUiState> = _uiState.asStateFlow()

    val readerEngine = ReaderEngine(
        scope = viewModelScope,
        ttsClient = ttsClient,
        repo = repo,
        player = player,
        readState = { _uiState.value },
        updateState = { block -> _uiState.update(block) }
    )

    val batchEngine = BatchEngine(
        scope = viewModelScope,
        ttsClient = ttsClient,
        repo = repo,
        player = player,
        copyToClipboard = { text -> copyTextToSystemClipboard(text) },
        onAddHistory = { item -> addHistoryItem(item) },
        readState = { _uiState.value },
        updateState = { block -> _uiState.update(block) }
    )

    private var cleanNoticeJob: Job? = null
    private var replaceFeedbackJob: Job? = null
    private var titleBadgeJob: Job? = null
    private var pendingExportFile: Pair<String, String>? = null

    init {
        viewModelScope.launch {
            val snap = repo.loadSnapshot()
            val selectedVoice = snap.selectedVoiceCode.let { code ->
                SpanishVoicesCatalog.voices.find { it.code == code }
            } ?: SpanishVoicesCatalog.defaultVoice()

            val defaultTags = listOf("{{@dlg1}}", "{{@dlg2}}", "{{@dlg3}}", "{{@dlg4}}", "{{@dlg5}}")
            val combinedTags = (defaultTags + snap.customTagMap.keys.filter { it.startsWith("{{@dlg") })
                .distinct()
                .sortedBy { it.replace(Regex("\\D"), "").toIntOrNull() ?: 0 }

            _uiState.update {
                it.copy(
                    theme = snap.theme,
                    fontSize = snap.fontSize,
                    selectedVoice = selectedVoice,
                    customTagMap = snap.customTagMap,
                    characterNames = snap.characterNames,
                    managedDialogueTags = combinedTags,
                    batchFragments = snap.batchFragments,
                    masterText = snap.masterText,
                    replaceTagsWithSpeaker = snap.replaceWithSpeaker,
                    batchOutputFolderUri = snap.batchOutputFolderUri,
                    batchOutputFolderName = snap.batchOutputFolderName,
                    batchAutoDownloadEnabled = snap.batchAutoDownloadEnabled,
                    history = snap.history
                )
            }
        }

        viewModelScope.launch {
            player.currentPositionMs.collect { pos ->
                _uiState.update { it.copy(readerPositionMs = pos) }
            }
        }
        viewModelScope.launch {
            player.durationMs.collect { dur ->
                _uiState.update { it.copy(readerDurationMs = dur) }
            }
        }

        PlaybackNotificationBridge.registerCallbacks(
            onPlayPause = { readerEngine.togglePlayPause() },
            onPrevious = {
                val cur = _uiState.value.currentChunkIndex
                if (cur > 0) readerEngine.playChunk(cur - 1)
            },
            onNext = {
                val s = _uiState.value
                if (s.currentChunkIndex < s.readerChunks.lastIndex) {
                    readerEngine.playChunk(s.currentChunkIndex + 1)
                }
            },
            onStop = { readerEngine.stopPlayback() }
        )

        var wasForegroundActive = false
        viewModelScope.launch {
            _uiState
                .map { s ->
                    val active = s.playbackState != PlaybackState.IDLE && s.readerChunks.isNotEmpty()
                    val curChunk = s.readerChunks.getOrNull(s.currentChunkIndex)
                    val title = s.readerTitleInput.ifBlank { s.customFileName }.ifBlank { "Lector TTS de Voces" }
                    val speakerName = curChunk?.voice?.name ?: s.selectedVoice.name
                    val tagSuffix = curChunk?.tag?.let { " ($it)" } ?: ""
                    val subtitle = if (s.readerChunks.isNotEmpty()) {
                        "Párrafo ${s.currentChunkIndex + 1}/${s.readerChunks.size} • $speakerName$tagSuffix"
                    } else {
                        speakerName
                    }
                    MediaNotificationState(
                        isActive = active,
                        isPlaying = s.playbackState == PlaybackState.PLAYING,
                        title = title,
                        subtitle = subtitle,
                        chunkIndex = s.currentChunkIndex,
                        totalChunks = s.readerChunks.size,
                        positionMs = s.readerPositionMs.toLong(),
                        durationMs = s.readerDurationMs.toLong(),
                        playbackSpeed = s.playbackRate
                    )
                }
                .distinctUntilChanged()
                .collect { notifState ->
                    PlaybackNotificationBridge.updateState(notifState)
                    if (notifState.isActive && !wasForegroundActive) {
                        wasForegroundActive = true
                        MediaPlaybackService.startOrUpdate(getApplication())
                    } else if (!notifState.isActive && wasForegroundActive) {
                        wasForegroundActive = false
                        MediaPlaybackService.stop(getApplication())
                    }
                }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                isReaderFullscreen = if (tab == AppTab.READER) it.isReaderFullscreen else false
            )
        }
    }

    fun setReaderFullscreen(enabled: Boolean) {
        _uiState.update { it.copy(isReaderFullscreen = enabled) }
    }

    fun toggleReaderFullscreen() {
        _uiState.update { it.copy(isReaderFullscreen = !it.isReaderFullscreen) }
    }

    fun toggleTheme() {
        val next = if (_uiState.value.theme == AppThemeMode.DARK) AppThemeMode.LIGHT else AppThemeMode.DARK
        _uiState.update { it.copy(theme = next) }
        viewModelScope.launch { repo.saveTheme(next) }
    }

    fun setFontSize(size: ReaderFontSize) {
        _uiState.update { it.copy(fontSize = size) }
        viewModelScope.launch { repo.saveFontSize(size) }
    }

    fun clearApiError() {
        _uiState.update { it.copy(apiError = null) }
    }

    fun selectVoice(voice: Voice) {
        _uiState.update { it.copy(selectedVoice = voice) }
        viewModelScope.launch { repo.saveSelectedVoice(voice.code) }
        if (_uiState.value.activeTab == AppTab.READER) {
            readerEngine.rebuildChunksAndRestart(autoPlay = false)
        }
    }

    fun setRate(rate: Float) {
        _uiState.update { it.copy(rate = rate.coerceIn(0.5f, 2.0f)) }
    }

    fun setPitch(pitch: Int) {
        _uiState.update { it.copy(pitch = pitch.coerceIn(-15, 15)) }
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        _uiState.update { it.copy(volume = clamped) }
        player.setVolume(clamped, _uiState.value.isMuted)
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        _uiState.update { it.copy(isMuted = next) }
        player.setVolume(_uiState.value.volume, next)
    }

    fun setOmitParenthesesAndSymbols(omit: Boolean) {
        _uiState.update { it.copy(omitParenthesesAndSymbols = omit) }
        if (_uiState.value.activeTab == AppTab.READER) {
            readerEngine.rebuildChunksAndRestart(autoPlay = false)
        }
    }

    fun setCustomFileName(name: String) {
        _uiState.update { it.copy(customFileName = name) }
    }

    fun onEditorTextChange(rawText: String, showCleanFeedback: Boolean = true) {
        val hadImages = DialogueParser.containsImageTags(rawText)
        val hadHeaders = DialogueParser.containsMultiTtsHeaderTags(rawText)
        val headerMappings = DialogueParser.extractMultiTtsHeaderMappings(rawText, _uiState.value.voices)
        val cleaned = DialogueParser.cleanPastedOrEnteredText(rawText)

        if (headerMappings.isNotEmpty()) {
            val updated = _uiState.value.customTagMap.toMutableMap()
            headerMappings.forEach { (tag, voice) -> updated[tag] = voice.code }
            _uiState.update { it.copy(customTagMap = updated) }
            viewModelScope.launch { repo.saveCustomTagMap(updated) }
        }

        _uiState.update { it.copy(text = cleaned) }

        if (showCleanFeedback && (hadImages || hadHeaders)) {
            val parts = buildList {
                if (hadImages) add("Se eliminó la etiqueta [IMAGEN: ...] automáticamente")
                if (hadHeaders) add("Configuración MultiTTS procesada y limpiada")
            }
            val msg = parts.joinToString(" • ")
            _uiState.update { it.copy(cleanNotice = msg) }
            cleanNoticeJob?.cancel()
            cleanNoticeJob = viewModelScope.launch {
                delay(4000L)
                _uiState.update { it.copy(cleanNotice = null) }
            }
        }
    }

    fun clearEditorText() {
        readerEngine.stopPlayback()
        _uiState.update { it.copy(text = "", cleanNotice = null, readerChunks = emptyList()) }
    }

    fun copyTextToSystemClipboard(content: String) {
        if (content.isBlank()) return
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Lector TTS", content))
    }

    // --- Search, Replace & Clean Tool ---

    fun toggleReplaceTool() {
        _uiState.update { it.copy(showReplaceTool = !it.showReplaceTool) }
    }

    private fun pushReplaceUndo(prevText: String) {
        _uiState.update { s ->
            s.copy(replaceUndoStack = (listOf(prevText) + s.replaceUndoStack).take(10))
        }
    }

    private fun showReplaceNotification(msg: String) {
        _uiState.update { it.copy(replaceFeedback = msg) }
        replaceFeedbackJob?.cancel()
        replaceFeedbackJob = viewModelScope.launch {
            delay(3500L)
            _uiState.update { it.copy(replaceFeedback = null) }
        }
    }

    fun undoReplaceTool() {
        val stack = _uiState.value.replaceUndoStack
        if (stack.isEmpty()) return
        val prev = stack.first()
        _uiState.update { it.copy(text = prev, replaceUndoStack = stack.drop(1)) }
        showReplaceNotification("Se deshizo la última modificación de texto")
    }

    fun replaceAllInEditor(target: String, replacement: String, caseSensitive: Boolean) {
        if (target.isBlank()) {
            showReplaceNotification("Escribe la palabra o frase que deseas buscar")
            return
        }
        val current = _uiState.value.text
        pushReplaceUndo(current)
        val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val regex = Regex(Regex.escape(target), options)
        val count = regex.findAll(current).count()
        if (count == 0) {
            showReplaceNotification("No se encontraron coincidencias para \"$target\"")
            return
        }
        val updated = current.replace(regex, Regex.escapeReplacement(replacement))
        onEditorTextChange(updated, showCleanFeedback = false)
        showReplaceNotification("Se reemplazaron $count coincidencia(s)")
    }

    fun deleteAllInEditor(target: String, wholeWordOnly: Boolean) {
        if (target.isBlank()) {
            showReplaceNotification("Escribe la palabra o patrón que deseas eliminar")
            return
        }
        val current = _uiState.value.text
        pushReplaceUndo(current)
        val pattern = if (wholeWordOnly) "\\b${Regex.escape(target)}\\b" else Regex.escape(target)
        val regex = Regex(pattern, RegexOption.IGNORE_CASE)
        val count = regex.findAll(current).count()
        if (count == 0) {
            showReplaceNotification("No se encontraron apariciones de \"$target\"")
            return
        }
        onEditorTextChange(current.replace(regex, ""), showCleanFeedback = false)
        showReplaceNotification("Se eliminaron $count aparición(es) de \"$target\"")
    }

    fun cleanSsmlTagsInEditor() {
        val current = _uiState.value.text
        pushReplaceUndo(current)
        val regex = Regex("\\{\\{[@~+\\w\\d]*\\}\\}")
        val count = regex.findAll(current).count()
        if (count == 0) {
            showReplaceNotification("No se encontraron etiquetas SSML o pausas para limpiar")
            return
        }
        onEditorTextChange(current.replace(regex, ""), showCleanFeedback = false)
        showReplaceNotification("Se limpiaron $count etiquetas/pausas SSML")
    }

    fun cleanParenthesesInEditor() {
        val current = _uiState.value.text
        pushReplaceUndo(current)
        val regex = Regex("\\([^)]*\\)|\\[[^\\]]*\\]")
        val count = regex.findAll(current).count()
        if (count == 0) {
            showReplaceNotification("No se encontraron paréntesis ni corchetes")
            return
        }
        onEditorTextChange(current.replace(regex, ""), showCleanFeedback = false)
        showReplaceNotification("Se eliminaron $count bloques entre paréntesis y corchetes")
    }

    fun cleanImageTagsInEditor() {
        val current = _uiState.value.text
        pushReplaceUndo(current)
        val count = DialogueParser.imageTagRegex.findAll(current).count()
        if (count == 0) {
            showReplaceNotification("No se encontraron etiquetas [IMAGEN: ...] para borrar")
            return
        }
        onEditorTextChange(DialogueParser.removeImageTags(current), showCleanFeedback = false)
        showReplaceNotification("Se eliminaron $count etiqueta(s) [IMAGEN: ...]")
    }

    fun cleanSpacesInEditor() {
        val current = _uiState.value.text
        pushReplaceUndo(current)
        val cleaned = current.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
        onEditorTextChange(cleaned, showCleanFeedback = false)
        showReplaceNotification("Se normalizaron los espacios y saltos de línea")
    }

    // --- Document Loader (EPUB / PDF) ---

    fun loadDocumentUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isDocLoading = true, docLoadingStatus = "Leyendo capítulos del documento...", docError = null)
            }
            try {
                val doc = DocumentParsers.parseUri(getApplication(), uri)
                _uiState.update {
                    it.copy(
                        loadedDoc = doc,
                        isDocLoading = false,
                        docLoadingStatus = "",
                        selectedChapterIndex = 0,
                        isSchemeOpen = true,
                        selectedIndices = if (it.isMultiSelectMode) emptyList() else listOf(0)
                    )
                }
                if (!_uiState.value.isMultiSelectMode && doc.chapters.isNotEmpty()) {
                    val first = doc.chapters.first()
                    applyChapterSelectionToEditor(first.text, first.title, doc.title)
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isDocLoading = false,
                        docLoadingStatus = "",
                        docError = t.message ?: "Error al procesar el archivo seleccionado."
                    )
                }
            }
        }
    }

    fun closeDocument() {
        _uiState.update {
            it.copy(loadedDoc = null, selectedChapterIndex = 0, selectedIndices = emptyList(), docError = null)
        }
    }

    fun toggleSchemeOpen() {
        _uiState.update { it.copy(isSchemeOpen = !it.isSchemeOpen) }
    }

    fun setChapterSearchFilter(query: String) {
        _uiState.update { it.copy(chapterSearchFilter = query) }
    }

    fun setMultiSelectMode(multi: Boolean) {
        val doc = _uiState.value.loadedDoc
        if (multi) {
            _uiState.update { it.copy(isMultiSelectMode = true, isSchemeOpen = true, selectedIndices = emptyList()) }
        } else {
            val idx = _uiState.value.selectedChapterIndex
            _uiState.update { it.copy(isMultiSelectMode = false, selectedIndices = listOf(idx)) }
            if (doc != null && idx in doc.chapters.indices) {
                val chap = doc.chapters[idx]
                applyChapterSelectionToEditor(chap.text, chap.title, doc.title)
            }
        }
    }

    fun setIncludeChapterHeaders(include: Boolean) {
        _uiState.update { it.copy(includeChapterHeaders = include) }
        val doc = _uiState.value.loadedDoc ?: return
        if (_uiState.value.selectedIndices.isNotEmpty()) {
            combineAndLoadChapters(doc, _uiState.value.selectedIndices, include)
        }
    }

    fun selectChapter(index: Int) {
        val doc = _uiState.value.loadedDoc ?: return
        if (index !in doc.chapters.indices) return

        if (_uiState.value.isMultiSelectMode) {
            val current = _uiState.value.selectedIndices
            val next = if (index in current) current - index else (current + index).sorted()
            _uiState.update { it.copy(selectedIndices = next) }
            if (next.isNotEmpty()) {
                combineAndLoadChapters(doc, next, _uiState.value.includeChapterHeaders)
            }
        } else {
            val chap = doc.chapters[index]
            _uiState.update { it.copy(selectedChapterIndex = index, selectedIndices = listOf(index)) }
            applyChapterSelectionToEditor(chap.text, chap.title, doc.title)
        }
    }

    fun selectAllChapters() {
        val doc = _uiState.value.loadedDoc ?: return
        val all = doc.chapters.indices.toList()
        _uiState.update { it.copy(selectedIndices = all) }
        combineAndLoadChapters(doc, all, _uiState.value.includeChapterHeaders)
    }

    fun deselectAllChapters() {
        _uiState.update { it.copy(selectedIndices = emptyList()) }
    }

    fun applyChapterRange(start1Based: Int, end1Based: Int) {
        val doc = _uiState.value.loadedDoc ?: return
        if (doc.chapters.isEmpty()) return
        val s = (start1Based.coerceIn(1, doc.chapters.size)) - 1
        val e = (end1Based.coerceIn(1, doc.chapters.size)) - 1
        val minIdx = minOf(s, e)
        val maxIdx = maxOf(s, e)
        val range = (minIdx..maxIdx).toList()
        _uiState.update { it.copy(selectedIndices = range) }
        combineAndLoadChapters(doc, range, _uiState.value.includeChapterHeaders)
    }

    fun loadSelectedMultiChapters() {
        val doc = _uiState.value.loadedDoc ?: return
        if (_uiState.value.selectedIndices.isNotEmpty()) {
            combineAndLoadChapters(doc, _uiState.value.selectedIndices, _uiState.value.includeChapterHeaders)
        }
    }

    private fun combineAndLoadChapters(doc: LoadedDocument, indices: List<Int>, withHeaders: Boolean) {
        val sorted = indices.distinct().sorted()
        if (sorted.isEmpty()) return
        if (sorted.size == 1) {
            val chap = doc.chapters.getOrNull(sorted[0]) ?: return
            _uiState.update { it.copy(selectedChapterIndex = sorted[0]) }
            applyChapterSelectionToEditor(chap.text, chap.title, doc.title)
            return
        }

        val combined = sorted.mapNotNull { idx ->
            val chap = doc.chapters.getOrNull(idx) ?: return@mapNotNull null
            if (withHeaders) "=== ${chap.title.uppercase()} ===\n\n${chap.text.trim()}" else chap.text.trim()
        }.joinToString("\n\n\n")

        val summaryTitle = "Capítulos ${sorted.first() + 1}-${sorted.last() + 1} (${sorted.size} caps)"
        _uiState.update { it.copy(selectedChapterIndex = sorted.first()) }
        applyChapterSelectionToEditor(combined, summaryTitle, doc.title)
    }

    private fun applyChapterSelectionToEditor(chapterText: String, chapterTitle: String, bookTitle: String) {
        onEditorTextChange(chapterText, showCleanFeedback = false)
        _uiState.update {
            it.copy(
                customFileName = "$bookTitle - $chapterTitle",
                readerTitleInput = "$bookTitle - $chapterTitle"
            )
        }
    }

    // --- Dialogue Voice Manager ---

    fun openDialogueVoiceModal() {
        _uiState.update { it.copy(showDialogueVoiceModal = true) }
    }

    fun closeDialogueVoiceModal() {
        player.stop()
        _uiState.update {
            it.copy(showDialogueVoiceModal = false, auditionPlayingVoiceCode = null, auditionLoadingVoiceCode = null)
        }
    }

    fun updateDialogueVoice(tag: String, voiceCode: String) {
        val updated = _uiState.value.customTagMap.toMutableMap().apply { put(tag, voiceCode) }
        _uiState.update { it.copy(customTagMap = updated) }
        viewModelScope.launch { repo.saveCustomTagMap(updated) }
    }

    fun updateCharacterName(tag: String, name: String) {
        val updated = _uiState.value.characterNames.toMutableMap().apply { put(tag, name) }
        _uiState.update { it.copy(characterNames = updated) }
        viewModelScope.launch { repo.saveCharacterNames(updated) }
    }

    fun addNewCharacter() {
        val currentTags = _uiState.value.managedDialogueTags
        val nextNum = (currentTags.maxOfOrNull { it.replace(Regex("\\D"), "").toIntOrNull() ?: 0 } ?: 0) + 1
        val newTag = "{{@dlg$nextNum}}"
        val voices = _uiState.value.voices
        val assigned = _uiState.value.customTagMap.values.toSet()
        val available = voices.firstOrNull { it.code !in assigned } ?: voices[nextNum % voices.size]

        val updatedTags = currentTags + newTag
        val updatedMap = _uiState.value.customTagMap + (newTag to available.code)
        val updatedNames = _uiState.value.characterNames + (newTag to "Personaje $nextNum")

        _uiState.update {
            it.copy(managedDialogueTags = updatedTags, customTagMap = updatedMap, characterNames = updatedNames)
        }
        viewModelScope.launch {
            repo.saveCustomTagMap(updatedMap)
            repo.saveCharacterNames(updatedNames)
        }
    }

    fun removeCharacter(tag: String) {
        val currentTags = _uiState.value.managedDialogueTags
        if (currentTags.size <= 2) return
        val updatedTags = currentTags - tag
        val updatedMap = _uiState.value.customTagMap - tag
        val updatedNames = _uiState.value.characterNames - tag
        _uiState.update {
            it.copy(managedDialogueTags = updatedTags, customTagMap = updatedMap, characterNames = updatedNames)
        }
        viewModelScope.launch {
            repo.saveCustomTagMap(updatedMap)
            repo.saveCharacterNames(updatedNames)
        }
    }

    fun resetDialogueDefaults() {
        val voices = _uiState.value.voices
        val jorge = voices.find { it.code == "es-MX-JorgeNeural" } ?: voices.first()
        val alvaro = voices.find { it.code == "es-ES-AlvaroNeural" } ?: voices[1]
        val dalia = voices.find { it.code == "es-MX-DaliaNeural" } ?: voices[2]
        val gonzalo = voices.find { it.code == "es-CO-GonzaloNeural" } ?: voices[3]
        val camila = voices.find { it.code == "es-PE-CamilaNeural" } ?: voices[4]

        val resetMap = mapOf(
            "narrator" to jorge.code,
            "{{@dlg1}}" to jorge.code,
            "{{@dlg2}}" to alvaro.code,
            "{{@dlg3}}" to dalia.code,
            "{{@dlg4}}" to gonzalo.code,
            "{{@dlg5}}" to camila.code
        )
        val resetNames = SpanishVoicesCatalog.defaultCharacterNames
        val resetTags = listOf("{{@dlg1}}", "{{@dlg2}}", "{{@dlg3}}", "{{@dlg4}}", "{{@dlg5}}")

        _uiState.update {
            it.copy(managedDialogueTags = resetTags, customTagMap = resetMap, characterNames = resetNames)
        }
        viewModelScope.launch {
            repo.saveCustomTagMap(resetMap)
            repo.saveCharacterNames(resetNames)
        }
    }

    fun auditionVoice(voice: Voice, customSampleText: String? = null) {
        if (_uiState.value.auditionPlayingVoiceCode == voice.code) {
            player.stop()
            _uiState.update { it.copy(auditionPlayingVoiceCode = null, auditionLoadingVoiceCode = null) }
            return
        }
        player.stop()
        _uiState.update { it.copy(auditionPlayingVoiceCode = null, auditionLoadingVoiceCode = voice.code, apiError = null) }

        viewModelScope.launch {
            try {
                val sample = customSampleText
                    ?: "Hola, mi nombre es ${voice.name} y esta es una muestra de mi voz en español de ${voice.country}."
                val bytes = ttsClient.synthesize(sample, voice.code, rateMultiplier = 1.0f, pitchHz = 0, retries = 3)
                val path = repo.writeTempAudioFile("audition_${voice.code}.mp3", bytes)
                _uiState.update {
                    it.copy(auditionLoadingVoiceCode = null, auditionPlayingVoiceCode = voice.code)
                }
                player.playFile(
                    filePath = path,
                    speed = 1.0f,
                    volume = if (_uiState.value.isMuted) 0f else _uiState.value.volume,
                    onCompletion = { _uiState.update { it.copy(auditionPlayingVoiceCode = null) } },
                    onError = { msg ->
                        _uiState.update { it.copy(auditionPlayingVoiceCode = null, apiError = msg) }
                    }
                )
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        auditionLoadingVoiceCode = null,
                        auditionPlayingVoiceCode = null,
                        apiError = t.message ?: "No se pudo reproducir la muestra"
                    )
                }
            }
        }
    }

    fun insertExampleDialogue() {
        val example = """
            {{@dlg1}} Jorge: Hola Gerardo, ¿cómo estás hoy?
            {{@dlg2}} Gerardo: Hola Jorge, muy bien, gracias por preguntar. ¿Qué tal tu día?
            {{@dlg1}} Jorge: Bastante productivo. Estuve revisando el informe que me enviaste.
            {{@dlg2}} Gerardo: Excelente. Me alegra mucho que todo haya quedado claro.
            {{@dlg1}} Jorge: Absolutamente. Sigamos adelante con el proyecto.
        """.trimIndent()
        onEditorTextChange(example, showCleanFeedback = false)
        _uiState.update { it.copy(showDialogueVoiceModal = false, activeTab = AppTab.EDITOR) }
    }

    // --- Real-Time Reader Actions ---

    fun startRealtimeReading(autoPlay: Boolean = true) {
        if (_uiState.value.text.isBlank()) {
            _uiState.update { it.copy(apiError = "Por favor, escribe o carga algún texto en el editor.") }
            return
        }
        val state = _uiState.value
        val resolvedTitle = state.readerTitleInput.ifBlank { state.customFileName }.ifBlank {
            val topic = TitleUtils.extractTopicFromContent(state.text)
            when (TitleUtils.detectContentType(state.text)) {
                ContentFormatType.DEBATE -> TitleUtils.formatDebateTitle(topic.ifBlank { "Discusión" })
                ContentFormatType.PODCAST -> TitleUtils.formatPodcastTitle(topic.ifBlank { "Enseñanza" })
                ContentFormatType.GENERAL -> if (topic.isNotBlank()) "Audio - $topic" else ""
            }
        }
        _uiState.update { it.copy(activeTab = AppTab.READER, readerTitleInput = resolvedTitle, apiError = null) }
        readerEngine.rebuildChunksAndRestart(autoPlay = autoPlay)
    }

    fun openReaderTab() {
        _uiState.update { it.copy(activeTab = AppTab.READER) }
        if (_uiState.value.text.isNotBlank() && _uiState.value.readerChunks.isEmpty()) {
            readerEngine.rebuildChunksAndRestart(autoPlay = false)
        }
    }

    fun setSentencesPerChunk(count: Int) {
        val clamped = count.coerceIn(1, 5)
        _uiState.update { it.copy(sentencesPerChunk = clamped) }
        readerEngine.rebuildChunksAndRestart(autoPlay = false)
    }

    fun setReaderPlaybackRate(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _uiState.update { it.copy(playbackRate = clamped) }
        player.setSpeed(clamped)
    }

    fun setReaderTitleInput(title: String) {
        _uiState.update { it.copy(readerTitleInput = title, customFileName = title) }
    }

    fun applyFormatToTitle(format: ContentFormatType) {
        val state = _uiState.value
        var coreTopic = state.readerTitleInput
            .replace(Regex("^debate\\s*(?:sobre|acerca\\s+de|de|entre|respecto\\s+a)?\\s*[:\\-–—]?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^podcast\\s*(?:jw|enseñanza|sobre|acerca\\s+de|de|respecto\\s+a)?\\s*[:\\-–—]?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^audio\\s*(?:de|del)?\\s*[:\\-–—]?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        if (coreTopic.isBlank()) {
            coreTopic = TitleUtils.extractTopicFromContent(state.text)
                .ifBlank { if (format == ContentFormatType.DEBATE) "Discusión Doctrinal" else "Enseñanza y Reflexión" }
        }
        val updated = if (format == ContentFormatType.DEBATE) {
            TitleUtils.formatDebateTitle(coreTopic)
        } else {
            TitleUtils.formatPodcastTitle(coreTopic)
        }
        val badge = if (format == ContentFormatType.DEBATE) "Formato Debate aplicado" else "Formato Podcast aplicado"
        _uiState.update {
            it.copy(
                formatMode = format,
                readerTitleInput = updated,
                customFileName = updated,
                titleBadgeMessage = badge
            )
        }
        scheduleClearTitleBadge()
    }

    fun generateSmartTitle(overrideType: ContentFormatType? = null) {
        val text = _uiState.value.text
        if (text.isBlank()) {
            _uiState.update { it.copy(apiError = "El editor está vacío. Ingresa texto para analizar y generar un título.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingTitle = true, apiError = null, titleBadgeMessage = null) }
            val result = aiTitleRepository.generateTitle(text, overrideType ?: _uiState.value.formatMode)
            _uiState.update {
                it.copy(
                    isGeneratingTitle = false,
                    readerTitleInput = result.title,
                    customFileName = result.title,
                    titleBadgeMessage = result.badgeMessage,
                    showFirebaseTitleNotice = result.isPlaceholderFallback
                )
            }
            scheduleClearTitleBadge()
        }
    }

    private fun scheduleClearTitleBadge() {
        titleBadgeJob?.cancel()
        titleBadgeJob = viewModelScope.launch {
            delay(4500L)
            _uiState.update { it.copy(titleBadgeMessage = null) }
        }
    }

    fun prepareExportReaderMp3(onReadyToSave: (suggestedFileName: String) -> Unit) {
        viewModelScope.launch {
            val result = readerEngine.prepareFullMergedMp3() ?: return@launch
            pendingExportFile = result
            onReadyToSave(result.second)
        }
    }

    fun prepareExportBatchMp3(fragment: BatchFragment, onReadyToSave: (suggestedFileName: String) -> Unit) {
        val path = fragment.audioFilePath
        if (path == null || !File(path).exists()) {
            _uiState.update { it.copy(apiError = "Sintetiza el fragmento ${fragment.label} antes de guardarlo.") }
            return
        }
        pendingExportFile = path to "${fragment.label}.mp3"
        onReadyToSave("${fragment.label}.mp3")
    }

    fun prepareExportHistoryMp3(item: HistoryItem, onReadyToSave: (suggestedFileName: String) -> Unit) {
        viewModelScope.launch {
            val path = ensureHistoryAudioFile(item) ?: return@launch
            val safeName = TitleUtils.sanitizeFileName(item.title ?: "LectorTTS_${item.voiceName}", "Audio_TTS")
            pendingExportFile = path to "$safeName.mp3"
            onReadyToSave("$safeName.mp3")
        }
    }

    fun completePendingExport(destinationUri: Uri?) {
        val pending = pendingExportFile ?: return
        pendingExportFile = null
        if (destinationUri == null) return
        viewModelScope.launch {
            val ok = repo.exportFileToUri(pending.first, destinationUri)
            if (ok) {
                _uiState.update { it.copy(titleBadgeMessage = "Archivo guardado: ${pending.second}") }
                scheduleClearTitleBadge()
            } else {
                _uiState.update { it.copy(apiError = "No se pudo guardar el archivo MP3 en la ubicación seleccionada.") }
            }
        }
    }

    fun setBatchOutputFolder(treeUri: Uri?) {
        if (treeUri == null) return
        val resolver = getApplication<Application>().contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.takePersistableUriPermission(treeUri, flags) }

        viewModelScope.launch {
            val folderName = repo.resolveTreeFolderDisplayName(treeUri)
            val uriStr = treeUri.toString()
            repo.saveBatchOutputFolder(uriStr, folderName)
            repo.saveBatchAutoDownload(true)
            _uiState.update {
                it.copy(
                    batchOutputFolderUri = uriStr,
                    batchOutputFolderName = folderName,
                    batchAutoDownloadEnabled = true,
                    batchAutoSaveNotice = "Carpeta asignada: $folderName",
                    apiError = null
                )
            }
        }
    }

    fun clearBatchOutputFolder() {
        val prevUri = _uiState.value.batchOutputFolderUri
        if (!prevUri.isNullOrBlank()) {
            val resolver = getApplication<Application>().contentResolver
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { resolver.releasePersistableUriPermission(Uri.parse(prevUri), flags) }
        }
        viewModelScope.launch {
            repo.saveBatchOutputFolder(null, null)
            _uiState.update {
                it.copy(
                    batchOutputFolderUri = null,
                    batchOutputFolderName = null,
                    batchAutoSaveNotice = null
                )
            }
        }
    }

    fun setBatchAutoDownload(enabled: Boolean) {
        _uiState.update { it.copy(batchAutoDownloadEnabled = enabled) }
        viewModelScope.launch { repo.saveBatchAutoDownload(enabled) }
    }

    // --- History Actions ---

    private fun addHistoryItem(item: HistoryItem) {
        _uiState.update { s ->
            val updated = (listOf(item) + s.history).take(40)
            viewModelScope.launch { repo.saveHistory(updated) }
            s.copy(history = updated)
        }
    }

    fun playOrPauseHistory(item: HistoryItem) {
        if (_uiState.value.currentlyPlayingHistoryId == item.id) {
            player.pause()
            _uiState.update { it.copy(currentlyPlayingHistoryId = null) }
            return
        }
        viewModelScope.launch {
            val path = ensureHistoryAudioFile(item) ?: return@launch
            _uiState.update { it.copy(currentlyPlayingHistoryId = item.id) }
            player.playFile(
                filePath = path,
                speed = 1.0f,
                volume = if (_uiState.value.isMuted) 0f else _uiState.value.volume,
                onCompletion = { _uiState.update { it.copy(currentlyPlayingHistoryId = null) } },
                onError = { msg -> _uiState.update { it.copy(currentlyPlayingHistoryId = null, apiError = msg) } }
            )
        }
    }

    private suspend fun ensureHistoryAudioFile(item: HistoryItem): String? {
        val existing = item.cachedFilePath
        if (existing != null && File(existing).exists()) return existing

        return try {
            val segments = DialogueParser.parseDialogueSegmentsForSynthesis(
                text = item.text,
                voices = _uiState.value.voices,
                defaultVoice = _uiState.value.voices.find { it.code == item.voiceCode } ?: _uiState.value.selectedVoice,
                omitParenthesesAndSymbols = _uiState.value.omitParenthesesAndSymbols,
                customTagMap = _uiState.value.customTagMap,
                characterNames = _uiState.value.characterNames
            )
            if (segments.isEmpty()) return null
            val paths = mutableListOf<String>()
            for ((idx, seg) in segments.withIndex()) {
                val bytes = ttsClient.synthesize(seg.text, seg.voiceCode, item.rate, item.pitch, retries = 3)
                paths.add(repo.writeTempAudioFile("hist_${item.id}_$idx.mp3", bytes))
            }
            val merged = repo.mergeAudioFiles(paths, "history_${item.id}.mp3")
            _uiState.update { s ->
                val updated = s.history.map { if (it.id == item.id) it.copy(cachedFilePath = merged) else it }
                viewModelScope.launch { repo.saveHistory(updated) }
                s.copy(history = updated)
            }
            merged
        } catch (t: Throwable) {
            _uiState.update { it.copy(apiError = "Error al regenerar audio del historial: ${t.message}") }
            null
        }
    }

    fun loadHistoryTextToEditor(text: String) {
        onEditorTextChange(text, showCleanFeedback = false)
        _uiState.update { it.copy(activeTab = AppTab.EDITOR) }
    }

    fun deleteHistoryItem(id: String) {
        if (_uiState.value.currentlyPlayingHistoryId == id) {
            player.stop()
        }
        _uiState.update { s ->
            val updated = s.history.filterNot { it.id == id }
            viewModelScope.launch { repo.saveHistory(updated) }
            s.copy(
                history = updated,
                currentlyPlayingHistoryId = if (s.currentlyPlayingHistoryId == id) null else s.currentlyPlayingHistoryId
            )
        }
    }

    fun clearAllHistory() {
        player.stop()
        _uiState.update { it.copy(history = emptyList(), currentlyPlayingHistoryId = null) }
        viewModelScope.launch { repo.saveHistory(emptyList()) }
    }

    override fun onCleared() {
        super.onCleared()
        PlaybackNotificationBridge.clearCallbacks()
        PlaybackNotificationBridge.updateState(MediaNotificationState(isActive = false))
        MediaPlaybackService.stop(getApplication())
        player.release()
    }
}
