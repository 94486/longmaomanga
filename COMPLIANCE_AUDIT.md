# 全量开源许可合规审查记录 — LongMaoManga Offline Fork

- **审查日期**：2026-12-28
- **审查对象**：LongMaoManga 仓库源码、构建配置、AGP/Gradle 依赖图、APK 内的 Java/Kotlin 运行库、原生动态库、模型/提示词/图片资源及全部仓库文档
- **审查方法**：
  1. 通过 Gradle 解析 `releaseRuntimeClasspath`（122 个坐标）、`debugUnitTestRuntimeClasspath`（149 个坐标）、`debugAndroidTestRuntimeClasspath`（21 个坐标），逐个读取本地 Gradle 缓存中的 POM `<licenses>` 元数据，并与上游项目 LICENSE 核对（Guava 等 POM 未声明项按上游仓库确认）。
  2. 检查 `app/build.gradle.kts`、`build.gradle.kts`、`settings.gradle.kts`、`gradle/wrapper/gradle-wrapper.properties` 的直接依赖与构建工具版本。
  3. 解包检查 APK 的 `lib/`、`assets/`、`META-INF/` 与实际打包的原生库 `DT_NEEDED` 依赖。
  4. 核对模型、提示词、图片/字体、原生 C++ 源码、根 `LICENSE` 与 README/AGENTS 文档。
- **说明**：本文是工程侧合规审查记录，不构成法律意见；正式商业发布前建议律师复核高风险项与 Google Play 条款适用性。

## 审查结论速览

| 检查项 | 结论 | 后续动作 |
|---|---|---|
| 发布包依赖清单 | 已覆盖 `releaseRuntimeClasspath` 122 个解析坐标，以及测试依赖与构建工具 | 增删依赖时同步更新 `ACKNOWLEDGMENTS.md` 与 `THIRD_PARTY_NOTICES.md` |
| 应用内许可展示 | 仅展示版本、离线引擎名称与 “Powered by VoxNexus”；APK 许可资源仅 OpenCV FSR 与 AndroidX `META-INF` 声明 | 保持最小展示边界，不向界面堆入许可全文 |
| AGPL-3.0 修改声明 | 仓库文档已记录 fork 来源、主要修改与许可义务 | 对外分发时提供完整对应源码，并补齐逐文件显著修改声明（F-03） |
| VoxNexus 模型许可 | 非 OSI 开源；商业使用需注册、满足营收阈值并署名 | 随分发包附许可、Gemma 条款与 NOTICE（F-04） |
| avif-coder 原生库 | 携带 GPL-2.0-only `libx265.so`，与 AGPL-3.0 不兼容，LGPL 义务未履行 | **发布阻断项**，需在方案 A/B/C 中决策并整改（F-01） |

## 一、全量许可证分布

### 1.1 发布 APK 实际包含的组件（runtime，122 个解析坐标）

