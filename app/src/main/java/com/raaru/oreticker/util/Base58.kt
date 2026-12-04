package com.raaru.oreticker.util

/**
 * Minimal Base58 codec (Bitcoin alphabet, Solana's encoding). Encode is
 * what the ticker needs (MWA returns account public keys as raw bytes);
 * decode is provided for completeness and unit tests.
 */
object Base58 {
    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private val INDEXES = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { i, c -> this[c.code] = i }
    }

    fun encode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        var zeros = 0
        while (zeros < input.size && input[zeros] == 0.toByte()) zeros++
        val size = input.size * 138 / 100 + 1
        val buffer = ByteArray(size)
        var length = 0
        for (b in input) {
            var carry = b.toInt() and 0xFF
            var i = 0
            var j = size - 1
            while ((carry != 0 || i < length) && j >= 0) {
                carry += 256 * (buffer[j].toInt() and 0xFF)
                buffer[j] = (carry % 58).toByte()
                carry /= 58
                i++
                j--
            }
            length = i
        }
        var idx = size - length
        while (idx < size && buffer[idx] == 0.toByte()) idx++
        val sb = StringBuilder()
        repeat(zeros) { sb.append('1') }
        while (idx < size) sb.append(ALPHABET[buffer[idx++].toInt()])
        return sb.toString()
    }

    fun decode(input: String): ByteArray {
        if (input.isEmpty()) return ByteArray(0)
        var zeros = 0
        while (zeros < input.length && input[zeros] == '1') zeros++
        val size = input.length * 733 / 1000 + 1
        val buffer = ByteArray(size)
        var length = 0
        for (c in input) {
            require(c.code < 128 && INDEXES[c.code] >= 0) { "invalid base58 char: $c" }
            var carry = INDEXES[c.code]
            var i = 0
            var j = size - 1
            while ((carry != 0 || i < length) && j >= 0) {
                carry += 58 * (buffer[j].toInt() and 0xFF)
                buffer[j] = (carry % 256).toByte()
                carry /= 256
                i++
                j--
            }
            length = i
        }
        var idx = size - length
        while (idx < size && buffer[idx] == 0.toByte()) idx++
        val out = ByteArray(zeros + (size - idx))
        System.arraycopy(buffer, idx, out, zeros, size - idx)
        return out
    }
}
