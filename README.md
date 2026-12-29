[中文](./README.md) | [English](./README_EN.md) | [Português (Brasil)](./README_PT_BR.md) | [Русский](./README_RU.md)

# 龙猫漫画翻译（LongMaoManga）

一个完全离线的 Android 漫画翻译与阅读应用：气泡与文字检测、OCR、翻译、嵌字排版都在设备本地完成，不依赖在线服务，应用清单不申请网络权限。支持 Android 7.0（API 24）及以上，当前仅打包 `arm64-v8a`。

> 本项目 fork 自 [jedzqer/manga-translator-android](https://github.com/jedzqer/manga-translator-android)（Manga Translator，作者 [jedzqer](https://github.com/jedzqer)），并进行了离线化与界面重做。原项目及本修改版均按 **AGPL-3.0** 发布，详见[原项目声明与许可证](#原项目声明与许可证)。

## 文档导航

- [ACKNOWLEDGMENTS.md](./ACKNOWLEDGMENTS.md)：完整第三方组件、版本与链接索引。
- [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)：正式第三方声明与许可文本索引。
- [COMPLIANCE_AUDIT.md](./COMPLIANCE_AUDIT.md)：全量开源合规审查、发布阻断项与整改记录。
- [AGENTS.md](./AGENTS.md)：开发约束、架构导航与验证方式。

## 功能概览

- **漫画库**：文件夹与章节集合、标签、排序与批量操作；支持从文件夹导入图片或漫画目录，导入 ZIP/CBZ、RAR/CBR（RAR4/RAR5）、7z/CB7、PDF 压缩包，导出 CBZ、ZIP、PDF。
- **离线翻译**：
  - 本地双标签检测模型识别普通气泡与游离文字，OpenCV 修补去除原文笔画，译文按气泡轮廓自动排版。
  - 本地 PP-OCRv6 OCR 识别原文，内置 **VoxNexus-MT-0.6B** 本地翻译引擎生成译文。
  - 支持逐页翻译、整文件夹/合集/多选批量翻译、仅翻译气泡与全文速译。全文速译按设备内存自动分窗处理，条漫模式下衔接相邻页，并沿用已有译名表。
  - 任务可随时取消中断；取消、失败或应用重启后不会自动续跑，书库顶部会保留「继续上次翻译」入口，由用户一键按已完成页面续跑、只补未完成页面。
  - 原文语言列表与实际内置 OCR 模型对齐：韩语仅在补入可选韩语 OCR 模型后显示，无本地 OCR 引擎的俄语不显示；悬浮翻译与漫画库共用同一份可选语种。
  - 翻译目标语言在设置中选择：简体中文、繁体中文、英语、日语、韩语、法语、德语、西班牙语、意大利语、俄语、巴西葡萄牙语。
  - 支持译后质检：作品页「译后质检」只读扫描全部页面，按失败、部分完成、空译文、未翻译、原图已变更归类并列出页码（合集附章节名），点击条目可直接跳到对应页面。
- **阅读与编辑**：横向翻页、条漫滚动、长图分片加载、缩放；译文气泡可拖动、调整和重新翻译；支持「自动适配背景」、普通/悬浮气泡独立外观、全局自定义字体与逐气泡横竖排版。作品页提供「译后质检」清单。
- **悬浮翻译**：授予悬浮窗与录屏权限后，可直接识别其他应用画面并**在原位置覆盖译文**。悬浮球单击始终翻译/重新翻译（已有译文也会重新识别），双击切换译文或原文、长按打开菜单；翻译中单击取消。支持悬浮语言选择（与漫画库同样跟随实际 OCR 模型能力）、半透明穿透与不透明冻结两种显示方式，以及独立的悬浮气泡外观设置。
- **界面与设置**：简体中文、繁体中文、英语、巴西葡萄牙语、俄语五种界面语言；跟随系统、浅色、深色三种主题；阅读显示、翻页动画、气泡字体与气泡外观；离线引擎自检与预热（设置 → 翻译与悬浮），可检查检测/OCR/翻译模型与原生库是否就绪并手动预热；日志查看与分享；漫画/译文与软件配置分别导出、导入备份。
- **不包含**：在线 AI 翻译、在线 OCR、VL 整页直译、AI 供应商/API 配置、自定义提示词、在线更新检查和使用教程。

## 快速上手

1. 在「漫画库」点击「导入文件夹」或「导入压缩包」导入漫画；也可点击「新建文件夹」后添加图片。
2. 在「设置 → 翻译与悬浮」选择翻译目标语言；进入作品页后，可在「翻译与阅读设置」中修改作品原文语言、阅读方式（横向阅读/条漫滚动）与气泡排版。
3. 在作品页点击「一键翻译」开始离线翻译；完成后点击「开始阅读」。作品页的「一键嵌字」会把已有译文写回导出图片。
4. 在「漫画库」点击「悬浮翻译」选择源语言并授权录屏，即可在其他应用中通过悬浮球翻译当前画面。悬浮窗显示方式、手势与源语言默认值可在「设置 → 翻译与悬浮 → 悬浮翻译与手势」调整。

## 数据与备份

- 漫画库、OCR 缓存与译文保存在应用外部私有目录：`Android/data/com.longmaomanga.manga/files/manga_library/`。
  - `*.json`：逐页翻译结果（用户数据，不会因语言、模式或版本变化自动失效）。
  - `*.ocr.json`：可重建的 OCR 缓存。
  - `glossary.json`：已有译名表（离线模式只读取和沿用，不自动提取新译名）；`synopsis*.json`：剧情概览文件的兼容位置，离线模式不写入新内容。
- 在「设置 → 数据与关于」可导出/导入备份包，分别选择：
  - 漫画和译文：漫画图片、已有译文、OCR 缓存、译名表、漫画库设置和阅读进度。
  - 软件配置：应用设置和自定义字体。离线版本不提供 API 密钥或在线服务配置入口。

## 构建

环境要求：JDK 17、Android SDK Platform 37、Build Tools 37.0.0。原生库与模型资源较大；缺少模型时仍可编译，但运行到对应检测/OCR/翻译会失败。

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

- 应用包名：`com.longmaomanga.manga`；版本号在 `app/build.gradle.kts` 中维护。
- Debug APK 位于 `app/build/outputs/apk/debug/`。
- Release 签名通过 Gradle 属性 `STORE_FILE`、`STORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` 提供；缺少签名配置时 release 产物不会自动签名。
- 定向测试示例：`./gradlew :app:testDebugUnitTest --tests 'com.manga.translate.SettingsStoreTest'`。

### 模型与原生库

构建前请确认以下资源就位。仓库当前跟踪双标签检测模型、提示词与许可文档；未标注“随仓库提供”的资源需要在本地准备。

- `assets/models/detection/mixed-dual-s-e5_float16.tflite`：双标签（气泡/游离文字）YOLO26s-seg 分割模型，TFLite FP16，约 21 MB，随仓库提供（AGPL-3.0）。
- `assets/models/voxnexus/VoxNexus-MT-0.6B-Q4_0.gguf`：VoxNexus-MT-0.6B 本地翻译模型（当前工作区已放置，未纳入 Git）；来源 <https://huggingface.co/VoxNexus/VoxNexus-MT-0.6B-GGUF>，许可与使用条款见 `THIRD_PARTY_LICENSES/voxnexus-mt/`。
- `app/src/main/jniLibs/arm64-v8a/`：VoxNexus CLI/引擎及 llama.cpp、ggml、libc++ 原生库（未纳入 Git）。
- 本地 OCR 模型（未纳入 Git，可从下方链接获取）：
  - `assets/models/detection/ppocrv6_small_det_640_fp32.tflite`
  - `assets/models/ocr/ppocrv6_small_rec_{320,640,960}_fp32.tflite`
  - `assets/models/ocr/characters.json`
  - 可选韩文 OCR：`assets/models/ocr/korean_PP-OCRv5_mobile_rec.onnx` 与 `korean_PP-OCRv5_mobile_rec_dict.txt`（当前构建包未内置，补齐后可用韩文原文）。
- 本地提示词位于 `assets/prompts/`，按界面语言选择中文或英文模板，目标语言通过 `{{TARGET_LANGUAGE}}` 注入。

PP-OCRv6 LiteRT 下载（<https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT>）：

```bash
cd assets/models
litert=https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main
curl -fL -o detection/ppocrv6_small_det_640_fp32.tflite $litert/ppocrv6_small_det_640_fp32.tflite
for w in 320 640 960; do curl -fL -o ocr/ppocrv6_small_rec_${w}_fp32.tflite $litert/ppocrv6_small_rec_${w}_fp32.tflite; done
curl -fL -o ocr/characters.json $litert/characters.json
```

韩文 OCR 可选资源（<https://huggingface.co/PaddlePaddle/korean_PP-OCRv5_mobile_rec_onnx>）：下载 `inference.onnx` 并重命名为 `korean_PP-OCRv5_mobile_rec.onnx`；字符表取 `inference.yml` 中 `PostProcess.character_dict`，逐行写入 `korean_PP-OCRv5_mobile_rec_dict.txt`（11945 行）。

## 原项目声明与许可证

- **原项目**：Manga Translator（Android），作者 **jedzqer**，仓库 <https://github.com/jedzqer/manga-translator-android>。
- **本项目关系**：本项目基于原项目 fork 并修改。根目录 `LICENSE` 保留原项目 `manga-translator-android` 的版权声明（`Copyright (C) 2026 jedzqer`）与完整 AGPL-3.0 许可证文本。
- **主要修改**：移除在线 AI 翻译、在线 OCR、VL 直译与相关配置入口；接入本地 VoxNexus 翻译引擎；重做应用名称/图标、Material 3 风格界面、阅读体验、设置页与悬浮翻译/悬浮球交互。
- **许可义务**：本项目源码及修改同样按 **AGPL-3.0** 发布。再分发修改版，或通过网络向他人提供本应用服务时，须按 AGPL-3.0 公开完整对应源码，并保留原项目版权声明与许可证。随仓库提供的双标签分割模型沿用 Ultralytics YOLO26s-seg 的 AGPL-3.0 条款。
- **声明位置**：应用内「关于与鸣谢」页展示软件名称、作者（略懂的大龙猫）、仓库地址、离线翻译引擎与许可要求的 “Powered by VoxNexus”，并集中列出所用开源模块名称与许可协议；不展示原项目名称/链接、修改说明或完整许可正文。界面协议栏按产品要求显示 MITNC-1.0；仓库自身的上游 AGPL-3.0 归属声明与完整第三方许可文档保留在 `LICENSE`、`README*.md`、`THIRD_PARTY_NOTICES.md`、`ACKNOWLEDGMENTS.md` 与 `THIRD_PARTY_LICENSES/`；单独分发 APK 时请随附这些文档。

## 第三方组件与致谢

完整鸣谢与版本/链接索引见 [ACKNOWLEDGMENTS.md](./ACKNOWLEDGMENTS.md)，正式许可与声明见 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。

- **原项目**：Manga Translator（Android），作者 **jedzqer**，<https://github.com/jedzqer/manga-translator-android>，AGPL-3.0。
- **翻译引擎与模型**：VoxNexus-MT-0.6B（VoxNexus MT Community License 1.0 + Gemma Terms of Use）；VoxNexus 原生引擎 / llama.cpp / ggml（MIT）；LLVM libc++（Apache-2.0 with LLVM Exceptions）。
- **检测与 OCR**：Ultralytics YOLO26s-seg（分割模型 AGPL-3.0）；PaddleOCR / PP-OCRv6 LiteRT（Apache-2.0）；可选韩文 OCR（Apache-2.0，当前未内置）。
- **Android 运行库与界面**：AndroidX / Jetpack（Apache-2.0）、Material Components for Android（Apache-2.0）、Kotlin / kotlinx.coroutines / kotlinx.serialization（Apache-2.0）、OkHttp / Okio（Apache-2.0）、Guava（Apache-2.0）、JSpecify（Apache-2.0）。
- **推理、文件与图像处理**：Google LiteRT（Apache-2.0；传递引入 Google Play AI/Asset Delivery、Play Services，受 Play Core SDK 条款与 Android SDK License 约束）、Microsoft ONNX Runtime（MIT）、Zip4j（Apache-2.0）、Junrar（UnRAR License，仅用于解压 RAR）、Apache Commons Compress / Codec（Apache-2.0）、XZ for Java（Public Domain）、SLF4J（MIT）、PDFBox-Android（Apache-2.0）、Bouncy Castle（Bouncy Castle Licence）、OpenCV 4.12.0 与 OpenCV FSR（Apache-2.0）、avif-coder 2.2.1 及其原生库（许可声明不一致，高风险待整改，见 `COMPLIANCE_AUDIT.md`）。
- **测试工具（不进入发布包）**：JUnit 4（EPL-1.0）、Robolectric（MIT）、OkHttp MockWebServer（Apache-2.0）、AndroidX Test（Apache-2.0）、OW2 ASM（BSD-3-Clause）、ICU4J（Unicode-3.0）、javax.annotation（CDDL + GPLv2 with Classpath Exception）等。

完整第三方声明与全量开源合规审查见 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md) 与 [COMPLIANCE_AUDIT.md](./COMPLIANCE_AUDIT.md)。