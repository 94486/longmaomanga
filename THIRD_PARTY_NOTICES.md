# Third-Party Notices — LongMaoManga Offline Fork

> 更新日期：2026-12-29  
> 适用范围：本仓库源码、文档与构建出的 Android 安装包（`applicationId`：`com.longmaomanga.manga`）。

## 原项目声明

- 本项目 fork 自 **Manga Translator**（Android），原项目仓库：<https://github.com/jedzqer/manga-translator-android>，作者：**jedzqer**。
- 原项目与本修改版均按 **GNU AGPL-3.0** 发布；根目录 `LICENSE` 完整保留原项目的版权声明（`Copyright (C) 2026 jedzqer`）与许可证全文。
- 本项目与上游项目的区别：移除在线 AI 翻译、在线 OCR、VL 整页直译及其配置入口；接入本地 VoxNexus-MT-0.6B 离线翻译引擎与本地 OCR；重做界面、阅读、设置、悬浮翻译/悬浮球交互；补充离线资源与第三方许可文档。

## 修改声明（AGPL-3.0 §5(a)）

- **修改版本**：LongMaoManga Offline Fork（龙猫漫画翻译离线版，版本 `0.1.8-offline`）。
- **修改日期**：2026-12-29。功能修改持续记录于版本控制历史。
- **修改性质**：对原项目的衍生修改，不是原项目官方发布版本。修改文件保留在原仓库路径中，具体变更可通过版本控制历史 diff 查阅。
- 对外分发修改版或通过网络提供本应用服务时，应按 AGPL-3.0 提供完整对应源码、保留原项目版权声明与 `LICENSE`，并随附本文件及相关许可文本。

## 应用内展示边界

- 应用内「关于与鸣谢」页集中展示软件名称、作者、仓库地址、离线翻译引擎名称与许可要求的 **“Powered by VoxNexus”**，以及所用第三方开源模块名称与许可协议列表（界面协议栏按产品要求显示 **MITNC-1.0**）；不展示原项目链接/名称、修改说明或完整第三方许可正文，也不提供额外许可说明页。
- 完整的原项目归属、修改说明、第三方依赖清单与许可证文本统一保存在仓库开发文档中：`LICENSE`、`README*.md`、`THIRD_PARTY_NOTICES.md`、`THIRD_PARTY_LICENSES/` 与 `COMPLIANCE_AUDIT.md`。
- 应用 APK 中仅内置 `assets/licenses/opencv-fsr.txt` 与 `assets/models/typesetting/LICENSE`（分别对应随原生库分发的 OpenCV FSR 许可声明和 Comic Text Mask 模型许可声明）；VoxNexus 等完整许可文档不再打入应用界面或 APK 资源。**单独分发 APK 时，请将本文件、`LICENSE`、`ACKNOWLEDGMENTS.md` 与 `THIRD_PARTY_LICENSES/` 随安装包一并提供**，以满足 VoxNexus §5.1(a)、Apache-2.0、MIT、BSD 等许可的附随义务。

## 离线翻译引擎与模型

- **VoxNexus-MT-0.6B-Q4_0**（`assets/models/voxnexus/VoxNexus-MT-0.6B-Q4_0.gguf`）
  - 来源：VoxNexus MT 0.6B（T5Gemma 2，33 语言），<https://huggingface.co/VoxNexus/VoxNexus-MT-0.6B-GGUF>
  - 许可证：**VoxNexus MT Community License 1.0 + Gemma Terms of Use**。这不是 OSI 认可的开源许可证：
    - 非商业使用与评估免费；商业使用须满足年营收（含关联方）不超过 USD 1,000,000，并在首次商业使用前完成注册（<https://voxnexus.ai/community-license/register> 或模型 Hugging Face 仓库的 access request）。
    - 超过营收阈值需 Enterprise License（`partner@voxnexus.ai`）。
    - 商业使用时须在网站、产品 UI、产品文档、「关于」页或公开发布材料中至少一处显著展示 “Powered by VoxNexus”（§5.2）；本应用在「关于与鸣谢」页与仓库文档中展示。
    - 分发模型或其集成产品时须随附 Agreement 与 Gemma Terms 副本，并原样保留 VoxNexus 提供的 NOTICE（§5.1(a)(b)）。
  - 完整原文：`THIRD_PARTY_LICENSES/voxnexus-mt/VoxNexus-LICENSE`、`VoxNexus-GEMMA_TERMS`、`VoxNexus-NOTICE`。