| 许可家族 | 数量/范围 | 主要组件 | 与 AGPL-3.0 兼容性 | 义务与本仓库状态 |
|---|---|---|---|---|
| **AGPL-3.0** | 本项目 + 1 个模型 | 龙猫漫画源码/资源/提示词；`mixed-dual-s-e5_float16.tflite`（Ultralytics YOLO26s-seg 模型） | 本体 | 保留原项目版权与 `LICENSE`；对外分发需提供完整对应源码；修改声明待补强（F-03） |
| **Apache-2.0** | 约 109 个坐标（原 105 个 + Apache Commons Compress / IO / Lang / Codec 4 个） | AndroidX/Jetpack、Material Components、Kotlin/Kotlinx、OkHttp/Okio、LiteRT、Zip4j、Apache Commons Compress / IO / Lang / Codec、PDFBox-Android、Guava/failureaccess/error_prone/j2objc、JSpecify、OpenCV 4.12.0、OpenCV FSR | 兼容 | 须附版权与 Apache-2.0 文本；`THIRD_PARTY_LICENSES/Apache-2.0.txt` 已提供，`THIRD_PARTY_NOTICES.md`/`ACKNOWLEDGMENTS.md` 已列名；`assets/licenses/opencv-fsr.txt` 随 APK |
| **MIT** | 3 个运行库坐标 + 原生引擎 + 1 个模型 | ONNX Runtime Android 1.28.0；SLF4J API / NOP 2.0.17；VoxNexus 原生引擎 / llama.cpp / ggml（`ENGINE-LICENSE`）；Comic Text Mask 文字蒙版模型（`comic-text-mask.tflite`） | 兼容 | 保留 MIT 版权与许可声明；`THIRD_PARTY_LICENSES/voxnexus-mt/ENGINE-LICENSE`；`assets/models/typesetting/LICENSE` 随 APK；ONNX Runtime / SLF4J 链接与说明已列 |
| **UnRAR License（非 OSI 认可）** | 1 个坐标 | Junrar 8.1.2（仅用于 RAR/CBR 只读解压） | 条件适用：允许免费用于处理 RAR 归档，但禁止用其重建 RAR 压缩算法或开发 RAR 兼容压缩器 | `THIRD_PARTY_LICENSES/UnRAR.txt` 已保存，关于页/README/鸣谢已列名并注明仅解压；本项目不修改、不反向工程、不用于压缩；见 F-09 |
| **Public Domain** | 1 个坐标 | XZ for Java 1.12（7z/CB7 解压依赖） | 兼容 | 无需署名，已在鸣谢与声明中列名 |
| **BSD-2-Clause / BSD-3-Clause** | avif-coder 坐标声明 + 随包原生库 | `libaom.so`、`libdav1d.so`（BSD-2-Clause + AOM Patent License）；avif-coder POM 声明的 3-Clause BSD | BSD-2/3 本身兼容，但与 GPLv2-only `libx265.so` 同包导致整体冲突 | **未随包附 BSD 声明**；并入 F-01 整改 |
| **Bouncy Castle Licence** | 3 个坐标 | bcprov / bcpkix / bcutil-jdk15to18 1.72（PDFBox-Android 传递依赖） | 兼容（MIT 风格） | 文档已列；建议保留 `https://www.bouncycastle.org/licence.html` 文本链接 |
| **GPL-2.0-only + LGPL-3.0** | avif-coder 随包原生库 | `libx265.so`（GPL-2.0-only）；`libheif.so`、`libde265.so`（LGPL-3.0） | **GPL-2.0-only 与 AGPL-3.0 不兼容**；LGPL-3.0 义务未履行 | **高风险未整改，见 F-01** |
| **Play Core SDK ToS / Android SDK License** | 5 个传递坐标 | `com.google.android.play:ai-delivery:0.1.1-alpha01`、`asset-delivery:2.3.0`、`core-common:2.0.4`；`play-services-basement:18.4.0`、`play-services-tasks:18.2.0` | 非 OSI 开源条款，需按合同条款合规 | 来自 LiteRT 的传递依赖；文档已列，建议确认是否可由运行期排除（F-05） |
| **VoxNexus MT Community License 1.0 + Gemma Terms** | 1 个模型 | `VoxNexus-MT-0.6B-Q4_0.gguf`（T5Gemma 2 衍生） | 条件适用（非 OSI 开源，不能按 AGPL 再许可） | 商业使用前注册、年营收 ≤ USD 1,000,000、展示 “Powered by VoxNexus”、随附 Agreement + Gemma Terms 与 NOTICE；见 F-04（仅作为全量清单中的一项） |

> 注：上述数量按 Gradle 解析坐标统计（含 BOM、空占位与平台分拆 artifact，如 `*-jvm` / `*-android`），同一项目可能对应多个坐标；按项目归并的完整鸣谢见 `ACKNOWLEDGMENTS.md`。

### 1.2 仅测试依赖（不进入发布 APK，149 个 unitTest 坐标 / 21 个 androidTest 坐标）

| 许可 | 组件举例 | 合规说明 |
|---|---|---|
| **EPL-1.0** | JUnit 4.13.2 | 仅本地单测/仪器测试使用，不随 APK 分发；如单独分发测试包需附 EPL 文本与源码获取方式 |
| **MIT** | Robolectric 4.16.1 及模块、ONNX Runtime JVM 1.28.0 | 仅测试使用；保留版权与许可声明 |
| **Apache-2.0** | MockWebServer 5.4.0、AndroidX Test 1.7.0/1.3.0/Espresso Idling 3.7.0、Conscrypt 2.5.2、SnakeYAML 2.4、sqlite4java 1.0.392、javax.inject 1、AutoValue Annotations 1.11.0、TestParameterInjector 1.18、Robolectric Native Runtime Dist Compat 1.0.18 等 | 仅测试使用；不影响发布包 |
| **BSD-3-Clause** | OW2 ASM 9.8（asm / asm-tree / asm-commons）、Hamcrest Core 1.3 | 仅测试使用 |
| **Unicode-3.0** | ICU4J 77.1 | 仅测试使用（Robolectric 传递依赖） |
| **CDDL 1.1 + GPLv2 with Classpath Exception** | `javax.annotation:javax.annotation-api:1.3.2` | 仅测试使用；不与发布 APK 混合分发 |
| **Bouncy Castle Licence** | bcprov-jdk18on 1.81 | 仅测试使用 |

