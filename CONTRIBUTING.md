# 贡献指南

欢迎提交 Issue 与 Pull Request。

- 提交前请先运行 `./gradlew :app:regressionTest` 与必要的构建检查。
- 识别相关改动必须遵守软门控原则：辅助能力失败时回落到既有 OCR/视觉基线。
- 不要提交 keystore、密码、`keystore.properties`、`local.properties`、APK/AAB、构建产物、个人截图或带 UID 的样本。
- 涉及存储字段、图鉴来源、`evidenceJson` 的改动需考虑旧版本数据向后兼容。
- 游戏素材与第三方模型请保留原有来源和许可声明，不要移除 NOTICE。
- 提交信息建议使用简短英文或中文，说明“为什么”而非只描述“改了什么”。
- 日常交流可加入 QQ 群：`1134472532`；问题与功能建议请提交 GitHub Issue。
