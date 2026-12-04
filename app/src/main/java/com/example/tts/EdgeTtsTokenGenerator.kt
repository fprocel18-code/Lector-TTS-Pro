package com.example.tts

import kotlin.math.floor

/**
 * Pure-Kotlin implementation of the Microsoft Edge ReadAloud Sec-MS-GEC v2 token generator,
 * ported directly from edgeTtsNative.ts using 64-bit masked unsigned arithmetic.
 */
object EdgeTtsTokenGenerator {

    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
    const val CHROMIUM_MAJOR_VERSION = "143"
    const val SEC_MS_GEC_VERSION = "2-$CHROMIUM_FULL_VERSION"

    private const val WIN_EPOCH = 11644473600L
    private const val U32_MASK = 0xFFFFFFFFL

    private val SHA256_INITIAL = longArrayOf(
        0x6A09E667L, 0xBB67AE85L, 0x3C6EF372L, 0xA54FF53AL,
        0x510E527FL, 0x9B05688CL, 0x1F83D9ABL, 0x5BE0CD19L
    )

    private val SHA256_STATE = longArrayOf(
        0xFD9FBEA2L, 0x91243CE7L, 0xBE499094L, 0xCD2E1E0AL,
        0x6C006F49L, 0x04BD35ABL, 0xFEB0A7E4L, 0x03EFFBD2L
    )

    private val SHA256_SCHEDULE = longArrayOf(
        0xEB24BF9EL, 0x1558691FL, 0xA0C09EE2L, 0x0CFA32BAL,
        0xA622EE8CL, 0xD1DD9491L, 0xC0DD25A0L, 0xF9E70AB6L,
        0xF0C31573L, 0x7058CE4EL, 0x7188E606L, 0x00E5AB33L,
        0xD258B060L, 0x72766564L
    )

    private val SHA256_ROUND_CONSTANTS = longArrayOf(
        0x428A2F98L, 0x71374491L, 0xB5C0FBCFL, 0xE9B5DBA5L, 0x3956C25BL, 0x59F111F1L, 0x923F82A4L, 0xAB1C5ED5L,
        0xD807AA98L, 0x12835B01L, 0x243185BEL, 0x550C7DC3L, 0x72BE5D74L, 0x80DEB1FEL, 0x9BDC06A7L, 0xC19BF174L,
        0xE49B69C1L, 0xEFBE4786L, 0x0FC19DC6L, 0x240CA1CCL, 0x2DE92C6FL, 0x4A7484AAL, 0x5CB0A9DCL, 0x76F988DAL,
        0x983E5152L, 0xA831C66DL, 0xB00327C8L, 0xBF597FC7L, 0xC6E00BF3L, 0xD5A79147L, 0x06CA6351L, 0x14292967L,
        0x27B70A85L, 0x2E1B2138L, 0x4D2C6DFCL, 0x53380D13L, 0x650A7354L, 0x766A0ABBL, 0x81C2C92EL, 0x92722C85L,
        0xA2BFE8A1L, 0xA81A664BL, 0xC24B8B70L, 0xC76C51A3L, 0xD192E819L, 0xD6990624L, 0xF40E3585L, 0x106AA070L,
        0x19A4C116L, 0x1E376C08L, 0x2748774CL, 0x34B0BCB5L, 0x391C0CB3L, 0x4ED8AA4AL, 0x5B9CCA4FL, 0x682E6FF3L,
        0x748F82EEL, 0x78A5636FL, 0x84C87814L, 0x8CC70208L, 0x90BEFFFAL, 0xA4506CEBL, 0xBEF9A3F7L, 0xC67178F2L
    )

    private const val SHA256_ADJUSTMENT = 0xC9DC06A7L
    private val SHA256_BLOCK_CONSTANTS = LongArray(64) { idx ->
        if (idx == 14) SHA256_ADJUSTMENT else SHA256_ROUND_CONSTANTS[idx]
    }
    private const val SHA256_SIGMA0_ADJUSTMENT = 0x059C0B80L
    private const val SHA256_SIGMA1_ADJUSTMENT = 0x000B92C0L

