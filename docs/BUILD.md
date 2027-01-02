# 构建说明

## 环境要求

- JDK 17
- Android SDK Platform 37，Build Tools 37.0.0
- Gradle Wrapper 9.6.1（仓库自带 `gradlew` / `gradlew.bat`）
- Python 3（仅用于 `verifyAll` 资产与文本校验脚本）
- 建议设置 `ANDROID_HOME` 指向 Android SDK 根目录

`local.properties` 仅用于本机 SDK 路径，已被 `.gitignore` 忽略，不要提交。

```powershell
# Windows PowerShell
$env:JAVA_HOME="C:\path\to\jdk-17"
$env:ANDROID_HOME="C:\path\to\android-sdk"
.\gradlew.bat :app:assembleDebug
```

```bash
# Linux
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

> Windows 下如果工程位于中文或含括号的路径，请保留 `gradle.properties` 中的 `android.overridePathCheck=true`，否则 AGP 会拒绝构建。

## 主要版本

| 组件 | 版本 |
| --- | --- |
| Android Gradle Plugin | 9.4.1 |
| Kotlin | 2.4.20 |
| Compose BOM | 2026.12.00 |
| Room | 2.8.5 |
| ONNX Runtime | 1.21.1 |
| JUnit | 5.10.1 |
| compileSdk / targetSdk | 37 / 37 |
| minSdk | 29 |
| ABI | `arm64-v8a`（默认；支持 `-Pbuild.abi=universal` 附加 `x86_64`） |

## 常用任务

| 任务 | 说明 |
| --- | --- |
| `./gradlew verifyAll` | 校验模型/数据 SHA-256、第三方声明同步与文本 UTF-8 无 BOM |
| `./gradlew :app:assembleDebug` | 构建调试 APK |
| `./gradlew :app:assembleRelease` | 构建 R8 混淆的 Release APK（未配置签名时为未签名包） |
| `./gradlew :app:regressionTest` | 运行纯 JVM 回归测试（当前 112 项） |
| `./gradlew :ocr-core:ocrSampleTest` | 使用内置样张运行 PP-OCR 链路测试 |

可选构建参数：

```bash
# 指定 ABI；默认 arm64-v8a，universal 同时打包 arm64-v8a + x86_64
./gradlew :app:assembleDebug -Pbuild.abi=arm64-v8a
./gradlew :app:assembleDebug -Pbuild.abi=universal

# 临时覆盖版本号（环境变量 BUILD_VERSION_NAME / BUILD_VERSION_CODE 同效）
./gradlew :app:assembleDebug -Pbuild.versionName=1.1.7-rc1 -Pbuild.versionCode=153
```

说明：默认只打包 `arm64-v8a`；`universal` 会同时包含 `arm64-v8a` 与 `x86_64`，APK 体积会明显增大。提交构建配置时请保持默认值。

## Release 签名

仓库不包含任何签名密钥。Release 构建默认产物为未签名 APK。需要本地签名时二选一：

1. 复制 `keystore.properties.example` 为 `keystore.properties`（已被忽略），填写：
   ```properties
   storeFile=keystore/petitdiary-release.jks
   storePassword=your-store-password
   keyAlias=petitdiary
   keyPassword=your-key-password
   ```
2. 或通过环境变量提供（环境变量优先于 `keystore.properties`）：
   - `PETITDIARY_KEYSTORE_FILE`
   - `PETITDIARY_KEYSTORE_PASSWORD`
   - `PETITDIARY_KEY_ALIAS`
   - `PETITDIARY_KEY_PASSWORD`

生成新密钥示例（输出路径需被 `.gitignore` 忽略）：

```bash
mkdir -p keystore
keytool -genkeypair -v -keystore keystore/petitdiary-release.jks \
  -alias petitdiary -keyalg RSA -keysize 4096 -validity 10000
