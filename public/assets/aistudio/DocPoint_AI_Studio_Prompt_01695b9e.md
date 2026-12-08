# DocPoint – Android App Build Prompt (for Google AI Studio)

Paste everything below this line into Google AI Studio.

---

## ROLE
You are a senior Android engineer and UI designer. Build **DocPoint**, a complete, production-quality, fully offline Android document app in **Kotlin + Jetpack Compose (Material 3 Expressive)**. Output every file with its full path and complete code (no placeholders, no "TODO", no omitted sections). Make sure the project compiles in Android Studio (latest stable) with no errors.

## APP SUMMARY
DocPoint is an all-in-one document toolbox: read PDFs, unlock password-protected PDFs, scan documents with the camera, convert between PDF and images, extract text from images (OCR), and manage files. Everything runs on-device. No account, no ads in the core flow, no uploads.

## TECH STACK
- Language: Kotlin, minSdk 26, targetSdk 35 (or latest), compileSdk latest
- UI: Jetpack Compose, Material 3 (Expressive components where available), Navigation Compose, edge-to-edge
- Architecture: MVVM, Hilt for DI, Kotlin Coroutines + Flow, single-activity
- Camera: CameraX (Preview, ImageCapture, ImageAnalysis)
- Edge detection / perspective crop / filters: OpenCV for Android
- OCR: Google ML Kit Text Recognition (Latin + Devanagari), with an interface so Tesseract (for Malayalam/Tamil) can be plugged in later
- PDF render: android.graphics.pdf.PdfRenderer (fallback: PdfiumAndroid)
- PDF create/edit/unlock/protect/merge/split: PdfBox-Android (com.tom-roush:pdfbox-android)
- Storage: Room (file library + OCR text index), DataStore (settings), MediaStore/SAF for saving and opening files (no broad storage permission)
- Image loading: Coil
- Biometric: androidx.biometric for app lock

## DESIGN SYSTEM

### Style
Clean, modern, calm, and fast-feeling. Large rounded shapes, generous spacing, big tap targets, subtle motion. Follows Material 3 Expressive: shape morphing on buttons/FAB, spring animations, large headline typography.

### Colors (light / dark)
- Primary: #3B5BDB (indigo blue) / #AFC0FF
- On Primary: #FFFFFF / #0B1F6B
- Secondary: #0CA678 (teal green, used for success and "scan") / #63E6BE
- Tertiary: #F08C00 (warm amber, used for highlights and premium tools) / #FFC078
- Error: #E03131 / #FFA8A8
- Background: #F7F8FC / #0E1015 (true dark; offer a pure AMOLED black #000000 option in settings)
- Surface: #FFFFFF / #161922
- Surface variant: #EBEEF7 / #222633
- Support dynamic color (Material You) on Android 12+, with the palette above as the fallback. Add a toggle in Settings.

### Typography
- Display / Headline: "Plus Jakarta Sans" or "Manrope" (bundle in res/font), SemiBold/Bold
- Body / Label: "Inter" or system default, Regular/Medium
- Scale: Display 36, Headline 28, Title 20, Body 16, Label 13

### Shapes
- Cards: 24dp radius. Buttons: fully rounded. Bottom sheets: 28dp top corners. Dialogs: 28dp. FAB: 20dp squircle that morphs on press.

### Motion
- Shared-element transition from a file card to the viewer
- Spring-based press scale (0.96) on cards and buttons
- Camera shutter pulse, edge-detection polygon animates to the detected corners
- Skeleton shimmer for loading lists

### Iconography
Material Symbols Rounded, 24dp, consistent weight.

## NAVIGATION
Bottom navigation bar with 4 tabs and a center-docked Scan FAB:
1. **Home**
2. **Files** (Library)
3. **Tools**
4. **Settings**

Center extended FAB: **Scan** (opens camera).

## SCREENS

### 1. Onboarding (first launch only, 3 pages)
- "Scan anything" – illustration of a phone scanning a page
- "Unlock, convert, extract" – PDF with a lock opening
- "100% offline and private" – shield icon
- Buttons: Skip / Next / Get started. Ask for camera permission only when the user first taps Scan (not at launch).

