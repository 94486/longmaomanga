# 鸣谢与第三方组件 — LongMaoManga Offline Fork

> 更新日期：2026-12-29  
> 本文件是面向开发与维护的完整鸣谢/来源索引；正式许可义务、免责声明和原生库风险说明以 `THIRD_PARTY_NOTICES.md`、`THIRD_PARTY_LICENSES/` 与 `COMPLIANCE_AUDIT.md` 为准。

## 原项目

- **Manga Translator（Android）** — 作者 **jedzqer**，<https://github.com/jedzqer/manga-translator-android>，AGPL-3.0。本项目基于其 fork 并修改，原始版权声明与 AGPL-3.0 全文保留在根目录 `LICENSE`。

## 离线翻译引擎与模型

| 组件 | 来源 | 许可 |
|---|---|---|
| VoxNexus-MT-0.6B-Q4_0 | <https://huggingface.co/VoxNexus/VoxNexus-MT-0.6B-GGUF> | VoxNexus MT Community License 1.0 + Gemma Terms of Use（非 OSI 开源；商业使用需先注册且受年营收阈值约束） |
| VoxNexus 原生引擎 / llama.cpp / ggml（`libvoxnexus-mt.so`、`libvoxnexus_cli.so`、`libllama.so`、`libggml*.so`） | VoxNexus MT v0.1.3 android-arm64-v8a 官方包；llama.cpp / ggml | MIT（`THIRD_PARTY_LICENSES/voxnexus-mt/ENGINE-LICENSE`） |
| LLVM libc++（`libc++_shared.so`） | Android NDK 运行时 | Apache-2.0 with LLVM Exceptions |
| Gemma / T5Gemma 2 | <https://ai.google.dev/gemma/terms> | Gemma Terms of Use（随 VoxNexus 模型传递） |

## 检测、OCR 与图像处理

| 组件 | 来源 | 许可 |
|---|---|---|
| 双标签气泡/文字分割模型（`mixed-dual-s-e5_float16.tflite`） | 基于 Ultralytics YOLO26s-seg 训练，<https://github.com/ultralytics/ultralytics> | AGPL-3.0（与本项目整体许可兼容） |
| PP-OCRv6 Small LiteRT 模型与字符表 | <https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT>（上游 PaddleOCR） | Apache-2.0 |
| Comic Text Mask 文字笔画蒙版模型（`comic-text-mask.tflite`） | 作者 TareHimself，<https://github.com/TareHimself/comic-text-mask>（随包许可文本见 `assets/models/typesetting/LICENSE`） | MIT |
| 可选韩文 OCR 模型（当前未打包） | <https://huggingface.co/PaddlePaddle/korean_PP-OCRv5_mobile_rec_onnx> | Apache-2.0 |
| OpenCV 4.12.0（Java/Android 及 `libopencv_java4.so`） | <https://opencv.org/> | Apache-2.0 |
| OpenCV FSR 文字修补（`inpainting_fsr.impl.hpp`，`libtypeset_fsr.so`） | OpenCV Contrib 4.12.0 `xphoto`，<https://github.com/opencv/opencv_contrib/tree/4.12.0/modules/xphoto/src> | Apache-2.0（`assets/licenses/opencv-fsr.txt`） |
| avif-coder 2.2.1 及随包原生库（`libheif`、`libde265`、`libx265`、`libaom`、`libdav1d`、`libcoder`） | <https://github.com/awxkee/avif-coder> | 声明不一致；`libheif`/`libde265` 为 LGPL-3.0，`libx265` 为 GPL-2.0-only，`libaom`/`libdav1d` 为 BSD-2-Clause；**高风险待整改，详见 `COMPLIANCE_AUDIT.md` F-01** |

## Android 应用运行库（进入发布 APK）

