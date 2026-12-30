plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}

val pythonCommand = if (System.getProperty("os.name").lowercase().contains("windows")) "python" else "python3"

tasks.register<Exec>("verifyAssets") {
    group = "verification"
    description = "Verifies bundled model/data hashes, notices and license files"
    workingDir = layout.projectDirectory.asFile
    commandLine(pythonCommand, "scripts/verify_repo.py", "--assets")
}

tasks.register<Exec>("verifyText") {
    group = "verification"
    description = "Verifies text files are UTF-8 without BOM"
    workingDir = layout.projectDirectory.asFile
    commandLine(pythonCommand, "scripts/verify_repo.py", "--text")
}

tasks.register("verifyAll") {
    group = "verification"
    description = "Runs repository asset/notice/encoding verification"
    dependsOn("verifyAssets", "verifyText")
}