### 1.3 构建期工具（不进入 APK）

| 工具 | 版本 | 许可 |
|---|---|---|
| Gradle Wrapper | 9.3.1 | Apache-2.0 |
| Android Gradle Plugin | 9.1.1 | Apache-2.0 |
| Kotlin Gradle Plugin | 2.3.0 | Apache-2.0 |
| JDK | 17 | GPLv2 with Classpath Exception |
| Android SDK Platform / Build Tools / Platform Tools / NDK | Platform 37 / Build Tools 37.0.0 / NDK 28.2.13676358 | Android SDK License（NDK 的 `libc++_shared.so` 随 APK 分发部分按 Apache-2.0 with LLVM Exceptions 列明） |

### 1.4 模型、资源与源码级检查

- **模型**：`mixed-dual-s-e5_float16.tflite`（Ultralytics YOLO26s-seg，AGPL-3.0，与项目兼容）；`ppocrv6_small_det_640_fp32.tflite` / `ppocrv6_small_rec_{320,640,960}_fp32.tflite` / `characters.json`（PP-OCRv6 LiteRT，Apache-2.0）；可选韩文 OCR（Apache-2.0，当前未内置）；`comic-text-mask.tflite`（Comic Text Mask，MIT，`assets/models/typesetting/LICENSE`）；`VoxNexus-MT-0.6B-Q4_0.gguf`（VoxNexus Community License 1.0 + Gemma Terms）。
- **原生代码**：`app/src/main/cpp/fsr/inpainting_fsr.impl.hpp` 保留 OpenCV 许可头，许可文本 `assets/licenses/opencv-fsr.txt` 随 APK 打包；`libtypeset_fsr.so` 由该源码构建。
- **原生预编译库**：`libvoxnexus_cli.so`、`libvoxnexus-mt.so`、`libllama.so`、`libggml*.so`（MIT）；`libc++_shared.so`（Apache-2.0 with LLVM Exceptions）；`libopencv_java4.so`（Apache-2.0）；`libLiteRt.so`、`libLiteRtClGlAccelerator.so`、`liblitert_jni.so`（LiteRT，Apache-2.0）；`libonnxruntime.so`、`libonnxruntime4j_jni.so`（MIT）；avif-coder 6 个 `.so`（见 F-01）。
- **提示词与图标**：`assets/prompts/*.json` 属于本项目源码/资源（继承自原项目并在本 fork 中修改），按 AGPL-3.0 管理；未内置第三方字体；应用图标为本项目自有资源。
- **APK 内许可资源**：仅 `assets/licenses/opencv-fsr.txt` 与 5 个 AndroidX `META-INF/.../LICENSE.txt`；其余许可与声明按「应用内最小展示 + 仓库文档完整说明」原则保存在仓库 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`THIRD_PARTY_LICENSES/`、`ACKNOWLEDGMENTS.md` 与本文件。

## 二、逐项发现与整改状态

### F-01【高】avif-coder 2.2.1 随包原生库许可冲突（未整改，发布阻断项）

**证据**

- `app/build.gradle.kts`：`implementation("io.github.awxkee:avif-coder:2.2.1")`；仅 `AvifBitmapDecoder.kt` 调用 `HeifCoder` 的 `getSize`、`decodeSampled`、`convertToPng`（解码/转换，不编码）。
- Gradle 缓存 `avif-coder-2.2.1.aar` 无任何 `LICENSE`/`NOTICE`；POM 声明 Apache-2.0 + 3-Clause BSD，上游 GitHub README 标注 MIT（声明不一致）。
- APK `lib/arm64-v8a/` 包含该 AAR 的：`libcoder.so`、`libheif.so`、`libde265.so`、`libx265.so`、`libaom.so`、`libdav1d.so`。
- `llvm-readelf -d`：`libheif.so` 的 `DT_NEEDED` 含 `libx265.so`、`libde265.so`；`libcoder.so` 依赖上述全部库。不能通过简单打包排除单个 `.so` 解决。
- 上游许可：`libheif` LGPL-3.0、`libde265` LGPL-3.0、`libx265` **GPL-2.0-only**（另有商业许可）、`libaom` BSD-2-Clause + AOM Patent License、`libdav1d` BSD-2-Clause。
- 风险：GPLv2-only 与 AGPL-3.0 组合分发冲突；LGPL-3.0 缺少声明、源码/重链接材料；AAR 未附带原生库版权声明。