- **VoxNexus Native Libraries**（`app/src/main/jniLibs/arm64-v8a/libvoxnexus_cli.so`、`libvoxnexus-mt.so`、`libllama.so`、`libggml*.so`）
  - 来源：VoxNexus MT v0.1.3 android-arm64-v8a 官方包（CLI 入口改名 `libvoxnexus_cli.so`）
  - 许可证：MIT License（`THIRD_PARTY_LICENSES/voxnexus-mt/ENGINE-LICENSE`，包含 ggml/llama.cpp 与 VoxNexus 版权声明）。
- **LLVM libc++**（`app/src/main/jniLibs/arm64-v8a/libc++_shared.so`）
  - 许可证：Apache License 2.0 with LLVM Exceptions；文本见 `THIRD_PARTY_LICENSES/Apache-2.0.txt` 与 LLVM 例外说明。

## 检测与本地 OCR 模型

- **双标签气泡/文字分割模型**（`assets/models/detection/mixed-dual-s-e5_float16.tflite`）
  - 基于 Ultralytics YOLO26s-seg 训练（<https://github.com/ultralytics/ultralytics>），模型沿用 **AGPL-3.0**，与本项目整体许可兼容；随仓库提供。
- **PP-OCRv6 Small LiteRT**（`assets/models/detection/ppocrv6_small_det_640_fp32.tflite`、`assets/models/ocr/ppocrv6_small_rec_{320,640,960}_fp32.tflite`、`assets/models/ocr/characters.json`）
  - 来源：`litert-community/PP-OCRv6-Small-LiteRT`（上游 PaddleOCR），<https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT>
  - 许可证：Apache License 2.0。
- **可选韩文 OCR 模型**（`korean_PP-OCRv5_mobile_rec.onnx` 与字典）
  - 来源：`PaddlePaddle/korean_PP-OCRv5_mobile_rec_onnx`，<https://huggingface.co/PaddlePaddle/korean_PP-OCRv5_mobile_rec_onnx>
  - 许可证：Apache License 2.0。当前构建包未内置，补齐资源后可使用韩文原文。
- **Comic Text Mask 文字笔画蒙版模型**（`assets/models/typesetting/comic-text-mask.tflite`）
  - 来源：TareHimself，<https://github.com/TareHimself/comic-text-mask>；用于「一键嵌字」的漫画文字笔画蒙版生成，模型经 LiteRT 转换并随 APK 打包。
  - 许可证：MIT License，版权声明与许可全文见 `assets/models/typesetting/LICENSE`。

## 原生代码与图像处理

### OpenCV 4.12.0 / OpenCV FSR

- **OpenCV**（`org.opencv:opencv:4.12.0`，APK 内 `libopencv_java4.so`）
  - 许可证：Apache License 2.0，文本见 `THIRD_PARTY_LICENSES/Apache-2.0.txt`。
- **OpenCV FSR 文字修补**（`app/src/main/cpp/fsr/inpainting_fsr.impl.hpp`、`inpainting.cpp`，APK 内 `libtypeset_fsr.so`）
  - 来源：OpenCV Contrib 4.12.0 `xphoto/inpainting_fsr.impl.hpp`，<https://github.com/opencv/opencv_contrib/tree/4.12.0/modules/xphoto/src>
  - 许可证：Apache License 2.0；源码保留 OpenCV 许可头，许可文本打包于 `assets/licenses/opencv-fsr.txt`（与 `THIRD_PARTY_LICENSES/Apache-2.0.txt` 一致）。

### avif-coder 2.2.1 及随包原生库（高风险，待整改）

- **avif-coder**（`io.github.awxkee:avif-coder:2.2.1`）
  - POM 声明：Apache License 2.0 + 3-Clause BSD License；上游 GitHub README 标注 MIT License（声明不一致）。
  - 用途：仅用于解码 AVIF/HEIF 与转换为 PNG（`AvifBitmapDecoder` 调用 `HeifCoder.getSize`、`decodeSampled`、`convertToPng`），不调用编码 API。
- 该 AAR 随包携带以下原生库（APK 内已确认）：`libcoder.so`、`libheif.so`、`libde265.so`、`libx265.so`、`libaom.so`、`libdav1d.so`。其中：