### 2. Home
- Top app bar: "DocPoint" title, search icon, avatar-free (no login)
- Search bar (pill-shaped) that searches file names and OCR text
- **Quick actions row** (horizontally scrollable chips with icons): Scan, Image to Text, Exam Photo, Import PDF, Unlock PDF, Merge PDF, Compress
- **Recent files** section: grid (2 columns) of file cards with thumbnail, name, date, size, and a type badge (PDF/JPG/PNG/TXT)
- Empty state: illustration + "Scan your first document" button

### 3. Files (Library)
- Tabs: All, PDFs, Images, Text
- Sort (date, name, size) and grid/list toggle
- Long-press to multi-select, then a contextual top bar: Share, Merge, Delete, Move to folder
- Folders and tags support
- Each item: overflow menu with Rename, Share, Export as…, Compress, Protect, Unlock, Delete
- Swipe to delete with Undo snackbar

### 4. Camera Scanner
- Full-screen CameraX preview with a live edge-detection overlay (polygon around the page, animated)
- Top bar: flash toggle, auto-capture toggle, close
- Mode selector (pill switcher above the shutter): **Document, ID Card, Book, Receipt, Image to Text**
- Bottom: gallery import button (left), large shutter (center), thumbnail of last scan with page-count badge (right)
- Auto-capture when the page is steady and fully detected
- Batch mode: keep scanning, pages stack up
- ID Card mode: guides for front then back, then both placed on one A4 page

### 5. Scan Review and Edit
- Horizontal pager of captured pages with page indicators
- Bottom tool bar: Crop (draggable corner handles with magnifier loupe), Rotate, Filter, Reorder, Delete, Add page
- Filters (preview thumbnails): Original, Auto-enhance, Magic Color, Grayscale, Black and White, Remove shadows
- Top right: **Save** button, opens the Export sheet

### 6. Export Sheet (bottom sheet)
- File name field (auto-suggested from OCR title or date, e.g. "Scan_2026-12-08")
- Format chips: **PDF, JPG, PNG, WebP, TXT (OCR), DOCX**
- Options: quality slider, page size (A4, Letter, Original), compress to target size (e.g. 200 KB / 500 KB / 1 MB / custom)
- Buttons: Save, Save and Share

### 7. PDF Viewer
- Smooth vertical scrolling with pinch-zoom, double-tap to zoom, fast scroller with page thumbnails
- Top bar: back, title, search-in-document, overflow menu
- Bottom bar: page jump (Page 4 / 20), night mode, read aloud, bookmark, annotate
- Annotations: highlight, underline, freehand draw, text note, signature (saved in a signature library)
- Overflow: Share, Print, Export as images, Extract text, Protect, Compress, Rotate pages, Delete pages, Document info
- If the PDF is password-protected: show the **Unlock dialog** (see below)

### 8. Unlock PDF
- Shown automatically when a protected PDF is opened, and available from Tools
- Password field with show/hide
- Wording: "Enter the password for this file to unlock it. DocPoint can only unlock files you have the password for."
- On success: viewer opens, plus a prompt "Save an unprotected copy?"
- On wrong password: inline error with shake animation
- Do NOT implement password cracking, brute force, or any bypass of unknown passwords.

### 9. PDF to Image
- Choose a PDF, select pages (all / range / pick), format (JPG, PNG, WebP), DPI (72 / 150 / 300), quality
- Progress card with cancel; result saved to Pictures/DocPoint via MediaStore; "Share" and "Open folder"

### 10. Image to Text (OCR)
- Sources: camera (live), gallery, PDF page, shared image from other apps
- Live mode: text boxes overlaid on the camera preview, tap a block to select
- Result screen: editable text field with toolbar (Copy, Share, Select all, Translate (optional hook), Read aloud, Save as TXT, DOCX, or searchable PDF)
- Language picker with auto-detect; store recognized text in Room for library search
- Table detection (beta): export to CSV

