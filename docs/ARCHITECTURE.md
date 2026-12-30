# 架构与模块

PetitDiary 是本地优先的 Android 应用，分为两个 Gradle 模块：

- `:app`：Compose UI、屏幕采集、识别调度、本地数据库与导入导出
- `:ocr-core`：纯 JVM 的 PP-OCRv6 检测/识别封装，不依赖 Android API

## 目录结构

```text
app/src/main/java/io/github/kouseki224/petitdiary/
├─ capture/      MediaProjection 采集、前台服务、悬浮窗
├─ data/         Room 数据库、图鉴、设置、档案、导出逻辑
├─ recognition/  HUD、咬钩、赶海、图标兜底、吐司与焕彩识别
├─ ui/           Compose 页面、组件、主题
├─ update/       可选远程更新
├─ util/         文本、时间、留影与分享辅助
└─ vision/       OCR 引擎接入与 ONNX 配置
```

## 主要数据流

1. 用户主动授权屏幕录制并开启记录。
2. `CaptureService` 通过 MediaProjection 获取画面，按区域抽样 HUD、对话、吐司、UID 等信息。
3. `RecognitionController` 在单一后台线程中按帧合并视觉、OCR、图标模型与辅助模型结果，做防重复与待确认门控。
4. 识别成功的记录写入本地 Room 数据库；低置信/冲突结果进入待确认列表。
5. UI 读取本地数据库展示统计、历史、背包与留影；用户可手动补录、编辑或删除。
6. 导入导出通过系统文件选择器完成，不经过服务器。

## 权限与运行边界

- 应用不自动点击游戏，不读取、不注入、不修改任何游戏进程内存或网络封包。
- 所有识别与记录均在本机完成。
- 网络权限仅用于用户手动触发的 GitHub Releases 更新检查；不自动轮询，也不用于统计或遥测。
- 应用关闭系统云备份；原始截图若由用户保存，会写入系统相册。

## 识别软门控原则

辅助模型和新识别分支都是“软门控”：模型缺失、加载失败或置信不足时必须回落到既有 OCR/视觉基线，不允许因为辅助模型失败而阻断高置信 OCR 记录。新增识别规则也应遵守这一原则。
