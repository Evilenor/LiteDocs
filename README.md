<p align="center">
  <img src="docs/icon.svg" width="112" alt="LiteDocs icon">
</p>

<h1 align="center">LiteDocs</h1>

<p align="center">
  <b>A featherweight PowerPoint viewer, universal document &amp; book reader (EPUB/FB2/MOBI/ODT/HTML/CBZ), PDF viewer with tools, manga reader, document &amp; ID-card scanner and photo-to-PDF maker for Android.</b><br>
  About 300&nbsp;KB. Zero runtime dependencies. No ads, no accounts, no tracking.
</p>

<p align="center">
  <a href="https://github.com/Evilenor/LiteDocs/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Evilenor/LiteDocs?style=flat-square&color=4C8DF6"></a>
  <a href="https://github.com/Evilenor/LiteDocs/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/Evilenor/LiteDocs/total?style=flat-square&color=2F6FD8"></a>
  <img alt="Android 5.0+" src="https://img.shields.io/badge/Android-5.0%2B-3DDC84?style=flat-square">
  <img alt="Dependencies: 0" src="https://img.shields.io/badge/dependencies-0-success?style=flat-square">
  <a href="LICENSE"><img alt="Proprietary license" src="https://img.shields.io/badge/license-Proprietary-lightgrey?style=flat-square"></a>
  <a href="https://the-evilenor.vercel.app/support"><img alt="Donate" src="https://img.shields.io/badge/%E2%99%A5%20donate-keep%20it%20free-ff4d6d?style=flat-square"></a>
</p>

<p align="center">
  <a href="https://github.com/Evilenor/LiteDocs/releases/latest"><b>Download the APK</b></a> ·
  <a href="CHANGELOG.md">Changelog</a> ·
  <a href="https://the-evilenor.vercel.app/support">♥ Support</a> ·
  <a href="README.fa.md">فارسی</a>
</p>

<p align="center">
  <img src="docs/images/showcase.png" alt="LiteDocs screenshots: slide viewer, Images to PDF editor, finished PDF, in-app update" width="100%">
</p>

---

## Why LiteDocs

Opening a `.pptx` someone sent you in a chat shouldn't need a 300&nbsp;MB office suite. Scanning a receipt or turning five photos into one clean PDF shouldn't need an account, a subscription or a watermark. LiteDocs does all of it, in a package smaller than a single phone photo, and updates itself.

| | |
|---|---|
| **Tiny** | The release APK is about 300&nbsp;KB. Only Android platform APIs are used at runtime. There is not a single third-party runtime library. |
| **Fast** | Slides are parsed only when they scroll into view, rendered lazily and cached, with a bitmap pool and 16-bit colour for flat slides — so a big deck opens near-instantly and uses far less memory. Global search caches each file's text once; the home screen appears without waiting for the update check or file cleanup. |
| **Private** | No analytics, no ads, no permissions to read your files. Your documents never leave the phone. |
| **Self-updating** | The app notices new releases by itself and keeps a dot on the **⋯** button until you update. Download once: it is remembered, verified, and offered for install even after you close the app. |
| **English UI, any language inside** | The interface is English, but right-to-left text (Persian, Arabic) inside slides and documents renders correctly. |

## Features