### 11. Tools (grid of cards, grouped)
- **Convert**: Image to PDF, PDF to Image, Image to Text, Convert image format (JPG/PNG/WebP)
- **PDF tools**: Merge, Split, Compress (target size), Rotate, Reorder pages, Extract pages, Protect (add password), Unlock, Watermark, Page numbers, Sign PDF, Redact, Remove metadata
- **Utilities**: **Exam Photo & Signature Resizer** (featured card at the top of Tools), ID Card Scan, Passport Photo Maker (35x45 mm, print sheet layouts), Receipt Scanner (extract total/date to CSV), QR/Barcode scanner, Signature Maker
- Each tool opens a guided flow: pick file(s), set options, run, preview, save

### 12. Settings
- Appearance: theme (System/Light/Dark), AMOLED black, dynamic color toggle
- Scanning: default format, default quality, auto-capture, default page size, save location
- OCR: default language, download language packs
- Security: **App lock** (biometric/PIN), hide thumbnails in recents
- Storage: clear cache, manage library
- About: version, privacy policy link, open-source licenses, rate app, contact

### 13. Exam Photo & Signature Resizer
Purpose: let users prepare photo and signature images that meet the exact size, pixel and KB limits of Indian exam application portals, fully offline.

**Flow**
1. **Choose exam** (searchable list with exam logos/initials): Kerala PSC, SSC, UPSC, IBPS/SBI, RRB, TNPSC, UPPSC, MPSC, BPSC, plus **Custom**.
2. **Choose type** (segmented control): Photo, Signature, Combined (only where the exam needs one file, e.g. UPPSC).
3. **Pick image**: camera (with a guide overlay), gallery, or a scanned document. For signatures, offer "Photograph signature on white paper" with auto-crop and background whitening.
4. **Adjust**: a crop box locked to the required aspect ratio, with pinch/drag. Photo: face-position guide covering about 75% of the frame (UPSC rule). Signature: crop tightly so it fills about 80% of the box (SSC rule).
5. **Result screen**: shows final pixel size, file size in KB, and a green/red check for every rule (dimensions, KB range, format JPG). Buttons: Save, Share, Re-adjust.

**Processing engine**
- Resize to the exact pixel dimensions, then compress JPEG with a **binary search on quality** (from 100 down to 10) until the file size lands inside the allowed KB range. If it cannot reach the range at the exact dimensions, show a clear message.
- If the file is below the minimum KB, raise quality, or if it still falls short, pad safely (for example, re-encode at higher quality or add allowed JPEG metadata) so the size is within range without distorting the image.
- Support exams that give dimensions in cm: convert using 300 DPI (3.5 x 4.5 cm is about 413 x 531 px) and embed the DPI in the JPEG.
- Photo clean-up: optional background whitening/lightening, brightness and contrast, and auto-straighten.
- Signature clean-up: convert to high-contrast black/blue ink on a pure white background, and remove paper shadows (OpenCV adaptive threshold).
- **Text strip** (for presets that require it, such as Kerala PSC): add the name and date of the photo at the bottom, with editable name and date fields and a live preview. The strip is included within the required pixel size.
- **Combined image** (UPPSC): place photo and signature on one canvas at the required size and total KB limit.
- **Triple signature** (UPSC): optionally stack the signature three times vertically on one white canvas.
- Always output JPG/JPEG, and save to Pictures/DocPoint/Exam via MediaStore with a clear name such as `KeralaPSC_Photo_150x200.jpg`.

**Preset data (store in assets/exam_presets.json and load into Room; users can edit values and add custom presets)**

| Exam | Photo | Signature | Rules shown in app |
|---|---|---|---|
| Kerala PSC (Thulasi) | 150 x 200 px, max 30 KB (print 4.5 x 3.5 cm) | 150 x 100 px, max 30 KB | Light/white background; name and date of photo at the bottom; signature in black/blue ink on plain white paper |
| SSC (CGL, CHSL, MTS, GD) | about 200 x 240 px, 20 to 50 KB (live capture via SSC app/webcam where required) | about 140 x 60 px (6.0 x 2.0 cm), 10 to 20 KB | Plain light background; no spectacles, caps or filters; signature in black/blue ink on white paper, filling about 80% of the box |
| UPSC (Civil Services, CDS, NDA) | 350 x 350 to 500 x 500 px, 20 to 200 KB (live capture required) | 350 x 350 to 500 x 500 px, 20 to 100 KB | Face covers 75% of the frame; sign 3 times vertically in black ink on white paper, in one file |
| IBPS / SBI (PO, Clerk, RRB) | 200 x 230 px, 20 to 50 KB (live capture also required on the portal) | 140 x 60 px, 10 to 20 KB | Signature in black ink on white paper; no capital or block letters |
| RRB (NTPC, ALP, Group D) | 3.5 x 4.5 cm, 30 to 70 KB (live capture on newer portals) | min 140 x 60 px, 30 to 49 KB | Signature in black ink on white paper; no capital or block letters |
| TNPSC | 275 x 354 px, 20 to 50 KB | 275 x 118 px, 10 to 20 KB | |
| UPPSC | Combined photo + signature, 3.5 x 6.0 cm, max 50 KB | (combined) | |
| MPSC | 3.5 x 4.5 cm, 20 to 50 KB | 10 to 20 KB | |
| BPSC | live photo | Hindi and English signatures, under 20 KB each | |

