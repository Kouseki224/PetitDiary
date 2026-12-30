package io.github.kouseki224.petitdiary.ui

import android.graphics.Bitmap
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.recognition.ManualRadiantAnalysis
import io.github.kouseki224.petitdiary.recognition.ManualRadiantAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 与「录入焕彩收藏」一致的本地截图识别：物种 + 焕彩线索 + UID 同时解析，不上传
internal suspend fun analyzeRadiantScreenshot(bitmap: Bitmap): ManualRadiantAnalysis? =
    withContext(Dispatchers.IO) {
        runCatching {
            ManualRadiantAnalyzer.analyze(
                bitmap = bitmap,
                engine = ServiceLocator.engine,
                catalog = ServiceLocator.catalog,
                region = ServiceLocator.settings.region,
                knownUids = ServiceLocator.accounts.knownUids(),
            )
        }.getOrNull()
    }
