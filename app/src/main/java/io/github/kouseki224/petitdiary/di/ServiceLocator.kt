package io.github.kouseki224.petitdiary.di

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import io.github.kouseki224.petitdiary.data.AccountProfileRepository
import io.github.kouseki224.petitdiary.data.CatalogRepository
import io.github.kouseki224.petitdiary.data.HarvestRepository
import io.github.kouseki224.petitdiary.data.SettingsRepository
import io.github.kouseki224.petitdiary.data.StatsRepository
import io.github.kouseki224.petitdiary.recognition.RecognitionController
import io.github.kouseki224.petitdiary.vision.SwitchableEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object ServiceLocator {
    private lateinit var app: Application
    lateinit var appScope: CoroutineScope
        private set

    private val captureActiveFlow = MutableStateFlow(false)
    val captureActive: StateFlow<Boolean> = captureActiveFlow

    private val floatVisibleFlow = MutableStateFlow(false)
    val floatVisible: StateFlow<Boolean> = floatVisibleFlow

    private val floatPositionTick = MutableStateFlow(0)
    val floatPositionTickFlow: StateFlow<Int> = floatPositionTick

    private val floatConfigTick = MutableStateFlow(0)
    val floatConfigTickFlow: StateFlow<Int> = floatConfigTick

    private val homeGuideReplayTick = MutableStateFlow(0)
    val homeGuideReplayTickFlow: StateFlow<Int> = homeGuideReplayTick

    internal fun setCaptureActive(active: Boolean) {
        captureActiveFlow.value = active
    }

    @Volatile var appInMultiWindow: Boolean = false
        private set

    fun setAppInMultiWindow(value: Boolean) {
        appInMultiWindow = value
    }

    @Volatile var onboardingShowing: Boolean = false
        private set

    fun setOnboardingShowing(showing: Boolean) {
        onboardingShowing = showing
    }

    fun setFloatVisible(visible: Boolean) {
        floatVisibleFlow.value = visible
    }

    fun notifyFloatPosition() {
        floatPositionTick.value += 1
    }

    fun notifyFloatConfigChanged() {
        floatConfigTick.value += 1
    }

    fun requestHomeGuideReplay() {
        homeGuideReplayTick.value += 1
    }

    fun homeGuideReplayTickSnapshot(): Int = homeGuideReplayTick.value

    fun init(application: Application) {
        app = application
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    val appContext: Context get() = app

    val catalog: CatalogRepository by lazy { CatalogRepository.get(appContext) }
    val harvest: HarvestRepository by lazy { HarvestRepository.get(appContext) }
    val settings: SettingsRepository by lazy { SettingsRepository.get(appContext) }
    val accounts: AccountProfileRepository by lazy { AccountProfileRepository.get(appContext) }
    val stats: StatsRepository by lazy { StatsRepository.get(appContext) }
    val engine: SwitchableEngine by lazy { SwitchableEngine(appContext) }

    // 由 CaptureService 在录屏期间提供整屏帧，用于焕彩特写截图
    @Volatile var fullFrameProvider: (() -> Bitmap?)? = null

    val controller: RecognitionController by lazy {
        RecognitionController(appScope, engine, catalog, harvest)
    }
}