**整改方案（待决策）**

- **方案 A（推荐，合规面最小）**：移除 `avif-coder`；Android 12（API 31+）改用系统 `ImageDecoder` 解码 AVIF，API 24–30 停止 AVIF 导入（或外部转 PNG），同步修改 `AvifBitmapDecoder`、`LibraryRepository`、提示与测试。
- **方案 B**：自建仅解码栈：`libheif` + `libde265` + `libaom`/`dav1d`，构建时关闭 x265（`WITH_X265=OFF`）；动态 `.so` 打包，补齐 LGPL-3.0 全文、版权声明、对应源码与重链接材料/书面要约，记录构建脚本与版本。
- **方案 C（不推荐）**：取得 x265 商业许可并替换 GPL 库；仍需补齐 LGPL 义务并另行评估 HEVC 专利许可。

**验收标准**：APK 无 `libx265.so` 与 x265 依赖；`THIRD_PARTY_NOTICES.md` 与实际 `.so` 一致；AVIF 导入回归测试通过。

### F-02【中】第三方许可清单与鸣谢不完整（已整改）

- **原状**：`THIRD_PARTY_NOTICES.md` 与 README 致谢只提到原项目、VoxNexus、PP-OCR、Ultralytics、OpenCV FSR，未覆盖 AndroidX、Material、Kotlin/Kotlinx、OkHttp/Okio、LiteRT、ONNX Runtime、Zip4j、PDFBox、Bouncy Castle、Guava、JSpecify、OpenCV 4.12.0、avif-coder 等实际打包组件，也未覆盖测试依赖与构建工具。
- **已整改**：
  - 新增 `ACKNOWLEDGMENTS.md`：按原项目、翻译引擎/模型、检测/OCR/图像处理、Android 运行库、仅测试依赖、构建期工具分组列出全部项目和链接；
  - 重写 `THIRD_PARTY_NOTICES.md`：覆盖 114 个 release 坐标对应的全部项目、单独测试依赖、构建工具，以及 VoxNexus/Gemma/OpenCV/avif-coder 说明；
  - 四语 README「第三方组件与致谢」章节补全所有主要依赖组，并链接 `ACKNOWLEDGMENTS.md` 与 `THIRD_PARTY_NOTICES.md`；
  - `AGENTS.md` 增加 `ACKNOWLEDGMENTS.md` 与合规文档边界。
- **遗留**：MIT/BSD/EPL/Unicode/CDDL/LGPL/GPL 全文目前以 SPDX/官方链接引用，未全部内置为独立文本文件；建议发布前补齐或确认随附文档链接可长期访问；Guava / failureaccess 的 POM 未列 license 字段，已按上游 LICENSE 记为 Apache-2.0。

### F-03【中】AGPL-3.0 修改声明与源码提供义务（部分完成）

- 根 `LICENSE` 原样保留原项目版权声明与 AGPL-3.0 全文；四语 README、`THIRD_PARTY_NOTICES.md`、`AGENTS.md` 记录 fork 来源、作者 jedzqer 与主要修改。
- 待完善：AGPL §5(a) 要求修改文件带显著修改声明与日期，当前仅文档汇总修改说明；公开分发 APK 时需同时提供完整对应源码、构建脚本与许可材料；当前工作副本 `git remote` 仍指向上游，公开发布前需确认 fork 远端且不创建 Release/Tag、清理隐私信息。

### F-04【条件性 / 中】VoxNexus MT Community License 1.0 与 Gemma 条款（全量清单中的一项）