| 原生库 | 实际许可证（上游） | 说明 |
|---|---|---|
| `libheif.so` | LGPL-3.0 | 动态库却经 `DT_NEEDED` 依赖 `libx265.so` 与 `libde265.so` |
| `libde265.so` | LGPL-3.0 | HEVC 解码器 |
| `libx265.so` | **GPL-2.0-only**（或商业许可） | 与 AGPL-3.0 不兼容；AAR 未提供商业许可证明 |
| `libaom.so` | BSD-2-Clause + AOM Patent License | AV1 编解码 |
| `libdav1d.so` | BSD-2-Clause | AV1 解码 |
| `libcoder.so` | 随 avif-coder 声明（POM/README 不一致） | 依赖上述全部原生库 |

- **合规风险**：AAR 未随包附带上述原生库的许可文本与版权声明；`libx265.so` 为 GPL-2.0-only，与 AGPL-3.0 组合分发存在许可证冲突。由于 `libheif.so`/`libcoder.so` 的 `DT_NEEDED` 直接依赖 `libx265.so`，不能简单从 APK 排除单个 `.so`。整改方案见 `COMPLIANCE_AUDIT.md`（F-01）。**整改完成前不应发布正式版或公开分发当前 APK。**

## 运行库与框架依赖

以下版本来自 `:app:dependencies --configuration releaseRuntimeClasspath` 的实际解析结果（2026-12-28，共 122 个解析坐标）；面向开发的完整鸣谢、项目链接与分组说明见 `ACKNOWLEDGMENTS.md`。

| 组件 | 版本 | 许可证 | 备注 |
|---|---|---|---|
| AndroidX / Jetpack（`core-ktx`、`appcompat`、`activity`、`fragment`、`lifecycle`、`recyclerview`、`constraintlayout`、`viewpager2`、`documentfile`、`room`、`work`、`savedstate`、`sqlite`、`emoji2`、`profileinstaller`、`tracing`、`vectordrawable` 等传递依赖） | 例如 core-ktx 1.18.0、appcompat 1.7.1、activity 1.13.0、fragment 1.8.9、lifecycle 2.11.0、recyclerview 1.4.0、constraintlayout 2.2.2、viewpager2 1.1.0 | Apache-2.0 | `THIRD_PARTY_LICENSES/Apache-2.0.txt` |
| Google Material Components for Android | 1.14.0 | Apache-2.0 | 同上 |
| Kotlin stdlib / annotations / kotlinx-coroutines / kotlinx-serialization | stdlib 2.3.0、annotations 23.0.0、coroutines 1.11.0、serialization-core 1.7.3 | Apache-2.0 | 同上 |
| OkHttp / Okio | 5.4.0 / 3.17.0 | Apache-2.0 | 同上 |
| LiteRT（`litert`、`litert-api`） | 2.2.0 | Apache-2.0 | 同上 |
| Google Play AI Delivery / Asset Delivery / Play Core Common（LiteRT 传递依赖） | 0.1.1-alpha01 / 2.3.0 / 2.0.4 | Play Core Software Development Kit Terms of Service | 需保留其条款；非 Apache-2.0；建议确认是否可由 LiteRT 运行期排除 |
| Google Play Services Basement / Tasks（上述库传递依赖） | 18.4.0 / 18.2.0 | Android Software Development Kit License | Google APIs 条款 |
| Guava / failureaccess / listenablefuture / error_prone_annotations / j2objc-annotations / JSpecify | 33.5.0-android / 1.0.3 / 9999.0-empty / 2.41.0 / 3.1 / 1.0.0 | Apache-2.0 | 其中 Guava 与 failureaccess 的 POM 未直接列 license 字段，依据上游 LICENSE 为 Apache-2.0 |
| ONNX Runtime Android | 1.28.0 | MIT License | <https://github.com/microsoft/onnxruntime/blob/main/LICENSE> |
| Zip4j | 2.11.6 | Apache-2.0 | `THIRD_PARTY_LICENSES/Apache-2.0.txt` |
| Junrar（RAR/CBR 只读解压） | 8.1.2 | UnRAR License（非 OSI） | 许可全文见 `THIRD_PARTY_LICENSES/UnRAR.txt`；仅用于解压，不修改/不反向/不用于重建 RAR 压缩算法或开发 RAR 兼容压缩器 |
| Apache Commons Compress / IO / Lang / Codec | 1.28.0 / 2.20.0 / 3.18.0 / 1.19.0 | Apache-2.0 | 同上；7z/CB7 读取使用 Commons Compress + XZ |
| XZ for Java | 1.12 | Public Domain | <https://tukaani.org/xz/java.html> |
| SLF4J API / NOP | 2.0.17 | MIT License | <https://www.slf4j.org/license.html>；仅保留 NOP 绑定，不输出第三方库日志 |
| PDFBox-Android | 2.0.27.0 | Apache-2.0 | 同上 |
| Bouncy Castle（bcprov / bcpkix / bcutil-jdk15to18） | 1.72 | Bouncy Castle Licence | <https://www.bouncycastle.org/licence.html> |
| OpenCV Java / Android | 4.12.0 | Apache-2.0 | 同上 |
| avif-coder 及原生库 | 2.2.1 | 见上节（待整改） | 高风险 |

