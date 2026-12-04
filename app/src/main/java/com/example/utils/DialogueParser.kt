package com.example.utils

import com.example.model.DialogueChunk
import com.example.model.DialogueSegmentForSynthesis
import com.example.model.Voice

object DialogueParser {

    fun normalizeDialogueTags(text: String): String {
        if (text.isEmpty()) return ""

        var result = text.replace(
            Regex("\\{\\{\\s*@?\\s*~\\s*(\\d+)\\s*\\}\\}", RegexOption.IGNORE_CASE)
        ) { m ->
            val ms = m.groupValues[1].toIntOrNull() ?: 0
            "{{@~$ms}}"
        }

        result = result.replace(
            Regex("\\{\\{\\s*@?\\s*(?:narrador|narrator|titulo|título|dlg0)\\s*\\}\\}", RegexOption.IGNORE_CASE),
            "{{@narrador}}"
        )

        result = result.replace(
            Regex("\\{\\{\\s*@?\\s*dlg\\s*[-_:]?\\s*(\\d+)\\s*:?\\s*\\}\\}", RegexOption.IGNORE_CASE)
        ) { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 1
            "{{@dlg$n}}"
        }

        result = result.replace(
            Regex("\\{\\{\\s*@?\\s*dlg\\s*[-_:]?\\s*([a-zA-ZáéíóúÁÉÍÓÚñÑ]+)\\s*:?\\s*\\}\\}", RegexOption.IGNORE_CASE)
        ) { m ->
            "{{@dlg_${m.groupValues[1].lowercase()}}}"
        }

        result = result.replace(
            Regex("\\{\\{\\s*@([a-zA-ZáéíóúÁÉÍÓÚñÑ]+)\\s*\\}\\}", RegexOption.IGNORE_CASE)
        ) { m ->
            val lower = m.groupValues[1].lowercase()
            when {
                lower.startsWith("~") -> "{{@$lower}}"
                lower == "narrador" || lower == "narrator" || lower == "titulo" || lower == "título" -> "{{@narrador}}"
                else -> "{{@dlg_$lower}}"
            }
        }

        return result
    }

    fun extractMultiTtsHeaderMappings(text: String, voices: List<Voice>): Map<String, Voice> {
        val map = mutableMapOf<String, Voice>()
        if (text.isEmpty() || voices.isEmpty()) return map

        val headerRegex = Regex("\\{\\{\\s*@\\+\\s*dlg\\s*(\\d+)\\s*=\\s*([^}]+)\\}\\}", RegexOption.IGNORE_CASE)
        for (match in headerRegex.findAll(text)) {
            val num = match.groupValues[1].toIntOrNull() ?: continue
            val value = match.groupValues[2].trim().lowercase()
            val tag = "{{@dlg$num}}"
            val found = voices.find { v ->
                v.code.lowercase() == value ||
                    v.code.lowercase().contains(value) ||
                    value.contains(v.code.lowercase()) ||
                    v.name.lowercase() == value ||
                    v.name.lowercase().contains(value) ||
                    value.contains(v.name.lowercase())
            }
            if (found != null) {
                map[tag] = found
            }
        }
        return map
    }

    fun removeMultiTtsHeaderTags(text: String): String {
        if (text.isEmpty()) return ""
        return text
            .replace(Regex("\\{\\{\\s*@\\+[^}]*\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^[\\r\\n]+"), "")
    }

    val imageTagRegex = Regex(
        "(?:\\[|【|［)\\s*(?:imagen|imágen|image|img|figura|foto)\\b[^\\]】］]*(?:\\]|】|］)",
        RegexOption.IGNORE_CASE
    )

    fun containsImageTags(text: String): Boolean = imageTagRegex.containsMatchIn(text)

    fun containsMultiTtsHeaderTags(text: String): Boolean =
        Regex("\\{\\{\\s*@\\+[^}]*\\}\\}", RegexOption.IGNORE_CASE).containsMatchIn(text)

    fun removeImageTags(text: String): String {
        if (text.isEmpty()) return ""
        val standaloneRegex = Regex(
            "(?:^|\\r?\\n)[ \\t]*${imageTagRegex.pattern}[ \\t]*(?=\\r?\\n|$)",
            RegexOption.IGNORE_CASE
        )
        var result = text.replace(standaloneRegex, "")
        result = result.replace(imageTagRegex, "")
        result = result
            .split(Regex("\\r?\\n"))
            .joinToString("\n") { line ->
                line.replace(Regex("[ \\t]{2,}"), " ").trimEnd()
            }
        return result.replace(Regex("\\n{3,}"), "\n\n")
    }