| 组件 | 版本 | 许可 | 项目链接 |
|---|---|---|---|
| AndroidX / Jetpack：`core-ktx`、`core`、`appcompat`、`activity`、`fragment`、`lifecycle`、`recyclerview`、`constraintlayout`、`viewpager2`、`documentfile`、`room`、`work`、`savedstate`、`sqlite`、`emoji2`、`profileinstaller`、`tracing`、`vectordrawable` 等 | 例如 core-ktx 1.18.0、appcompat 1.7.1、activity 1.13.0、fragment 1.8.9、lifecycle 2.11.0、recyclerview 1.4.0、constraintlayout 2.2.2、viewpager2 1.1.0 | Apache-2.0 | <https://android.googlesource.com/platform/frameworks/support/> |
| Material Components for Android | 1.14.0 | Apache-2.0 | <https://github.com/material-components/material-components-android> |
| Kotlin stdlib 与 JetBrains annotations | 2.3.0 / 23.0.0 | Apache-2.0 | <https://github.com/JetBrains/kotlin> |
| kotlinx-coroutines | 1.11.0 | Apache-2.0 | <https://github.com/Kotlin/kotlinx.coroutines> |
| kotlinx-serialization-core | 1.7.3 | Apache-2.0 | <https://github.com/Kotlin/kotlinx.serialization> |
| OkHttp / Okio | 5.4.0 / 3.17.0 | Apache-2.0 | <https://square.github.io/okhttp/> · <https://square.github.io/okio/> |
| Google LiteRT（`litert`、`litert-api`） | 2.2.0 | Apache-2.0 | <https://github.com/google-ai-edge/LiteRT> |
| Google Play AI Delivery / Asset Delivery / Play Core Common（LiteRT 传递依赖） | 0.1.1-alpha01 / 2.3.0 / 2.0.4 | Play Core Software Development Kit Terms of Service | <https://developer.android.com/guide/playcore> |
| Google Play Services Basement / Tasks（上述库传递依赖） | 18.4.0 / 18.2.0 | Android Software Development Kit License | <https://developer.android.com/studio/terms> |
| Google Guava / failureaccess / error_prone_annotations / j2objc-annotations / listenablefuture | 33.5.0-android / 1.0.3 / 2.41.0 / 3.1 / 9999.0-empty | Apache-2.0 | <https://github.com/google/guava> |
| JSpecify | 1.0.0 | Apache-2.0 | <https://jspecify.dev/> |
| Microsoft ONNX Runtime Android | 1.28.0 | MIT | <https://github.com/microsoft/onnxruntime> |
| Zip4j | 2.11.6 | Apache-2.0 | <https://github.com/srikanth-lingala/zip4j> |
| Junrar（仅用于解压 RAR/CBR） | 8.1.2 | UnRAR License（非 OSI；不得用于开发 RAR 兼容压缩器） | <https://github.com/junrar/junrar> |
| Apache Commons Compress | 1.28.0 | Apache-2.0 | <https://commons.apache.org/proper/commons-compress/> |
| Apache Commons IO | 2.20.0 | Apache-2.0 | <https://commons.apache.org/proper/commons-io/> |
| Apache Commons Lang | 3.18.0 | Apache-2.0 | <https://commons.apache.org/proper/commons-lang/> |
| Apache Commons Codec | 1.19.0 | Apache-2.0 | <https://commons.apache.org/proper/commons-codec/> |
| XZ for Java | 1.12 | Public Domain | <https://tukaani.org/xz/java.html> |
| SLF4J API / NOP | 2.0.17 | MIT | <https://www.slf4j.org/> |
| Apache PDFBox-Android | 2.0.27.0 | Apache-2.0 | <https://github.com/TomRoush/PdfBox-Android> · <https://pdfbox.apache.org/> |
| Bouncy Castle（bcprov / bcpkix / bcutil-jdk15to18） | 1.72 | Bouncy Castle Licence（MIT 风格） | <https://www.bouncycastle.org/licence.html> |
| OpenCV Java/Android | 4.12.0 | Apache-2.0 | <https://opencv.org/> |

