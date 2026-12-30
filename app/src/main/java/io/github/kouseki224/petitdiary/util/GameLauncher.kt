package io.github.kouseki224.petitdiary.util

import android.content.Context
import android.content.Intent
import io.github.kouseki224.petitdiary.di.ServiceLocator

object GameLauncher {
    const val GAME_PACKAGE = "com.miHoYo.Planet"
    private val CANDIDATES = listOf(
        "com.miHoYo.Planet",
        "com.hoyoverse.planet",
        "com.miHoYo.PetitPlanet",
        "com.hoyoverse.petitplanet",
    )

    fun gamePackage(context: Context): String {
        val custom = ServiceLocator.settings.gamePackage.trim()
        if (custom.isNotEmpty()) return custom
        val pm = context.packageManager
        return CANDIDATES.firstOrNull { runCatching { pm.getLaunchIntentForPackage(it) != null }.getOrDefault(false) }
            ?: GAME_PACKAGE
    }

    /** @return false 表示未检测到游戏或启动失败 */
    fun launch(context: Context): Boolean {
        val pkg = gamePackage(context)
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
