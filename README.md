<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="PetitDiary" width="120" height="120" />

<h1>种星日记（PetitDiary）</h1>

**简体中文** · [English](README.en.md)

面向《星布谷地》（Petit Planet）的本地优先收获日记与图鉴伴侣

[![License](https://img.shields.io/badge/license-AGPL--3.0--only-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android%2010%2B%20%C2%B7%20PC%20planned-informational.svg)](#基础信息)
[![Downloads](https://img.shields.io/github/downloads/Kouseki224/PetitDiary/total?label=downloads&color=2ea44f)](https://github.com/Kouseki224/PetitDiary/releases)
![QQ Group](https://img.shields.io/badge/QQ%E7%BE%A4-1134472532-12B7F5)

</div>

---

## 项目简介

**PetitDiary（种星日记）** 是一个面向《星布谷地》玩家的本地优先记录工具：目前优先完善 Android 版，电脑版处于规划阶段。在你主动授权录屏后，识别画面中的收获提示，自动整理收获记录、图鉴进度、统计与焕彩留影。

> 本项目是非官方粉丝作品，与游戏开发/发行方无关。游戏名称、图鉴、图标、角色及相关素材的权利归原权利人所有。

### 基础信息

- **应用名称**：种星日记 / PetitDiary
- **应用包名**：`io.github.kouseki224.petitdiary`
- **当前平台**：Android 10+（API 29+），`arm64-v8a`；电脑版处于规划阶段，见 [电脑版计划](#电脑版计划)
- **离线优先**：识别与数据存储默认全部在本机完成
- **开源许可**：AGPL-3.0-only
- **运行边界**：仅屏幕识别与本地记录，不自动点击，不读取、不注入、不修改任何游戏进程内存或网络封包

## 下载与安装

当前 Android 版通过 GitHub Releases 发布，提供 `arm64-v8a`（Android 10+）APK、SHA-256 与更新说明。

| 渠道 | 说明 |
| --- | --- |
| [GitHub Releases](https://github.com/Kouseki224/PetitDiary/releases) | 下载最新正式版 APK、SHA-256 与更新说明 |
| 源码构建 | 见 [docs/BUILD.md](docs/BUILD.md)，需要 JDK 17、Android SDK 37 与 Python 3（资产校验脚本） |

> 仓库不包含签名密钥；自行构建的 APK 使用你自己的签名。Release APK 与 Debug APK 签名不同，不能直接覆盖安装，请按发布说明操作。

## 电脑版计划

目前优先完善 Android 版。Windows 电脑版已在规划中，但尚未开始开发，暂时没有发布时间表，也暂不提供下载或安装包。

后续计划把同一套本地识别、图鉴、统计与焕彩留影带到电脑端，并适配电脑端游戏画面。如果你有想要的功能或使用场景，欢迎到 [GitHub Issues](https://github.com/Kouseki224/PetitDiary/issues) 或 QQ 群 `1134472532` 告诉我们。

> 电脑版目前仅处于规划阶段，不代表已排期或承诺上线时间。

## 功能概览

- **本地识别与记录**
  - PP-OCRv6 离线识别收获提示与图鉴闭集匹配
  - 连续帧合并、防重复记录、低置信/冲突结果进入待确认
  - 可选 HUD、赶海目标、图标兜底等辅助模型；失败自动回落，不阻断主识别链路
- **图鉴与统计**
  - 背包图鉴、品质分类、焕彩记录与万象橱窗
  - 今日、近 7 日、本月、全部与按场次统计
  - 历史场次、事件编辑、手动补记与删除
  - 历史页收益速览：全部 / 本月 / 近 7 日 / 自定义范围，按钓鱼、捕虫、赶海估算碎钱收益与单件均价
- **焕彩留影**
  - 手动补录与截图上传 OCR
  - 留影编辑、删除、时间选择与事件关联
  - 收藏卡与分享卡风格
- **档案与权限**
  - 多 UID 档案隔离（档案匹配使用本地加盐哈希；完整 UID 仅保存在本机用于展示，不上传）
  - 首次权限引导、状态通知与悬浮窗快捷控制
- **数据与备份**
  - 本地 Room 数据库，支持收获记录 JSON 导出/导入（导出附带来源 UID，未绑定 UID 的档案不写入；导入前预览确认并提示来源档案不一致）
  - 无登录、无广告、无第三方统计/崩溃上报；支持本地缓存的轻量公告；启动时静默检查更新（最多每 24 小时一次，仅发现新版本时提示），也可在设置中手动检查
- **隐私与安全**
  - 所有识别在本机完成；不自动操控游戏，不读取游戏进程数据
  - 参见 [PRIVACY.md](PRIVACY.md)

## 界面预览

| 首页 | 详细统计 | 背包与万象橱窗 | 场次游玩记录 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01-home.jpg" width="170" alt="首页"> | <img src="docs/screenshots/02-stats.jpg" width="170" alt="详细统计"> | <img src="docs/screenshots/03-backpack.jpg" width="170" alt="背包与万象橱窗"> | <img src="docs/screenshots/04-session.jpg" width="170" alt="场次游玩记录"> |

## 开源声明与安全说明

- **独立开源项目**：PetitDiary 由社区维护，与《星布谷地》官方及 MaaPetit / PetitMeow 等项目作者无隶属、授权或合作关系。
- **仅辅助记录**：应用只通过用户授权的屏幕捕获做视觉识别与本地记录，不模拟点击、不自动执行游戏操作，不读取、不注入、不修改任何游戏进程内存或网络封包。
- **本地优先**：默认不向服务器上传数据，不包含广告 SDK、在线账号系统、统计或崩溃上报 SDK。启动或手动刷新公告时读取 GitHub 静态公告文件；启动时最多每 24 小时静默检查一次 GitHub Releases，仅在发现新版本时提示，设置中也可手动检查；不做后台定时轮询。
- **完全免费开源**：源代码以 AGPL-3.0-only 发布，不设付费群或付费授权；如遇第三方倒卖请勿购买。
- **风险自担**：本项目仅用于学习、交流与个人记录辅助，请遵守游戏用户协议与当地法律法规；使用造成的账号或设备风险由使用者自行承担。
- **素材声明**：内置图鉴数据、图标、主题图片与测试样张来自游戏/社区公开资料，不作为本项目自有资产主张；详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 文档导航

| 文档 | 内容 |
| --- | --- |
| [docs/BUILD.md](docs/BUILD.md) | 环境要求、构建、签名与 CI |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 模块划分、数据流与权限边界 |
| [docs/RECOGNITION.md](docs/RECOGNITION.md) | OCR 与辅助模型识别链路 |
| [docs/TESTING.md](docs/TESTING.md) | 自动测试与真机验收清单 |
| [docs/RELEASE.md](docs/RELEASE.md) | 日常提交、版本号、CI、发版与测试流程 |
| [docs/ANNOUNCEMENTS.md](docs/ANNOUNCEMENTS.md) | 轻量公告 JSON 的字段、发布与缓存策略 |
| [PRIVACY.md](PRIVACY.md) | 权限、数据保存与导出隐私说明 |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | 第三方代码、模型与素材声明 |
| [CHANGELOG.md](CHANGELOG.md) | 版本记录 |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 贡献指南 |

## 交流与反馈

- **QQ 交流群**：`1134472532`
- **问题反馈**：请提交 [GitHub Issue](https://github.com/Kouseki224/PetitDiary/issues)
- 反馈识别问题时，请尽量说明：
  - 手机型号、Android 版本、游戏客户端
  - 使用的应用版本与复现步骤
  - 必要时附日志或截图；**上传前请遮挡 UID、昵称、聊天内容等个人信息**
  - 不要直接上传完整录屏、未遮挡截图或含真实 UID 的导出 JSON

## 致谢

- [PetitMeow](https://github.com/huanxin886/PetitMeow)（AGPL-3.0-only）：HUD、赶海目标与图标兜底模型资产
- [MaaPetit](https://github.com/architect9331/MaaPetit)（AGPL-3.0-only）与 PetitMeow：公开识别思路与工程实践参考
- [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR)（Apache-2.0） / [MaaCommonAssets](https://github.com/MaaXYZ/MaaCommonAssets)（MIT）：PP-OCRv6 离线文字识别模型与词典
- [ONNX Runtime](https://github.com/microsoft/onnxruntime)（MIT）：本地模型推理运行时
- AndroidX / Jetpack Compose / Material 3 / Room / Kotlin（Apache-2.0）
- 感谢所有提交问题、提供真机样本与参与测试的玩家

## 开源许可

本项目源码采用 **[AGPL-3.0-only](LICENSE)** 许可。

- 第三方组件、模型与素材的来源和许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)；部分许可全文放在 [`licenses/`](licenses/)。
- 内置的 PetitMeow 模型为 AGPL-3.0-only；PP-OCRv6 为 Apache-2.0/MIT。
- 游戏图鉴数据、图标、角色与截图等素材权利归原权利人所有，不在本项目 AGPL 授权范围内。
