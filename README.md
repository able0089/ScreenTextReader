# ScreenTextReader

**ScreenTextReader** is a clean, offline-ready Android OCR application built with **Kotlin**, **XML / Material Design 3**, and **Google ML Kit Text Recognition**.

Select any photo or screenshot from your gallery to extract readable text on-device while preserving line breaks and paragraph structure.

> **Direct APK Download:** [ScreenTextReader-v1.0.0-debug.apk](https://github.com/able0089/ScreenTextReader/raw/main/apk/ScreenTextReader-v1.0.0-debug.apk) (48.4 MB, Android 6.0+, SHA-256: `651eb49fae5cb9fd55146f5159f70bbc52899c5041e577310ac9a66e68dd02db`)

- **Package name:** `com.abel.screentextreader`
- **Minimum SDK:** API 23 (Android 6.0 Marshmallow)
- **Compile / Target SDK:** API 35 (Android 15)
- **Language:** Kotlin 1.9.24 (targeting JVM 17 bytecode)
- **Build System:** Gradle 8.8 + Android Gradle Plugin 8.6.1 (Groovy DSL)
- **OCR Engine:** Google ML Kit Text Recognition v2 bundled (`com.google.mlkit:text-recognition:16.0.1`)

## Features

- Modern **Android Photo Picker** (`ActivityResultContracts.PickVisualMedia`) with automatic fallback to Storage Access Framework (`OpenDocument`) — **no storage or camera permissions required**.
- Safe off-thread image decoding with **EXIF orientation correction**, **SVG/non-image rejection**, **power-of-two downsampling** (max 2048 px), and `OutOfMemoryError` protection.
- **Bundled Google ML Kit Text Recognition** (Latin script) — works immediately offline after installing the APK without waiting for a Play Services model download.
- Preserves line breaks within text blocks and blank lines between distinct paragraphs (`OcrTextFormatter`).
- Live status pill with indeterminate spinner during decoding/recognition and clear states for ready, processing, success (word count), no text detected, cancelled, and errors.
- Scrollable, selectable **Extracted Text** area with nested-scroll touch handling, word/character count, **Copy Text** (with Snackbar confirmation), and **Clear**.
- Full **light and dark theme** support and **Android 15 edge-to-edge** window inset handling.
- Preserves extracted text and status across screen rotations and guards against stale async OCR results.

## Project Structure

```text
ScreenTextReader/
├── build.gradle                              # Root Gradle build (AGP 8.6.1, Kotlin 1.9.24)
├── settings.gradle                           # Project repositories & module include
├── gradle.properties                         # AndroidX & conservative 2 GB heap setting
├── gradlew / gradlew.bat / gradle/wrapper/   # Gradle 8.8 wrapper
└── app/
    ├── build.gradle                          # App config (API 23–35, JDK 17 target, ML Kit)
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/abel/screentextreader/
        │   │   ├── MainActivity.kt           # UI, Photo Picker, ML Kit OCR, Copy/Clear
        │   │   ├── OcrImageLoader.kt         # Safe Bitmap decode, sampling & EXIF rotation
        │   │   └── OcrTextFormatter.kt       # Block/line formatting, stats, MIME & sizing
        │   └── res/
        │       ├── drawable/                 # Vector icons & rounded backgrounds
        │       ├── layout/activity_main.xml  # Material 3 main screen layout
        │       ├── mipmap-*/                 # Adaptive (API 26+) & PNG launcher icons
        │       ├── values/ & values-night/   # Colors, dimens, strings, Material 3 themes
        │       └── xml/                      # Backup & data extraction rules
        ├── test/java/.../OcrTextFormatterTest.kt
        └── androidTest/java/.../MainActivityTest.kt
```

## Build & Install Instructions

### Option 1: Build with Gradle CLI (JDK 17 or JDK 21)

```bash
cd ScreenTextReader
./gradlew assembleDebug
```

The compiled debug APK will be written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

To run unit tests and lint:

```bash
./gradlew testDebugUnitTest lintDebug
```

To run the instrumented UI test on a connected device or emulator:

```bash
./gradlew connectedDebugAndroidTest
```

### Option 2: Open in Android Studio

1. Open Android Studio (Koala / Ladybug or newer with JDK 17).
2. Choose **File → Open** and select the `ScreenTextReader/` folder.
3. Wait for Gradle Sync to complete.
4. Click **Run** or **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

### Installing the APK on an Android Phone

- **Via ADB:**
  ```bash
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```
- **Manually on your phone:** Copy `app-debug.apk` to your phone, tap it in your file manager, allow **Install unknown apps** if prompted, and install.

## A-IDE / On-Device Android IDE Compatibility

There are two commonly used on-device Android IDE apps with similar names, and they have very different capabilities:

1. **AndroidIDE (and its active successor, Code on the Go)**
   - Uses real Gradle + JDK 11 / **JDK 17**, Kotlin, AndroidX, XML, and requires **AGP 7.2.0+**.
   - **Compatible with this project:** `ScreenTextReader` uses **Groovy DSL** (`build.gradle` / `settings.gradle`), **AGP 8.6.1**, **Gradle 8.8**, **Kotlin 1.9.24**, **`jvmTarget = 17`** (no JDK 21 requirement), `findViewById` (no ViewBinding indexing issues), and a conservative `-Xmx2048m` heap in `gradle.properties`.
   - Select **JDK 17** in AndroidIDE settings before opening and building.

2. **Classic AIDE by appfour (`com.aide.ui`, last released May 2021)**
   - Targets API 29, does **not** run Gradle 8 / AGP 8, does **not** support JDK 11 or JDK 17 (uses an embedded legacy Java compiler), does **not** have native Kotlin compilation, and cannot compile modern AndroidX/Material 3/Photo Picker AARs or Google ML Kit `com.google.mlkit:text-recognition:16.0.1` (`minSdk 23`, modern D8/R8 & AAR metadata).
   - **Limitation:** This project cannot be compiled inside classic AIDE (appfour) without dropping Kotlin, Material 3, Photo Picker, and modern ML Kit.
   - **Recommended path on your phone:**
     - Install the prebuilt **`app-debug.apk`** directly on your phone to use ScreenTextReader right away.
     - If you want to edit and rebuild the source code directly on your phone, use **Code on the Go** / **AndroidIDE** with **JDK 17**.
     - If you specifically must stay on classic AIDE (Java 7/8), you would need a separate legacy Java-only project using older Tesseract (`tess-two`) or cloud REST OCR over HTTP rather than Google ML Kit.

## Notes on Google ML Kit Model

This project uses the **bundled** Latin script artifact (`com.google.mlkit:text-recognition:16.0.1`), which embeds the OCR model in the APK so recognition works offline immediately on first launch. To reduce APK size when distributing via Google Play, you can switch to the Play Services unbundled artifact (`com.google.android.gms:play-services-mlkit-text-recognition:19.0.2`) and add the `com.google.mlkit.vision.DEPENDENCIES` metadata (`android:value="ocr"`) inside `AndroidManifest.xml`.