    fun cleanPastedOrEnteredText(text: String): String {
        if (text.isEmpty()) return ""
        return removeImageTags(removeMultiTtsHeaderTags(text))
    }

    fun buildDialogueVoiceMappings(
        voices: List<Voice>,
        defaultVoice: Voice?,
        customTagMap: Map<String, String>? = null,
        characterNames: Map<String, String>? = null
    ): Map<String, Voice> {
        val map = mutableMapOf<String, Voice>()
        if (voices.isEmpty()) {
            if (defaultVoice != null) {
                map["{{@dlg1}}"] = defaultVoice
                map["{{@dlg2}}"] = defaultVoice
                map["{{@dlg3}}"] = defaultVoice
            }
            return map
        }

        var narratorVoice = defaultVoice ?: voices.first()
        if (customTagMap != null) {
            val customNarratorCode = customTagMap["narrator"]
                ?: customTagMap["{{@narrador}}"]
                ?: customTagMap["titulo"]
                ?: customTagMap["{{@titulo}}"]
            if (!customNarratorCode.isNullOrBlank()) {
                voices.find { it.code == customNarratorCode }?.let { narratorVoice = it }
            }
        }
        map["narrator"] = narratorVoice
        map["{{@narrador}}"] = narratorVoice
        map["{{@titulo}}"] = narratorVoice

        val jorge = voices.find { it.code == "es-MX-JorgeNeural" || it.name.lowercase().contains("jorge") } ?: voices.first()
        val alvaro = voices.find { it.code == "es-ES-AlvaroNeural" || it.name.lowercase().contains("alvaro") }
            ?: voices.find { it.gender == "male" && it.code != jorge.code }
            ?: voices.getOrElse(1) { voices.first() }
        val dalia = voices.find { it.code == "es-MX-DaliaNeural" || it.name.lowercase().contains("dalia") }
            ?: voices.find { it.gender == "female" }
            ?: voices.getOrElse(2) { voices.first() }
        val gonzalo = voices.find { it.code == "es-CO-GonzaloNeural" || it.name.lowercase().contains("gonzalo") }
            ?: voices.getOrElse(3) { voices.first() }
        val camila = voices.find { it.code == "es-PE-CamilaNeural" || it.name.lowercase().contains("camila") }
            ?: voices.getOrElse(4) { voices.first() }
        val tomas = voices.find { it.code == "es-AR-TomasNeural" || it.name.lowercase().contains("tomas") }
            ?: voices.getOrElse(5) { voices.first() }

        map["{{@dlg1}}"] = jorge
        map["{{@dlg2}}"] = alvaro
        map["{{@dlg3}}"] = dalia
        map["{{@dlg4}}"] = gonzalo
        map["{{@dlg5}}"] = camila
        map["{{@dlg6}}"] = tomas

        val assignedCodes = setOf(jorge.code, alvaro.code, dalia.code, gonzalo.code, camila.code, tomas.code)
        val pool = voices.filterNot { it.code in assignedCodes }.ifEmpty { voices }
        for (i in 7..30) {
            map["{{@dlg$i}}"] = pool[(i - 7) % pool.size]
        }

        customTagMap?.forEach { (tag, voiceCode) ->
            val normalizedTag = normalizeDialogueTags(tag).lowercase()
            voices.find { it.code == voiceCode }?.let { target ->
                map[normalizedTag] = target
            }
        }

        map["{{@dlg_jorge}}"] = map["{{@dlg1}}"] ?: jorge
        map["{{@dlg_gerardo}}"] = map["{{@dlg2}}"] ?: alvaro

        characterNames?.forEach { (tag, name) ->
            val cleanName = name.trim().lowercase()
            if (cleanName.isNotEmpty()) {
                val normalizedTag = normalizeDialogueTags(tag).lowercase()
                val assignedVoice = map[normalizedTag]
                if (assignedVoice != null) {
                    map["{{@dlg_$cleanName}}"] = assignedVoice
                }
            }
        }

        return map
    }