### PowerPoint viewer
- Opens `.pptx` from file managers, Telegram, WhatsApp, Gmail, browsers, or the *Share* menu.
- Vertical, card-style slide list with a page counter, and pinch-to-zoom.
- Understands slide **masters and layouts** (placeholders inherit position, size, fonts and colours), shapes (rectangles, rounded rectangles, ellipses, lines, freeform paths, groups, **15+ preset shapes** like arrows, stars, hexagons, chevrons), gradient and solid fills, borders, theme colours with tints, **tables**, bullets and numbering, text anchoring and autofit, and pictures with cropping.
- **Right-to-left text** (Persian, Arabic) with correct alignment and bullets.
- Everything is parsed and drawn by the app itself, straight from the file's XML.
- **Speaker notes**: a badge on the slide counter, tap to read notes from any slide.
- **Slide search** (**⋯ > Search slides**): full-text search across shapes, tables and notes.
- **Go to slide** (**⋯ > Go to slide**): slider and number input to jump instantly.
- **Share current slide** (**⋯ > Share current slide**): renders the visible slide as a PNG.
- **Keep screen on** toggle in the overflow menu.
- **Export as PDF** (**⋯ > Export as PDF**): every slide is rendered to a page, then you can save, open or share the file.
- **Recent files** on the start screen with relative timestamps, slide count and remembered position. Long-press one for its details (type, count, size, last opened); sort them by recency, name or type from the menu.
- **Global search** (**⋯ > Search all files**): searches the text of every recent file — presentations, documents, books, HTML and sheets — with a snippet per hit; tap to jump to that slide, block or row. PDFs are excluded here; use Search in PDF inside the PDF viewer on Android 15+.
- **Bookmarks** (**⋯ > Bookmark**): save the current slide; the home screen lists them, tap to jump back, long-press to delete.
- **Night mode** (**⋯ > Night mode**): dims the slides for reading in the dark; remembered across sessions.

### Universal document viewer
Open a file someone sent you without installing an office suite: **Open document** on the start screen, in the menu, or from any app's *Share* menu.

- **Word (`.docx`, `.docm`, `.dotx`):** styles and headings, bullets and numbering, tables, right-to-left text, inline images. Macro-enabled and template files open as ordinary documents; macros are never executed.
- **Books (`.epub`, `.fb2`, `.mobi`, `.prc`, `.azw`, `.odt`, `.ott`, `.fodt`, `.html`, `.htm`, `.xhtml`):** FB2 also opens inside `.zip`, images included. A table of contents is built from headings (for DOCX, HTML and Markdown too), the counter shows reading percentage and your position is saved automatically.
- **MOBI:** DRM-free PalmDOC/MOBI 6 books (compression 1 or 2) with EXTH title/author and cover extraction. DRM-protected, HUFF/CDIC and KF8/AZW3 books are rejected with a clear message rather than misread. Body images and NCX indexes are not rendered yet.
- **HTML:** local HTML/HTM/XHTML is converted by a small built-in reader with headings, paragraphs, lists, quotes, preformatted text, emphasis, tables as text rows and HTML entities. Scripts, styles, frames and remote resources are never executed or loaded, so it is a safe reading subset rather than a browser engine.
- **Comics/manga (`.cbz`):** paged reading with LTR/RTL direction, cover-aware double-page spreads, whole-page / fit-width / fit-height modes, pinch and double-tap zoom, panning, edge-tap page turns and centre-tap to hide the chrome; or continuous Webtoon mode. A layout panel previews each choice live and safely rolls it back on Cancel.
- **Sheets (`.xlsx`, `.csv`):** sheet tabs, A/B/C column headers, column widths, cell colours, merged cells, Excel-style date and percent formatting, go-to-row. CSV files open as a single sheet with a bold header row.
- **Plain text:** `.txt`, `.rtf` (bold/italic/underline, Unicode escapes) and Markdown (headings, bullets, `**bold**`, `*italic*`, `` `code` ``).
- **Legacy Office, text-only:** old `.doc`, `.ppt` and `.xls` files open as recovered plain text, with a clear note that formatting, tables and images are lost.
- **Everywhere:** full-text search, text size 0.8–2.0×, typeface/line-spacing/margin controls, pinch-to-zoom, share the original file, open externally, reading options, bookmarks, and recent files with block/row counts.
- Limits, stated up front in the app: XLSX is capped at 5,000 rows / 100 columns, DOCX at 2,000 blocks.

### Reading comfort
Open **Reading options** from any reader's menu to adjust your reading session without leaving the page:

