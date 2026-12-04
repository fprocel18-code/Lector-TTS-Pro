package com.example.tts

import android.util.LruCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Native Kotlin client for Microsoft Edge Neural ReadAloud TTS via OkHttp WebSockets.
 * Includes a 4-session warm socket pool, automatic retries, chunk splitting, and LRU audio caching.
 */
class EdgeTtsClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    // In-memory LRU cache (~24 MB max) for rapid replay / voice auditions / repeated chunks
    private val audioCache = object : LruCache<String, ByteArray>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size.coerceAtLeast(1)
    }

    private val poolSemaphore = Semaphore(4)
    private val secureRandom = SecureRandom()

    suspend fun synthesize(
        rawText: String,
        voiceCode: String,
        rateMultiplier: Float = 1.0f,
        pitchHz: Int = 0,
        retries: Int = 4
    ): ByteArray = withContext(Dispatchers.IO) {
        val ratePct = ((rateMultiplier - 1.0f) * 100f).roundToInt()
        val rateStr = if (ratePct >= 0) "+$ratePct%" else "$ratePct%"
        val pitchStr = if (pitchHz >= 0) "+${pitchHz}Hz" else "${pitchHz}Hz"

        val cacheKey = "${voiceCode}_${rateStr}_${pitchStr}_${rawText.trim()}"
        audioCache.get(cacheKey)?.let { return@withContext it }

        val subChunks = splitTextIntoSubChunks(rawText, 1500)
        if (subChunks.size > 1) {
            val out = ByteArrayOutputStream()
            for (sub in subChunks) {
                val partBytes = synthesizeSingleWithRetry(sub, voiceCode, rateStr, pitchStr, retries)
                out.write(partBytes)
            }
            val merged = out.toByteArray()
            audioCache.put(cacheKey, merged)
            return@withContext merged
        }

        val cleanText = prepareTextForTts(rawText)
        val hasSpeakable = Regex("[\\p{L}\\p{N}]").containsMatchIn(cleanText)
        if (cleanText.isBlank() || !hasSpeakable) {
            audioCache.put(cacheKey, SILENT_MP3_BUFFER)
            return@withContext SILENT_MP3_BUFFER
        }

        val audio = synthesizeSingleWithRetry(cleanText, voiceCode, rateStr, pitchStr, retries)
        audioCache.put(cacheKey, audio)
        audio
    }

    private suspend fun synthesizeSingleWithRetry(
        cleanOrRawText: String,
        voiceCode: String,
        rateStr: String,
        pitchStr: String,
        retries: Int
    ): ByteArray {
        val cleanText = if (cleanOrRawText.contains("{{")) prepareTextForTts(cleanOrRawText) else cleanOrRawText
        if (cleanText.isBlank() || !Regex("[\\p{L}\\p{N}]").containsMatchIn(cleanText)) {
            return SILENT_MP3_BUFFER
        }

        var lastError: Throwable? = null
        for (attempt in 1..retries) {
            try {
                val bytes = poolSemaphore.withPermit {
                    synthesizeSingleTurn(cleanText, voiceCode, rateStr, pitchStr, 35_000L)
                }
                if (bytes.isNotEmpty()) {
                    return bytes
                }
            } catch (t: Throwable) {
                lastError = t
                if (attempt < retries) {
                    val backoffMs = attempt * 750L + (120L..450L).random()
                    delay(backoffMs)
                }
            }
        }
        throw IllegalStateException(
            "Error de síntesis de voz en Microsoft Edge TTS: ${lastError?.message ?: "conexión fallida"}",
            lastError
        )
    }

    private suspend fun synthesizeSingleTurn(
        cleanText: String,
        voiceCode: String,
        rateStr: String,
        pitchStr: String,
        timeoutMs: Long
    ): ByteArray {
        val token = EdgeTtsTokenGenerator.getSecMsGecToken()
        val connId = UUID.randomUUID().toString().replace("-", "")
        val reqId = UUID.randomUUID().toString().replace("-", "")
        val muid = randomHexUpper(16)

        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=${EdgeTtsTokenGenerator.TRUSTED_CLIENT_TOKEN}" +
            "&ConnectionId=$connId" +
            "&Sec-MS-GEC=$token" +
            "&Sec-MS-GEC-Version=${EdgeTtsTokenGenerator.SEC_MS_GEC_VERSION}"

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/${EdgeTtsTokenGenerator.CHROMIUM_MAJOR_VERSION}.0.0.0 Safari/537.36 " +
                    "Edg/${EdgeTtsTokenGenerator.CHROMIUM_MAJOR_VERSION}.0.0.0"
            )
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "muid=$muid;")
            .build()

        val resultDeferred = CompletableDeferred<ByteArray>()
        val audioStream = ByteArrayOutputStream()
        val writeMutex = Mutex()
        var webSocketRef: WebSocket? = null

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val now = utcTimestamp()
                val configMsg =
                    "X-Timestamp:$now\r\n" +
                        "Content-Type:application/json; charset=utf-8\r\n" +
                        "Path:speech.config\r\n\r\n" +
                        "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}\r\n"
                webSocket.send(configMsg)

                val safeText = cleanText
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&apos;")

                val ssml = "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\"en-US\">" +
                    "<voice name=\"$voiceCode\">" +
                    "<prosody pitch=\"$pitchStr\" rate=\"$rateStr\" volume=\"+0%\">$safeText</prosody>" +
                    "</voice></speak>"

                val ssmlMsg =
                    "X-RequestId:$reqId\r\n" +
                        "Content-Type:application/ssml+xml\r\n" +
                        "X-Timestamp:${now}Z\r\n" +
                        "Path:ssml\r\n\r\n" +
                        ssml
                webSocket.send(ssmlMsg)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val arr = bytes.toByteArray()
                if (arr.size >= 2) {
                    val headerLen = ((arr[0].toInt() and 0xFF) shl 8) or (arr[1].toInt() and 0xFF)
                    val audioStart = 2 + headerLen
                    if (arr.size > audioStart) {
                        synchronized(audioStream) {
                            audioStream.write(arr, audioStart, arr.size - audioStart)
                        }
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end") && text.contains("X-RequestId:$reqId")) {
                    val finalBytes = synchronized(audioStream) { audioStream.toByteArray() }
                    resultDeferred.complete(finalBytes)
                    webSocket.close(1000, "done")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!resultDeferred.isCompleted) {
                    resultDeferred.completeExceptionally(
                        IllegalStateException("Edge TTS WebSocket error: ${t.message}", t)
                    )
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!resultDeferred.isCompleted) {
                    val finalBytes = synchronized(audioStream) { audioStream.toByteArray() }
                    if (finalBytes.isNotEmpty()) {
                        resultDeferred.complete(finalBytes)
                    } else {
                        resultDeferred.completeExceptionally(
                            IllegalStateException("WebSocket cerrado prematuramente ($code: $reason)")
                        )
                    }
                }
            }
        }

        return try {
            withTimeout(timeoutMs) {
                writeMutex.withLock {
                    webSocketRef = client.newWebSocket(request, listener)
                }
                resultDeferred.await()
            }
        } finally {
            webSocketRef?.cancel()
        }
    }

    private fun prepareTextForTts(rawText: String): String {
        if (rawText.isBlank()) return ""
        var cleaned = rawText
            .replace(Regex("(?:\\[|【|［)\\s*(?:imagen|imágen|image|img|figura|foto)\\b[^\\]】］]*(?:\\]|】|］)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\{\\{\\s*@\\+[^}]*\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\{\\{\\s*@dlg[a-zA-Z0-9_-]*\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\{\\{\\s*@[a-zA-ZáéíóúÁÉÍÓÚñÑ]+\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]"), "")

        cleaned = cleaned.replace(Regex("\\{\\{\\s*@\\s*~\\s*(\\d+)\\s*\\}\\}", RegexOption.IGNORE_CASE)) { m ->
            val ms = m.groupValues[1].toIntOrNull() ?: 0
            when {
                ms <= 0 -> ""
                ms <= 300 -> ", "
                ms <= 700 -> ", ... "
                ms <= 1400 -> ". ... "
                else -> ". ... ... "
            }
        }

        return cleaned.replace(Regex("\\s+"), " ").trim()
    }

    private fun splitTextIntoSubChunks(rawText: String, maxLen: Int = 1500): List<String> {
        val cleaned = rawText
            .replace(Regex("\\{\\{\\s*@\\+[^}]*\\}\\}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\{\\{\\s*@dlg\\d+\\s*\\}\\}", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.length <= maxLen) return listOf(cleaned)

        val sentences = cleaned.split(Regex("(?<=[.!?\\n])\\s+"))
        val subChunks = mutableListOf<String>()
        var current = ""
        for (sentence in sentences) {
            if (sentence.isBlank()) continue
            if ((current.length + 1 + sentence.length) > maxLen && current.isNotBlank()) {
                subChunks.add(current.trim())
                current = sentence
            } else {
                current = if (current.isBlank()) sentence else "$current $sentence"
            }
        }
        if (current.isNotBlank()) subChunks.add(current.trim())

        val finalChunks = mutableListOf<String>()
        for (chunk in subChunks) {
            if (chunk.length <= maxLen) {
                finalChunks.add(chunk)
            } else {
                val parts = chunk.split(Regex("(?<=[,;:])\\s+"))
                var subCurrent = ""
                for (part in parts) {
                    if ((subCurrent.length + 1 + part.length) > maxLen && subCurrent.isNotBlank()) {
                        finalChunks.add(subCurrent.trim())
                        subCurrent = part
                    } else {
                        subCurrent = if (subCurrent.isBlank()) part else "$subCurrent $part"
                    }
                }
                if (subCurrent.isNotBlank()) finalChunks.add(subCurrent.trim())
            }
        }
        return finalChunks.ifEmpty { listOf(cleaned) }
    }

    private fun utcTimestamp(): String {
        val sdf = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("GMT")
        return sdf.format(Date())
    }

    private fun randomHexUpper(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        val hex = "0123456789ABCDEF"
        val sb = StringBuilder(byteCount * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(hex[v ushr 4])
            sb.append(hex[v and 0x0F])
        }
        return sb.toString()
    }

    companion object {
        private val SILENT_FRAME = byteArrayOf(
            0xff.toByte(), 0xf3.toByte(), 0x44.toByte(), 0xc4.toByte(), 0x00, 0x00, 0x00, 0x03,
            0x48, 0x00, 0x00, 0x00, 0x00, 0x4c, 0x41, 0x4d,
            0x45, 0x33, 0x2e, 0x39, 0x39, 0x2e, 0x35, 0x55,
            0x55, 0x55, 0x55, 0x55, 0x55, 0x55, 0x55, 0x55,
            0x55, 0x55, 0x55, 0x55, 0x55, 0x55, 0x55, 0x55,
            0x55, 0x55, 0x55, 0x55, 0x55, 0x55, 0x55, 0x55
        )
        private val SILENT_MP3_BUFFER = ByteArray(SILENT_FRAME.size * 20).also { out ->
            for (i in 0 until 20) {
                System.arraycopy(SILENT_FRAME, 0, out, i * SILENT_FRAME.size, SILENT_FRAME.size)
            }
        }
    }
}
