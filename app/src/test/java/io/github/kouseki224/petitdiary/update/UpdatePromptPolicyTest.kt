package io.github.kouseki224.petitdiary.update

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UpdatePromptPolicyTest {
    @Test
    fun autoCheckRequiresConfigAndOnboardingAndThrottles24Hours() {
        val now = 1_000_000_000_000L
        val day = UpdatePromptPolicy.AUTO_CHECK_INTERVAL_MS
        assertFalse(UpdatePromptPolicy.shouldAutoCheck(now, 0L, configured = false, onboardingDone = true))
        assertFalse(UpdatePromptPolicy.shouldAutoCheck(now, 0L, configured = true, onboardingDone = false))
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(now, 0L, configured = true, onboardingDone = true))
        assertFalse(UpdatePromptPolicy.shouldAutoCheck(now, now - day + 1L, configured = true, onboardingDone = true))
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(now, now - day, configured = true, onboardingDone = true))
        assertTrue(UpdatePromptPolicy.shouldAutoCheck(now, now + 10_000L, configured = true, onboardingDone = true))
    }

    @Test
    fun promptIsSkippedForSameVersionAndBlankVersions() {
        assertTrue(UpdatePromptPolicy.shouldPrompt("1.1.8", "1.1.7"))
        assertTrue(UpdatePromptPolicy.shouldPrompt("1.1.8", ""))
        assertFalse(UpdatePromptPolicy.shouldPrompt("1.1.8", "1.1.8"))
        assertFalse(UpdatePromptPolicy.shouldPrompt("1.1.8", " 1.1.8 "))
        assertFalse(UpdatePromptPolicy.shouldPrompt("", "1.1.7"))
    }
}