- **Themes:** Day, Sepia, Night and Console (documents); Day, Sepia and Night for rendered pages such as PDF and comics.
- **Typography:** text size 80–200%, System / Serif / Monospace typeface, line spacing 85–150% and Compact / Balanced / Wide page margins.
- **Screen comfort:** brightness slider with a **Follow system brightness** switch, plus keep-screen-on.
- Changes preview live. **Cancel**, Back or an outside tap restores the opening settings, so an experiment never leaves the reader changed accidentally. Preferences are stored locally on the device.

### Home, library and continuity

- The home screen opens with a **Continue reading** card for the freshest document, with type, position and progress line. Recent files show progress, real file-type icons and resume at the exact saved position.
- The **Library** now has a designed card list with covers, reading-progress bars, search, collections, status, sort and an actionable empty state with an **Add folder** button. It scans every supported document format, not only books and comics.
- Small screens and narrow layouts stay usable: reading panels scroll instead of clipping, page taps are optional shortcuts, and every key action also has a labelled menu entry.

### Library, quotes and read aloud

- **Library** on the start screen: pick a folder once (the system folder picker, so no storage permission is needed) and its books and comics appear with covers, title, author and series read from the files. Search, sort by title/author/date/format, mark Unread/Reading/Finished, and group books into collections.
- **Quotes**: long-press a paragraph while reading to save it with your own note; every quote from every book lives in one list, and tapping one jumps back to the paragraph. A paragraph can also be copied, translated or looked up in apps installed on the phone.
- **Read aloud**: from the reading menu, in the background with the screen off, at 0.75×–1.5× speed. It uses the phone's built-in text-to-speech voices, so it works fully offline; a voice only exists for languages the phone has installed.

### Document & ID-card scanner
A CamScanner-style scanner with no account, no ads and no upload: **Scan document** on the start screen, in the menu, or as a launcher shortcut.

- **Take photos or pick them** from the gallery, several pages in a row. The photo is taken by your phone's own camera app, so LiteDocs needs **no camera permission**.
- **Automatic page detection** proposes the outline of the paper, and you can drag the four corners to fix it (or tap *Full photo* / *Auto*). The page is straightened (perspective corrected) on the device.
- **Filters:** *Original*, *Clean* (removes shadows and evens out the paper), *B&W*, *Gray* and *Magic* (stronger levels, saturation boost and light sharpening for dull pages), with a live preview. Rotate any page.
- **Undo**: remove the last captured page without starting over.
- **Save images**: every captured page can also be saved as a JPEG in Downloads.
- **PDF quality choice**: pick *Original*, *Smart* or *Small* before building the scan PDF (remembered for next time).
- **ID-card mode**: capture front and back of an ID card, then both sides are composited onto one A4 page at 200 DPI — ready for forms, applications and photocopies.
- **Create PDF** from all the pages, then save to Downloads, open or share. Each page is stored as a JPEG with a long edge of up to 2600&nbsp;px, which keeps text sharp and files small.
- All the image processing is our own code, with no ML library and no Google Play Services, so it works on any phone.

### Images to PDF
Select photos in your gallery, tap **Share > Create PDF**, and get a clean, professional PDF in seconds.

- **Reorder, rotate, remove** pages before creating.
- **Page size:** Fit (page matches each image), A4 or Letter. Portrait and landscape are chosen per image.
- **Margins:** none, small or normal.
- **Honours EXIF orientation**, so phone photos come out the right way up. Transparent PNGs are flattened onto white.
- **Share, save to Downloads, or open** the finished file, with the size and the saving versus your originals shown.

#### Compression that respects your pictures

| Preset | What it does | Best for |
|---|---|---|
| **Original** | No resampling. JPEGs are embedded **byte-for-byte**, PNGs stay lossless. | Archiving, maximum fidelity |
| **High** | Up to 300 dpi / 3600 px, JPEG q90. PNG screenshots stay lossless. | Printing |
| **Smart** *(default)* | Up to 200 dpi / 2600 px, JPEG q82. Looks identical on screen and in print, far smaller. | Everyday use |
| **Small** | Up to 130 dpi / 1600 px, JPEG q68. | Chat and email |

