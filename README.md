# DocPoint

DocPoint is a 100% offline, privacy-first Android document toolbox built in **Kotlin + Jetpack Compose (Material 3)**.

## Features
- **Camera Scanner**: CameraX live preview with animated edge-detection polygon, auto-capture, batch multi-page scanning, ID Card front/back A4 mode, and live OCR block selection.
- **Scan Review & Edit**: Interactive 4-corner perspective crop with magnifier loupe, 90° rotation, scan filters (Original, Auto, Magic Color, Grayscale, B&W, No Shadow), page reorder, and Export bottom sheet (PDF, JPG, PNG, WebP, TXT, DOCX with target KB compression).
- **PDF Reader & Editor**: Lazy page rendering with LRU caching for 200+ page PDFs, pinch/double-tap zoom, search in document, night mode, Text-to-Speech read aloud, bookmarks, freehand/highlight/underline/note/signature annotations, print, and password-aware unlock/protect.
- **OCR (Image to Text)**: On-device ML Kit Latin + Devanagari recognition with a pluggable `OcrService` interface, beta CSV table export, receipt parser, and QR/barcode scanning.
- **Exam Photo & Signature Resizer**: Presets for Kerala PSC, SSC, UPSC, IBPS/SBI, RRB, TNPSC, UPPSC, MPSC, BPSC, and Custom specs. Converts cm to 300 DPI pixels, binary-searches JPEG quality to hit KB bounds, supports ink whitening, Kerala PSC name/date strip, UPPSC combined photo+signature canvas, and UPSC triple vertical signature.

## Local Build & Testing
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Play Store Release Build (AAB)
1. Configure signing keys in `signingConfigs.release` via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`).
2. Enable `isMinifyEnabled = true` and `isShrinkResources = true` in `app/build.gradle.kts` (`release` buildType) when building your final store binary (`app/proguard-rules.pro` already preserves PdfBox-Android, ML Kit, Room, Serialization, and Biometric).
3. Generate the App Bundle:
```bash
./gradlew :app:bundleRelease
```
4. Output AAB path: `app/build/outputs/bundle/release/app-release.aab`.
