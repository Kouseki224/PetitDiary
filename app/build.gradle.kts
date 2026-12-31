import org.gradle.api.tasks.testing.Test
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
fun releaseProperty(key: String, env: String): String =
    System.getenv(env)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(key).orEmpty()

val releaseStoreFile = releaseProperty("storeFile", "PETITDIARY_KEYSTORE_FILE")
val releaseStorePassword = releaseProperty("storePassword", "PETITDIARY_KEYSTORE_PASSWORD")
val releaseKeyAlias = releaseProperty("keyAlias", "PETITDIARY_KEY_ALIAS")
val releaseKeyPassword = releaseProperty("keyPassword", "PETITDIARY_KEY_PASSWORD")
val hasReleaseSigning = releaseStoreFile.isNotBlank() &&
    rootProject.file(releaseStoreFile).isFile &&
    releaseStorePassword.isNotBlank() &&
    releaseKeyAlias.isNotBlank() &&
    releaseKeyPassword.isNotBlank()

val updateRepository = (providers.gradleProperty("updateRepository").orNull ?: System.getenv("UPDATE_REPOSITORY") ?: "Kouseki224/PetitDiary").trim()
val updateApiBaseUrl = (providers.gradleProperty("updateApiBaseUrl").orNull ?: System.getenv("UPDATE_API_BASE") ?: "https://api.github.com").trim()
val updateRepositoryEscaped = updateRepository.replace("\\", "\\\\").replace("\"", "\\\"")
val updateApiBaseEscaped = updateApiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
fun buildProperty(name: String, env: String): String =
    (providers.gradleProperty(name).orNull ?: System.getenv(env) ?: "").trim()

val versionNameOverride = buildProperty("build.versionName", "BUILD_VERSION_NAME").removePrefix("v")
val appVersionName = versionNameOverride.ifBlank { "1.1.5" }
val appVersionCode = buildProperty("build.versionCode", "BUILD_VERSION_CODE").toIntOrNull() ?: 151
val abiSpec = buildProperty("build.abi", "BUILD_ABI").lowercase().ifBlank { "arm64-v8a" }
val abiList = when (abiSpec) {
    "universal", "all" -> listOf("arm64-v8a", "x86_64")
    else -> abiSpec.split(',').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("arm64-v8a") }
}

android {
    namespace = "io.github.kouseki224.petitdiary"
    compileSdk = 37
    compileSdkMinor = 2
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.kouseki224.petitdiary"
        minSdk = 29
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "UPDATE_REPOSITORY", "\"$updateRepositoryEscaped\"")
        buildConfigField("String", "UPDATE_API_BASE", "\"$updateApiBaseEscaped\"")
        ndk {
            abiFilters.addAll(abiList)
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// Gradle 9.6 + AGP 9 外部 Kotlin 插件的单元测试 worker 加载不到 Kotlin 测试类，改用 JavaExec 直接跑 JUnit Platform
tasks.withType<Test>().configureEach {
    enabled = false
}

tasks.register<JavaExec>("regressionTest") {
    group = "verification"
    description = "Runs pure-JVM regression tests for recognition utilities"
    dependsOn("compileDebugUnitTestKotlin")
    mainClass.set("io.github.kouseki224.petitdiary.RegressionTestRunner")
    val kotlinTestClasses = layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest")
    classpath = files(kotlinTestClasses) + configurations.getByName("debugUnitTestRuntimeClasspath")
    args = listOf("io.github.kouseki224.petitdiary")
    workingDir = projectDir
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    debugImplementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coroutines.android)
    implementation(libs.onnxruntime.android)
    implementation(project(":ocr-core"))

    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.platform.launcher)
    testRuntimeOnly(libs.junit.jupiter.engine)
}
