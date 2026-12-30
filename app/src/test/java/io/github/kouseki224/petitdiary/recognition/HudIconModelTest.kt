package io.github.kouseki224.petitdiary.recognition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class HudIconModelTest {
    private val weightsFile = File("src/main/assets/model/hud/hud_icon_tiny.bin")

    @Test
    fun flatInputReturnsBgEmpty() {
        val model = HudIconModel(weightsFile.readBytes())
        val pred = model.classify(ByteArray(32 * 32 * 3))
        assertNotNull(pred)
        assertEquals(HudIconClass.BgEmpty, pred!!.label)
        assertEquals(1f, pred.confidence)
    }

    @Test
    fun nonUniformInputReturnsNormalizedPrediction() {
        val model = HudIconModel(weightsFile.readBytes())
        val rgb = ByteArray(32 * 32 * 3)
        for (i in rgb.indices) rgb[i] = if ((i / 3) % 2 == 0) 240.toByte() else 20.toByte()
        val pred = model.classify(rgb)
        assertNotNull(pred)
        assertTrue(pred!!.confidence in 0f..1f)
        assertTrue(pred.probs.all { it >= 0f })
        assertTrue(kotlin.math.abs(pred.probs.sum() - 1f) < 1e-3f)
    }
}
