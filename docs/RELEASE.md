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

- `versionCode` 必须严格递增（当前 `147`）；
- `versionName` 使用语义版本（如 `1.1.0`、`1.1.1`、`1.2.0`）。

发版步骤：

1. 更新 `versionCode`（+1）与 `versionName`；
2. 在 `CHANGELOG.md` 增加 `## <versionName>` 小节，写清用户可感知变化（应用内更新弹窗会读取这些条目）；
3. 提交并推送到 `main`，等待 `Android CI` 通过；
4. 创建并推送与 `versionName` 一致的 tag：
   ```bash
   git tag -a v1.1.1 -m "PetitDiary v1.1.1"
   git push origin v1.1.1
   ```
5. `Release` 工作流自动：
   - 校验 4 个签名 Secrets；
   - 构建 R8 Release APK 并验证签名；
   - 生成 `PetitDiary-<version>-arm64-v8a.apk`、`latest.json`、`SHA256SUMS.txt`；
   - 创建 GitHub Release。

> tag 必须为 `v<versionName>`；不一致时 Release 工作流会直接失败。`latest.json` 通过
> `https://github.com/Kouseki224/PetitDiary/releases/latest/download/latest.json` 稳定访问。
> 如需预发布测试，请先不要推送正式 `v*` tag，直接使用 Actions 的 Debug Artifact 或本地 Release 构建。

## 非公开仓库阶段

可以先保持仓库私有，等测试稳定后再公开。需要注意：

- GitHub Actions 在非公开仓库可用（受账户套餐分钟数限制；公开仓库后免费）；
- Secrets 可正常用于构建和创建 Release；
- **非公开仓库的 Release 资产需要登录 GitHub 才能访问**，应用内未登录的 `Check for updates` 无法下载私有 Release 资产；在仓库公开前，远程更新下载不会对测试设备生效；
- 仓库公开后，已有 Releases 与资产会变为公开，应用内更新检查即可正常工作；公开前请确认 Release 中不包含不应公开的内容；
- 预发布测试新版本建议：`Android CI` 下载 Debug Artifact 手工安装，或本地构建 Release 后用 `adb install -r` 覆盖测试（需同一签名）。

### 本地模拟更新检查

Debug 构建允许 `http://` 更新地址，可在本地起一个 HTTP 服务模拟 `latest.json` + APK 流程：

```bash
./gradlew :app:assembleDebug -PupdateManifestUrl=http://<电脑局域网IP>:8000/latest.json
```

需要 APK 的 `versionCode` 高于当前安装版本，且 APK 包名、大小、SHA-256 与 `latest.json` 一致。正式 Release 构建只允许 HTTPS。

## 维护检查清单

- [ ] 修改模型/数据后同步更新 `scripts/verify_repo.py` 与 `THIRD_PARTY_NOTICES.md` 的 SHA-256；
- [ ] 更新依赖或模型时保留 `NOTICE.txt` 与 `licenses/`；
- [ ] 每次发布确认 `verifyAll`、`regressionTest`、`ocrSampleTest` 通过；
- [ ] 发布前核对 `versionCode` 递增、tag 与 `versionName` 一致；
- [ ] 不提交 keystore、密码、`keystore.properties`、练习/测试截图或个人数据；
- [ ] 发布前再次确认无签名密钥、个人截图或其他不应公开的材料。
