package com.example.utils

import com.example.model.ContentFormatType

object TitleUtils {

    private val debateKeywords = listOf(
        Regex("\\bdebate\\b", RegexOption.IGNORE_CASE),
        Regex("\\bdiscusión\\b", RegexOption.IGNORE_CASE),
        Regex("\\bcontroversia\\b", RegexOption.IGNORE_CASE),
        Regex("\\bpostura\\s*(?:a|b|1|2|contraria|opuesta)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bcontraargumento\\b", RegexOption.IGNORE_CASE),
        Regex("\\bréplica\\b", RegexOption.IGNORE_CASE),
        Regex("\\bobjeción\\b", RegexOption.IGNORE_CASE),
        Regex("\\bdilema\\s*teológico\\b", RegexOption.IGNORE_CASE),
        Regex("\\binterlocutor\\b", RegexOption.IGNORE_CASE)
    )

    private val podcastKeywords = listOf(
        Regex("\\bpodcast\\b", RegexOption.IGNORE_CASE),
        Regex("\\bepisodio\\b", RegexOption.IGNORE_CASE),
        Regex("\\bbienvenidos\\s*a\\s*(?:este|nuestro)\\s*podcast\\b", RegexOption.IGNORE_CASE),
        Regex("\\benseñanza\\b", RegexOption.IGNORE_CASE),
        Regex("\\breflexión\\s*bíblica\\b", RegexOption.IGNORE_CASE),
        Regex("\\bmeditación\\b", RegexOption.IGNORE_CASE),
        Regex("\\bguion\\s*de\\s*podcast\\b", RegexOption.IGNORE_CASE),
        Regex("\\bconducción\\b", RegexOption.IGNORE_CASE),
        Regex("\\blocución\\b", RegexOption.IGNORE_CASE)
    )

    fun detectContentType(text: String): ContentFormatType {
        if (text.isBlank()) return ContentFormatType.GENERAL
        val lower = text.lowercase()

        val hasDlg1 = text.contains("{{@dlg1}}", ignoreCase = true)
        val hasDlg2 = text.contains("{{@dlg2}}", ignoreCase = true)
        val hasDlg3 = text.contains("{{@dlg3}}", ignoreCase = true)

        if (hasDlg1 && hasDlg2) return ContentFormatType.DEBATE
        if (hasDlg3 && !hasDlg2) return ContentFormatType.PODCAST

        val speakerRegex = Regex(
            "^(?:[A-ZÁÉÍÓÚ][a-záéíóú]+|\\b(?:Persona|Interlocutor|Participante|Voz|Debatiente|Hno\\.|Hermano|Speaker)\\s*\\d+)\\s*[:\\-–—]",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
        )
        val distinctSpeakers = speakerRegex.findAll(text).map { it.value.lowercase().trim() }.toSet().size
        if (distinctSpeakers >= 2) return ContentFormatType.DEBATE

        var debateScore = 0
        for (rx in debateKeywords) if (rx.containsMatchIn(lower)) debateScore++
        var podcastScore = 0
        for (rx in podcastKeywords) if (rx.containsMatchIn(lower)) podcastScore++

        if (debateScore > podcastScore && debateScore > 0) return ContentFormatType.DEBATE
        if (podcastScore > debateScore && podcastScore > 0) return ContentFormatType.PODCAST
        if (hasDlg1 || distinctSpeakers > 1) return ContentFormatType.DEBATE

        return ContentFormatType.PODCAST
    }

