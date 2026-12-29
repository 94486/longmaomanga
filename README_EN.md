[中文](./README.md) | English | [Português (Brasil)](./README_PT_BR.md) | [Русский](./README_RU.md)

# LongMaoManga Translator

A fully offline Android manga translation and reading app. Bubble and text detection, OCR, translation, and typesetting all run on the device. It does not depend on online services, and the app manifest requests no network permission. Requires Android 7.0 (API 24) or later; only `arm64-v8a` is packaged.

> This project is a fork of [jedzqer/manga-translator-android](https://github.com/jedzqer/manga-translator-android) (Manga Translator by [jedzqer](https://github.com/jedzqer)), rebuilt for offline use with a redesigned interface. Both the original project and this modified version are licensed under **AGPL-3.0**. See [Original Project & License](#original-project--license).

## Documentation

- [ACKNOWLEDGMENTS.md](./ACKNOWLEDGMENTS.md): complete third-party component, version, and link index.
- [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md): formal third-party notices and license text index.
- [COMPLIANCE_AUDIT.md](./COMPLIANCE_AUDIT.md): full open-source compliance audit, release blockers, and remediation records.
- [AGENTS.md](./AGENTS.md): development constraints, architecture guide, and verification steps.

## Features

- **Manga library**: folders and chapter collections, tags, sorting, and batch actions; import images or manga directories from storage, and import ZIP/CBZ, RAR/CBR (RAR4/RAR5), 7z/CB7, and PDF archives; export CBZ, ZIP, and PDF.
- **Offline translation**:
  - A local dual-label detection model recognizes speech bubbles and free-standing text. OpenCV inpainting removes original lettering, and translations are typeset to fit bubble contours.
  - Local PP-OCRv6 OCR recognizes source text, and the bundled **VoxNexus-MT-0.6B** engine translates it locally.
  - Page-by-page, whole-folder, collection, and multi-select batch translation; translate-bubbles-only mode; full-text fast translation. Full-text fast translation processes pages in memory-sized windows, connects adjacent pages in webtoon mode, and reuses the existing glossary.
  - Translation tasks can be canceled at any time. After a cancel, failure, or app restart the task never auto-resumes; the Library shows a **Resume last translation** card so the user can continue with the already saved pages and translate only what is left.
  - Source languages match the OCR models actually bundled: Korean appears only when the optional Korean OCR assets are present, and Russian (no local OCR engine) stays hidden. Floating translation shares the same list as the Library.
  - Translation target language is selected in Settings: Simplified Chinese, Traditional Chinese, English, Japanese, Korean, French, German, Spanish, Italian, Russian, and Brazilian Portuguese.
  - Post-translation quality check: **Quality check** on a work page scans all pages read-only and lists failed, partial, empty-translation, untranslated, and stale-source pages (with chapter names in collections); tapping an item opens that page.
- **Reading and editing**: horizontal paging, webtoon scrolling, tiled loading for long images, zoom; draggable and adjustable translation bubbles with retranslation; automatic background adaptation; separate appearance settings for normal and floating bubbles; global custom fonts and per-bubble horizontal/vertical layout; a per-work **Quality check** list.
- **Floating translation**: after granting overlay and screen-capture permissions, translate content in other apps and **overlay the translation in place**. Floating-ball gestures: tap always translates/retranslates (even when a translation is already shown), double-tap toggles translation/original, long-press opens the menu, and tap during translation cancels. Includes floating source-language selection (following the same actual OCR model capabilities as the Library), translucent touch-through and opaque frozen display modes, plus independent floating bubble appearance settings.
- **Interface and settings**: five UI languages (Simplified Chinese, Traditional Chinese, English, Brazilian Portuguese, Russian); three themes (follow system, light, dark); reading display, page-turn animation, bubble font and bubble appearance; offline engine self-check and warm-up (**Settings → Translation & overlay**) that verifies detection/OCR/translation models and native libraries and can pre-start the engine; log viewing/sharing; separate backup export/import for manga+translations and app settings.
- **Not included**: online AI translation, online OCR, VL full-page translation, AI provider/API configuration, custom prompts, online update checks, and usage tutorials.

## Quick Start

1. In **Library**, tap **Import folder** or **Import archive** to import manga; or tap **New folder** and add images.
2. Choose the translation target language in **Settings → Translation & overlay**. On a work page, **Translation & reading** lets you change its source language, reading mode (horizontal paging/webtoon scroll), and bubble layout.
3. Tap **Translate** on the work page to start offline translation, then **Start reading** when it finishes. **Typeset folder** writes existing translations back into exported images.
4. Tap **Floating** in **Library**, choose the source language, and grant screen capture. Use the floating ball in other apps to translate the current screen. Default overlay language, display mode, and gestures can be changed in **Settings → Translation & overlay → Floating translation & gestures**.

## Data and Backup

- Library files, OCR caches, and translations are stored under `Android/data/com.longmaomanga.manga/files/manga_library/`:
  - `*.json`: per-page translation results (user data; not invalidated by language, mode, or version changes).
  - `*.ocr.json`: rebuildable OCR cache.
  - `glossary.json`: existing glossary (offline mode only reads and reuses it; it does not extract new terms); `synopsis*.json`: compatibility location for story synopsis files, not updated in offline mode.
- In **Settings → Data & about**, export or import a backup with separate choices:
  - Manga and translations: manga images, saved translations, OCR caches, glossaries, library preferences, and reading progress.
  - App settings: app preferences and custom fonts. The offline version exposes no API key or online service settings.

## Building

Requirements: JDK 17, Android SDK Platform 37, Build Tools 37.0.0. Native libraries and model assets are large; the project still compiles without models, but detection/OCR/translation will fail at runtime when a required file is missing.

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

- Application ID: `com.longmaomanga.manga`; version is maintained in `app/build.gradle.kts`.
- Debug APK output: `app/build/outputs/apk/debug/`.
- Release signing uses Gradle properties `STORE_FILE`, `STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`; without signing configuration, release output is unsigned.
- Example targeted test: `./gradlew :app:testDebugUnitTest --tests 'com.manga.translate.SettingsStoreTest'`.

### Models and Native Libraries

Make sure these resources are present before building. The repository currently tracks the dual-label detection model, prompts, and license documents; resources not marked as tracked must be prepared locally.

- `assets/models/detection/mixed-dual-s-e5_float16.tflite`: dual-label (bubble/free text) YOLO26s-seg detection model, TFLite FP16, about 21 MB, tracked in the repository (AGPL-3.0).
- `assets/models/voxnexus/VoxNexus-MT-0.6B-Q4_0.gguf`: VoxNexus-MT-0.6B local translation model (present in the current workspace, not tracked in Git); source <https://huggingface.co/VoxNexus/VoxNexus-MT-0.6B-GGUF>; license terms in `THIRD_PARTY_LICENSES/voxnexus-mt/`.
- `app/src/main/jniLibs/arm64-v8a/`: VoxNexus CLI/engine plus llama.cpp, ggml, and libc++ native libraries (not tracked in Git).
- Local OCR models (not tracked in Git; download from the links below):
  - `assets/models/detection/ppocrv6_small_det_640_fp32.tflite`
  - `assets/models/ocr/ppocrv6_small_rec_{320,640,960}_fp32.tflite`
  - `assets/models/ocr/characters.json`
  - Optional Korean OCR: `assets/models/ocr/korean_PP-OCRv5_mobile_rec.onnx` and `korean_PP-OCRv5_mobile_rec_dict.txt` (not bundled in the current build; add them to enable Korean source text).
- Built-in prompts live in `assets/prompts/`, with Chinese and English templates selected by UI language and `{{TARGET_LANGUAGE}}` injected at request time.

PP-OCRv6 LiteRT downloads (<https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT>):

```bash
cd assets/models
litert=https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main
curl -fL -o detection/ppocrv6_small_det_640_fp32.tflite $litert/ppocrv6_small_det_640_fp32.tflite
for w in 320 640 960; do curl -fL -o ocr/ppocrv6_small_rec_${w}_fp32.tflite $litert/ppocrv6_small_rec_${w}_fp32.tflite; done
curl -fL -o ocr/characters.json $litert/characters.json
```

Optional Korean OCR (<https://huggingface.co/PaddlePaddle/korean_PP-OCRv5_mobile_rec_onnx>): download `inference.onnx` as `korean_PP-OCRv5_mobile_rec.onnx`; write `PostProcess.character_dict` from `inference.yml` line by line to `korean_PP-OCRv5_mobile_rec_dict.txt` (11945 lines).

## Original Project & License

- **Original project**: Manga Translator (Android), by **jedzqer**, <https://github.com/jedzqer/manga-translator-android>.
- **Relationship**: This project is a modified fork of the original project. The root `LICENSE` retains the original `manga-translator-android` copyright notice (`Copyright (C) 2026 jedzqer`) and the full AGPL-3.0 license text.
- **Main changes**: removed online AI translation, online OCR, VL translation, and their configuration entry points; integrated the local VoxNexus translation engine; redesigned the app name/icon, Material 3-style UI, reading experience, settings, and floating translation/floating-ball interaction.
- **License obligations**: Source code and modifications in this fork are released under **AGPL-3.0**. If you redistribute a modified version or offer the app as a network service, you must make the complete corresponding source code available under AGPL-3.0 and preserve the original copyright notice and license. The bundled dual-label detection model follows the AGPL-3.0 terms of Ultralytics YOLO26s-seg.
- **Where notices live**: The in-app **About & acknowledgments** page shows the app name, author (略懂的大龙猫), repository address, offline translation engine with the required “Powered by VoxNexus” attribution, and a centralized list of third-party open-source module names and licenses; it does not show original-project names/links, modification notes, or full license texts. The license line in the UI displays MITNC-1.0 as required by the product; upstream AGPL-3.0 attribution and full third-party license documents remain in `LICENSE`, `README*.md`, `THIRD_PARTY_NOTICES.md`, `ACKNOWLEDGMENTS.md`, and `THIRD_PARTY_LICENSES/`. Include these documents when distributing an APK.

## Third-Party Components & Credits

See [ACKNOWLEDGMENTS.md](./ACKNOWLEDGMENTS.md) for the complete acknowledgements with versions and links, and [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md) for formal notices.

- **Original project**: Manga Translator (Android), by **jedzqer**, <https://github.com/jedzqer/manga-translator-android>, AGPL-3.0.
- **Translation engine & models**: VoxNexus-MT-0.6B (VoxNexus MT Community License 1.0 + Gemma Terms of Use); VoxNexus native engine / llama.cpp / ggml (MIT); LLVM libc++ (Apache-2.0 with LLVM Exceptions).
- **Detection & OCR**: Ultralytics YOLO26s-seg (detection model under AGPL-3.0); PaddleOCR / PP-OCRv6 LiteRT (Apache-2.0); optional Korean OCR (Apache-2.0, not bundled).
- **Android runtime & UI**: AndroidX / Jetpack (Apache-2.0), Material Components for Android (Apache-2.0), Kotlin / kotlinx.coroutines / kotlinx.serialization (Apache-2.0), OkHttp / Okio (Apache-2.0), Guava (Apache-2.0), JSpecify (Apache-2.0).
- **Inference, file & image processing**: Google LiteRT (Apache-2.0; transitively brings Google Play AI/Asset Delivery and Play Services, subject to Play Core SDK Terms and Android SDK License), Microsoft ONNX Runtime (MIT), Zip4j (Apache-2.0), Junrar (UnRAR License, extraction only), Apache Commons Compress / Codec (Apache-2.0), XZ for Java (Public Domain), SLF4J (MIT), PDFBox-Android (Apache-2.0), Bouncy Castle (Bouncy Castle Licence), OpenCV 4.12.0 and OpenCV FSR (Apache-2.0), avif-coder 2.2.1 with bundled native libraries (inconsistent license metadata; high-risk remediation pending, see `COMPLIANCE_AUDIT.md`).
- **Test tools (not shipped in release APK)**: JUnit 4 (EPL-1.0), Robolectric (MIT), OkHttp MockWebServer (Apache-2.0), AndroidX Test (Apache-2.0), OW2 ASM (BSD-3-Clause), ICU4J (Unicode-3.0), javax.annotation (CDDL + GPLv2 with Classpath Exception), etc.

See [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md) and [COMPLIANCE_AUDIT.md](./COMPLIANCE_AUDIT.md) for formal notices and the full open-source compliance audit.