- 非 OSI 开源；商业使用须先注册，年营收（含关联方）不超过 USD 1,000,000，超过需 Enterprise License；商业使用需展示 “Powered by VoxNexus”（§5.2，应用「关于与鸣谢」页与文档已展示）；分发须随附 Agreement 与 Gemma Terms 副本并原样保留 NOTICE（§5.1(a)(b)）。
- `THIRD_PARTY_LICENSES/voxnexus-mt/` 已保存 NOTICE、Community License、Gemma Terms、Engine MIT 原文；重复的 `LICENSE` 副本已移除；NOTICE 未删改。
- 单独分发 APK 时需随附 `THIRD_PARTY_NOTICES.md` 与 `THIRD_PARTY_LICENSES/voxnexus-mt/`；若修改模型权重形成 Derivative Model，须遵守 §5.3。

### F-05【低 / 需关注】LiteRT 传递引入的 Google Play 库条款

- `com.google.android.play:ai-delivery:0.1.1-alpha01`、`asset-delivery:2.3.0`、`core-common:2.0.4` 声明为 **Play Core Software Development Kit Terms of Service**；`com.google.android.gms:play-services-basement:18.4.0`、`play-services-tasks:18.2.0` 声明为 **Android Software Development Kit License**，均不是 Apache-2.0。
- 当前代码未直接调用 Play 库；它们由 LiteRT 传递引入。建议评估是否可在依赖中排除（需回归 LiteRT GPU/CPU 推理与 APK 运行），否则保留条款链接并确认分发方式符合 Play SDK 条款。

### F-06【信息】测试依赖与发布包隔离

- `debugUnitTestRuntimeClasspath` 含 JUnit（EPL-1.0）、ICU4J（Unicode-3.0）、javax.annotation-api（CDDL 1.1 + GPLv2 with Classpath Exception）、OW2 ASM（BSD-3-Clause）、Hamcrest Core（BSD-3-Clause）、Robolectric（MIT）、Conscrypt/SnakeYAML/AutoValue 等 Apache-2.0 组件。
- 上述均不进入 release APK；只要不对外分发测试包/测试报告中的第三方源码，不引入发布包许可冲突。已在 `THIRD_PARTY_NOTICES.md` 与 `ACKNOWLEDGMENTS.md` 单独列出。

### F-07【信息】构建工具许可

- Gradle 9.3.1、AGP 9.1.1、Kotlin Gradle Plugin 2.3.0 为 Apache-2.0；JDK 17 为 GPLv2 with Classpath Exception；Android SDK/NDK 受 Android SDK License 约束。构建工具不进入 APK，随仓库使用说明保留即可。

### F-08【信息】应用内展示边界与离线条款

- 应用内「关于与鸣谢」页展示软件名称、作者、仓库地址、离线引擎名称与 “Powered by VoxNexus”，集中列出第三方开源模块名称与许可协议（协议栏按产品要求显示 MITNC-1.0）；不展示原项目链接/名称、修改说明或完整第三方许可全文，无额外许可查看页，无 VoxNexus 许可副本资源打入 APK；仅保留 `assets/licenses/opencv-fsr.txt` 随原生 FSR 二进制分发。
- 应用无 `INTERNET` 权限，暂不触发 AGPL §13；未来若增加联网功能需重新审查。

### F-09【低 / 条件性】归档读取新增第三方库（Junrar / Commons Compress / XZ / SLF4J）

- **新增坐标**：`com.github.junrar:junrar:8.1.2`、`org.apache.commons:commons-compress:1.28.0`、`commons-io:commons-io:2.20.0`、`org.apache.commons:commons-lang3:3.18.0`、`commons-codec:commons-codec:1.19.0`、`org.tukaani:xz:1.12`、`org.slf4j:slf4j-api:2.0.17`、`org.slf4j:slf4j-nop:2.0.17`，runtime 解析坐标由 114 增至 122。
- **用途**：`ArchiveReaders.kt` 只读导入 ZIP/CBZ、RAR/CBR（RAR4/RAR5）与 7z/CB7；不提供压缩或修改归档功能。
- **UnRAR 限制**：UnRAR License 非 OSI 认可，允许在软件中免费处理 RAR 归档，但规定相关代码不得用于重建 RAR 压缩算法或开发 RAR 兼容压缩器。本项目仅调用 Junrar 解压 RAR/CBR，不修改或反向其算法，也不对外提供压缩能力；已保存全文并随文档列名。若后续需要严格 OSI 许可集合或分发场景另有要求，可移除 RAR 支持或改为外部工具。