Under the hood there is no PDF library. LiteDocs writes the PDF itself and embeds JPEG data directly, so a photo that is already small enough is **never re-encoded**. Images are only downscaled when they carry more pixels than the page can show at the chosen resolution.

In our emulator test (a 4000×3000 photo, a small JPEG and a text-heavy PNG screenshot, 1.5&nbsp;MB in total) the results were 1.50&nbsp;MB with *Original*, 758&nbsp;kB with *Smart* and 356&nbsp;kB with *Small*.

### PDF viewer
Open any PDF from a file manager, browser, or the *Open PDF* tile on the start screen. Built on Android's `PdfRenderer` (API 21+), no libraries.

- **Pinch-to-zoom** that keeps the point under your fingers (no jump to the top-left on one-page PDFs), two-finger pan, double-tap zoom, and **page jump** (slider + number input). The page counter follows the page at the centre of the viewport, even at deep zoom.
- **Search in PDF** on **Android 15+**, powered by the platform's PDF text layer. It lists matching pages and jumps to a hit; older Android versions explain clearly why this feature needs Android 15.
- **Share**, **save to Downloads**, or **open externally** in another app.
- **Keep screen on** toggle.
- **Night mode** (**⋯ > Night mode**) dims the pages for reading in the dark; **Bookmark** (**⋯ > Bookmark**) saves the current page to the home screen's Bookmarks section.
- LiteDocs registers itself as a PDF handler, so tapping any `.pdf` file can open it directly. It also accepts PDFs from any app's *Share* menu.

### PDF tools
**PDF Tools** on the start screen (or in the menu): compress, merge and split PDFs, all offline.

- **Compress:** tries a lossless rebuild first. It re-deflates the compressed streams inside classic xref-table PDFs and only keeps the result when it saves at least 5% — text stays text. If that cannot help, it offers a rendered rebuild at Keep (200 dpi), Balanced (170 dpi) or Small (130 dpi), and says plainly that every page becomes an image. Pick several PDFs at once and they are compressed in a row, each with its own Save button in the results list.
- **Merge:** pick two or more PDFs; they are joined in the order you picked them.
- **Split:** pick a page range and get just those pages as a new PDF.
- Every result can be shared, saved to Downloads or opened in the viewer.

### Updates
- Checks GitHub Releases at most every 6 hours (and on demand from **⋯ > Check for updates**).
- Tap the update bar to read *What's new*, then **Update**.
- Until you update, a red dot stays on the **⋯** button and the menu entry reads *Update to v…* or *Install v…*.
- A finished download is remembered: even after you close the app or go offline, the bar comes back as "ready to install" and you do not have to download again.
- The APK is verified (size, SHA-256, package identity) before Android's installer opens, and Android refuses anything not signed with the same key.

## Install

