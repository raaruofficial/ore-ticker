package com.raaru.oreticker

import com.raaru.oreticker.util.Base58
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class Base58Test {
    @Test
    fun knownVectors() {
        // The ORE Board address round-trips through decode/encode.
        val board = "BrcSxdp1nXFzou1YyDnQJcPNBNHgoypZmTsyKBSLLXzi"
        assertEquals(board, Base58.encode(Base58.decode(board)))
        // All-zero 32-byte key is the System Program address.
        assertEquals(
            "11111111111111111111111111111111",
            Base58.encode(ByteArray(32))
        )
        assertArrayEquals(ByteArray(32), Base58.decode("11111111111111111111111111111111"))
        // "hello world" — the canonical base58 test vector.
        assertEquals("StV1DL6CwTryKyV", Base58.encode("hello world".toByteArray()))
    }
}