    fun extractTopicFromContent(text: String): String {
        if (text.isBlank()) return ""
        val chapterHeaderRegex = Regex(
            "^={0,4}\\s*(?:Capítulo|Cap\\.|Tema|Título|Debate|Podcast)\\s*\\d*\\s*[:\\-–—]?\\s*(.*?)\\s*={0,4}$",
            RegexOption.IGNORE_CASE
        )
        val speakerPrefixRegex = Regex(
            "^(?:Gerardo|Jorge|Juan|Rosa|Persona\\s*\\d+|Interlocutor\\s*\\d+|Speaker\\s*\\d+|[A-Za-zÁÉÍÓÚáéíóúñÑ]+)\\s*[:\\-–—]\\s*",
            RegexOption.IGNORE_CASE
        )

        for (rawLine in text.split("\n")) {
            var line = rawLine.trim()
            if (line.isEmpty()) continue

            val chapterMatch = chapterHeaderRegex.find(line)
            val chapterGroup = chapterMatch?.groupValues?.getOrNull(1)?.trim()
            if (!chapterGroup.isNullOrEmpty()) {
                return cleanTopicString(chapterGroup)
            }

            line = line
                .replace(Regex("\\{\\{@dlg\\d+\\}\\}", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\{\\{@~\\d+\\}\\}", RegexOption.IGNORE_CASE), "")
                .trim()
            line = line.replace(speakerPrefixRegex, "").trim()

            if (line.length > 5) {
                val clean = cleanTopicString(line)
                return if (clean.length > 50) "${clean.take(50).trim()}..." else clean
            }
        }
        return ""
    }

    private fun cleanTopicString(str: String): String {
        return str
            .replace(Regex("^[\"'«»“”`]+|[\"'«»“”`]+$"), "")
            .replace(Regex("[^\\w\\s\\u00C0-\\u024F\\-,.?]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun formatDebateTitle(rawTopic: String): String {
        val trimmed = rawTopic.trim()
        if (trimmed.isEmpty()) return "Debate - Tema Principal"

        var cleanTopic = trimmed
        val debatePrefixRegex = Regex(
            "^debate\\s*(?:sobre|acerca\\s+de|de|entre|respecto\\s+a|en\\s+torno\\s+a)?\\s*[:\\-–—]?\\s*",
            RegexOption.IGNORE_CASE
        )
        if (debatePrefixRegex.containsMatchIn(cleanTopic)) {
            val after = cleanTopic.replaceFirst(debatePrefixRegex, "").trim()
            if (after.isNotEmpty()) cleanTopic = after
        }
        cleanTopic = cleanTopic.replaceFirst(Regex("^podcast\\s*[:\\-–—]?\\s*", RegexOption.IGNORE_CASE), "").trim()
        if (cleanTopic.isNotEmpty()) {
            cleanTopic = cleanTopic.replaceFirstChar { it.uppercase() }
        }
        return "Debate - $cleanTopic"
    }

    fun formatPodcastTitle(rawTopic: String): String {
        val trimmed = rawTopic.trim()
        if (trimmed.isEmpty()) return "Podcast - Enseñanza y Reflexión"

        var cleanTopic = trimmed
        val podcastPrefixRegex = Regex(
            "^podcast\\s*(?:jw|enseñanza|sobre|acerca\\s+de|de|respecto\\s+a)?\\s*[:\\-–—]?\\s*",
            RegexOption.IGNORE_CASE
        )
        if (podcastPrefixRegex.containsMatchIn(cleanTopic)) {
            val after = cleanTopic.replaceFirst(podcastPrefixRegex, "").trim()
            if (after.isNotEmpty()) cleanTopic = after
        }
        cleanTopic = cleanTopic.replaceFirst(Regex("^debate\\s*[:\\-–—]?\\s*", RegexOption.IGNORE_CASE), "").trim()
        if (cleanTopic.isNotEmpty()) {
            cleanTopic = cleanTopic.replaceFirstChar { it.uppercase() }
        }
        return "Podcast - $cleanTopic"
    }

    fun sanitizeFileName(name: String?, fallback: String = "Audio_TTS"): String {
        if (name.isNullOrBlank()) return fallback
        var cleaned = name.trim()
        if (cleaned.lowercase().endsWith(".mp3")) {
            cleaned = cleaned.dropLast(4).trim()
        }
        cleaned = cleaned.replace(Regex("[\\\\/:*?\"<>|]"), "-")
        cleaned = cleaned.replace(Regex("\\s+"), " ").replace(Regex("-+"), "-").trim()
        cleaned = cleaned.replace(Regex("^[.\\-_]+|[.\\-_]+$"), "").trim()
        return cleaned.ifEmpty { fallback }
    }
}
