# 第三方组件、模型、数据与素材许可声明（THIRD_PARTY_NOTICES）

**PetitDiary（种星日记）** 是独立的非官方粉丝项目，整体源码采用 **[AGPL-3.0-only](LICENSE)** 许可发布。本项目与《星布谷地》（Petit Planet）游戏开发/发行方，以及 MaaPetit、PetitMeow 等项目作者均无隶属、授权或合作关系。

第三方代码、模型文件、图鉴数据与游戏素材各自保留原权利人的版权和原始许可；本清单基于当前仓库实际文件整理，不替代对应许可证全文。

## 1. 上游与核心依赖组件

| 组件 | 上游仓库 / 版本 | 许可证 | 许可文件 | 用途说明 |
| :--- | :--- | :--- | :--- | :--- |
| **PetitMeow 辅助模型** | [huanxin886/PetitMeow](https://github.com/huanxin886/PetitMeow)（当前 `main` 对应资产） | `AGPL-3.0-only` | 根目录 [LICENSE](LICENSE) · `app/src/main/assets/model/*/NOTICE.txt` | HUD 工具/钓鱼状态、赶海目标与图标兜底模型；应用内均为可选辅助能力，加载失败自动回落 |
| **种星手帐（loomix.fun）** | [loomix.fun](https://loomix.fun)（经 PetitMeow `app/src/main/assets/data/fish_prices.json` 整理） | `CC BY-NC-SA 4.0` | [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) | 离线收益估算使用的鱼类 1/2/3 星碎钱回收价与时鱼汤可入锅标记；`prices.json` 的鱼类价格字段据此整理，仅限非商业用途并按相同协议共享 |
| **PaddleOCR PP-OCRv6** | [PaddlePaddle/PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR)（PP-OCRv6 small） | `Apache-2.0` | [licenses/PaddleOCR-Apache-2.0.txt](licenses/PaddleOCR-Apache-2.0.txt) | 本地离线文本检测/识别模型与词典上游来源 |
| **MaaCommonAssets** | [MaaXYZ/MaaCommonAssets](https://github.com/MaaXYZ/MaaCommonAssets) | `MIT` | [licenses/MaaCommonAssets-MIT.txt](licenses/MaaCommonAssets-MIT.txt) | PP-OCRv6 模型与词典打包分发 |
| **ONNX Runtime** | [microsoft/onnxruntime](https://github.com/microsoft/onnxruntime) `1.21.1`（Android AAR） | `MIT` | [licenses/OnnxRuntime-MIT.txt](licenses/OnnxRuntime-MIT.txt) | 本地 ONNX 模型推理 |
| **AndroidX / Jetpack Compose / Material 3 / Lifecycle / Room** | AndroidX 官方发布（Core KTX `1.18.0`、Activity Compose `1.13.0`、Compose BOM `2026.12.00`、Lifecycle `2.10.0`、Room `2.8.5`） | `Apache-2.0` | 随 Maven 依赖分发 | Android UI、生命周期与本地数据库 |
| **Kotlin / kotlinx.coroutines** | JetBrains 官方发布（Kotlin `2.4.20`、Coroutines `1.10.2`） | `Apache-2.0` | 随 Maven 依赖分发 | 应用语言与协程 |
| **JUnit 5** | JUnit Team `5.10.1` / Platform `1.10.1` | `EPL-2.0` | 随测试依赖分发 | 纯 JVM 回归测试 |
| **Android Gradle Plugin / Gradle Wrapper** | AGP `9.4.1` / Gradle `9.6.1` | `Apache-2.0` | 随构建工具分发 | 构建入口 |

> 说明：MaaPetit（[architect9331/MaaPetit](https://github.com/architect9331/MaaPetit)）与 PetitMeow 的公开资料为本项目识别思路与工程实践提供了参考；本仓库未内置 MaaPetit 的代码或模型资产。

## 2. 模型、数据清单与校验值（SHA-256）

### 2.1 内置模型

以下路径均相对 `app/src/main/assets/`，SHA-256 为仓库实际文件校验值：

| 路径 | 角色 | 是否必需 | 体积（Bytes） | SHA-256（小写） | 来源与许可 |
| :--- | :--- | :---: | ---: | :--- | :--- |
| `model/ppocr/det.onnx` | PP-OCRv6 文本检测 | 是（OCR） | `5000578` | `d5608df1f49e7bce2373266127c0171cfb55bcd97d2937ef46db17eeabf5c2f6` | PaddleOCR (`Apache-2.0`) / MaaCommonAssets (`MIT`) |
| `model/ppocr/rec.onnx` | PP-OCRv6 文本识别 | 是（OCR） | `10627354` | `3095a0b67a50723faaa977eda5694e1c560fa472d3f4972787dff6943986fdd9` | PaddleOCR (`Apache-2.0`) / MaaCommonAssets (`MIT`) |
| `model/ppocr/keys.txt` | PP-OCRv6 字典 | 是（OCR） | `93655` | `769e7fa79bb297b5f18d8dbd149e364a45bc61f2b3f574e5ea836f0b261c23a6` | PaddleOCR (`Apache-2.0`) / MaaCommonAssets (`MIT`) |
| `model/beach/beachcombing_det_int8.onnx` | 赶海目标检测辅助 | 否（可选） | `4044920` | `124a77bafd56f586640c2c97a89e3fa2cd95b32cc332da3d6e1d1d6ac17e7042` | PetitMeow (`AGPL-3.0-only`)，见 `model/beach/NOTICE.txt` |
| `model/hud/hud_icon_tiny.bin` | HUD 工具/钓鱼状态辅助 | 否（可选） | `81368` | `9c3c945223c7920556268b715d231d2795114743d3064ba8087cc3e31d06931f` | PetitMeow (`AGPL-3.0-only`)，见 `model/hud/NOTICE.txt` |
| `model/icon/backpack_item_int8.onnx` | 图标物种/品质兜底 | 否（可选） | `2314491` | `946108e290619d41f34371af0ea7262e8f48eb00fc7ebbd7c80a256f5a2ab940` | PetitMeow (`AGPL-3.0-only`)，见 `model/icon/NOTICE.txt` |
| `model/icon/backpack_item_bank.bin` | 图标原型库（4072 类） | 否（可选） | `1248855` | `0c734c11ea14fcc274edc52f756fffc141419e3248316f06b1cd56a3ba941e2d` | PetitMeow (`AGPL-3.0-only`)，见 `model/icon/NOTICE.txt` |

### 2.2 内置数据与素材

| 路径 | 内容 | 体积/数量 | SHA-256 或说明 |
| :--- | :--- | :--- | :--- |
| `app/src/main/assets/catalog/catalog.json` | 物种图鉴数据（317 条） | 98,461 B | `3eabc9568e5e6a17386b447177ecc2b3f17819a47919d3349b4597a8dd3ea53d`；参考星布谷地 BWIKI 等公开图鉴资料整理 |
| `app/src/main/assets/catalog/prices.json` | 物品价格/回收数据（317 条 + 非生物名单） | 34,303 B | `a87484079d63ddeb4279e66c033b4420e637a5807d0089ba6415a1853b483804`；鱼类价格与 PetitMeow `fish_prices.json`（来源种星手帐 loomix.fun，CC BY-NC-SA 4.0）一致/整理自该数据 |
| `app/src/main/assets/catalog/icons/*.webp` | 物种图标（317 个文件） | 2,984,832 B | 参考星布谷地 BWIKI 等公开图鉴资料整理；游戏图标素材，不逐个列哈希 |
| `app/src/main/assets/theme/*.webp` | 主题角色/树图片（7 个文件） | 49,776 B | 参考星布谷地 BWIKI 等公开角色立绘/花树资料裁切整理 |
| `app/src/main/assets/samples/ref-full.png`、`ref-toast.png` | 离线识别测试样张（2 个文件） | 407,315 B | 游戏画面截图，仅用于本机调试与测试 |
| `app/src/main/assets/samples/ref-full.png`、`ref-toast.png` | 离线识别测试样张（2 个文件） | 407,315 B | 游戏画面截图，仅用于本机调试与测试 |

复核模型哈希：

```bash
sha256sum app/src/main/assets/model/ppocr/* \
  app/src/main/assets/model/beach/beachcombing_det_int8.onnx \
  app/src/main/assets/model/hud/hud_icon_tiny.bin \
  app/src/main/assets/model/icon/backpack_item_*
```

## 3. 图鉴、图像与测试样张来源说明

- 图鉴数据、物种图标、主题角色立绘与花树图片参考 **星布谷地 BWIKI**（[wiki.biligame.com/xbgd](https://wiki.biligame.com/xbgd/)）等公开图鉴与游戏资料整理；《星布谷地》名称、图标、角色与相关美术资源权利归其各自权利人所有。
- 价格表 `prices.json` 中的鱼类 1/2/3 星回收价与“可入时鱼汤”标记来自 PetitMeow 的 `app/src/main/assets/data/fish_prices.json`（其上游为种星手帐 [loomix.fun](https://loomix.fun) `20261208-g1.0.0-f43-r001`，按 `CC BY-NC-SA 4.0` 提供）。本项目仅保留纯数值字段并扩展本地字段，不包含该数据集的图片、图标或描述文案；该数据部分独立于程序源码的 AGPL-3.0-only，仅限非商业使用并以相同协议共享。
- 本仓库没有内置桌面端键帽模板或自动化点击模板。
- `app/src/main/assets/samples/ref-full.png`、`ref-toast.png` 仅用于 `CalibrateScreen`、`SampleTestScreen` 与 `:ocr-core:ocrSampleTest` 的离线调试/回归测试。
- 若后续替换为自制/授权样张，请同步更新相关测试预期及本节说明。

## 4. 游戏素材与商标声明

《星布谷地》（Petit Planet）的名称、界面截图、图标、角色与相关美术资源的知识产权归其各自权利人所有。本仓库包含的图鉴数据、物种图标、主题图片与测试样张，仅用于合法个人记录辅助中的离线图鉴展示、本地识别匹配与测试，不构成对任何游戏资产的权利主张，也不代表与游戏官方存在合作或授权关系。

`catalog.json` 自身标注为“仅供学习测试”；本项目未取得其独立商业再分发许可。如你是权利人或认为本项目素材使用不当，请通过仓库 Issues 联系维护者，我们会按官方同人创作指引核实后移除或替换。任何再分发或商业使用前，请自行确认授权与适用条款。

## 5. 许可文件

- 项目主许可（AGPL-3.0-only）：[LICENSE](LICENSE)
- 第三方许可副本：[licenses/README.md](licenses/README.md)，包含：
  - [MaaCommonAssets-MIT.txt](licenses/MaaCommonAssets-MIT.txt)
  - [PaddleOCR-Apache-2.0.txt](licenses/PaddleOCR-Apache-2.0.txt)
  - [OnnxRuntime-MIT.txt](licenses/OnnxRuntime-MIT.txt)
- 各模型目录下保留原始 `NOTICE.txt`，请勿删除。
