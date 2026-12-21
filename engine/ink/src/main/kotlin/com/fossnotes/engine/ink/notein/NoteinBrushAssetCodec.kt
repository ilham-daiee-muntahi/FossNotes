package com.fossnotes.engine.ink.notein

import java.io.FilterInputStream
import java.io.InputStream

/**
 * XOR byte codec for Notein `.noteinbrush` assets, ported from
 * `com.orion.ni_render_engine.impl.ink.BrushFamilyProvider` (v2.1.87.0,
 * decompiled): the original wraps the asset stream in a FilterInputStream
 * that XORs every byte with [MAGIC_NUMBER] (93 / 0x5d) before decoding.
 */
object NoteinBrushAssetCodec {
    const val MAGIC_NUMBER: Byte = 93

    /** XOR-decode a fully buffered Notein brush asset. */
    fun decodeBytes(encoded: ByteArray): ByteArray =
        ByteArray(encoded.size) { index -> (encoded[index].toInt() xor MAGIC_NUMBER.toInt()).toByte() }

    /** Wrap [input] so reads are XOR-decoded on the fly, mirroring the original FilterInputStream. */
    fun xorDecodingStream(input: InputStream): InputStream = object : FilterInputStream(input) {
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = super.read(b, off, len)
            if (count > 0) {
                for (i in 0 until count) {
                    val index = off + i
                    b[index] = (b[index].toInt() xor MAGIC_NUMBER.toInt()).toByte()
                }
            }
            return count
        }

        override fun read(): Int {
            val value = super.read()
            if (value == -1) {
                return -1
            }
            return (value xor MAGIC_NUMBER.toInt()) and 0xFF
        }
    }
}