    fun buildVoiceToTagMap(
        voices: List<Voice>,
        customTagMap: Map<String, String>? = null
    ): Map<String, String> {
        val tagMap = buildDialogueVoiceMappings(voices, null, customTagMap)
        val voiceToTag = mutableMapOf<String, String>()
        val numericTagRegex = Regex("^\\{\\{@dlg\\d+\\}\\}$")
        tagMap.forEach { (tag, voice) ->
            if (numericTagRegex.matches(tag) && !voiceToTag.containsKey(voice.code)) {
                voiceToTag[voice.code] = tag
            }
        }
        return voiceToTag
    }

    fun cleanDialogueTags(text: String): String {
        return cleanPastedOrEnteredText(text)
            .replace(Regex("\\{\\{\\s*@?\\s*dlg[^}]*\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\{\\{\\s*@[a-zA-Z0-9_-]+\\s*\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\{\\{\\s*@?\\s*~\\s*\\d+\\s*\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun sanitizeTextForCleanReading(text: String): String {
        if (text.isEmpty()) return ""
        val textWithNormalizedTags = normalizeDialogueTags(cleanPastedOrEnteredText(text))
        val protectedTags = mutableListOf<String>()

        var protectedText = textWithNormalizedTags.replace(
            Regex("\\{\\{@(dlg[a-zA-Z0-9_-]+|~\\d+|narrador)\\}\\}", RegexOption.IGNORE_CASE)
        ) { m ->
            protectedTags.add(m.value)
            "___DLG_TAG_HOLD_${protectedTags.size - 1}___"
        }

        protectedText = protectedText.replace(Regex("\\([^)]*\\)"), " ")
        protectedText = protectedText.replace(Regex("[@#$&*/€£¥^<>\\\\¶|]"), " ")
        protectedText = removeEmojiChars(protectedText)

        protectedText = protectedText.replace(Regex("___DLG_TAG_HOLD_(\\d+)___")) { m ->
            val idx = m.groupValues[1].toIntOrNull() ?: -1
            protectedTags.getOrElse(idx) { "" }
        }

        return protectedText
            .split(Regex("\\r?\\n"))
            .map { it.replace(Regex("[ \\t]+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun removeEmojiChars(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            val charCount = Character.charCount(cp)
            val isEmoji = (cp in 0x1F300..0x1FAFF) ||
                (cp in 0x2600..0x27BF) ||
                cp == 0x200D ||
                cp == 0xFE0F
            if (isEmoji) {
                sb.append(' ')
            } else {
                sb.appendCodePoint(cp)
            }
            i += charCount
        }
        return sb.toString()
    }

    private data class RawSentenceWithVoice(
        val rawText: String,
        val cleanText: String,
        val ttsText: String,
        val voice: Voice,
        val tag: String?,
        val isUntagged: Boolean
    )

    fun parseDialogueChunks(
        text: String,
        voices: List<Voice>,
        defaultVoice: Voice?,
        sentencesPerChunk: Int = 2,
        omitParenthesesAndSymbols: Boolean = true,
        customTagMap: Map<String, String>? = null,
        characterNames: Map<String, String>? = null
    ): List<DialogueChunk> {
        if (text.isBlank()) return emptyList()

        val normalizedRawText = normalizeDialogueTags(cleanPastedOrEnteredText(text))
        val headerMappings = extractMultiTtsHeaderMappings(normalizedRawText, voices)

        val effectiveCustomMap = mutableMapOf<String, String>()
        customTagMap?.let { effectiveCustomMap.putAll(it) }
        headerMappings.forEach { (tag, voice) ->
            effectiveCustomMap[tag] = voice.code
        }

        val textToProcess = if (omitParenthesesAndSymbols) {
            sanitizeTextForCleanReading(normalizedRawText)
        } else {
            normalizedRawText
        }
        if (textToProcess.isBlank()) return emptyList()

        val mappings = buildDialogueVoiceMappings(voices, defaultVoice, effectiveCustomMap, characterNames)
        val fallbackVoice = defaultVoice ?: voices.firstOrNull() ?: Voice(
            code = "es-MX-JorgeNeural",
            name = "Jorge",
            country = "México",
            gender = "male",
            locale = "es-MX",
            fullName = "México - Jorge"
        )

        val narratorVoice = mappings["narrator"] ?: defaultVoice ?: fallbackVoice

        val speakerNameToTag = mutableMapOf(
            "narrador" to "{{@narrador}}",
            "narrator" to "{{@narrador}}",
            "titulo" to "{{@narrador}}",
            "título" to "{{@narrador}}",
            "jorge" to "{{@dlg1}}",
            "gerardo" to "{{@dlg2}}",
            "dalia" to "{{@dlg3}}",
            "alvaro" to "{{@dlg2}}",
            "álvaro" to "{{@dlg2}}"
        )
        characterNames?.forEach { (tag, charName) ->
            val trimmed = charName.trim()
            if (trimmed.isNotEmpty()) {
                speakerNameToTag[trimmed.lowercase()] = normalizeDialogueTags(tag).lowercase()
            }
        }

        val parsedSentences = mutableListOf<RawSentenceWithVoice>()
        var currentTag: String? = null
        var currentVoice: Voice = narratorVoice

        val tagSplitRegex = Regex("(\\{\\{@(?:dlg[a-zA-Z0-9_-]+|narrador)\\}\\})", RegexOption.IGNORE_CASE)
        val speakerNumRegex = Regex("(^|\\s)Speaker\\s*(\\d+)\\s*:\\s*", RegexOption.IGNORE_CASE)
        val namePrefixRegex = Regex("^([a-zA-ZáéíóúÁÉÍÓÚñÑ]+)\\s*:\\s*", RegexOption.IGNORE_CASE)
        val sentenceSplitRegex = Regex("(?<=[.!?…¿¡])\\s+")

        for (line in textToProcess.split(Regex("\\r?\\n"))) {
            var trimmedLine = line.trim()
            if (trimmedLine.isEmpty()) continue

            trimmedLine = trimmedLine.replace(speakerNumRegex) { m ->
                val prefix = m.groupValues[1]
                val n = m.groupValues[2].toIntOrNull() ?: 1
                "$prefix{{@dlg$n}} "
            }.trim()

            val nameMatch = namePrefixRegex.find(trimmedLine)
            if (nameMatch != null && !trimmedLine.startsWith("{{@")) {
                val detectedName = nameMatch.groupValues[1].lowercase()
                val mappedTag = speakerNameToTag[detectedName]
                if (mappedTag != null && (mappings.containsKey(mappedTag) || mappedTag == "{{@narrador}}")) {
                    currentTag = mappedTag
                    currentVoice = mappings[mappedTag] ?: narratorVoice
                    trimmedLine = "$mappedTag $trimmedLine"
                }
            }

            val tokens = splitKeepingDelimiters(trimmedLine, tagSplitRegex)
            for (token in tokens) {
                if (token.isEmpty()) continue
                if (Regex("^\\{\\{@narrador\\}\\}$", RegexOption.IGNORE_CASE).matches(token)) {
                    currentTag = "{{@narrador}}"
                    currentVoice = mappings["{{@narrador}}"] ?: narratorVoice
                    continue
                }
                if (Regex("^\\{\\{@dlg[a-zA-Z0-9_-]+\\}\\}$", RegexOption.IGNORE_CASE).matches(token)) {
                    val fullTag = token.lowercase()
                    currentTag = fullTag
                    mappings[fullTag]?.let { currentVoice = it }
                    continue
                }

                for (part in token.split(sentenceSplitRegex)) {
                    val cleanPart = cleanDialogueTags(part)
                    val ttsPart = part
                        .replace(Regex("\\{\\{\\s*@?\\s*(?:dlg[^}]*|narrador)\\}\\}", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("\\{\\{\\s*@[a-zA-Z0-9_-]+\\s*\\}\\}", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("\\s+"), " ")
                        .trim()

                    if (cleanPart.isNotEmpty() || ttsPart.isNotEmpty()) {
                        parsedSentences.add(
                            RawSentenceWithVoice(
                                rawText = part.trim(),
                                cleanText = cleanPart,
                                ttsText = ttsPart,
                                voice = currentVoice,
                                tag = currentTag,
                                isUntagged = currentTag == null || currentTag == "{{@narrador}}"
                            )
                        )
                    }
                }
            }
        }

        if (parsedSentences.isEmpty()) return emptyList()

        val chunks = mutableListOf<DialogueChunk>()
        var currentGroup = mutableListOf<RawSentenceWithVoice>()
        var groupStartNum = 1

        for (i in parsedSentences.indices) {
            val s = parsedSentences[i]
            if (currentGroup.isEmpty()) {
                currentGroup.add(s)
                groupStartNum = i + 1
            } else {
                val first = currentGroup[0]
                val sameTag = first.tag == s.tag
                val sameVoice = first.voice.code == s.voice.code
                val sameUntagged = first.isUntagged == s.isUntagged

                if (sameTag && sameVoice && sameUntagged && currentGroup.size < sentencesPerChunk) {
                    currentGroup.add(s)
                } else {
                    chunks.add(
                        DialogueChunk(
                            index = chunks.size,
                            text = currentGroup.joinToString(" ") { it.ttsText },
                            cleanText = currentGroup.joinToString(" ") { it.cleanText },
                            voice = first.voice,
                            tag = first.tag,
                            startSentence = groupStartNum,
                            endSentence = groupStartNum + currentGroup.size - 1,
                            count = currentGroup.size,
                            isUntagged = first.isUntagged
                        )
                    )
                    currentGroup = mutableListOf(s)
                    groupStartNum = i + 1
                }
            }
        }

        if (currentGroup.isNotEmpty()) {
            val first = currentGroup[0]
            chunks.add(
                DialogueChunk(
                    index = chunks.size,
                    text = currentGroup.joinToString(" ") { it.ttsText },
                    cleanText = currentGroup.joinToString(" ") { it.cleanText },
                    voice = first.voice,
                    tag = first.tag,
                    startSentence = groupStartNum,
                    endSentence = groupStartNum + currentGroup.size - 1,
                    count = currentGroup.size,
                    isUntagged = first.isUntagged
                )
            )
        }

        return chunks
    }

    fun parseDialogueSegmentsForSynthesis(
        text: String,
        voices: List<Voice>,
        defaultVoice: Voice?,
        omitParenthesesAndSymbols: Boolean = true,
        customTagMap: Map<String, String>? = null,
        characterNames: Map<String, String>? = null
    ): List<DialogueSegmentForSynthesis> {
        if (text.isBlank()) return emptyList()

        val chunks = parseDialogueChunks(
            text = text,
            voices = voices,
            defaultVoice = defaultVoice,
            sentencesPerChunk = 50,
            omitParenthesesAndSymbols = omitParenthesesAndSymbols,
            customTagMap = customTagMap,
            characterNames = characterNames
        )

        val segments = mutableListOf<DialogueSegmentForSynthesis>()
        for (chunk in chunks) {
            if (chunk.text.isBlank()) continue
            val safeSubChunks = splitIntoChunks(chunk.text, 3500)
            for (subText in safeSubChunks) {
                if (subText.isBlank()) continue
                if (segments.isNotEmpty()) {
                    val last = segments.last()
                    if (!last.isUntagged && !chunk.isUntagged &&
                        last.voiceCode == chunk.voice.code &&
                        (last.text.length + subText.length) < 3500
                    ) {
                        segments[segments.lastIndex] = last.copy(text = "${last.text} $subText".trim())
                        continue
                    }
                }
                var formatted = subText.trim()
                if (chunk.isUntagged && !Regex("[.!?…;:~]$").containsMatchIn(formatted)) {
                    formatted = "$formatted."
                }
                segments.add(
                    DialogueSegmentForSynthesis(
                        text = formatted,
                        voiceCode = chunk.voice.code,
                        voiceName = chunk.voice.name,
                        isUntagged = chunk.isUntagged
                    )
                )
            }
        }
        return segments
    }

    fun splitIntoSentences(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        val sentenceSplit = Regex("(?<=[.!?¿¡])\\s+")
        for (line in text.split(Regex("\\n+"))) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            for (part in trimmed.split(sentenceSplit)) {
                val p = part.trim()
                if (p.isNotEmpty()) result.add(p)
            }
        }
        return result
    }

    fun splitIntoChunks(text: String, maxChunkSize: Int = 4500): List<String> {
        val sentences = splitIntoSentences(text)
        val chunks = mutableListOf<String>()
        var currentChunk = ""

        for (sentence in sentences) {
            if (sentence.length > maxChunkSize) {
                if (currentChunk.isNotBlank()) {
                    chunks.add(currentChunk.trim())
                    currentChunk = ""
                }
                val words = sentence.split(Regex("\\s+"))
                var wordChunk = ""
                for (word in words) {
                    if ((wordChunk.length + 1 + word.length) > maxChunkSize) {
                        if (wordChunk.isNotBlank()) chunks.add(wordChunk.trim())
                        wordChunk = word
                    } else {
                        wordChunk = if (wordChunk.isEmpty()) word else "$wordChunk $word"
                    }
                }
                if (wordChunk.isNotBlank()) currentChunk = wordChunk
            } else {
                if ((currentChunk.length + 1 + sentence.length) > maxChunkSize) {
                    if (currentChunk.isNotBlank()) chunks.add(currentChunk.trim())
                    currentChunk = sentence
                } else {
                    currentChunk = if (currentChunk.isEmpty()) sentence else "$currentChunk $sentence"
                }
            }
        }
        if (currentChunk.isNotBlank()) chunks.add(currentChunk.trim())
        return chunks
    }

    fun getFragmentLabel(index: Int): String {
        var label = ""
        var num = index
        while (num >= 0) {
            label = ('A'.code + (num % 26)).toChar() + label
            num = (num / 26) - 1
        }
        return label
    }

    fun splitTextByUppercaseParte(rawText: String, stripParteLine: Boolean = false): List<String> {
        val cleaned = cleanPastedOrEnteredText(rawText).trim()
        if (cleaned.isEmpty()) return emptyList()

        val markerRegex = Regex("(?:(?:^|\\r?\\n)[ \\t]*(?:[#*=\\-_•\\[\\]【】]+[ \\t]*)?)?\\bPARTE\\b")
        val splitIndices = mutableListOf<Int>()
        for (match in markerRegex.findAll(cleaned)) {
            var idx = match.range.first
            if (idx < cleaned.length && cleaned[idx] == '\r') idx++
            if (idx < cleaned.length && cleaned[idx] == '\n') idx++
            if (splitIndices.isEmpty() || splitIndices.last() != idx) {
                splitIndices.add(idx)
            }
        }

        if (splitIndices.isEmpty()) return listOf(cleaned)

        val rawChunks = mutableListOf<String>()
        if (splitIndices[0] > 0) {
            val preamble = cleaned.substring(0, splitIndices[0]).trim()
            if (preamble.isNotEmpty()) rawChunks.add(preamble)
        }

        for (i in splitIndices.indices) {
            val start = splitIndices[i]
            val end = if (i + 1 < splitIndices.size) splitIndices[i + 1] else cleaned.length
            var piece = cleaned.substring(start, end).trim()
            if (stripParteLine && piece.isNotEmpty()) {
                if (Regex("^(?:[#*=\\-_•\\[\\]【】 \\t]*)\\bPARTE\\b").containsMatchIn(piece)) {
                    piece = piece.replaceFirst(
                        Regex("^(?:[#*=\\-_•\\[\\]【】 \\t]*)\\bPARTE\\b[^\\r\\n]*(?:\\r?\\n)?"),
                        ""
                    ).trim()
                } else {
                    piece = piece.replace(
                        Regex("\\bPARTE\\b(?:\\s*(?:\\d+|[A-Z])\\b)?[\\s:.\\-–—=*#]*"),
                        ""
                    ).trim()
                }
            }
            if (piece.isNotEmpty()) rawChunks.add(piece)
        }
        return rawChunks
    }

    fun replaceDialogueTagsWithSpeakers(rawText: String): Pair<String, Int> {
        if (rawText.isEmpty()) return "" to 0
        var count = 0
        val regex = Regex("\\{\\{\\s*@?\\s*dlg\\s*[-_:]?\\s*(\\d+)\\s*:?\\s*\\}\\}(?:[ \\t]*:)?([ \\t]*)", RegexOption.IGNORE_CASE)
        val converted = regex.replace(rawText) { m ->
            count++
            val n = m.groupValues[1].toIntOrNull() ?: 1
            val afterIdx = m.range.last + 1
            val nextChar = if (afterIdx < rawText.length) rawText[afterIdx] else null
            val needsSpace = nextChar != null && nextChar != '\n' && nextChar != '\r'
            if (needsSpace) "Speaker $n: " else "Speaker $n:"
        }
        return converted to count
    }

    private fun splitKeepingDelimiters(input: String, regex: Regex): List<String> {
        val result = mutableListOf<String>()
        var lastIndex = 0
        for (match in regex.findAll(input)) {
            if (match.range.first > lastIndex) {
                result.add(input.substring(lastIndex, match.range.first))
            }
            result.add(match.value)
            lastIndex = match.range.last + 1
        }
        if (lastIndex < input.length) {
            result.add(input.substring(lastIndex))
        }
        return result
    }
}
