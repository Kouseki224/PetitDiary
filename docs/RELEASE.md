# 发布与维护流程


## 日常开发

1. 在 `PetitDiary` 仓库开发；本地至少执行：
   ```bash
   ./gradlew verifyAll :app:regressionTest :app:assembleDebug
   ```
2. 提交信息保持简短明确，使用 `type(scope): 中文简述`（例如 `fix(onboarding): ...` / `feat(settings): ...`）。
3. 推送到 `main` 或开 PR 后，GitHub Actions 的 `Android CI` 自动执行校验、测试、OCR 样张、Debug 构建，并上传 Debug APK Artifact（保留 14 天）。
4. Debug APK 可在 Actions 运行页的 Artifacts 下载或通过 `adb install -r` 安装到测试机；不需要签名 Secrets。

## 版本号与发版

版本号在 `app/build.gradle.kts`：

- `versionCode` 必须严格递增（当前 `148`）；
- `versionName` 使用语义版本（如 `1.1.0`、`1.1.1`、`1.2.0`）。

发版步骤：

1. 更新 `versionCode`（+1）与 `versionName`；
2. 在 `CHANGELOG.md` 增加 `## <versionName>` 小节，写清用户可感知变化（同时用于应用内更新弹窗和 GitHub Release 正文）；
3. 提交并推送到 `main`，等待 `Android CI` 通过；发布提交使用 `chore(release): 升级版本到 <versionName>`；
4. 创建并推送与 `versionName` 一致的 annotated tag：
   ```bash
   git tag -a v1.1.2 -m "PetitDiary 1.1.2"
   git push origin v1.1.2
   ```
5. `Release` 工作流自动：
   - 校验 4 个签名 Secrets；
   - 构建 R8 Release APK 并验证签名；
   - 生成 `PetitDiary-<version>-arm64-v8a.apk`、`latest.json`、`SHA256SUMS.txt`；
   - 通过 `scripts/make_release_body.py` 从 `CHANGELOG.md` 生成发布说明（版本信息、更新日志、发布文件说明与完整变更链接），并用 `--notes-file` 创建 GitHub Release。

Release 资产固定包含三项：APK、`latest.json`（应用内检查更新清单）和 `SHA256SUMS.txt`（APK 校验值）；缺少 `CHANGELOG.md` 当前版本小节时发布脚本会直接失败，避免出现没有发布日志的 Release。

> tag 必须为 `v<versionName>`；不一致时 Release 工作流会直接失败。`latest.json` 通过
> `https://github.com/Kouseki224/PetitDiary/releases/latest/download/latest.json` 稳定访问。
> 如需预发布测试，请先不要推送正式 `v*` tag，直接使用 Actions 的 Debug Artifact 或本地 Release 构建。

## 测试与预发布

正式发布前可先用 `Android CI` 的 Debug Artifact 或本地 Release 构建验证，确认稳定后再推送 `v<versionName>` tag 产出正式 Release。

- Release 资产需要匿名可访问，应用内「检查更新」才能正常下载；
- 发布前请在真机确认首页、识别、统计、背包、首次引导与更新安装流程；
- 测试新版本建议：从 Actions 下载 Debug Artifact 手工安装，或本地构建 Release 后用 `adb install -r` 覆盖（需同一签名）；
- 公开仓库前请确认 Release 与仓库历史中不包含签名密钥、个人数据或不应公开的材料。

### 本地模拟更新检查

Debug 构建允许 `http://` 更新地址，可在本地起一个 HTTP 服务模拟 `latest.json` + APK 流程：

```bash
./gradlew :app:assembleDebug -PupdateManifestUrl=http://<电脑局域网IP>:8000/latest.json
```

需要 APK 的 `versionCode` 高于当前安装版本，且 APK 包名、大小、SHA-256 与 `latest.json` 一致。正式 Release 构建只允许 HTTPS。

## 测试工作区

- 本仓库是唯一发布源；请避免在其他目录二次开发后手工复制文件，以免产生分叉或误提交本地文件。
- 如需独立测试工作区，推荐从本仓库克隆或用 worktree：
  ```bash
  git worktree add ../PetitDiary-test main
  ```
- 测试环境与正式仓库共用同一套版本号、校验和签名配置；签名密钥只放在仓库外安全位置，不要把本地资料、个人数据或密钥带入仓库。

## 维护检查清单

- [ ] 修改模型/数据后同步更新 `scripts/verify_repo.py` 与 `THIRD_PARTY_NOTICES.md` 的 SHA-256；
- [ ] 更新依赖或模型时保留 `NOTICE.txt` 与 `licenses/`；
- [ ] 每次发布确认 `verifyAll`、`regressionTest`、`ocrSampleTest` 通过；
- [ ] 发布前核对 `versionCode` 递增、tag 与 `versionName` 一致；
- [ ] `CHANGELOG.md` 已填写当前版本更新日志，确保 GitHub Release 正文完整；
- [ ] 不提交 keystore、密码、`keystore.properties`、练习/测试截图或个人数据；
- [ ] 发布前再次确认无签名密钥、个人截图或其他不应公开的材料。