    private val CS64_COEFFICIENTS = arrayOf(
        0xE82E91B1L to 0xB32700D0L, 0x44DE24C6L to 0x88DFF51DL,
        0x3BEB65BCL to 0x29514038L, 0xC89C5933L to 0xB328CBDFL,
        0x8D1EC211L to 0xD405B4D5L, 0x314EF5D5L to 0x26E55F3CL,
        0xE92491B1L to 0x607801C6L, 0xF0A5B9D5L to 0x82B2C1FBL,
        0x06064CF3L to 0xFA51A3DAL, 0xDA79FA60L to 0x207CC464L,
        0xBED20560L to 0x3C3C74F3L, 0x89F9C9F8L to 0xD2D14B61L,
        0x35FA38C6L to 0xBB04A2C1L, 0xCB49E3C6L to 0xC5626167L
    )
    private const val CS64_FACTOR = 0x82893933L
    private const val CS64_ADJUSTMENT0 = 0xF2F90B1AL
    private const val CS64_ADJUSTMENT1 = 0x0B1A0000L

    @Volatile
    private var cachedToken: String? = null
    @Volatile
    private var tokenExpiresAtMs: Long = 0L

    fun getSecMsGecToken(): String {
        val nowMs = System.currentTimeMillis()
        val current = cachedToken
        if (current != null && nowMs < tokenExpiresAtMs) {
            return current
        }
        val computed = computeTokenForEpochSeconds(floor(nowMs / 1000.0).toLong())
        cachedToken = computed
        tokenExpiresAtMs = nowMs + 4L * 60L * 1000L
        return computed
    }

    internal fun computeTokenForEpochSeconds(epochSeconds: Long): String {
        var ticks = epochSeconds + WIN_EPOCH
        ticks -= ticks % 300L
        ticks *= 10_000_000L
        val strToHash = "${ticks}$TRUSTED_CLIENT_TOKEN".toByteArray(Charsets.US_ASCII)
        val digest = sha256Digest(strToHash)
        val (cs0, cs1) = cs64Digest(strToHash, digest)
        val csBytes = ByteArray(8)
        writeUInt32LE(csBytes, 0, cs0)
        writeUInt32LE(csBytes, 4, cs1)
        return "${csBytes.toHexUpper()}-${digest.toHexUpper()}"
    }

    private fun rotr32(v: Long, bits: Int): Long {
        val u = v and U32_MASK
        return ((u ushr bits) or (u shl (32 - bits))) and U32_MASK
    }

    private fun rol16(v: Long): Long {
        val u = v and U32_MASK
        return ((u shl 16) or (u ushr 16)) and U32_MASK
    }

    private fun sigma0(v: Long): Long {
        val u = v and U32_MASK
        return ((u ushr 7) xor (u shl 25) xor (u ushr 18) xor (u shl 14) xor (u ushr 3)) and U32_MASK
    }

    private fun sigma1(v: Long): Long {
        val u = v and U32_MASK
        return ((u ushr 17) xor (u shl 15) xor (u ushr 19) xor (u shl 13) xor (u ushr 10)) and U32_MASK
    }

    private fun sha256Rounds(state: LongArray, words: LongArray, firstRound: Int = 0): LongArray {
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]

        val constants = if (firstRound == 14) SHA256_BLOCK_CONSTANTS else SHA256_ROUND_CONSTANTS
        for (i in firstRound until 64) {
            val s1 = rotr32(e, 6) xor rotr32(e, 11) xor rotr32(e, 25)
            val ch = g xor (e and (f xor g))
            val t1 = h + s1 + ch + constants[i] + words[i]
            val s0 = rotr32(a, 2) xor rotr32(a, 13) xor rotr32(a, 22)
            val maj = (a and b) or (c and (a or b))
            val t2 = s0 + maj

            h = g
            g = f
            f = e
            e = (d + t1) and U32_MASK
            d = c
            c = b
            b = a
            a = (t1 + t2) and U32_MASK
        }
        return longArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun expand(w: LongArray, start: Int = 16) {
        for (i in start until 64) {
            val x = w[i - 2]
            val y = w[i - 15]
            val s1 = sigma1(x)
            val s0 = sigma0(y)
            w[i] = (s1 + w[i - 7] + s0 + w[i - 16]) and U32_MASK
        }
    }

