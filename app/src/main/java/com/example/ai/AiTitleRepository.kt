package com.example.ai

import com.example.model.ContentFormatType
import com.example.utils.TitleUtils

data class GeneratedTitleResult(
    val title: String,
    val detectedType: ContentFormatType,
    val isPlaceholderFallback: Boolean,
    val badgeMessage: String
)

interface AiTitleRepository {
    suspend fun generateTitle(text: String, requestedMode: ContentFormatType?): GeneratedTitleResult
}

/**
 * Local heuristic placeholder implementation used because Firebase AI Logic was declined.
 * Clearly communicates that cloud Gemini analysis requires enabling Firebase.
 */
class HeuristicPlaceholderAiTitleRepository : AiTitleRepository {

    override suspend fun generateTitle(
        text: String,
        requestedMode: ContentFormatType?
    ): GeneratedTitleResult {
        val detected = when (requestedMode) {
            ContentFormatType.DEBATE, ContentFormatType.PODCAST -> requestedMode
            else -> TitleUtils.detectContentType(text)
        }

        val topic = TitleUtils.extractTopicFromContent(text)
        val formattedTitle = when (detected) {
            ContentFormatType.DEBATE -> TitleUtils.formatDebateTitle(topic.ifBlank { "Discusión Doctrinal" })
            ContentFormatType.PODCAST -> TitleUtils.formatPodcastTitle(topic.ifBlank { "Enseñanza y Reflexión" })
            ContentFormatType.GENERAL -> if (topic.isNotBlank()) "Audio - $topic" else "Audio_TTS"
        }

        val badgePrefix = when (detected) {
            ContentFormatType.DEBATE -> "Debate (Local)"
            ContentFormatType.PODCAST -> "Podcast (Local)"
            ContentFormatType.GENERAL -> "Audio (Local)"
        }

        return GeneratedTitleResult(
            title = formattedTitle,
            detectedType = detected,
            isPlaceholderFallback = true,
            badgeMessage = "$badgePrefix: Título heurístico aplicado (la IA en la nube requiere Firebase)"
        )
    }
}
