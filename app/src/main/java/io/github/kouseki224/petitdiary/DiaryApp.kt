package io.github.kouseki224.petitdiary

import android.app.Application
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.preloadIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class DiaryApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // 留一份上次崩溃堆栈，便于真机无法连 adb 时排查
            runCatching {
                File(filesDir, "last_crash.txt").writeText(error.stackTraceToString())
            }
            previousHandler?.uncaughtException(thread, error)
                ?: android.os.Process.killProcess(android.os.Process.myPid())
        }
        ServiceLocator.init(this)
        ServiceLocator.appScope.launch {
            // 数据库初始化与旧库备份可能较重，放到后台线程避免首帧卡顿
            runCatching { UiStateCache.warmUp() }
            val accounts = ServiceLocator.accounts
            // 旧版本数据在 default 档、新版本已切到 UID 档时，把遗留数据并回当前唯一 UID 档案，避免“升级后数据消失”
            runCatching {
                val target = accounts.activeAccount
                if (target != io.github.kouseki224.petitdiary.data.AccountUidReader.DEFAULT_ACCOUNT) {
                    ServiceLocator.harvest.claimDefaultAccount(target)
                    accounts.claimDefaultProfile(target, accounts.uidOf(target))
                    io.github.kouseki224.petitdiary.util.RadiantSupport.reassignShotsAccount(
                        this@DiaryApp,
                        io.github.kouseki224.petitdiary.data.AccountUidReader.DEFAULT_ACCOUNT,
                        target,
                    )
                }
            }.onFailure { android.util.Log.w("DiaryApp", "legacy account recovery failed", it) }
            runCatching {
                val activeHash = accounts.activeAccount
                io.github.kouseki224.petitdiary.util.RadiantSupport.migrateLegacyShotsTo(this@DiaryApp, activeHash)
            }.onFailure { android.util.Log.w("DiaryApp", "legacy radiant shots migration failed", it) }
            val ok = runCatching { ServiceLocator.catalog.loadBundled(this@DiaryApp) }
                .onFailure { android.util.Log.e("DiaryApp", "catalog load failed", it) }
                .isSuccess
            if (ok) {
                runCatching { ServiceLocator.harvest.repairEventDataIfNeeded() }
                    .onFailure { android.util.Log.w("DiaryApp", "event data repair failed", it) }
                runCatching { ServiceLocator.harvest.repairCrossGameDaySessionsIfNeeded() }
                    .onFailure { android.util.Log.w("DiaryApp", "session day split repair failed", it) }
            }
            runCatching { ServiceLocator.harvest.pruneEmptySessions() }
                .onFailure { android.util.Log.w("DiaryApp", "prune empty sessions failed", it) }
            if (ok) {
                delay(500)
                runCatching {
                    val s = ServiceLocator.settings
                    val wanted = setOf(
                        s.featuredSpeciesId,
                        s.planetSlotSpeciesId(io.github.kouseki224.petitdiary.data.Category.FISH),
                        s.planetSlotSpeciesId(io.github.kouseki224.petitdiary.data.Category.INSECT),
                        s.planetSlotSpeciesId(io.github.kouseki224.petitdiary.data.Category.SHORE),
                    )
                    val paths = ServiceLocator.catalog.all()
                        .filter { it.id in wanted }
                        .mapNotNull { it.iconPath }
                        .distinct()
                    preloadIcons(this@DiaryApp, paths)
                }
            }
        }
    }
}