    private fun bytesToBigEndianInt(data: ByteArray, from: Int, to: Int): Long {
        var acc = 0L
        for (i in from until to) {
            acc = (acc shl 8) or (data[i].toLong() and 0xFFL)
        }
        return acc and U32_MASK
    }

    private fun sha256Init(first7Bytes: ByteArray): LongArray {
        val w = LongArray(64)
        w[14] = bytesToBigEndianInt(first7Bytes, 0, 3)
        w[15] = bytesToBigEndianInt(first7Bytes, 3, 7)

        for (i in 16 until 30) {
            var v = SHA256_SCHEDULE[i - 16]
            if (i - 2 >= 14) {
                v += if (i == 16) (sigma1(w[i - 2]) xor SHA256_SIGMA1_ADJUSTMENT) else sigma1(w[i - 2])
            }
            if (i - 7 >= 14) {
                v += w[i - 7]
            }
            if (i - 15 >= 14) {
                v += if (i == 29) (sigma0(w[i - 15]) xor SHA256_SIGMA0_ADJUSTMENT) else sigma0(w[i - 15])
            }
            w[i] = v and U32_MASK
        }

        w[30] = (sigma1(w[28]) + w[23] + sigma0(w[15]) + w[14] + SHA256_ADJUSTMENT - SHA256_ROUND_CONSTANTS[14]) and U32_MASK
        expand(w, 31)

        val work = sha256Rounds(SHA256_STATE, w, 14)
        return LongArray(8) { idx -> (SHA256_INITIAL[idx] + work[idx]) and U32_MASK }
    }

    private fun sha256Digest(data: ByteArray): ByteArray {
        val length = 57 + data.size
        val tail = data.copyOfRange(7, data.size)
        val zeroPadLen = Math.floorMod(55 - length, 64)
        val padded = ByteArray(tail.size + 1 + zeroPadLen + 8)
        System.arraycopy(tail, 0, padded, 0, tail.size)
        padded[tail.size] = 0x80.toByte()
        val bitLen = length.toLong() * 8L
        val lenOffset = tail.size + 1 + zeroPadLen
        for (i in 0 until 8) {
            padded[lenOffset + i] = ((bitLen ushr ((7 - i) * 8)) and 0xFFL).toByte()
        }

        var state = sha256Init(data.copyOfRange(0, 7))
        var off = 0
        while (off < padded.size) {
            val w = LongArray(64)
            for (i in 0 until 16) {
                w[i] = bytesToBigEndianInt(padded, off + i * 4, off + i * 4 + 4)
            }
            expand(w, 16)
            val work = sha256Rounds(state, w, 0)
            for (i in 0 until 8) {
                state[i] = (state[i] + work[i]) and U32_MASK
            }
            off += 64
        }

        val out = ByteArray(32)
        for (i in 0 until 8) {
            val word = state[i]
            out[i * 4] = ((word ushr 24) and 0xFFL).toByte()
            out[i * 4 + 1] = ((word ushr 16) and 0xFFL).toByte()
            out[i * 4 + 2] = ((word ushr 8) and 0xFFL).toByte()
            out[i * 4 + 3] = (word and 0xFFL).toByte()
        }
        return out
    }

    private fun readUInt32LE(bytes: ByteArray, offset: Int): Long {
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun writeUInt32LE(bytes: ByteArray, offset: Int, value: Long) {
        bytes[offset] = (value and 0xFFL).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xFFL).toByte()
        bytes[offset + 2] = ((value ushr 16) and 0xFFL).toByte()
        bytes[offset + 3] = ((value ushr 24) and 0xFFL).toByte()
    }

