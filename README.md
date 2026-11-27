# PDF Editor — Free Offline Android PDF Editor

A production-ready, 100% free and offline Android PDF Editor built with **Kotlin**, **Jetpack Compose**, and **Material 3**. Designed with zero cloud dependencies, zero internet permission, zero paid SDKs, and zero login walls.

## Core Capabilities

### Genuine PDF Content-Stream Text Editing & Original Font Preservation
- Parses and rewrites real PDF page content streams (`PDFStreamParser` / `ContentStreamWriter` via **PDFBox-Android**) instead of covering text with white rectangles.
- Automatically detects embedded fonts, font types (`Type0/CID`, `TrueType`, `Type1`), and subset prefixes (`ABCDEE+FontName`).
- Performs per-character glyph compatibility checks against the original embedded `PDFont`.
  - When all characters are supported by the original font, text is edited directly while preserving the original embedded font.
  - When an embedded subset lacks newly entered glyphs, the app displays an explicit **Font Compatibility Warning** listing the missing characters instead of silently substituting fonts.
- **Bengali & English Unicode Support**:
  - Uses legally distributable **SIL Open Font License (OFL)** fonts bundled locally (`Noto Sans Bengali`, `Noto Serif Bengali`, `Noto Serif`, `Plus Jakarta Sans`, `JetBrains Mono`).
  - Handles complex Bengali conjuncts (`যুক্তবর্ণ`) and pre-base vowel signs (`ি`, `ে`, `ৈ`, `ো`, `ৌ`) using Android's native **HarfBuzz** shaping engine paired with an invisible embedded `PDType0Font` Unicode layer (`RenderingMode.NEITHER`) so Bengali text renders with 100% typographic fidelity AND remains selectable/searchable in every PDF viewer.

### Signatures & Annotations
- Draw smooth finger signatures on a transparent canvas or import PNG/JPG photos with automatic light-background removal.
- Save transparent PNG signatures locally in Room for 1-tap reuse, with resize and rotation controls before stamping on any PDF page.
- Real translucent `BlendMode.MULTIPLY` highlights, underlines, strikethroughs, freehand vector ink drawings, geometric shapes (rectangle, oval, line, arrow), PDF sticky notes (`PDAnnotationText`), and zero-permission Photo Picker image embedding.

### Document & Page Management
- Storage Access Framework (SAF) open/save/Save As with overwrite-confirmation safety (never overwrites original PDFs without explicit confirmation).
- Local Room database for Recent Documents, pinned files, and automatic offline editing drafts.
- Full lossless Undo/Redo history snapshots.
- Merge PDFs, Split/Extract pages by range or tap selection, Delete/Reorder/Rotate pages, Add Page Numbers, Add Diagonal Watermarks, Compress PDF (with before/after size savings), Image to PDF, AES-128 password-protected PDF unlock & export, full-text Search, Share (`FileProvider`), and Print via the **Android Print Framework**.

### Offline OCR (Scanned PDFs)
- Automatically distinguishes scanned/image-based pages from native text PDFs.
- Powered by open-source **Tesseract4Android (Apache 2.0)** supporting English (`eng`), Bengali (`ben`), and Bilingual (`ben+eng`) offline OCR.
- Supports importing `.traineddata` language packs directly from device storage via SAF, and bundles Apache-2.0 `tessdata_fast` English & Bengali models automatically in GitHub Actions release builds.

## Architecture & Tech Stack
- **Language / UI**: Kotlin, Jetpack Compose, Material 3 (Light default + Dark/System themes), Navigation Compose, Adaptive `NavigationBar` / `NavigationRail`.
- **Architecture**: MVVM (`PdfEditorViewModel` + `StateFlow`) with modular `pdf/`, `data/`, and `ui/` packages.
- **Persistence**: Room (recent documents, saved signatures) + DataStore Preferences (user settings).
- **PDF & OCR Engines**: `com.tom-roush:pdfbox-android` (Apache 2.0), Android `PdfRenderer`, `cz.adaptech.tesseract4android:tesseract4android` (Apache 2.0).
- **APK Size Optimization**: Unused cloud/network SDKs removed, R8 code shrinking (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and PNG crunching enabled in `release`.

## Building & Releasing a Signed APK via GitHub Actions

1. Push this repository to GitHub (via AI Studio's **Push to GitHub** menu or `git push`).
2. Add the following **GitHub Repository Secrets** (`Settings → Secrets and variables → Actions`):
   - `KEYSTORE_BASE64`: Base64-encoded release `.jks` upload keystore (with key alias `upload`)
   - `STORE_PASSWORD`: Keystore password
   - `KEY_PASSWORD`: Key password
3. Push a version tag (e.g., `git tag v1.0.0 && git push origin v1.0.0`) or trigger the **Build & Publish Signed Release APK** workflow manually.
4. The workflow tests the PDF engine, bundles open-source `eng.traineddata` and `ben.traineddata`, runs `gradle :app:assembleRelease`, verifies the signature with `apksigner verify`, and publishes the signed `PDF-Editor-release.apk` under **GitHub Releases**.