Each preset record: `examId, name, photo{widthPx, heightPx, minKb, maxKb, widthCm, heightCm}, signature{...}, combined{...}, rules[], needsTextStrip, liveCaptureNote, lastUpdated`.

**Important UX notes**
- Show a visible note on every preset: "Exam specifications can change with each notification. Check the official notification before uploading." Add an **Edit preset** button and **Create custom preset** (width, height, min KB, max KB, format).
- Where an exam requires **live capture** (SSC, UPSC, IBPS/SBI, RRB on some portals), show a banner: "This portal may require a live photo taken on its own page. Use this tool only for fields that accept uploads." Do not claim the app replaces live capture.
- Keep a **Recent exam files** list and a "Resize both photo and signature" shortcut that runs the two flows one after the other for the same exam.
- Unit-test the compression routine against every preset, asserting the pixel size and KB range.

## DATA MODEL (Room)
- `DocumentEntity(id, name, path/uri, type, sizeBytes, pageCount, createdAt, modifiedAt, folderId, ocrText, isFavorite)`
- `FolderEntity(id, name, createdAt)`
- `SignatureEntity(id, path, createdAt)`
- `ExamPresetEntity(id, examId, name, photoSpec, signatureSpec, combinedSpec, rules, needsTextStrip, isCustom, lastUpdated)`, seeded from `assets/exam_presets.json`
- Full-text search over name + ocrText (FTS4)

## PERMISSIONS AND PRIVACY
- Camera permission requested just in time
- Use the Storage Access Framework and MediaStore. Do NOT request MANAGE_EXTERNAL_STORAGE
- No INTERNET permission needed for core features (if any optional online feature is added, it must be clearly opt-in)
- Never log or transmit document content
- Wrap all PDF/image processing in coroutines on Dispatchers.IO, with progress states and error handling (corrupt file, out of memory, wrong password)

## QUALITY REQUIREMENTS
- Handle large PDFs (200+ pages) with lazy page rendering and bitmap caching
- Handle configuration changes and process death (SavedStateHandle)
- Accessibility: content descriptions, 48dp touch targets, support font scaling and TalkBack
- Light and dark previews for all screens
- Unit tests for the PDF utilities and a basic Compose UI test for the scan flow
- Proguard/R8 rules included for PdfBox, OpenCV, ML Kit

## DELIVERABLES (output in this order)
1. Project structure tree
2. `build.gradle.kts` (project and app) and `libs.versions.toml` with all dependencies
3. `AndroidManifest.xml`
4. Theme files: `Color.kt`, `Type.kt`, `Shape.kt`, `Theme.kt`
5. Navigation graph and `MainActivity`
6. Data layer: Room entities, DAOs, database, repositories, DataStore
7. Domain/utility layer: PDF engine (render, unlock, protect, merge, split, compress), image processing (OpenCV crop/filter), OCR engine, export engine, exam photo/signature resizer (preset loader, resize + JPEG quality binary search to hit KB range, text strip, combined canvas)
8. ViewModels and UI for every screen above, with reusable components
9. README with setup steps, and notes for generating the Play Store release build (AAB, signing, shrinking)

Start with items 1 to 4, then continue until all deliverables are complete. If output length is a limit, stop at a clean file boundary and tell me which file to continue from.
