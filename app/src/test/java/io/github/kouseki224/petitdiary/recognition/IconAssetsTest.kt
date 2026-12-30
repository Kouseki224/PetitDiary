package io.github.kouseki224.petitdiary.recognition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class IconAssetsTest {
    private val iconDir = File("src/main/assets/model/icon")

    @Test
    fun bankHeaderAndSizeAreValid() {
        val bank = File(iconDir, "backpack_item_bank.bin")
        assertTrue(bank.exists() && bank.length() > 1024 * 1024, "icon bank asset missing")
        val bytes = bank.readBytes()
        assertEquals("BPBK", String(bytes, 0, 4, Charsets.US_ASCII))
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        val version = buf.int
        val classes = buf.int
        val dim = buf.int
        val metaLen = buf.int
        assertEquals(1, version)
        assertEquals(128, dim)
        assertTrue(classes > 4000)
        assertEquals(bytes.size, 20 + metaLen + classes * dim * 2)
    }

    @Test
    fun onnxModelExists() {
        val model = File(iconDir, "backpack_item_int8.onnx")
        assertTrue(model.exists() && model.length() > 1024 * 1024, "icon onnx model missing")
    }

    @Test
    fun halfFloatDecodingMatchesBankFormat() {
        assertEquals(1f, halfToFloat(0x3C00))
        assertEquals(2f, halfToFloat(0x4000))
        assertEquals(0.5f, halfToFloat(0x3800))
        assertEquals(-1.5f, halfToFloat(0xBE00))
        assertEquals(Math.scalb(1f, -24), halfToFloat(0x0001))
    }
}
