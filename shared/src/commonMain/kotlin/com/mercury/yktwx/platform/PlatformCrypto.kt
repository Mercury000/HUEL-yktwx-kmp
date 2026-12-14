package com.mercury.yktwx.platform

import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid

fun randomUuid(): String = Uuid.random().toString()

fun base64Encode(bytes: ByteArray): String = Base64.encode(bytes)

fun base64Decode(text: String): ByteArray = Base64.decode(text)

fun base64MimeDecode(text: String): ByteArray = Base64.Mime.decode(text)

fun ByteArray.toHexLower(): String = buildString(size * 2) {
    val hex = "0123456789abcdef"
    for (byte in this@toHexLower) {
        val value = byte.toInt() and 0xFF
        append(hex[value ushr 4])
        append(hex[value and 0x0F])
    }
}

fun sha256(bytes: ByteArray): ByteArray = PureSha256.digest(bytes)

fun sha256Hex(text: String): String = sha256(text.encodeToByteArray()).toHexLower()

fun md5(bytes: ByteArray): ByteArray = PureMd5.digest(bytes)

fun md5Hex(text: String): String = md5(text.encodeToByteArray()).toHexLower()

fun constantTimeEquals(first: ByteArray, second: ByteArray): Boolean {
    if (first.size != second.size) return false
    var diff = 0
    for (index in first.indices) {
        diff = diff or (first[index].toInt() xor second[index].toInt())
    }
    return diff == 0
}

private object PureSha256 {
    private val constants = intArrayOf(
        0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b,
        -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c,
        -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b,
        -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0x0bf1ca7b, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8, -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e,
    )

    fun digest(input: ByteArray): ByteArray {
        val bitLength = input.size.toLong() * 8L
        val paddedLength = ((input.size + 9 + 63) / 64) * 64
        val padded = ByteArray(paddedLength)
        input.copyInto(padded)
        padded[input.size] = 0x80.toByte()
        for (index in 0..7) {
            padded[paddedLength - 1 - index] = (bitLength ushr (index * 8)).toByte()
        }
        var h0 = 0x6a09e667
        var h1 = -0x4498517b
        var h2 = 0x3c6ef372
        var h3 = -0x5ab00ac6
        var h4 = 0x510e527f
        var h5 = -0x64fa9774
        var h6 = 0x1f83d9ab
        var h7 = 0x5be0cd19
        val words = IntArray(64)
        var offset = 0
        while (offset < paddedLength) {
            for (index in 0..15) {
                val pos = offset + index * 4
                words[index] = ((padded[pos].toInt() and 0xFF) shl 24) or
                    ((padded[pos + 1].toInt() and 0xFF) shl 16) or
                    ((padded[pos + 2].toInt() and 0xFF) shl 8) or
                    (padded[pos + 3].toInt() and 0xFF)
            }
            for (index in 16..63) {
                val s0 = words[index - 15].rotateRight(7) xor words[index - 15].rotateRight(18) xor (words[index - 15] ushr 3)
                val s1 = words[index - 2].rotateRight(17) xor words[index - 2].rotateRight(19) xor (words[index - 2] ushr 10)
                words[index] = words[index - 16] + s0 + words[index - 7] + s1
            }
            var a = h0; var b = h1; var c = h2; var d = h3
            var e = h4; var f = h5; var g = h6; var h = h7
            for (index in 0..63) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + s1 + ch + constants[index] + words[index]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + maj
                h = g; g = f; f = e; e = d + temp1
                d = c; c = b; b = a; a = temp1 + temp2
            }
            h0 += a; h1 += b; h2 += c; h3 += d
            h4 += e; h5 += f; h6 += g; h7 += h
            offset += 64
        }
        val output = ByteArray(32)
        val state = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
        for (index in 0..7) {
            val word = state[index]
            output[index * 4] = (word ushr 24).toByte()
            output[index * 4 + 1] = (word ushr 16).toByte()
            output[index * 4 + 2] = (word ushr 8).toByte()
            output[index * 4 + 3] = word.toByte()
        }
        return output
    }
}

