package io.github.kouseki224.petitdiary.capture

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CaptureConsentGuideTest {
    @Test
    fun modeOptionsFollowLandscapeRecommendation() {
        val legacy = CaptureConsentGuide.modeOptions(33, landscape = true)
        assertEquals(listOf(CaptureShareMode.FullDisplay to CaptureConsentGuide.CONFIRM), legacy)

        val landscape = CaptureConsentGuide.modeOptions(34, landscape = true)
        assertEquals(
            listOf(CaptureShareMode.FullDisplay, CaptureShareMode.UserChoice),
            landscape.map { it.first },
        )
        assertTrue(landscape.first().second == CaptureConsentGuide.FULL_DISPLAY_RECOMMENDED_LABEL)

        val portrait = CaptureConsentGuide.modeOptions(34, landscape = false)
        assertEquals(
            listOf(CaptureShareMode.UserChoice, CaptureShareMode.FullDisplay),
            portrait.map { it.first },
        )
        assertTrue(portrait.first().second == CaptureConsentGuide.USER_CHOICE_RECOMMENDED_LABEL)
    }

    @Test
    fun messageMentionsBothShareModesOnApi34Only() {
        val landscape = CaptureConsentGuide.message(34, landscape = true)
        assertTrue(landscape.contains("横屏"))
        assertTrue(landscape.contains("共享整个屏幕"))
        assertTrue(landscape.contains("仅共享单个应用"))
        val legacy = CaptureConsentGuide.message(33)
        assertFalse(legacy.contains("仅共享单个应用"))
        assertTrue(legacy.contains("开始录制"))
    }
}
