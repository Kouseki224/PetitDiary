plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    compileOnly(libs.onnxruntime.desktop)
    testImplementation(libs.onnxruntime.desktop)

}


tasks.register<JavaExec>("ocrSampleTest") {
    group = "verification"
    description = "在样张上跑 PP-OCR det+rec 验证识别链路"
    mainClass.set("io.github.kouseki224.petitdiary.ocr.SampleOcrKt")
    classpath(sourceSets["test"].output, sourceSets["main"].output, configurations["testRuntimeClasspath"])
}