    private fun wordsLe4Even(data: ByteArray): LongArray {
        val pad = Math.floorMod(-data.size, 4)
        val p = data.copyOf(data.size + pad)
        if (p.isEmpty()) return LongArray(0)
        val wordCount = p.size / 4
        val outSize = if (wordCount % 2 == 1) wordCount + 1 else wordCount
        val w = LongArray(outSize)
        for (i in 0 until wordCount) {
            w[i] = readUInt32LE(p, i * 4)
        }
        return w
    }

    private fun cs64Digest(data: ByteArray, digest: ByteArray): Pair<Long, Long> {
        val ka = readUInt32LE(digest, 0) or 1L
        val kb = readUInt32LE(digest, 4) or 1L
        val fac0 = (ka * CS64_FACTOR) and U32_MASK
        val fac1 = (kb * CS64_FACTOR) and U32_MASK

        val prefixed = ByteArray(1 + data.size)
        prefixed[0] = 0
        System.arraycopy(data, 0, prefixed, 1, data.size)
        val extraWords = wordsLe4Even(prefixed)

        val totalLen = CS64_COEFFICIENTS.size + extraWords.size
        val terms = LongArray(totalLen)
        val offsets = LongArray(totalLen)

        for (i in CS64_COEFFICIENTS.indices) {
            val (c, o) = CS64_COEFFICIENTS[i]
            val fac = if (i % 2 == 0) fac0 else fac1
            terms[i] = (c * fac) and U32_MASK
            offsets[i] = o
        }

        for (i in extraWords.indices) {
            val w = extraWords[i]
            var term = w * (if (i % 2 == 0) ka else kb)
            var offset = rol16(w) * (if (i % 2 == 0) 0xEF0569FBL else 0xC31713DBL)
            if (i == 0) {
                term += CS64_ADJUSTMENT0 * fac0
                offset += CS64_ADJUSTMENT1
            }
            terms[CS64_COEFFICIENTS.size + i] = term and U32_MASK
            offsets[CS64_COEFFICIENTS.size + i] = offset and U32_MASK
        }

        var sa = 0L
        var sl = 0L
        var state = 0L
        var acc = 0L

        var i = 0
        while (i < totalLen) {
            val x = terms[i]
            val y = terms[i + 1]

            var t = rol16((offsets[i] + x) and U32_MASK)
            var q = (t * 0x76F50F34L) and U32_MASK
            sa = (sa + ((rol16(q) * 0xC3EFEA97L + q) and U32_MASK)) and U32_MASK

            t = rol16((offsets[i + 1] + y) and U32_MASK)
            q = (t * 0x1881CE3CL) and U32_MASK
            sl = (rol16(q) * 0x35BD1EC9L + q) and U32_MASK
            sa = (sa + sl) and U32_MASK

            state = (state * ka + x) and U32_MASK
            state = (rol16(state) * 0xCF98B111L) and U32_MASK
            state = (rol16(state) * 0x87085B9FL) and U32_MASK
            state = (rol16(state) * 0x12CEB96DL) and U32_MASK
            state = (rol16(state) * 0x257E1D83L) and U32_MASK
            acc = (acc + state) and U32_MASK

            t = (state * kb + y) and U32_MASK
            t = (rol16(t) * 0xA27416F5L) and U32_MASK
            t = (rol16(t) * 0xD38396FFL) and U32_MASK
            state = (rol16((rol16(t) * 0x7C932B89L) and U32_MASK) * 0xBFA49F69L) and U32_MASK
            acc = (acc + state) and U32_MASK

            i += 2
        }

        return (sl xor state) to (sa xor acc)
    }

    private fun ByteArray.toHexUpper(): String {
        val hexChars = "0123456789ABCDEF"
        val sb = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            sb.append(hexChars[v ushr 4])
            sb.append(hexChars[v and 0x0F])
        }
        return sb.toString()
    }
}
