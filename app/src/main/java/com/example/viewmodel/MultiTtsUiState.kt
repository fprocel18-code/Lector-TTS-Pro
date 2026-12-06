package com.example.viewmodel

import com.example.model.AppTab
import com.example.model.AppThemeMode
import com.example.model.BatchFragment
import com.example.model.ChunkAudioState
import com.example.model.ClipboardCopyProgress
import com.example.model.ContentFormatType
import com.example.model.DialogueChunk
import com.example.model.DownloadProgress
import com.example.model.HistoryItem
import com.example.model.LoadedDocument
import com.example.model.PlaybackState
import com.example.model.ReaderFontSize
import com.example.model.Voice
import com.example.tts.SpanishVoicesCatalog

data class MultiTtsUiState(
    val theme: AppThemeMode = AppThemeMode.DARK,
    val fontSize: ReaderFontSize = ReaderFontSize.LG,
    val activeTab: AppTab = AppTab.EDITOR,

    // Voices & Prosody
    val voices: List<Voice> = SpanishVoicesCatalog.voices,
    val selectedVoice: Voice = SpanishVoicesCatalog.defaultVoice(),
    val rate: Float = 1.10f,
    val pitch: Int = 0,
    val volume: Float = 0.85f,
    val isMuted: Boolean = false,
    val apiError: String? = null,

    // Editor
    val text: String = "",
    val omitParenthesesAndSymbols: Boolean = true,
    val customFileName: String = "",
    val cleanNotice: String? = null,
    val showReplaceTool: Boolean = false,
    val replaceUndoStack: List<String> = emptyList(),
    val replaceFeedback: String? = null,

    // Dialogue Manager
    val showDialogueVoiceModal: Boolean = false,
    val customTagMap: Map<String, String> = emptyMap(),
    val characterNames: Map<String, String> = SpanishVoicesCatalog.defaultCharacterNames,
    val managedDialogueTags: List<String> = listOf("{{@dlg1}}", "{{@dlg2}}", "{{@dlg3}}", "{{@dlg4}}", "{{@dlg5}}"),
    val auditionPlayingVoiceCode: String? = null,
    val auditionLoadingVoiceCode: String? = null,

    // Document Loader (EPUB / PDF)
    val loadedDoc: LoadedDocument? = null,
    val isDocLoading: Boolean = false,
    val docLoadingStatus: String = "",
    val docError: String? = null,
    val selectedChapterIndex: Int = 0,
    val selectedIndices: List<Int> = emptyList(),
    val isMultiSelectMode: Boolean = false,
    val isSchemeOpen: Boolean = true,
    val includeChapterHeaders: Boolean = true,
    val chapterSearchFilter: String = "",

    // Real-Time Reader
    val sentencesPerChunk: Int = 5,
    val readerChunks: List<DialogueChunk> = emptyList(),
    val chunkAudios: Map<Int, ChunkAudioState> = emptyMap(),
    val currentChunkIndex: Int = 0,
    val playbackState: PlaybackState = PlaybackState.IDLE,
    val playbackRate: Float = 1.0f,
    val readerPositionMs: Int = 0,
    val readerDurationMs: Int = 100,
    val isLoadingActiveChunk: Boolean = false,
    val allReadyBanner: Boolean = false,
    val readerTitleInput: String = "",
    val formatMode: ContentFormatType? = null, // null = auto
    val isGeneratingTitle: Boolean = false,
    val titleBadgeMessage: String? = null,
    val showFirebaseTitleNotice: Boolean = false,
    val downloadProgress: DownloadProgress? = null,
    val isReaderFullscreen: Boolean = false,

    // Batch Fragments Synthesizer
    val batchFragments: List<BatchFragment> = emptyList(),
    val masterText: String = "",
    val stripParteLine: Boolean = false,
    val replaceTagsWithSpeaker: Boolean = false,
    val splitNotice: String? = null,
    val speakerReplaceNotice: String? = null,
    val canUndoSpeakerReplace: Boolean = false,
    val canUndoClearBatch: Boolean = false,
    val isBatchRunning: Boolean = false,
    val batchOverallProgress: Pair<Int, Int>? = null,
    val activeBatchPlayingId: String? = null,
    val isCopyingStaggered: Boolean = false,
    val copyIntervalMs: Int = 350,
    val copyProgress: ClipboardCopyProgress? = null,
    val copiedFragmentIds: Set<String> = emptySet(),
    val activeCopyingFragId: String? = null,
    val copyNotice: Pair<Boolean, String>? = null, // isSuccess to message
    val isKeyStepMode: Boolean = false,
    val keyStepQueueIds: List<String> = emptyList(),
    val keyStepIndex: Int = 0,
    val batchOutputFolderUri: String? = null,
    val batchOutputFolderName: String? = null,
    val batchAutoDownloadEnabled: Boolean = true,
    val batchAutoSaveNotice: String? = null,

    // History
    val history: List<HistoryItem> = emptyList(),
    val currentlyPlayingHistoryId: String? = null
) {
    val wordCount: Int
        get() = if (text.isBlank()) 0 else text.trim().split(Regex("\\s+")).size

    val charCount: Int
        get() = text.length

    val synthesizedChunksCount: Int
        get() = readerChunks.indices.count { i ->
            chunkAudios[i]?.status == com.example.model.ChunkLoadStatus.READY
        }

    val isAllSynthesized: Boolean
        get() = readerChunks.isNotEmpty() && synthesizedChunksCount == readerChunks.size

    val synthesisProgressPct: Int
        get() = if (readerChunks.isEmpty()) 0 else ((synthesizedChunksCount * 100f) / readerChunks.size).toInt()
}