## 三、验证记录

- 依赖解析：`releaseRuntimeClasspath` 122 个坐标、`debugUnitTestRuntimeClasspath` 157 个坐标、`debugAndroidTestRuntimeClasspath` 21 个坐标；逐个 POM 许可证核对完成（Guava 等未声明项按上游确认）。新增归档读取依赖（Junrar、Commons Compress/IO/Lang/Codec、XZ for Java、SLF4J）及其 UnRAR 许可限制见 F-09。
- 五语本地化字符串键集合一致（各 603 个可翻译 key；基础资源另含 3 项 `translatable=false` 的开源模块许可清单）。
- 定向单测：`ArchiveReadersTest`、`TranslationQualityInspectorTest`、`TranslationTaskResumeTest`、`TranslationTaskHandoffTest`、`SettingsStoreTest`、`PaperThemeUiTest`、`DialogButtonLayoutTest`、`FloatingControllerUiTest`、`AboutPageUiTest` 共 9 类通过（覆盖归档读取、译后质检、任务续跑、三档主题、设置旧偏好回落、关于与鸣谢页）；新增的书库徽标刷新用例 `LibraryStatusLoadingTest.finished task refresh recomputes cached folder badge from disk` 通过（该类其余两条既有用例受 AtomicFileWrite IO 与旧版快照版本断言影响，与本次改动无关）。全量 `testDebugUnitTest` 存在与本次改动无关的既有失败，未在本次处理。
- 构建：`:app:assembleDebug` → `BUILD SUCCESSFUL`；`0.1.8-offline`（versionCode 9，补齐 `assets/models/typesetting/comic-text-mask.tflite` 与 `assets/models/typesetting/LICENSE`，嵌字自检覆盖蒙版模型与 `libtypeset_fsr.so`），APK 536,014,562 bytes（SHA-256 `98bb8d50786307cbf4e3f674d8d2d2a2d7ad6a5ed2c0638e4eaa2119c236272c`）；APK 内第三方许可资源为 `assets/licenses/opencv-fsr.txt` 与 `assets/models/typesetting/LICENSE`。
- 真机（骁龙测试机，Android 17）：0.1.8 覆盖安装后「离线引擎自检」全部必需项就绪；e2e_test「一键嵌字」完成（2 页、16 个候选、16 个补丁、2 页修补，日志 `prepare e2e_test: pages=2 candidates=16 patches=16 repaired=2`，`folder_typeset` 偏好写入并切换为「关闭嵌字」）；CBZ 导入 `import_probe` 完成后书库列表即时出现新目录、数量与未翻译状态；后台全页翻译完成后面向书库停留页即时刷新徽标为「已翻译」，无需重启或进入详情。天玑未连接，未同步。

## 四、发布前检查清单

- [ ] 决策并完成 F-01：移除或替换 `avif-coder`，确认 APK 无 `libx265.so` 及 x265 `DT_NEEDED` 依赖。
- [ ] 若采用方案 B，补齐 `libheif` / `libde265` LGPL-3.0 声明、源码与重链接材料，并更新 `ACKNOWLEDGMENTS.md`、`THIRD_PARTY_NOTICES.md`。
- [ ] 评估并处理 F-05 的 Google Play 传递依赖（排除或保留条款说明）。
- [ ] 发布 APK 时随附 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`THIRD_PARTY_LICENSES/` 与 `ACKNOWLEDGMENTS.md`（或发布仓库可公开访问）。
- [ ] 增删依赖时同步更新 `ACKNOWLEDGMENTS.md` 与 `THIRD_PARTY_NOTICES.md`，并重新运行依赖许可核对。
- [ ] 为修改文件补充 AGPL §5(a) 显著变更声明（或发布时附统一修改清单并确认满足要求）。
- [ ] 若涉及商业使用 VoxNexus，先完成 Community License 注册并确认营收阈值；超过阈值取得 Enterprise License。
- [ ] 对外公开源码前确认 fork 远端、保留原项目版权与 AGPL-3.0，不创建 Release/Tag，清理隐私信息。
- [x] 应用内保持最小必要展示（版本、离线引擎名称、Powered by VoxNexus），完整许可与鸣谢放入开发文档。
- [x] 完整鸣谢覆盖全部第三方组件（`ACKNOWLEDGMENTS.md` + README 致谢章节）。