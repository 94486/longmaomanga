# 龙猫漫画（LongMaoManga）AI Agent 指南

> 本项目 fork 自 [jedzqer/manga-translator-android](https://github.com/jedzqer/manga-translator-android)（Manga Translator，AGPL-3.0），保留原项目版权与许可声明于 `LICENSE`、`README*.md`、`THIRD_PARTY_NOTICES.md`、`ACKNOWLEDGMENTS.md` 与 `THIRD_PARTY_LICENSES/`。离线分支已移除在线 AI 翻译、在线 OCR、VL 直译及其配置入口，翻译统一走本地 VoxNexus-MT-0.6B；应用内菜单与「关于与鸣谢」页不展示原项目链接、声明或在线服务说明。

## 文档导航

- `README*.md`：四语用户说明、构建步骤与资源准备。
- `ACKNOWLEDGMENTS.md`：第三方组件、版本与链接的完整鸣谢索引。
- `THIRD_PARTY_NOTICES.md`：正式第三方声明与许可文本索引。
- `COMPLIANCE_AUDIT.md`：开源合规审查结论、发布阻断项与整改清单。
- `THIRD_PARTY_LICENSES/`：随仓库保存的许可与声明原文。

## 适用范围

本文面向在本仓库中开发、修复和审查代码的 AI Agent，提供必须遵守的约束、验证方式和高频源码入口。

- 行为细节以现有测试和源码为准。若本文与实现不一致，先确认是文档过期还是代码回归，再同步修正实现、测试或文档，不得静默选择其中一方。
- 开始修改前检查工作区状态；保留用户已有改动。
- 修改范围应紧贴任务。不要借机重构无关模块，也不要把临时实现过程或单次调参记录到本文。

## 项目基线

- Android 应用按业务领域组织为 `library`、`reader`、`translation`、`detection`、`ocr`、`network`、`rendering`、`floating`、`background`、`settings`、`storage`、`offline`、`theming` 等源码模块，共享依赖由 `di/AppContainer.kt` 装配。
- 应用名为「龙猫漫画翻译」（`app_name`），`applicationId` 为 `com.longmaomanga.manga`，namespace 为 `com.manga.translate`；离线翻译引擎为 `assets/models/voxnexus/VoxNexus-MT-0.6B-Q4_0.gguf`。
- Gradle 构建模块以 `settings.gradle.kts` 的实际声明为准；当前注册的构建模块为 `:app`。业务源码模块与 Gradle 子项目须明确区分，不得用构建模块数量概括业务架构。
- JDK 17；Java/Kotlin JVM target 17。
- `compileSdk` / `targetSdk` 37，`minSdk` 24；仅打包 `arm64-v8a`。
- Kotlin、AGP 和依赖版本以 `build.gradle.kts`、`app/build.gradle.kts` 为唯一来源。
- 依赖仓库统一配置在 `settings.gradle.kts`，不得在根或模块构建脚本重复声明。
- Kotlin 源码根目录：`app/src/main/java/com/manga/translate/`，其下按业务领域分包；单元测试位于 `app/src/test/java/com/manga/translate/`。
- Android 资源：`app/src/main/res/`；Manifest：`app/src/main/AndroidManifest.xml`。
- Assets 同时来自 `app/src/main/assets/` 和根目录 `assets/`。

推荐环境变量：

```bash
export ANDROID_HOME=<本机 Android SDK 路径>
export PATH=$PATH:$ANDROID_HOME/platform-tools
```

本机低版本兼容性测试使用 Android 9（API 28、x86_64）模拟器 `manga_api28`。模拟器、系统镜像和 AVD 数据通过本机软链接映射到仓库根目录的 `.android/api28/`（该目录被 git 忽略，不入库）。以下命令在仓库根目录执行：

```bash
api28_sdk="$PWD/.android/api28"
env ANDROID_HOME="$api28_sdk" ANDROID_SDK_ROOT="$api28_sdk" \
  ANDROID_AVD_HOME="$api28_sdk/avd" ANDROID_USER_HOME="$api28_sdk/user" \
  ANDROID_EMULATOR_HOME="$api28_sdk/user" ANDROID_TMP="$api28_sdk/tmp" \
  TMPDIR="$api28_sdk/tmp" "$api28_sdk/emulator/emulator" \
  -avd manga_api28 -port 5556 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader
```

通过 `adb -s emulator-5556 shell getprop sys.boot_completed` 检查启动状态，返回 `1` 后可运行测试。常规 APK 含 arm64-v8a 原生库，涉及原生推理的验证使用 arm64 设备。

嵌字、阅读与导出几何、条漫跨页排版改动可在仓库根目录运行 `./scripts/test-rendering-api28.sh`。脚本使用 Gradle Wrapper 构建独立 QA 包，在只读的 `manga_api28` 实例上运行定向设备测试，结束后关闭该实例。默认使用空闲的 5556 端口，可通过 `API28_PORT` 指定其他空闲偶数端口，通过 `API28_SDK` 指定同结构的模拟器目录。测试结果与模拟器日志保存在启动时输出的目录，失败时额外采集 logcat。该 QA 图形测试包省略 JNI 库，模型推理与 OpenCV 修补仍需使用常规 arm64 包验证。

所有构建操作必须使用 Gradle Wrapper：

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:lint
```

- Kotlin 编译或定向单测至少预留 5 分钟。
- APK、完整单测或 lint 至少预留 10 分钟。
- Debug APK：`app/build/outputs/apk/debug/`；Release APK：`app/build/outputs/apk/release/`；报告：`app/build/reports/`。

## 强制开发约束

### 离线产品与声明边界

- 应用内界面、菜单、关于与鸣谢页与错误提示不得出现原项目名称/链接/声明，也不得引导用户前往已移除的「AI 配置」「API 设置」「OCR 设置」等入口；离线引擎不可用时提示检查完整应用或重启。
- 原项目归属、修改说明与完整第三方许可文档保留在 `LICENSE`、`README*.md`、`THIRD_PARTY_NOTICES.md`、`ACKNOWLEDGMENTS.md`、`THIRD_PARTY_LICENSES/` 与 `COMPLIANCE_AUDIT.md`，不得从仓库文档中删除；应用内「关于与鸣谢」页（`AboutActivity`）展示软件名称、作者（略懂的大龙猫）、仓库地址、离线引擎名称与 “Powered by VoxNexus”，并集中列出所用开源模块名称与许可协议，协议栏显示 MITNC-1.0；不展示原项目链接/名称、修改说明或完整许可正文，也不得把完整许可文本、许可说明页或无关声明塞进应用界面或 APK 资源。仓库根 `LICENSE` 仍保留上游 AGPL-3.0 声明，界面展示调整不得删除或替换兼容文档。单独分发 APK 时需随附仓库中的 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`ACKNOWLEDGMENTS.md` 与 `THIRD_PARTY_LICENSES/`。开源合规以许可证义务为依据做合适展示与开发文档说明，依赖增删需同步更新鸣谢与许可清单，详细清单与整改项见 `COMPLIANCE_AUDIT.md`。
- 不再新增在线 AI/OCR 供应商、提示词编辑、在线更新检查或使用教程入口；翻译统一使用本地 VoxNexus 引擎。

### 用户数据与兼容性

- 修复检测、OCR、渲染或缓存问题时，不得删除、覆盖、隐藏或主动使已有 `*.json` 翻译结果失效。
- 不得仅为强制重新处理而修改 `TranslationStore` 的 metadata 可用性规则、结果版本或缓存兼容判定。
- 已落盘 `*.json` 翻译结果是用户数据，不做缓存有效性校验；文风、语言、模式、供应商、源文件指纹或版本变化不得隐藏、丢弃或自动重译已有结果。只有用户主动重译才替换已有译文；部分结果补填仅处理未译气泡，失败时保留已有内容。metadata（含可选 `styleFingerprint`）只记录产出信息，旧文件缺失新字段仍正常读取。
- OCR 等可重建缓存继续按各自语义维度严格校验，不得将译文结果的直接读取规则扩展到 OCR 缓存。
- 悬浮窗翻译缓存的键与相似度匹配范围统一由 `FloatingCacheScope`（语言 + `providerId` + `modelName` + `promptAsset` + `promptFingerprint`）决定。该缓存启用相似文本匹配，缺失任一维度会导致静默返回错误译文；新增影响译文的维度必须加入 scope 并提升缓存 schema 版本。
- 跨页合并后的 `PageOcrResult` 只存在于内存中，不得落盘。若将来需要持久化，必须先在 `OcrMetadata` 中记录阅读模式，否则普通阅读会读到跨页坐标。
- 必须变更持久化格式时，先说明影响并获得用户同意，同时提供向后兼容、迁移或恢复方案。`cacheDir` 下的可重建缓存（如 `floating_translate_cache.json`）可通过提升版本直接丢弃，不属于用户数据。
- 漫画库页级翻译标记使用 `cache/library_status/` 下可重建的目录快照，先显示缓存，再在打开目录后后台核对译文文件；合集只读取章节摘要。该缓存仅供展示，不能参与译文读取、跳过或重译判定，缺失标记显示待检查。
- 漫画库文件操作统一经 `LibraryRepository`；翻译、OCR、glossary 和进度数据统一经对应 Store，避免在 UI 或 Coordinator 中另写一套文件协议。
- 归档导入统一走 `library/ArchiveReaders.kt`（ZIP/CBZ、RAR/CBR RAR4/RAR5、7z/CB7；先按文件魔数识别、再按扩展名回退，条目按路径自然排序），不支持的密码保护/损坏归档映射为 `ArchivePasswordRequiredException` / `ArchiveInvalidException` 并弹对应文案。RAR 仅使用 Junrar 解压（UnRAR License：只能用于解压，不得用于开发 RAR 兼容压缩器），7z 使用 Apache Commons Compress + XZ，SLF4J 仅保留 NOP 绑定；不得把归档读取细节复制到 Fragment。
- 译后质检统一走 `library/TranslationQualityInspector.kt`：只读 `TranslationStore` / `OcrStore`，把页面归为失败、部分完成、空译文、未翻译、原图已变更，跳过 `manual` 与 `SKIPPED` 页；合集按展平页序并带章节名。质检不得修改任何译文、OCR 或进度文件。

### 多语言与文案

- 用户可见文案不得硬编码在 Kotlin 或布局中，必须写入资源。
- 日常功能和修复至少同步更新基础资源 `app/src/main/res/values/strings.xml`（简体中文）。
- 新增或修改用户可见文案时，必须同步补齐全部四套语言资源（`values-b+zh+Hant`、`values-en`、`values-pt-rBR`、`values-ru`）；只更新简体中文会导致其他界面语言回退。非英语语言资源中与英文逐字相同的长文案属于未翻译缺口，不得引入。
- 新增界面语言时，必须同时接入 `model/AppLanguage.kt`、`res/xml/locales_config.xml`、对应 `values-*` 资源，以及该语言需要的 Prompt 变体。
- 内置提示词维护简体中文与英文两套；`PromptAssetResolver` 按界面语言选择中文或英文模板，目标语言通过 `{{TARGET_LANGUAGE}}` 注入。新增目标语言规则应同时检查两套模板及提示词缓存。
- 原文语种列表必须与实际内置 OCR 模型一致：统一走 `TranslationLanguage.supportedForOcr(true)` / `supportedForFloating(true)`。`KO_TO_ZH` 由 `LocalOcrAvailability.koreanOcrAvailable`（`App.onCreate` 与引擎自检刷新）按可选韩语 OCR 资产是否存在决定；`RU_TO_ZH` 无本地 OCR 引擎，不进入离线选择器；悬浮翻译与漫画库共用同一列表，不得另写排除表。
- 主题仅保留 `ThemeMode.FOLLOW_SYSTEM` / `DARK` / `LIGHT` 三档，应用样式仅 `Theme.MangaTranslator`（`values` 与 `values-night`）。旧偏好 `pastel` / `deep_sea` / `retro` / `custom` 由 `ThemeMode.fromPref` 回落到跟随系统；不得恢复自定义主题运行时、旧主题样式或相关文案。

### 依赖与共享实例

- 项目使用轻量 `di/AppContainer.kt`，不使用完整 DI 框架。
- `Activity`、`Fragment` 和 `Service` 必须通过 `context.appContainer` 获取共享核心依赖，不得各自重复创建 Pipeline、Store、检测器或 OCR 引擎。
- 新增 OCR 调用必须复用 `OcrEngineRegistry` 和 `BubbleTextRecognizer`，不得在业务类直接持有新的 `PPOcrV6SmallRec`、`KoreanOcr` 或文字检测器实例。

## 源码导航

本仓库已建立 CodeGraph 代码图谱（根目录 `.codegraph/`，Kotlin 全量索引，随文件改动自动同步）。定位代码时`优先`查图谱，不要一上来就 grep 或逐个读文件。

- 主入口 `codegraph explore "<符号名或问题>"`：一次返回相关符号的逐行源码、彼此的调用链和受影响范围（blast radius）。配置了 MCP 的 Agent 用等价的 `codegraph_explore` 工具。
- `codegraph query <关键字>` 按名字找符号位置；`codegraph node <符号>` 看单个符号的源码与调用上下游。
- 改动共享契约前用 `codegraph impact <符号>` 确认影响面，`codegraph callers <符号>` 列出全部调用方，`codegraph affected <文件...>` 找出需要跟着跑的测试。
- `codegraph explore` 输出的源码即当前磁盘内容，已展示的文件不需再读一遍。图谱只覆盖代码符号，资源、Prompt asset 等非代码文件仍需直接查看。
- 图谱是本地派生数据，不进版本库；新克隆的工作副本执行一次 `codegraph init` 即可，无需手动重建或提交。

下表是按领域的高频入口，用于确定探索起点；具体调用关系查图谱，不在本文展开。以下路径均相对于 `app/src/main/java/com/manga/translate/`：

| 领域 | 入口与关键文件 |
|---|---|
| 应用入口 | `app/MangaTranslateApp.kt`、`app/MainActivity.kt`、`di/AppContainer.kt` |
| 漫画库 | `library/LibraryFragment.kt`、`LibraryViewModel.kt`、`LibraryPageLoader.kt`、`LibraryRepository.kt`、`LibraryImportExportCoordinator.kt`、`LibraryPreferencesGateway.kt` |
| 阅读 | `reader/ReadingFragment.kt`、`ReadingSessionViewModel.kt`、`ReadingPageTransitionController.kt`、`ReadingBitmapDecoder.kt`、`WebtoonReadingAdapter.kt` |
| 翻译主流程 | `translation/TranslationPipeline.kt`、`FolderTranslationCoordinator.kt`、`TextBubbleTranslationCoordinator.kt` |
| 页面检测 | `detection/PageRegionDetector.kt`、`BubbleDetector.kt`、`TextBlockMerger.kt` |
| OCR | `ocr/OcrSharedTools.kt`、`OcrEngine.kt`、`PPOcrV6SmallRec.kt`、`KoreanOcr.kt`、`EnglishLineDetector.kt` |
| 网络与模型协议 | `network/LlmClient.kt`、`LlmContracts.kt`、`model/ApiFormat.kt`、`OcrApiFormat.kt` |
| 气泡渲染 | `rendering/BubbleRenderer.kt`、`BubbleShapePaths.kt`、`BubbleTextScaling.kt`、`VerticalTextLayout.kt`、`VerticalTextRenderer.kt` |
| 悬浮窗 | `floating/FloatingBallOverlayService.kt`、`FloatingDetectionOverlayView.kt`、`FloatingEmptyBubbleCoordinator.kt`、`ProjectionCaptureSession.kt` |
| 悬浮翻译协调 | `translation/FloatingBubbleTranslationCoordinator.kt` |
| 后台任务 | `background/TranslationKeepAliveService.kt`、`ServiceLibraryUiCallbacks.kt`、`library/LibraryUiBridge.kt` |
| 设置 | `settings/ui/SettingsFragment.kt`、`settings/ui/AboutActivity.kt`、`settings/SettingsStore.kt` 及同目录各领域 Store |
| 持久化 | `storage/TranslationStore.kt`、`OcrStore.kt`、`GlossaryStore.kt`、`TranslationProgressStore.kt`、`TranslationTaskPersistence.kt` |
| 平台能力 | `platform/AppLogger.kt`、`PromptAssetResolver.kt`、`ModelErrorDialogs.kt`、`ErrorDialogFormatter.kt`、`PerformanceTrace.kt`、`RequestPerfTrace.kt` |

## 核心行为契约

> 离线边界：当前产品默认路径为本地检测、PP-OCRv6 与 VoxNexus 翻译，界面不暴露供应商、VL 或云端 OCR 配置。以下涉及 LLM 请求、整页直译（VL）、在线 OCR、模型目录、提示词编辑与网络重试的条目，描述仓库保留的兼容层和测试契约；修改共享组件时仍需遵守，但不得据此恢复在线配置入口。

### 翻译与结构化响应

- `TranslationPipeline` 是单页翻译主入口，负责缓存检查、区域检测、OCR 或 VL、LLM 翻译及结果落盘。逐页、全文、文件夹和合集翻译不得绕开它另拼主流程。
- 文本气泡统一经 `TextBubbleTranslationCoordinator`，协议为 `items[{id,text}] -> items[{id,translation}]`。
- 响应 ID 集合必须与请求完全一致。重复 ID、额外 ID 或缺失 ID 均为 `LlmResponseException`；不得将其静默丢弃或留空。
- 译文字段只接受 `translation`、`translated_text` 或 `translatedText`，不得把输入侧 `text` 当作译文。
- 译文与 OCR 原文相同是合法结果。无意义气泡仍必须返回对应 ID 和空译文；完整响应中的空译文表示移除该气泡。
- 调整上述协议、glossary 回传或错误分类时，必须同步检查 `LlmClient`、`TextBubbleTranslationCoordinator` 及其单元测试。

### 纯文本预算

- `translation/TextRequestBudget.kt` 是独立预算与有序分批组件，使用模型能力快照、完整序列化输入、输出及推理预留和安全余量；默认 UTF-8 字节保守估算不是服务端精确 token 计数。使用契约以 `TextRequestBudget.kt` 及其单元测试为准。
- 一张图片的全部文字作为不可拆单元；上下文超限或输出截断只能按完整图片边界缩小批次，单页失败不得截断原文。组件只规划批次，实际请求接入须共享原重试预算并严格验证完整响应后提交。

### 翻译供应商与 glossary

- 文字翻译使用选定的主模型，VL 使用指定视觉模型或跟随主模型。启动 VL 时检查实际模型的视觉输入能力，未确认支持时关闭 VL 并提醒用户。
- 自定义请求参数随所属供应商应用，参数键不可重复。
- 并发逐页翻译使用 glossary 快照，成功后串行合并。关闭译名处理时仍可读取已有 `glossary.json` 作为上下文，但不得提取、合并或写入新译名；文字请求必须将开关传至请求构造层，关闭时明确要求 `glossary_used` 为空对象。
- VL 整页直译由共享 `VlPageTranslationCoordinator` 处理：漫画库可按文件夹或集合选择完整画面或仅气泡：完整画面保留原图并标注 ID，仅气泡使用白底蒙版着色标注；悬浮窗和 API OCR 仍使用白底蒙版。默认每页或长图检测分块发送一次结构化图片请求；合并设置大于 1 时，漫画库按页序将多页及其检测分块作为独立图片合并发送，ID 按图片顺序在请求内连续编号，响应拆回各页原始 ID 与几何。合并请求受 AI 并发数限制，超时按实际发送的图片（页及其检测分块）数扩展，逐张编码后释放位图；已有结果仍直接读取，部分结果单独补填。文本块优先编号，无文本块气泡单独编号；响应 ID 必须与请求完全一致。回填时同一气泡内的非空文字块译文合并到父气泡的坐标与蒙版，游离文字保持文字块几何；误检与纯拟声词返回空译文并过滤。漫画库沿用译名处理开关，开启时使用 glossary 快照并在成功后串行合并，关闭时只读已有译名。悬浮窗暂不处理译名；携带译名上下文或启用译名提取的图片请求不得复用悬浮窗图片缓存。全文速译不接入 VL。
- 多页气泡合并仅合并 AI 请求，不拼接图片或改写页内坐标；由 `TranslationPipeline.translatePagesWithGlossary()` 分配请求级唯一 ID 并拆回逐页结果。合并后的请求受 AI 并发数限制，超时按实际含文字页数扩展；已有部分译文仍走补填流程，已有缓存不因合并页数变化而失效。普通阅读模式使用有界、保持页序的 OCR 队列，凑批后即可发送并继续准备后续页面；不得将该流水线直接套用于条漫或全文速译。
- 全文速译按有界窗口依次完成 OCR、译名提取和翻译落盘，译名请求按 token 预算装入完整页面文本并沿用已累积的译名；不得恢复为整文件夹 OCR 结果常驻或一次性全文译名请求。条漫窗口须保留相邻页衔接，跨页合并结果仍只存在于内存。
- 剧情概览与译名提取的在线兼容路径：离线接线通过 `FolderTranslationCoordinator` 将 `onlineExtractionEnabled` 设为 `false`，`FolderTranslationGlossary.extractWindow()` 只把当前窗口页面标记为已处理并返回 `false`，不调用模型生成译名或更新 `synopsis.json`；界面不得暴露对应入口。保留的 `extractWindowOnline()` 遵循按完整页预算滚动更新、提示词压缩关键事件与人物关系、最多 6000 字符的契约；概览按目标语言隔离保存于 `synopsis.json`（旧文件缺失时从空概览开始），分析响应必须返回字符串 `synopsis`，缺失或类型错误按无效响应报错。概览不修改用户译文或 glossary 结构。
- 全文速译固定启用译名处理（离线模式只沿用已有译名表，不提取新译名）；`CrossPageBubbleMerger` 只用于 `WEBTOON_SCROLL`，普通横向阅读不得执行跨页气泡合并。
- 条漫模式下，相邻两页在接缝附近有区域时，先由 `TranslationPipeline.repairPageSeam()` 在拼接视图（`StitchedBitmapCropSource`）上对接缝上下各 0.25 倍页宽的条带重新检测一次（`PageRegionDetector.detectSeamBubbles()`），只保留跨越接缝且未被条带边缘截断的气泡并整体 OCR，替换两页上的残片后再执行 `CrossPageBubbleMerger`。修复结果与跨页合并一样只存在于内存，不写入 OCR 缓存；修复失败时保留原逐页结果。

- AI 请求设置仅提供并发数和每次请求合并页数（1–500）。VL 实际合并最多 50 页，超过时按 50 页处理。处理窗口按应用堆容量与余量自动估算，并至少容纳当前模式实际使用的合并页数，每个窗口重新计算；旧的手动处理页数偏好不再读取。普通翻译、全文速译、条漫和 VL 均受窗口约束，条漫额外保留一页衔接；这不是 native/GPU 内存的精确预算，文本请求还受模型预算约束。

### 检测与 OCR

- `PageRegionDetector` 是主翻译与悬浮窗共享的页面区域入口，固定使用双标签模型同时检测普通气泡和游离文字，不提供检测模式切换。
- 普通气泡来自 `BubbleDetector`，标记为 `BubbleSource.BUBBLE_DETECTOR`；当前双标签分割模型类别 0 为气泡、类别 1 为文字，气泡提供 `maskContour`。文字类别覆盖气泡内外，VL 内存检测结果保留全部文本蒙板和实际检测分块；普通 OCR 页面层过滤归属于气泡的文字块后，其余文字块标记为 `BubbleSource.TEXT_DETECTOR`，不得作为 OCR 行框复用。页面检测统一使用 TFLite，Paddle 仅保留 OCR 阶段按需行检测；`TextBlockMerger` 保留为行框工具。
- `BubbleDetector` 持有共享 LiteRT GPU / CPU 会话，推理与关闭必须串行；`PageRegionDetector.releaseLoadedDetectors()` 负责释放。模型 assets 使用不压缩的 `.tflite` 以支持映射加载。 GPU CompiledModel 的创建、推理和释放必须在同一专用线程执行；不支持 GPU 或 GPU 初始化、推理失败时回退 CPU，并重试当前图片。
- 云端 OCR 区域处理使用有界 worker，裁剪、编码、请求到图片释放的整个生命周期受并发约束，同时保留共享网络限流；不得为每个区域一次性启动持有图片的等待任务。
- 漫画库页面 API OCR 与本地 OCR 的批量 API 补充复用 VL 的白底蒙版、着色和 ID 标注，按检测结果中的实际分块发送结构化请求；每个待识别区域只分配到一个块，跨块区域完整保留，响应 ID 必须与当前块一致，结果恢复原页 ID 与几何。任一块失败不得保存本次 OCR 缓存。
- 长图分块、坐标映射、去重阈值和模型输入细节属于检测模块，不得复制到 Pipeline 或悬浮窗 Service。
- 本地 OCR 的语言路由、裁剪、行识别和 API fallback 统一在 `OcrSharedTools.kt` 调整。除韩语专用模型和俄语 API OCR 外，本地文字识别与行检测使用 PP-OCRv6 LiteRT GPU FP32，GPU 初始化或推理失败时回退 CPU 并重试当前输入；创建、推理和释放在同一专用线程执行。识别按行宽选择 320/640/960 模型并按需加载，超宽行完整缩放到 960，CTC 字典使用 `characters.json` 的原始索引。识别引擎由 `OcrEngineRegistry` 共享。日文行检测比较原方向与旋转方向，选中的行框必须映射回原裁剪坐标。
- AI OCR 补充模式在本地行过滤前检查识别置信度，对低置信度区域发送整块裁剪图；手动框选默认 API OCR 为独立开关，阅读页与悬浮窗共用识别路由。补充请求失败不得保存本次 OCR 缓存；补充模式及 API 配置计入 OCR 缓存匹配，已有翻译结果仍直接读取。

### 阅读与渲染

- 文件夹「一键嵌字」处理有译文的游离文字及有有效轮廓的检测气泡。条漫跨页气泡在相邻原图的拼接区域统一嵌字；只有矩形的跨页检测气泡直接按游离文字流程修补，气泡类型与译文排版仍按原记录处理。游离文字的蒙版识别、修补和显示范围跟随游离气泡大小调整。普通气泡按普通气泡回缩参数缩放真实轮廓，限制底色分析、笔画识别、取色和修补范围。白底黑字沿用普通绘制；白底特殊字色或描边只提取样式；复杂背景及游离文字用文字蒙版和 OpenCV FSR FAST 修补。阅读器和导出共用修补补丁、译文字色与描边；编辑时移动或缩放只预览位置，确认保存后弹窗等待变更区域按最终坐标生成补丁。文件夹嵌字由后台翻译服务执行并报告进度，成功启用后已打开的阅读页同步刷新。

- 阅读器和导出共用 `FreeTextInpaint`。启用「自动适配背景」时，对游离文字和手动框当前位置的原图裁片生成笔画蒙版并用 Telea 修补。大范围选区复用共享文字行检测器，只修补落在文字行内的完整笔画，保留延伸到行外的轮廓。修补层和译文字形衬底沿用背景透明度。衬底从修补后的局部画面缩采样并做高斯模糊；等待修补或修补失败时使用原图取色并加宽字形衬底，取色前按译文字色提供对比衬底。阅读器在观看和编辑时后台生成补丁，裁切在气泡路径内显示。新建、移动或调整大小后按当前区域重新计算。

- PDF 导入优先直接提取完整单图页；无法直提的超长竖页按横向清晰度确定渲染比例，顺序渲染为有界高度的独立图片。每片渲染单独打开并关闭 PdfRenderer.Page，在编码前释放页级原图解码缓存，文档继续复用；不得跨片持有页面导致 native 缓存累积。内存预估只读图片结构及变换，按单片涉及的原图解码、目标位图、编码和文档余量估算新增工作内存；直拷 JPEG 不按整图解码计费。该预估不是进程 PSS 的精确值或上限。分片共享页面变换并保持顺序，已有导入文件及译文不自动替换。
- 阅读页面通过普通 `ImageView` 显示整图解码结果，优先使用 `ARGB_8888`；长图和高分辨率页面同样按尺寸与像素预算采样，不返回无内容的占位 drawable。图片矩阵、滚动和缩放手势由阅读层统一管理，显示坐标与源图坐标按实际采样尺寸映射。
- 条漫长图按源图坐标拆为高度受限的阅读片段，独立区域解码；不得用极高 View 承载整页。译文保留原页坐标并在片段边界裁切，阅读位置仍按原页记录。缩放和平移由条漫列表统一处理，不得各片段独立缩放；进入编辑时恢复原始比例。已交给 View 的位图在缓存淘汰时不得主动回收，以免硬件绘制仍引用它。
- 普通气泡设置作用于阅读页、条漫页和导出；悬浮窗气泡设置只作用于 overlay。两套大小、透明度、形状和文字密度设置不得串用。
- 悬浮窗检测 overlay 是全屏的不可信窗口。Android 12 起窗口 alpha 高于 0.8 时，即使带 `FLAG_NOT_TOUCHABLE` 也会丢弃下层应用的触摸，所以窗口 alpha、可触摸性与手势接管统一由 `DetectionOverlayWindowPolicy` 按 `FloatingOverlayMode`（`FloatingTranslateApiSettings.overlayMode`）决定，不得在 Service 中另写 flags 或 alpha。半透明穿透模式 alpha 固定 0.8；不透明模式仅在有气泡或编辑时 alpha 1.0 并拦截触摸，此时 `FloatingScreenTapDetector` 把单击、双击和长按映射为悬浮球手势配置，目前只执行清屏。不透明模式要求至少一个悬浮球手势为清屏：设置弹窗拒绝保存不满足的组合，导入的不满足配置由 `FloatingTranslateApiSettings.effectiveOverlayMode()` 回退半透明。
- 普通气泡横竖排版在文件夹或集合的阅读设置中配置，集合内章节共用；阅读和导出使用同一设置，新方向偏好默认自动，不读取旧方向设置。阅读和导出按统一参考页宽计算气泡文字区域及排版，再映射到显示或输出尺寸。自动模式按译文的文字体系、气泡可用尺寸和实测字号逐泡选择方向；空间紧张时优先保留可读字号，允许增加行列。横排和竖排均为逐气泡可回退的偏好，比较方向时使用未应用文字填充比例的字号。悬浮窗在启动确认中选择并单独保存。仅简繁中文翻译目标开放方向选择，其他目标锁定自动；竖排只适用于以汉字、假名为主的译文。
- 全局字体由 `BubbleFontResolver` 管理，普通渲染与悬浮窗共用；上传字体持久化在应用私有 `custom_fonts` 目录。
- 普通气泡、游离文字气泡和悬浮窗气泡的文字填充比例独立保存，范围为 20%–100%，默认 100%。比例缩放自动适配后的字号，不改变气泡几何；横排、竖排、阅读与导出共用该规则，手动框使用普通气泡比例。
- `BubbleTextScaling` 和竖排布局是共享算法。修改排版、路径缩放或密度规则时，必须检查 `BubbleRenderer`、`FloatingTranslationView`、`FloatingDetectionOverlayView` 以及对应测试。
- `BubbleSource.TEXT_DETECTOR` 才是普通模式中的游离文字框；用户手动框继续按普通气泡参数处理。

### 后台任务

- `LibraryFragment` 只提交任务描述；`TranslationKeepAliveService` 持有任务 `CoroutineScope` / `Job`，是文件夹、合集和批量翻译的实际执行宿主。
- 翻译任务通过 `PendingTranslationTasks` 在同进程中一次性交接，启动 Service 的 Intent 只携带任务 ID，不得携带整批图片路径或任务 JSON，避免超过 Binder 事务大小限制。进程死亡后交接任务自然失效，不从持久化描述恢复。
- `FolderTranslationCoordinator` 负责编排并返回任务，不得自行启动或停止保活 Service。
- `TranslationTaskPersistence` 同时保存 `active_task`（供同进程管理与异常清理）与 `resumable_task`（最近一次翻译任务，供用户手动续跑，`typeset` 任务不覆盖它）。`clear()` 只清 `active_task`；`clearResumable()` 清续跑记录。应用冷启动、崩溃处理与 Service `onDestroy` 只清 `active_task`，绝不自动续跑；只有 Service 确认任务成功完成（终态非取消/失败且非嵌字任务）才清除 `resumable_task`。
- 取消、失败或进程重启后，书库顶部「继续上次翻译」卡片从 `resumable_task` 读取并一键提交给 `TranslationKeepAliveService.startTranslationTask()`；`resumableDescriptor()` 必须剔除已不存在的文件夹/图片并把 `force` 改为 `false`，使已有 `*.json` / `*.ocr.json` 被直接复用、只补未完成页面；取消/继续/忽略都必须在书库中可见并更新卡片。翻译任务进入终态时，书库列表需对本次任务涉及的文件夹（及所属合集）重新核对译文文件并刷新仅用于展示的文件夹状态缓存，使徽标无需打开详情即可更新。
- Service 的任务展示快照由 `GlobalTaskProgressStore` 提供，`LibraryUiBridge` / `ServiceLibraryUiCallbacks` 仅适配瞬时 UI 操作和待确认错误；不得让后台任务直接持有 Fragment/View 引用。
- 任务展示状态统一由 `GlobalTaskProgressStore` 的只读 `StateFlow` 提供；Service 接收任务时分配 taskId，Coordinator 仅通过绑定该 ID 的 `TaskProgressWriter` 更新快照。旧任务回调不能更新新任务，同任务完成、取消和失败的首个终态不可被后续进度或终态覆盖；`running` 由 Service 在清理完成后释放。
- 页面按视图生命周期在主线程收集快照并合并积压进度，完成或清除状态不得被排队中的旧进度覆盖。`LibraryUiBridge` 不维护第二套任务进度，负责带任务 ID 校验的瞬时 UI 操作及待确认错误/决策；无人订阅和视图重建不能丢失未确认错误，决策确认必须幂等，超时或取消清除模型决策。
- 书架列表、目录、筛选和选择状态由 `LibraryViewModel` 管理，目录加载复用 `LibraryPageLoader`；阅读目录、图片列表、页索引与模式由 `ReadingSessionViewModel` 一次发布一致快照。ViewModel 不持有 Fragment、View 或 Activity，SavedStateHandle 只保存轻量恢复信息。状态写入入口和恢复来源以这两个 ViewModel 及相关测试为准。

### 网络请求

- 文字、图片、OCR 和模型列表请求统一由 `LlmClient` 通过 OkHttp 执行；超时、取消、请求头和重试策略不得散落到 Coordinator。
- 主 AI 请求的连接超时独立于页数；按含文字页数扩展的单次超时必须封顶（VL 多页合并按实际发送的图片分块数扩展），网络重试、模型响应重试及退避共享有上限的总预算。预算耗尽不得重新获取预算继续重试，取消必须覆盖响应体读取；OCR 使用所选模型供应商的超时设置。
- Android 17（API 37）及以上连接局域网 AI / OCR 服务需要 `ACCESS_LOCAL_NETWORK` 运行时权限，通过设置页授权入口申请；HTTP 地址兼容性由 `res/xml/network_security_config.xml` 管理。
- OpenAI 兼容地址：已以 `/chat/completions` 结尾则原样使用，否则直接追加该路径；不得自动插入 `/v1`。
- OpenAI Responses 地址同理追加 `/responses`；两种 OpenAI 格式的模型列表地址追加 `/models`。
- `OPENAI_RESPONSES` 用 `model`、`input` 和可选 `instructions`，响应优先读 `output_text`，再解析 `output[].content[].text`。
- API OCR 独立选择已保存且支持视觉的模型，按该模型所属供应商的协议、连接、超时及重试配置发送请求。
- 主 AI 自动重试次数来自 `SettingsStore`；可重试范围由 `LlmClient` 统一判断，包括网络错误、超时、HTTP 408/429/5xx 和明确的暂时不可用响应。

### 设置与持久化

- 引擎自检与预热统一在 `offline/OfflineEngineSelfCheck.kt`：`check()` 只读检查检测模型、OCR 模型与字符表、翻译模型、原生库（含 `libggml-cpu-android*`）及可选韩语 OCR，不加载大模型；`warmUp()` 用互斥锁串行执行模型解包并按当前悬浮翻译语种预启动 VoxNexus worker，低内存设备只解包不预启动。应用启动后台调用 `warmUp()`，设置页「翻译与悬浮 → 离线引擎自检」展示分项结果并可手动预热。
- `SettingsStore` 是设置访问门面；新增设置应归入 `ApiSettingsStore`、`OcrSettingsStore`、`RenderSettingsStore`、`AppSettingsStore`、`LlmParameterStore` 或 `ProviderProfileStore`，不得继续膨胀 UI 层持久化逻辑。
- 文件夹级设置、标签、排序和阅读方式统一经 `LibraryPreferencesGateway`。
- 文件夹及集合文风由 `LibraryPreferencesGateway` 管理，默认跟随全局；集合内章节共用集合设置。专属空字符串表示不附加文风要求，不能当作跟随全局。实际文风随请求传递，禁止临时修改全局文风实现覆盖。
- 模型上下文能力通过 `SettingsStore.loadModelContextSettings()` 读取，按供应商 profile、endpoint、接口格式、模型和 providerId 隔离。最大输入、最大输出及总上下文可分别留空，缺失表示未知，上限由服务端执行。AI 参数中的单次请求输出上限与模型能力独立，留空时请求省略该字段，采样和思考未配置时沿用模型默认。文本请求按已知上限预检实际序列化 Payload，内部输出估算用于分批。结构化翻译及全文译名提取以整页为不可拆单元，确认截断或上下文溢出后按完整页面缩批。模型能力、提示词和请求参数按逻辑操作冻结，网络与响应重试共享截止时间和调用上限。
- `AiModelCatalogStore` 管理供应商、原始模型 ID、可编辑的视觉与思考能力、实际参数和三种角色选择，并导入旧偏好及 `files/ai_provider_profiles.json`。供应商域名前缀只用于显示。Models.dev 目录只在新增模型时提供预填值；缺失能力保留未知。
- 设置弹窗默认对齐 `dialog_ocr_settings.xml`：滚动容器关闭 padding 裁剪，内容边距和控件节奏复用现有布局资源；不要为单个弹窗另建一套视觉规则。

## 数据位置

漫画库位于 `getExternalFilesDir()/manga_library/`。

| 数据 | 负责组件 |
|---|---|
| `*.json` 翻译结果 | `TranslationStore` |
| `*.ocr.json` OCR 缓存 | `OcrStore` |
| `glossary.json` | `GlossaryStore` |
| `synopsis.json` / `synopsis_<目标语言>.json` 剧情概览 | `SynopsisStore`（离线模式不提取或更新，仅保留兼容读取） |
| `.extract-state.json` | `ExtractStateStore` |
| 页级任务进度 | `TranslationProgressStore` |
| `cache/floating_translate_cache.json` | `FloatingTranslationCacheStore`；清除应用缓存即可删除 |
| `files/ai_provider_profiles.json` | `ProviderProfileStore` |
| 应用备份包（ZIP） | `AppBackupManager`；可独立选择漫画和译文（含库偏好、阅读进度）与软件配置（含 AI profile、自定义字体），沿用 v2 格式；备份格式与兼容逻辑以 `AppBackupManager.kt` 及对应测试为准 |
| 当前后台任务描述与可续跑记录 | `TranslationTaskPersistence`（`active_task` 仅同进程有效；`resumable_task` 供用户手动续跑） |
| 阅读进度 | `ReadingProgressStore` |

Prompt 位于 `assets/prompts/`，基础文件包括 `llm_prompts.json`、`llm_prompts_abstract.json`、`llm_prompts_FullTrans.json`、`float_llm_prompts.json`、`vl_bubble_prompts.json`、`vl_page_prompts.json` 和 `ocr_prompts.json`。加载时必须通过 `PromptAssetResolver` 处理语言变体。自定义提示词由 `CustomPromptStore` 按界面语言与模式保存在设置偏好中，请求构造通过该 Store 读取覆盖内容，未配置时读取内置资源。内置提示词以 `_说明` 字段按模式提供说明，编辑器直接展示，导出保留文档自身的说明，不另行注入。导入使用严格 JSON 校验，兼容缺失说明的旧文件；说明不参与协议占位符校验、保存的有效指令或缓存指纹，不得发送给模型。自定义提示词窗口支持当前界面语言全部模式的 ZIP 提示词包；根目录使用各模式基础 JSON 文件名，导出包含草稿，导入须完整校验全部模式后一次性保存，仅覆盖当前语言。自定义提示词指纹计入悬浮缓存 scope 及使用 API 的 OCR 缓存，不影响已有译文的直接读取规则。

- 内置翻译提示词在 `example_messages` 开头用用户询问和助手回复传递文风。请求组装在助手回复原位替换 `{{STYLE_HINT}}`，保留 JSON 中的消息角色和顺序，并将当前输入放在最后一条用户消息中。设置为空时，回复中的内置说明要求沿用原文语气。

## 验证要求

- 文档或纯注释：检查 diff、路径和命令是否真实存在。
- Kotlin 小改动：至少运行 `./gradlew :app:compileDebugKotlin`。
- 有对应测试的逻辑改动：运行相关定向测试；共享契约、Store、Pipeline、网络或渲染算法改动应运行 `./gradlew :app:testDebugUnitTest`。
- 资源、Manifest、依赖、打包或跨模块行为：运行 `./gradlew :app:assembleDebug`；发布相关改动再检查 release 构建。
- UI 改动必须检查窄屏、长文案、滚动、深浅主题和关键交互，不得只以编译通过作为完成标准。
- 无法运行要求的验证时，交付说明中必须明确未验证项和原因。

可按类定向运行 Robolectric/JUnit 测试，例如：

```bash
./gradlew :app:testDebugUnitTest --tests 'com.manga.translate.TextBubbleTranslationCoordinatorTest'
```

## 日志与排查

- 日志入口为 `platform/AppLogger.kt`；日志优先写外部私有目录上级的 `log/`，回退到 `files/logs/`。
- 性能基线通过 `PerformanceTrace`（分阶段耗时 + `attribute()` 页面上下文）和 `RequestPerfTrace`（每请求重试次数、各次尝试的 HTTP 状态、耗时）以日志形式输出，两者共用 `loadModelIoLogging()` 开关，默认关闭。关闭时不采样时钟、不产生日志行。
- 新增性能埋点应复用这两个类，不要在业务代码里另写计时与日志拼接；耗时数值属于一次性测量结果，不得记录到本文。
- 普通日志通过有界队列在后台串行格式化、聚合并写入文件和 logcat，不得在调用线程等待写盘或强制刷盘；队列溢出必须记录丢弃数量。重复错误保留首次堆栈并定时输出计数摘要，致命异常绕过队列和聚合，同步写入并强制刷盘。
- Java/Kotlin 未捕获异常会写 `crash_latest.log`；ONNX 等 native 崩溃不会进入 Java handler，使用 `adb logcat` 或 tombstone 排查。
- 翻译问题依次检查 `TranslationPipeline`、`TextBubbleTranslationCoordinator`、`LlmClient` 和对应 `*.json` / `*.ocr.json`。
- 翻译供应商问题检查 `SettingsStore.load()`、`TranslationPipeline` 和 `FolderTranslationCoordinator`。
- OCR/区域问题检查 `OcrSharedTools`、`PageRegionDetector`、模型加载日志与坐标映射；不要先改缓存兼容规则。
- 后台任务问题检查 `TranslationKeepAliveService`、`FolderTranslationCoordinator`、`TranslationTaskPersistence` 和 `LibraryUiBridge`。

## 文档维护

- 现状类文档（包括本文、README 和架构说明）只记录当前有效的实现、约束与使用方式，不记录修改过程、阶段回顾、前后对比或已废弃方案。实现变化时直接改写或删除过时描述，不追加“原先／本次改为／已完成”等过程记录；变更历史由版本控制和发布说明承载。开发计划只保留尚待执行的事项，完成后同步更新相关现状文档并移除对应计划，不累积完成日志。
- 本离线 fork 不包含在线更新检查、使用教程入口或更新链接来源设置；应用版本信息只读取本地构建配置。
- 新增模块、资源类型、持久化格式或跨模块行为约束时更新本文；普通实现调整只需更新源码和测试。
- 本文只保留当前有效的稳定约束和定位信息。具体阈值、模型尺寸和完整偏好键以源码与测试为准；版本迁移历史及一次性排查记录放在提交说明、发布说明或专门的历史记录中，不混入现状文档。兼容和恢复说明只保留当前仍适用的规则。
