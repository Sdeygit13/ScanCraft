# ScanCraft

**ScanCraft** (`com.suvam.scancraft`) is a privacy-first, 100% offline native Android document scanner, PDF creator, PDF editor, and document conversion toolkit built with Kotlin, Jetpack Compose, and Material 3.

## Zero-Internet Privacy Guarantee
- **No `INTERNET` permission** (explicitly stripped via manifest merger `tools:node="remove"`).
- No account login, no ads, no analytics, no Firebase, no cloud OCR, no remote APIs.
- All document scanning, Magic White enhancement, OCR (bundled ML Kit model), QR scanning (ZXing), PDF processing (PdfBox-Android + Android `PdfRenderer`), and Office conversions run strictly on-device.

## Build on GitHub Actions (No Android Studio Required)
1. Upload this repository folder to a GitHub repository (`main` branch).
2. Open the **Actions** tab on GitHub (works directly in your Android phone browser).
3. Select **Build ScanCraft APK** and tap **Run workflow** (or push to `main`).
4. Once complete, download the **`ScanCraft-debug-apk`** artifact and install `app-debug.apk`.

### Optional Signed Release Builds
Add these GitHub Repository Secrets (**Settings → Secrets and variables → Actions**):
- `KEYSTORE_BASE64`: Base64-encoded `.jks`/`.keystore` file (`base64 -w 0 release.keystore`).
- `KEYSTORE_PASSWORD`: Keystore password.
- `KEY_ALIAS`: Signing key alias.
- `KEY_PASSWORD`: Signing key password.

When configured, the workflow automatically produces signed release APKs (per-ABI `arm64-v8a`, `armeabi-v7a`, and universal).

## Replacing the Developer Photograph
Drop your real photo at `app/src/main/res/drawable/developer.jpg` and remove `app/src/main/res/drawable/developer.xml` (or update the drawable reference in `AboutDeveloperScreen.kt`).

## Architecture Overview
- **UI**: Jetpack Compose + Material 3 with Indian tricolour-inspired theme (`#FF9933` Saffron, `#FFFFFF` White, `#138808` India Green, `#000080` Navy Blue).
- **State & Architecture**: MVVM + Repository pattern + Kotlin Coroutines & Flow + Hilt DI.
- **Storage**: Room database (metadata, page order, non-destructive edit metadata, annotations, watermarks, saved signatures, folders) + DataStore (settings, SAF output path, hashed PIN) + app-private file storage.
- **Camera**: CameraX live preview with custom real-time document detection overlay (no Play Services document-scanner UI).
- **Image Processing**: Pure Kotlin/Android Bitmap + Matrix pipeline (`DocumentDetector`, `ImageEnhancer`) implementing grayscale conversion, edge density detection, quadrilateral estimation, perspective warp, and **Magic White** illumination estimation/division preserving colored stamps and signatures.
- **PDF Engine**: `com.tom-roush:pdfbox-android` (Apache 2.0) for creation, merge, split, reorder, rotate, delete, watermark, compression, and password encryption + `android.graphics.pdf.PdfRenderer` for fast previews.
- **OCR & QR**: Bundled `com.google.mlkit:text-recognition` (offline Latin model) and `com.google.zxing:core`.

## Known Technical Limitations (Honest Disclosure)
1. **Office Format Conversion Fidelity (DOCX/PPTX ↔ PDF)**: Pure offline Android OOXML parsing preserves text, headings, basic styles, paragraphs, tables, basic shapes, and embedded images, but complex Word/PowerPoint layouts (SmartArt, animations, custom embedded fonts, equations, or legacy binary `.doc` / `.ppt` files) cannot be rendered with desktop LibreOffice fidelity. Legacy `.doc` files are rejected with a clear message.
2. **Scanned PDF to Word**: Editable text from scanned PDFs uses bundled offline ML Kit OCR (Latin script). Users can choose between OCR text output or embedding original page images; the UI clearly distinguishes the two modes.
3. **Computer Vision Engine**: To guarantee reproducible GitHub Actions builds without fragile third-party OpenCV Maven AAR dependencies, the default build ships a pure Kotlin/Android edge-detection, quadrilateral-estimation, perspective-warp, and illumination-division Magic White engine. It performs genuine boundary detection with manual-crop fallback whenever contrast is low.
4. **Drawn Signatures**: Hand-drawn signatures are visual image overlays, not cryptographically verified PKI digital signatures.