private object PureMd5 {
    private val shifts = intArrayOf(
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
        5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
        4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
    )
    private val table = intArrayOf(
        -0x28955b88, -0x173848aa, 0x242070db, -0x3e423112, -0x0a83f051, 0x4787c62a, -0x57cfb9ed, -0x02b96aff,
        0x698098d8, -0x74bb0851, -0x0000a44f, -0x76a32842, 0x6b901122, -0x02678e6d, -0x5986bc72, 0x49b40821,
        -0x09e1da9e, -0x3fbf4cc0, 0x265e5a51, -0x16493856, -0x29d0efa3, 0x02441453, -0x275e197f, -0x182c0438,
        0x21e1cde6, -0x3cc8f82a, -0x0b2af279, 0x455a14ed, -0x561c16fb, -0x03105c08, 0x676f02d9, -0x72d5b376,
        -0x0005c6be, -0x788e097f, 0x6d9d6122, -0x021ac7f4, -0x5b4115bc, 0x4bdecfa9, -0x0944b4a0, -0x41404390,
        0x289b7ec6, -0x155ed806, -0x2b10cf7b, 0x04881d05, -0x262b2fc7, -0x1924661b, 0x1fa27cf8, -0x3b53a99b,
        -0x0bd6ddbc, 0x432aff97, -0x546bdc59, -0x036c5fc7, 0x655b59c3, -0x70f3336e, -0x00100b83, -0x7a7ba22f,
        0x6fa87e4f, -0x01d31920, -0x5cfebcec, 0x4e0811a1, -0x08ac817e, -0x42c50dcb, 0x2ad7d2bb, -0x14792c6f,
    )

    fun digest(input: ByteArray): ByteArray {
        val bitLength = input.size.toLong() * 8L
        val paddedLength = ((input.size + 9 + 63) / 64) * 64
        val padded = ByteArray(paddedLength)
        input.copyInto(padded)
        padded[input.size] = 0x80.toByte()
        for (index in 0..7) {
            padded[paddedLength - 8 + index] = (bitLength ushr (index * 8)).toByte()
        }
        var a0 = 0x67452301
        var b0 = -0x10325477
        var c0 = -0x67452302
        var d0 = 0x10325476
        val words = IntArray(16)
        var offset = 0
        while (offset < paddedLength) {
            for (index in 0..15) {
                val pos = offset + index * 4
                words[index] = (padded[pos].toInt() and 0xFF) or
                    ((padded[pos + 1].toInt() and 0xFF) shl 8) or
                    ((padded[pos + 2].toInt() and 0xFF) shl 16) or
                    ((padded[pos + 3].toInt() and 0xFF) shl 24)
            }
            var a = a0; var b = b0; var c = c0; var d = d0
            for (index in 0..63) {
                val f: Int
                val g: Int
                when {
                    index < 16 -> { f = (b and c) or (b.inv() and d); g = index }
                    index < 32 -> { f = (d and b) or (d.inv() and c); g = (5 * index + 1) % 16 }
                    index < 48 -> { f = b xor c xor d; g = (3 * index + 5) % 16 }
                    else -> { f = c xor (b or d.inv()); g = (7 * index) % 16 }
                }
                val temp = d
                d = c
                c = b
                b += (a + f + table[index] + words[g]).rotateLeft(shifts[index])
                a = temp
            }
            a0 += a; b0 += b; c0 += c; d0 += d
            offset += 64
        }
        val output = ByteArray(16)
        val state = intArrayOf(a0, b0, c0, d0)
        for (index in 0..3) {
            val word = state[index]
            output[index * 4] = word.toByte()
            output[index * 4 + 1] = (word ushr 8).toByte()
            output[index * 4 + 2] = (word ushr 16).toByte()
            output[index * 4 + 3] = (word ushr 24).toByte()
        }
        return output
    }
}