## 仅测试依赖（不进入发布 APK）

| 组件 | 版本 | 许可 | 项目链接 |
|---|---|---|---|
| JUnit 4 | 4.13.2 | Eclipse Public License 1.0 | <https://junit.org/junit4/> |
| Robolectric 及其模块（`robolectric`、`junit`、`shadows-framework`、`sandbox`、`utils` 等） | 4.16.1 | MIT | <https://robolectric.org/> |
| OkHttp MockWebServer / mockwebserver3 | 5.4.0 | Apache-2.0 | <https://square.github.io/okhttp/> |
| AndroidX Test（core / runner / ext:junit / espresso-idling-resource） | 1.7.0 / 1.3.0 / 3.7.0 | Apache-2.0 | <https://developer.android.com/jetpack/androidx/releases/test> |
| OW2 ASM（asm / asm-tree / asm-commons） | 9.8 | BSD-3-Clause | <https://asm.ow2.io/> |
| ICU4J | 77.1 | Unicode-3.0 | <https://github.com/unicode-org/icu> |
| javax.annotation-api | 1.3.2 | CDDL 1.1 + GPLv2 with Classpath Exception | <https://github.com/jakartaee/common-annotations-api> |
| Hamcrest Core | 1.3 | BSD-3-Clause | <https://hamcrest.org/> |
| Bouncy Castle（bcprov-jdk18on） | 1.81 | Bouncy Castle Licence | <https://www.bouncycastle.org/licence.html> |
| Conscrypt OpenJDK Uber | 2.5.2 | Apache-2.0 | <https://github.com/google/conscrypt> |
| SnakeYAML | 2.4 | Apache-2.0 | <https://bitbucket.org/snakeyaml/snakeyaml> |
| Robolectric Native Runtime Dist Compat | 1.0.18 | Apache-2.0 | <https://robolectric.org/> |
| Google AutoValue Annotations / TestParameterInjector | 1.11.0 / 1.18 | Apache-2.0 | <https://github.com/google/auto> · <https://github.com/google/TestParameterInjector> |
| javax.inject / sqlite4java / androidx.concurrent 等测试间接依赖 | 随 Robolectric/测试解析 | Apache-2.0 | 随对应项目 |

## 构建期工具（不进入 APK）

- **Gradle Wrapper 9.3.1**：Apache-2.0，<https://gradle.org/>。
- **Android Gradle Plugin 9.1.1**：Apache-2.0，<https://developer.android.com/build>。
- **Kotlin Gradle Plugin 2.3.0**：Apache-2.0，<https://kotlinlang.org/>。
- **Android SDK Platform 37 / Build Tools 37.0.0 / Platform Tools / NDK 28.2.13676358**：受 Android SDK License 约束，<https://developer.android.com/studio/terms>；NDK 的 libc++ 运行时随 APK 打包部分已单独列明。
- **JDK 17**：GPLv2 with Classpath Exception，<https://openjdk.org/legal/gplv2+ce.html>。

## 完整依赖与许可文件

- 逐项依赖版本与许可证声明核对：见 `COMPLIANCE_AUDIT.md`（含 `:app:dependencies` 的实际解析结论）。
- 正式第三方声明：`THIRD_PARTY_NOTICES.md`。
- 许可原文：`THIRD_PARTY_LICENSES/`（Apache-2.0、UnRAR.txt、VoxNexus NOTICE/LICENSE/Gemma Terms/ENGINE-LICENSE）与 `assets/licenses/opencv-fsr.txt`（OpenCV FSR）。
- 本项目自身：仓库 `LICENSE` 保留上游 AGPL-3.0 声明；应用内「关于与鸣谢」页按产品要求显示 MITNC-1.0，并集中列出所用开源模块名称与许可协议，同时展示版本、作者、仓库地址、离线引擎名称与 “Powered by VoxNexus”。