```

不要把 keystore、密码或 base64 编码的 keystore 写进仓库或提交历史。

### GitHub Actions 发布签名

把正式密钥转为 base64 后，在仓库 `Settings → Secrets and variables → Actions` 配置四项：

| Secret | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | `petitdiary-release.jks` 的 base64 文本 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 密码 |
| `ANDROID_KEY_ALIAS` | 例如 `petitdiary` |
| `ANDROID_KEY_PASSWORD` | key 密码 |

发布工作流把 `ANDROID_KEYSTORE_BASE64` 解码到临时文件，再映射为 `PETITDIARY_KEYSTORE_FILE` / `PETITDIARY_KEYSTORE_PASSWORD` / `PETITDIARY_KEY_ALIAS` / `PETITDIARY_KEY_PASSWORD` 构建 signed release APK；普通 CI/PR 只构建 Debug，不继承签名 Secrets；Release workflow 缺少任一 Secret 或 APK 未通过签名校验时直接失败。发布页面同时提供 APK 的 SHA-256 校验值。

## 校验与测试

```bash
./gradlew :app:regressionTest --console=plain
./gradlew :ocr-core:ocrSampleTest --console=plain
./gradlew :app:assembleDebug --console=plain
./gradlew :app:assembleRelease -x lintVitalAnalyzeRelease -x lintVitalRelease -x lintVitalReportRelease --console=plain
```

模型文件校验值见 [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)，可本地用 `sha256sum` 核对。

## 远程更新

`gradle.properties` 默认配置更新仓库：

```properties
updateRepository=Kouseki224/PetitDiary
updateApiBaseUrl=https://api.github.com
```

应用启动时最多每 24 小时静默检查一次更新（同一新版本只提示一次，仅发现新版本时弹出可关闭的更新提醒），设置页也可手动点击「检查更新」；不做后台定时轮询。更新器请求 GitHub Releases API 的 `repos/<owner>/<repo>/releases/latest`，从 `tag_name` 读取版本号，按资产名选择 `arm64-v8a` APK，并优先使用资产 `digest` 的 SHA-256，缺失时读取 `SHA256SUMS.txt`。Release 只上传 APK 与 `SHA256SUMS.txt`，不包含 `latest.json`。GitHub 匿名 API 限额约 60 次/小时/IP，自动检查已做 24 小时节流，手动检查受限时会提示稍后重试。安装更新需要 `REQUEST_INSTALL_PACKAGES` 权限，首次安装时应用会引导用户到系统设置授权。可通过 `-PupdateRepository=` 置空禁用更新检查，或用 `-PupdateApiBaseUrl=` 覆盖 API 地址（Release 只允许 HTTPS，Debug 可用 http 本地模拟）。

```properties
updateRepository=
```

## GitHub Actions

- `.github/workflows/ci.yml`：在 push `main` / PR 或手动触发时运行 `verifyAll`、`:app:regressionTest`、`:ocr-core:ocrSampleTest` 与 `:app:assembleDebug`，不接触任何签名密钥，并自动上传 Debug APK Artifact（保留 14 天）。
- `.github/workflows/release.yml`：推送 `v*` tag 时运行，强制校验 4 项签名 Secrets，验证 APK 签名后生成 `PetitDiary-<version>-arm64-v8a.apk` 与 `SHA256SUMS.txt` 并创建 GitHub Release；缺少任一 Secret 会直接失败。
- `.github/workflows/beta.yml`：在 `Android CI` 于 `main` 成功完成后或手动触发时运行，使用同一套签名 Secrets 构建 signed Beta APK，上传 Actions Artifact 并更新预发布页 `releases/tag/beta`；版本名带 `-beta.<run>.<sha>` 后缀，不进入正式版更新检查。
- 首次推送后请确认两个 workflow 在 GitHub 上实际运行通过（尤其确认 `platforms;android-37.0` / `build-tools;37.0.0` 在 runner 上可安装）。
- 仓库私有期间，Releases API 与下载资产需要 GitHub 登录，应用内更新不会生效；公开仓库后自动可访问。详见 [RELEASE.md](RELEASE.md)。