/** Exact base-10 fixed-point value for currency and numeric JSON comparison across KMP targets. */
class PlatformDecimal private constructor(
    val unscaled: Long,
    val scale: Int,
) : Comparable<PlatformDecimal> {
    fun signum(): Int = when {
        unscaled > 0L -> 1
        unscaled < 0L -> -1
        else -> 0
    }

    fun stripTrailingZeros(): PlatformDecimal {
        if (unscaled == 0L) return ZERO
        var value = unscaled
        var currentScale = scale
        while (currentScale > 0 && value % 10L == 0L) {
            value /= 10L
            currentScale -= 1
        }
        return PlatformDecimal(value, currentScale)
    }

    fun setScale(targetScale: Int, halfUp: Boolean = true): PlatformDecimal {
        if (targetScale == scale) return this
        if (targetScale > scale) {
            return PlatformDecimal(multiplyPow10Exact(unscaled, targetScale - scale), targetScale)
        }
        val diff = scale - targetScale
        val factor = pow10Exact(diff)
        val quotient = unscaled / factor
        val remainder = unscaled % factor
        if (!halfUp) {
            require(remainder == 0L) { "Rounding necessary" }
            return PlatformDecimal(quotient, targetScale)
        }
        val absRem = kotlin.math.abs(remainder)
        val roundUp = absRem * 2L >= factor
        val adjusted = if (roundUp) quotient + (if (unscaled >= 0L) 1L else -1L) else quotient
        return PlatformDecimal(adjusted, targetScale)
    }

    fun toCentsExact(): Long = setScale(2, halfUp = false).unscaled

    operator fun plus(other: PlatformDecimal): PlatformDecimal {
        val target = maxOf(scale, other.scale)
        val left = setScale(target, halfUp = false).unscaled
        val right = other.setScale(target, halfUp = false).unscaled
        return PlatformDecimal(left + right, target)
    }

    operator fun minus(other: PlatformDecimal): PlatformDecimal {
        val target = maxOf(scale, other.scale)
        val left = setScale(target, halfUp = false).unscaled
        val right = other.setScale(target, halfUp = false).unscaled
        return PlatformDecimal(left - right, target)
    }

    override fun compareTo(other: PlatformDecimal): Int {
        val leftNorm = stripTrailingZeros()
        val rightNorm = other.stripTrailingZeros()
        val target = maxOf(leftNorm.scale, rightNorm.scale)
        val left = leftNorm.setScale(target, halfUp = false).unscaled
        val right = rightNorm.setScale(target, halfUp = false).unscaled
        return left.compareTo(right)
    }

    fun toPlainString(): String {
        if (scale == 0) return unscaled.toString()
        val negative = unscaled < 0L
        val digits = kotlin.math.abs(unscaled).toString()
        val prefix = if (negative) "-" else ""
        return if (scale > 0) {
            if (digits.length <= scale) {
                prefix + "0." + "0".repeat(scale - digits.length) + digits
            } else {
                val split = digits.length - scale
                prefix + digits.substring(0, split) + "." + digits.substring(split)
            }
        } else {
            prefix + digits + "0".repeat(-scale)
        }
    }

    override fun equals(other: Any?): Boolean =
        other is PlatformDecimal && unscaled == other.unscaled && scale == other.scale

    override fun hashCode(): Int = 31 * unscaled.hashCode() + scale

    override fun toString(): String = toPlainString()

    companion object {
        val ZERO = PlatformDecimal(0L, 0)

        fun fromCents(cents: Long): PlatformDecimal = PlatformDecimal(cents, 2)

        fun parseOrNull(raw: String): PlatformDecimal? = runCatching { parse(raw) }.getOrNull()

        fun parse(raw: String): PlatformDecimal {
            val text = raw.trim()
            require(text.isNotEmpty()) { "Empty decimal" }
            var index = 0
            var negative = false
            if (text[index] == '+') {
                index += 1
            } else if (text[index] == '-') {
                negative = true
                index += 1
            }
            val expIndex = text.indexOfAny(charArrayOf('e', 'E'), startIndex = index)
            val mantissa = if (expIndex >= 0) text.substring(index, expIndex) else text.substring(index)
            val exponent = if (expIndex >= 0) text.substring(expIndex + 1).toInt() else 0
            val dotIndex = mantissa.indexOf('.')
            val integerPart = if (dotIndex >= 0) mantissa.substring(0, dotIndex) else mantissa
            val fractionPart = if (dotIndex >= 0) mantissa.substring(dotIndex + 1) else ""
            require(integerPart.isNotEmpty() || fractionPart.isNotEmpty()) { "Invalid decimal: $raw" }
            require(integerPart.all { it in '0'..'9' } && fractionPart.all { it in '0'..'9' }) { "Invalid decimal: $raw" }
            val combined = (integerPart + fractionPart).trimStart('0').ifEmpty { "0" }
            val magnitude = combined.toLong()
            val signed = if (negative && magnitude != 0L) -magnitude else magnitude
            val scale = fractionPart.length - exponent
            return if (scale < 0) {
                PlatformDecimal(multiplyPow10Exact(signed, -scale), 0)
            } else {
                PlatformDecimal(signed, scale)
            }
        }

        private fun pow10Exact(exp: Int): Long {
            require(exp in 0..18) { "Scale out of range: $exp" }
            var result = 1L
            repeat(exp) { result *= 10L }
            return result
        }

        private fun multiplyPow10Exact(value: Long, exp: Int): Long {
            val factor = pow10Exact(exp)
            val product = value * factor
            require(value == 0L || product / factor == value) { "Decimal overflow" }
            return product
        }
    }
}
