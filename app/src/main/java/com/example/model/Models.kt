package com.example.model

import kotlinx.serialization.Serializable

@Serializable
data class Voice(
    val code: String,
    val name: String,
    val country: String,
    val gender: String, // "male" | "female"
    val locale: String,
    val fullName: String
)

@Serializable
data class HistoryItem(
    val id: String,
    val title: String? = null,
    val text: String,
    val voiceCode: String,
    val voiceName: String,
    val country: String,
    val gender: String,
    val timestamp: Long,
    val rate: Float,
    val pitch: Int,
    val cachedFilePath: String? = null
)

data class DialogueChunk(
    val index: Int,
    val text: String,
    val cleanText: String,
    val voice: Voice,
    val tag: String?,
    val startSentence: Int,
    val endSentence: Int,
    val count: Int,
    val isUntagged: Boolean = false
)

data class DialogueSegmentForSynthesis(
    val text: String,
    val voiceCode: String,
    val voiceName: String,
    val isUntagged: Boolean = false
)

enum class ChunkLoadStatus {
    IDLE,
    LOADING,
    READY,
    ERROR
}

data class ChunkAudioState(
    val status: ChunkLoadStatus = ChunkLoadStatus.IDLE,
    val filePath: String? = null,
    val errorMessage: String? = null
)

enum class PlaybackState {
    IDLE,
    PLAYING,
    PAUSED
}

@Serializable
enum class BatchFragmentStatus {
    IDLE,
    SYNTHESIZING,
    COMPLETED,
    ERROR
}

@Serializable
data class BatchFragment(
    val id: String,
    val label: String,
    val text: String,
    val status: BatchFragmentStatus = BatchFragmentStatus.IDLE,
    val progressText: String? = null,
    val errorMessage: String? = null,
    val audioFilePath: String? = null,
    val cleanNotice: String? = null
)

data class DocumentChapter(
    val id: String,
    val title: String,
    val text: String,
    val index: Int,
    val startPage: Int? = null,
    val endPage: Int? = null,
    val level: Int = 0
)

enum class DocumentType {
    EPUB,
    PDF
}

data class LoadedDocument(
    val type: DocumentType,
    val title: String,
    val author: String,
    val totalPages: Int? = null,
    val chapters: List<DocumentChapter>,
    val hasEmbeddedOutline: Boolean = false,
    val fileName: String
)

enum class ReaderFontSize(val label: String, val fontSizeSp: Int, val lineHeightSp: Int) {
    SM("SM", 13, 20),
    MD("MD", 15, 23),
    LG("LG", 17, 26),
    XL("XL", 20, 31),
    XXL("2XL", 23, 35)
}

enum class ContentFormatType {
    DEBATE,
    PODCAST,
    GENERAL
}

enum class AppThemeMode {
    DARK,
    LIGHT
}

data class DownloadProgress(
    val current: Int,
    val total: Int,
    val phase: String
)

data class ClipboardCopyProgress(
    val current: Int,
    val total: Int,
    val currentLabel: String,
    val sequenceText: String,
    val effectiveDelayMs: Int
)

enum class AppTab(val route: String, val title: String) {
    EDITOR("editor", "Editor"),
    READER("reader", "Lector"),
    BATCH("batch", "Lotes"),
    VOICES("voices", "Voces")
}
