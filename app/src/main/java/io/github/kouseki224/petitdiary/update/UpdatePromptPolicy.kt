package io.github.kouseki224.petitdiary.update

object UpdatePromptPolicy {
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    fun shouldAutoCheck(
        nowMs: Long,
        lastCheckAtMs: Long,
        configured: Boolean,
        onboardingDone: Boolean,
    ): Boolean {
        if (!configured || !onboardingDone) return false
        if (lastCheckAtMs <= 0L) return true
        if (nowMs < lastCheckAtMs) return true
        return nowMs - lastCheckAtMs >= AUTO_CHECK_INTERVAL_MS
    }

    fun shouldPrompt(versionName: String, lastPromptedVersion: String): Boolean {
        val version = versionName.trim()
        return version.isNotEmpty() && version != lastPromptedVersion.trim()
    }
}