## 仅测试依赖（不进入发布 APK）

以下来自 `debugUnitTestRuntimeClasspath` / `debugAndroidTestRuntimeClasspath`（2026-12-25），仅用于本地测试与仪器测试，不随正式 APK 分发：

- **JUnit 4.13.2** — Eclipse Public License 1.0
- **Robolectric 4.16.1 及模块**（robolectric、junit、shadows-framework、sandbox、utils 等）— MIT；**Robolectric Native Runtime Dist Compat 1.0.18** — Apache-2.0
- **OkHttp MockWebServer / mockwebserver3 5.4.0** — Apache-2.0
- **AndroidX Test**（core 1.7.0、runner 1.7.0、ext:junit 1.3.0、espresso-idling-resource 3.7.0）— Apache-2.0
- **OW2 ASM**（asm / asm-tree / asm-commons 9.8）— BSD-3-Clause
- **ICU4J 77.1** — Unicode-3.0
- **javax.annotation-api 1.3.2** — CDDL 1.1 + GPLv2 with Classpath Exception
- **Hamcrest Core 1.3** — BSD-3-Clause
- **Bouncy Castle bcprov-jdk18on 1.81** — Bouncy Castle Licence
- **Conscrypt OpenJDK Uber 2.5.2 / SnakeYAML 2.4 / sqlite4java 1.0.392 / javax.inject 1 / AutoValue Annotations 1.11.0 / TestParameterInjector 1.18 / ONNX Runtime（JVM）1.28.0** — Apache-2.0 或 MIT（ONNX Runtime）

## 构建期工具（不进入 APK）

- **Gradle Wrapper 9.3.1**、**Android Gradle Plugin 9.1.1**、**Kotlin Gradle Plugin 2.3.0** — Apache-2.0。
- **Android SDK Platform 37 / Build Tools 37.0.0 / Platform Tools / NDK 28.2.13676358** — Android SDK License；NDK 的 `libc++_shared.so` 已单独列为 Apache-2.0 with LLVM Exceptions。
- **JDK 17** — GPLv2 with Classpath Exception。

## 许可文件位置

- `LICENSE`：AGPL-3.0 全文与原项目版权声明。
- `THIRD_PARTY_LICENSES/voxnexus-mt/`：VoxNexus NOTICE（原样保留）、VoxNexus MT Community License 1.0、Gemma Terms of Use、Engine MIT License。
- `THIRD_PARTY_LICENSES/Apache-2.0.txt`：Apache License 2.0 全文。
- `THIRD_PARTY_LICENSES/UnRAR.txt`：UnRAR License 全文（Junrar 解压实现遵循，仅用于 RAR 解压）。
- `assets/licenses/opencv-fsr.txt`：随 APK 分发的 OpenCV FSR 许可文本（OpenCV Contrib 4.12.0 来源说明 + Apache-2.0）。
- `ACKNOWLEDGMENTS.md`：完整鸣谢与第三方组件来源索引。
- `COMPLIANCE_AUDIT.md`：全量开源合规审查记录、风险分级与整改清单。
- 标准许可证原文（GPL-2.0-only、LGPL-3.0-only、MIT、BSD-2-Clause、BSD-3-Clause、EPL-1.0、Unicode-3.0、CDDL 1.1、Bouncy Castle 等）：以 SPDX License List（<https://spdx.org/licenses/>）或对应项目仓库为准；avif-coder 原生库整改时需同时补齐相应全文与源码/重链接材料。