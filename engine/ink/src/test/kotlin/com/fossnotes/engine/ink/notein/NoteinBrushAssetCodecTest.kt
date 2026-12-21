package com.fossnotes.engine.ink.notein

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NoteinBrushAssetCodecTest {
    @Test
    fun decodeBytesIsXorRoundTrip() {
        val original = byteArrayOf(0x00, 0x01, 0x5D.toByte(), 0x7F, -1, -128, 127)
        val encoded = NoteinBrushAssetCodec.decodeBytes(original)
        assertThat(NoteinBrushAssetCodec.decodeBytes(encoded)).isEqualTo(original)
    }

    @Test
    fun magicNumberIs93() {
        assertThat(NoteinBrushAssetCodec.MAGIC_NUMBER).isEqualTo(93.toByte())
    }

    @Test
    fun xorStreamDecodesAllBytes() {
        val original = byteArrayOf(1, 2, 3, 93, 200.toByte(), -50)
        val encoded = original.map { (it.toInt() xor 93).toByte() }.toByteArray()
        val decoded = encoded.inputStream().use { stream ->
            NoteinBrushAssetCodec.xorDecodingStream(stream).readBytes()
        }
        assertThat(decoded).isEqualTo(original)
    }
}
