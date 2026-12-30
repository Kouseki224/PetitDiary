package io.github.kouseki224.petitdiary.vision

import ai.onnxruntime.OrtSession

// 关闭 ORT 线程池忙等并限制 inter-op 并发，减少前台游戏时的争核与积热
internal fun OrtSession.SessionOptions.applyLowSpinDefaults(intraThreads: Int) {
    setIntraOpNumThreads(intraThreads)
    setInterOpNumThreads(1)
    setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
    addConfigEntry("session.intra_op.allow_spinning", "0")
    addConfigEntry("session.inter_op.allow_spinning", "0")
    addConfigEntry("session.set_denormal_as_zero", "1")
}