1. Download `LiteDocs.apk` from the [latest release](https://github.com/Evilenor/LiteDocs/releases/latest).
2. Open it. If Android asks, allow installs from your browser or file manager.
3. Done. Future versions install from inside the app.

Requires **Android 5.0 (API 21)** or newer. Integrity: each release ships a `.sha256` file (`sha256sum -c LiteDocs.apk.sha256`).

## Using it

- **View a presentation:** open any `.pptx` file, or launch the app and tap *Open PowerPoint*. Use the overflow menu for speaker notes, slide search, go-to, share, and export.
- **View a PDF:** open any `.pdf` file, or tap *Open PDF* on the start screen.
- **View a document:** open `.docx`/`.docm`/`.dotx`, `.xlsx`/`.xlsm`/`.xltx`, `.csv`, `.txt`, `.rtf`, Markdown, `.html`/`.htm`/`.xhtml`, `.odt`/`.ott`/`.fodt`, `.mobi`/`.prc`/`.azw`, or legacy `.doc`/`.ppt`/`.xls`, or tap *Open document* on the start screen. Legacy Office files open as recovered plain text.
- **Read a book or comic:** open `.epub`, `.fb2`, `.mobi`, `.odt`, `.html` or a `.cbz` comic — or tap *Library* on the start screen, pick a folder once, and browse everything in it with covers and reading status. Long-press a paragraph to save it under *Quotes*, use *Read aloud* from the reading menu, and use *Comic layout* for RTL manga, double-page spreads, fit modes and Webtoon scrolling.
- **Shrink, join or cut a PDF:** tap *PDF Tools*, pick *Compress*, *Merge* or *Split*, and choose a quality preset for rebuilds.
- **Scan a document:** tap *Scan document*, take or pick photos, adjust the corners, choose a filter, then *Create PDF*. For ID cards, tap *ID Card* for a 2-sided scan onto one page. Long-press the app icon for a shortcut.
- **Make a PDF from photos:** select images in Gallery / Photos / Files, tap *Share*, choose **Create PDF**. Or long-press the app icon and pick *Images to PDF*.

## Limitations

LiteDocs is deliberately minimal:

- Charts and SmartArt are not rendered; some less common preset shapes may fall back to rectangles.
- Animations, transitions and embedded fonts are ignored (system fonts are used).
- Only `.pptx` is supported, not legacy `.ppt` — but legacy `.doc`/`.ppt`/`.xls` open as plain text in the document viewer.
- Lossless PDF compression only works on classic xref-table PDFs; other PDFs fall back to a rendered rebuild, which turns pages into images (text can no longer be selected).
- Global search covers recent files only and does not search inside PDFs. In-viewer PDF search is available on Android 15+; older Android versions render PDFs as images.
- XLSX is capped at 5,000 rows / 100 columns and DOCX at 2,000 blocks; the viewer says so when the cap is hit.
- DRM-protected books, KF8/AZW3, HUFF/CDIC MOBI, DJVU, CHM, CBR/RAR and OCR are not supported in this base release. A narrow DRM-free MOBI 6 reader fits the budget; the others need heavier decoders or licensing changes. MOBI body images and NCX navigation are not yet rendered.
- HTML support is a safe reading subset (no browser engine, CSS layout, scripts or remote assets); CBZ is the only comic archive format.
- Page reordering uses the ◀ ▶ buttons rather than drag and drop.
- The scanner has **no OCR** (no searchable text). Automatic edge detection works best on a plain background; on a busy one, drag the corners by hand.
- On very low-memory phones the scanner reduces the page resolution automatically; this has only been tested on an emulator so far.

Rendering fidelity has been checked on an Android 15 emulator with test decks; real-world files vary, so please [open an issue](https://github.com/Evilenor/LiteDocs/issues) with a sample if something looks wrong.

## Privacy

LiteDocs has no analytics and no ads. Its only network traffic is the update check (`GET api.github.com/.../releases/latest`) and, when you tap Update, the APK download from GitHub. Files you open, scan or convert are processed on the device. Scanning uses your phone's camera app to take the photo, so LiteDocs never asks for the camera permission. The **Donate** button only opens the support page in your browser; the app itself sends nothing. Declared permissions: `INTERNET` (updates) and `REQUEST_INSTALL_PACKAGES` (to hand the verified update to Android's installer), plus the normal install-time `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permissions that let read-aloud keep playing in the background — neither of those ever prompts.

## Build from source

```bash
git clone https://github.com/Evilenor/LiteDocs.git
cd LiteDocs
./gradlew testReleaseUnitTest assembleRelease lintRelease   # JDK 17 + Android SDK 35
```

The APK lands in `app/build/outputs/apk/release/`. Without signing secrets it is signed with the debug key.
CI runs the pure-JVM test suite, builds the release APK, runs Android Lint and enforces a hard **500,000-byte** APK budget with a per-bucket size report. JUnit is test-only and is never packaged.

### Project layout

```
app/src/main/java/com/litepptx/viewer/
  MainActivity.kt        viewer screen, update bar
  OfficeViewerActivity.kt  Word / Sheets / books / plain-text viewer
  ComicViewerActivity.kt CBZ comic viewer
  LibraryActivity.kt     folder library: covers, search, sort, collections, reading status
  QuotesActivity.kt      every saved quote from every book, in one list
  ReaderPanel.kt         shared live reading-options panel (theme, text, brightness, awake)
  ReadingSettings.kt     pure typography rules (size, font, spacing, margins)
  ComicLayout.kt         pure manga paging/spread/fit/tap rules
  ComicPagerView.kt      paged manga surface: RTL, spreads, zoom, pan, fit modes
  ComicPanel.kt          live layout settings with safe rollback
  TtsService.kt          background read-aloud with the phone's built-in voices
  PdfToolsActivity.kt    compress, merge and split PDFs
  PdfMakerActivity.kt    Images to PDF editor and share target
  ScanActivity.kt        document scanner: capture, crop, filter, PDF
  scan/                  page detection, perspective warp, filters, crop view
  books/                 EPUB / FB2 / ODT / MOBI parsers on the shared document model
  pptx/                  PPTX parser and slide renderer (pure Android APIs)
  office/                OOXML/ODF helpers, DOCX/XLSX, HTML reader, encoding detection, text formats
  pdf/                   streaming PDF writer, image pipeline, slide-to-PDF export, file provider, PDF tools
  update/Updater.kt      GitHub Releases updater
```

### Releasing

GitHub Actions builds and runs Android Lint for pushes to `main`, pull requests, and version tags. Tag builds also check that the tag matches `versionName`, verify the APK package and signature, compare the signing certificate with the latest release, and generate a SHA-256 checksum. The release job has write access only when publishing a version tag.

For a new repository, or if the workflow secrets are missing, add these **repository Actions secrets** under **Settings → Secrets and variables → Actions**. Keep the values private; never commit the keystore or passwords:

| Secret | Value |
|---|---|
| `LITE_KEYSTORE_B64` | Base64-encoded release keystore (`.jks`) |
| `LITE_KEYSTORE_PASSWORD` | Keystore password |
| `LITE_KEY_ALIAS` | Signing key alias |
| `LITE_KEY_PASSWORD` | Signing key password |

Each release must use the same keystore as earlier releases so Android can install it as an update. A tagged build fails if any signing secret is missing or invalid; it never publishes a debug-signed APK. Build on `main` and wait for CI before tagging:

```bash
# 1. bump versionCode and versionName in app/build.gradle.kts
# 2. update README files, CHANGELOG.md, and release-notes/vX.Y.Z.md
# 3. commit and push the changes to main; wait for the build workflow
git tag vX.Y.Z
git push origin vX.Y.Z
```

The tag workflow builds the APK with the stored release key, checks the signature and package version, computes SHA-256, then publishes `LiteDocs.apk` and `LiteDocs.apk.sha256` as the latest GitHub Release. The in-app updater reads that release.

## Support LiteDocs ♥

LiteDocs is free, open source and ad-free, and it will stay that way. If it saved you time, a donation keeps it maintained and lets me keep building small, honest tools.

<p align="center">
  <a href="https://the-evilenor.vercel.app/support"><img src="https://img.shields.io/badge/%E2%99%A5%20Support%20LiteDocs-the--evilenor.vercel.app%2Fsupport-ff4d6d?style=for-the-badge" alt="Support LiteDocs: the-evilenor.vercel.app/support"></a>
</p>

It is also one tap away inside the app: the **Donate** card on the start screen and **⋯ → Donate ♥**. Can't donate? Starring the repo, sharing it with a friend or reporting a bug helps just as much.

## License

LiteDocs is proprietary software. Copyright (c) 2026 Evilenor. All rights reserved.
The source code is published for review only — see [LICENSE](LICENSE). You may use the official app for free, but you may not copy, rebrand, redistribute, or claim the work as your own.
