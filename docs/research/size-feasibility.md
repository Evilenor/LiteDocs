# LiteDocs size and format feasibility

**Date:** 2026-12-26. **Scope:** Android architecture and APK-size research for coming LiteDocs releases. No local build, test, install, or emulator was run. The only artifact inspected locally was the official CI-published v1.9.0 APK.

**Reading the numbers.** “Measured” means read from the official APK or an upstream artifact using HTTP metadata/ZIP inspection. “Estimate” means a planning range. Library APK deltas are uncertain because R8 cannot remove code reached through reflection, JNI, or serialization. Growth figures are compressed-APK estimates unless called measured.

I use decimal ceilings: 500 KB = 500,000 bytes and 1 MB = 1,000,000 bytes. If “500 KB” means 500 KiB (512,000 bytes), add 12,000 bytes to headroom. Headroom on v1.9.0 is **240,237 bytes** to 500,000 and **740,237 bytes** to 1,000,000.

## Bottom line

LiteDocs can remain a useful **text-first universal reader under 500 KB**, but not a high-fidelity reader of every historical or native format. The realistic product is the current platform-backed document/PDF reader plus DRM-free EPUB/FB2/ODT/CBZ, a narrow pure-Kotlin MOBI/AZW3 reader, stronger manga controls, a better CSS subset, and platform PDF search on Android 15+. **CBR/RAR, OCR, DjVu, CHM, and high-fidelity PDF text extraction on Android 11 are separate, optional capabilities**, unless the owner raises the ceiling to 1 MB and accepts third-party/native code.

Keep the GitHub-distributed base APK dependency-free, with a hard 500,000-byte gate. Take a CI-only size spike for Junrar if CBR is a must; do not put MuPDF, PDFBox, Readium, Tesseract, or ML Kit in the base. A separate optional “Extras” app or Play on-demand module is the honest home for heavy formats and OCR.

## 1. Measured v1.9.0 APK decomposition

I downloaded the official [v1.9.0 release asset](https://github.com/Evilenor/LiteDocs/releases/tag/v1.9.0) (259,763 bytes; SHA-256 `fb76d77137d722e3ccba9086a9867b26c5b4e1d8800f8703e78b29c5239c0ddb`, matching the release API digest) and read its ZIP directory and DEX header without extracting or executing it.

| APK component | Uncompressed bytes | Contribution to APK | Share | Reading |
|---|---:|---:|---:|---|
| `classes.dex` | 342,312 | 173,537 | 66.8% | All app code after R8, including used Kotlin runtime code |
| `res/**` (60 files) | 101,772 | 32,744 | 12.6% | Layouts, drawables, menus, compiled XML |
| `resources.arsc` | 31,800 | 31,800 | 12.2% | Stored uncompressed (100% ratio) |
| `AndroidManifest.xml` | 19,380 | 3,563 | 1.4% | Compiled manifest |
| `META-INF/**` (5 files) | 12,686 | 6,829 | 2.6% | v1 signature files and manifest |
| `kotlin-tooling-metadata.json` | 624 | 284 | 0.1% | Removable metadata, negligible gain |
| APK Signing Block | — | 4,096 | 1.6% | v2/v3 block; fixed overhead |
| ZIP local headers, central directory, EOCD | — | 6,910 | 2.7% | 69 entries plus index |
| **Total** | **508,574 in entries** | **259,763** | **100%** | compressed entries total 248,757, plus 11,006 overhead |

This matters: **two-thirds of the APK is DEX**, so features and dependencies dominate; shaving resource XML is secondary. Resource shrinking already leaves only **35 drawables, 14 layouts, 5 menus, 280 strings, one style, one mipmap, one XML resource**, with one locale. The source is about 12,700 Kotlin lines (566 KB), but source bytes correlate poorly with DEX bytes. R8 reports 279 class definitions, 2,016 method IDs and 2,458 string IDs; it renamed most types, so app logic versus Kotlin stdlib cannot be split reliably. This is still a **zero-declared-dependency** build; Kotlin runtime code is included and counted.

A 500 KB ceiling therefore allows the compressed DEX to grow by roughly 90% if resources stay flat. That is enough for several custom parsers, not enough for a general-purpose rendering engine plus its dependencies.

## 2. Format and feature feasibility

For each row, “delta” is the estimated compressed APK growth over v1.9.0, assuming UI reuse and a narrow scope. Estimates are not additive guarantees; R8 and new UI strings can move the result.

| Capability | Sensible route | Delta (estimate) | License / maintenance | Recommendation |
|---|---|---:|---|---|
| **MOBI/AZW3** | Clean-room Kotlin: PDB record table, PalmDOC decompression, EXTH metadata, then KF8 skeleton/Frag/guide reconstruction for AZW3. Reuse the block model, search, TOC, themes, quotes, TTS. | 25–75 KB for a useful DRM-free text + image subset | No library required. High test burden: PalmDOC and HUFF/CDIC variants, hybrid MOBI/KF8, malformed indexes. | **Best new-format investment** for under 500 KB. Promise only DRM-free MOBI/AZW3, not all Kindle books. |
| **CBR / RAR, including RAR5** | [Junrar](https://github.com/junrar/junrar) is a pure-Java candidate; README claims RAR through v7, multi-part and password-protected archives. Or native libarchive. | Junrar: roughly 80–200 KB after R8, including its SLF4J runtime dependency (needs CI measurement). Native libarchive: multi-MB across ABIs. | Junrar uses the [UnRAR restriction](https://raw.githubusercontent.com/junrar/junrar/master/LICENSE): free extraction is allowed, but the code may not be used to build a RAR-compatible archiver. Not OSI-approved. Native adds NDK ownership. | CI size/licence spike only. If CBR is mandatory, allow the 1 MB ceiling. Do not bundle libarchive in the base. |
| **DjVu** | Native DjVuLibre-class decoder plus Android bridge. | Multi-MB per ABI; not close to either budget. | DjVuLibre is GPL-licensed; incompatible with proprietary closed-source distribution without complying or obtaining other terms. | **Reject from base.** Offer “open with another app”; optional add-on at most. |
| **CHM** | A narrow Kotlin extractor for the ITSF container, decompression, help index, HTML extraction, then the block/HTML renderer. Or native 7-Zip-class code. | Limited extractor: 50–120 KB and high effort; native route: multi-MB. | No small, proven, permissively licensed Android decoder was identified. Compression/index edge cases and security surface are large. | **Not in the next two releases.** Research, not a promised format. |
| **HTML, MHTML, flat ODT (`.fodt`)** | FODT/OTT reuse the ODT XML path. HTML variants can be sanitized into the block model; WebView is a zero-payload alternative. MHTML needs a MIME unwrapper. | 10–30 KB custom; WebView path is mostly UI code. | Pure Kotlin for FODT/OTT. WebView brings device-dependent versions and security work; disable JavaScript and network for local files. | **Good low-risk value**; start with FODT/OTT and a safe HTML subset. |
| **PDF text extraction/search** | On **API 35+**, `PdfRenderer.Page.getTextContents()` and `searchText()` are platform APIs. Below API 35, a custom PDF text engine is not realistic in this budget. | API 35 path: a few KB of UI/index code. PDFBox-Android AAR: 3.25 MB measured archive, unknown R8 delta, likely too large. | Platform API is free and maintained by the OS. PDFBox is Apache-2.0 but its AAR and font/CMap machinery are large. | **Do the API 35 path now**, with an explicit “search requires Android 15+” state. Do not replace PdfRenderer with PDFBox. |
| **OCR** | Bundled Tesseract/ML Kit, on-demand model download, cloud OCR, or a companion app. | Offline: multiple MB plus native models. Tesseract4Android `tessdata_fast` alone measured 4,113,088 bytes for English and 10,562,727 for `osd`; native libraries are additional. | Tesseract4Android is Apache-2.0 but native. ML Kit is proprietary under [ML Kit Terms](https://developers.google.com/ml-kit/terms); unbundled models depend on Play services. Cloud OCR sacrifices offline privacy and adds keys/accounts. | **Never in the 500 KB core.** Opt-in companion/feature module only. |
| **Better EPUB/CSS** | Extend the custom cascade/layout for common EPUB 3 CSS; use a controlled WebView fidelity mode only if needed. | 15–50 KB for a focused CSS subset; WebView adds no rendering engine payload. | High fidelity is open-ended (CSS, fonts, SVG, columns, RTL). [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit) is BSD-3-Clause but brings a framework stack and no MOBI support. | Improve the existing renderer incrementally with golden fixtures. **Do not adopt Readium** for the base APK. |
| **Manga RTL, spreads, crop** | Pure Kotlin page-order logic, spread pairing, cover offset, right-to-left progression, non-destructive whiteness crop and tap zones in the existing comic viewer. | 8–25 KB. | No dependency or licence issue. Needs real-page image tests and careful zoom/pan interaction. | **High ROI; do early.** This directly serves the “manga/comics” goal without format risk. |
| **Cloud sync** | Opt-in WebDAV or direct provider REST using platform `HttpURLConnection` and `org.json`; sync positions, bookmarks, quotes and library metadata, not book files. Keystore-protected credentials. | 20–60 KB for metadata-only sync; broader sync and OAuth/token refresh cost more. | No SDK needed. Ongoing work: authentication UX, conflicts, TLS errors, privacy policy, backup/export. | Useful later, but **not before core formats and reading polish**. Never block local reading on the network. |

Two details change the roadmap. First, the README’s statement that Android cannot extract PDF text is true for the owner’s Android 11 phone, not for the whole app target. The installed API 35 platform signatures expose `getTextContents()`, `searchText()`, `getImageContents()`, and link APIs on `PdfRenderer.Page`; the API 34 signatures do not. The official reference is [PdfRenderer.Page](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer.Page). This is a zero-dependency, API-35-gated win: text search, selectable text, and link targets can be layered over the existing rendered page list. It still does nothing for API 30 and below.

Second, MOBI/AZW3 is not inherently a native-library problem. The blocker is format complexity, not math. A DRM-free implementation can be pure Kotlin, but only after accepting a well-defined subset and building a fixture corpus. [MobileRead’s MOBI description](https://wiki.mobileread.com/wiki/MOBI) and [KF8 description](https://wiki.mobileread.com/wiki/KF8) are useful format references; clean-room implementation avoids importing GPL reference code. DRM-protected Kindle books should remain unsupported, just as Adobe/Readium LCP DRM is not part of this plan.

## 3. Dependencies: sizes and licences

The following are **measured archive sizes**, retrieved by HTTP HEAD from Maven Central or GitHub, not compiled APK deltas. A JAR/AAR is compressed and contains unused code, metadata, and possibly multiple ABIs; only an R8 build shows the true cost.

| Candidate | Measured artifact | Licence | Assessment |
|---|---:|---|---|
| **Junrar 8.1.2** | 247,983-byte JAR | UnRAR restriction | Pure Java, RAR through v7. POM adds `org.slf4j:slf4j-api:2.0.17` at runtime. Only credible CBR candidate; needs licence notice and CI spike. Test RAR4, RAR5, solid, multi-part, password and malformed archives. |
| **Apache Commons Compress 1.28.0** | 1,117,221-byte JAR | Apache-2.0 | Its README lists zip, 7z, arj, tar, etc.; it does **not** list RAR. Useful only if CB7/7z support becomes a goal. Pulling it for ZIP work is pointless because `java.util.zip` is already used. |
| **PDFBox-Android 2.0.27.0** | 3,254,019-byte AAR | Apache-2.0 | Text extraction and PDF object parsing. A 3.25 MB AAR is not fatal by itself after R8, but font/CMap/text code is broad and likely pushes past 1 MB. Repository activity is slow (last push March 2024). CI spike only, in an optional module. |
| **Readium Kotlin Toolkit 3.1.1** | `readium-navigator` 1,122,304; `readium-streamer` 295,461; `readium-shared` 1,507,246 bytes (AARs) | BSD-3-Clause | Well-maintained EPUB/PDF architecture, but not a drop-in for this View-based zero-dependency app. Requires core-library desugaring, AndroidX/Kotlin coroutine stack, and newer build tools; README now lists minSdk 24 for current branches. Its format table shows no MOBI/AZW3, CBZ partial, CBR not planned. Fails the base budget. |
| **MuPDF** | Native per-ABI payload, not measured here | AGPL-3.0 or commercial | Broad format/rendering coverage, but Artifex explicitly offers AGPL or a [commercial licence](https://artifex.com/licensing). AGPL is incompatible with LiteDocs’ proprietary distribution absent source-release compliance. Even with a paid licence, native payload breaks the size goal. |
| **libarchive** | Native per-ABI payload, not measured here | BSD-2-Clause (including its RAR/RAR5 readers) | README claims RAR and RAR 5 reading “with some limitations”; no CHM/DjVu. A clean C licence, but not a small Android dependency: NDK builds, ABIs, JNI wrapper, and JNI/R8 keep rules. |
| **Tesseract4Android 4.9.0** | Native AAR + traineddata, not downloaded | Apache-2.0 | Offline OCR with no ML service. The measured training data alone is far over budget before ABI libraries. Good candidate for an optional companion only. |
| **ML Kit Text Recognition v2** | Not measured; bundled model or Play-services model | Proprietary ML Kit terms | Easy API, not open source and not pure Kotlin. Bundled model is multi-MB; unbundled depends on Google Play services and downloads. Rejected for the offline base. |
| **kotlinx-coroutines-core-jvm 1.11.0** | 1,577,052-byte JAR | Apache-2.0 | Excellent library, zero product value here: the app already uses `Executors` and `Handler`. Skip it and AndroidX dependencies. |

A packaging trap: `app/build.gradle.kts` excludes `/META-INF/**`. That is harmless for the current code, but dependencies often need `META-INF/services/*` for service discovery and must retain licence notices. Replace the blanket exclusion with narrow exclusions before adding any JAR/AAR, and verify the shrunk APK. Keep a ProGuard mapping archive in CI; do not add broad `-keep` rules that hide size regressions.

## 4. Architecture and delivery choices

**Stay on the platform stack.** This is not nostalgia; it is the size moat. `PdfRenderer`, `PdfDocument`, `BitmapFactory`, `ZipFile`, `XmlPullParser`, `Deflater`, `MediaStore`, `TextToSpeech`, `HttpURLConnection`, `org.json`, and `WebView` already supply substantial capability without bundled bytes. The app’s custom parsers and Views are the right architecture. Compose, AndroidX, coroutines, and a web framework would each add a runtime and rebuild the UI “for free” at tens or hundreds of KB.

**Extend by capability, not by subsystem.** MOBI, CHM, HTML, FODT and EPUB should produce the existing `DocDocument`/`DocBlock` model so search, TOC, bookmarks, themes, quotes and TTS work unchanged. New archives should produce page lists for the existing comic viewer; manga RTL/spread/crop belongs there. PDF API 35 text belongs over `PdfRenderer`, not in a second viewer. Cap records, blocks, decompressed bytes and recursion depth, since parsers process untrusted files. Reflection- and ServiceLoader-heavy libraries defeat R8 and complicate shrinking.

**App Bundle is a Play delivery optimization, not a GitHub download optimization.** Play's generated APK set splits by ABI, density and language; a standalone GitHub APK cannot assume that infrastructure. With one locale and vector resources, language/density splitting has little to gain. If native libraries are added, per-ABI splits matter greatly, and a “universal” APK carries every ABI. Play Feature Delivery ([on-demand modules](https://developer.android.com/guide/playcore/feature-delivery/on-demand)) suits optional OCR/CBR/native extras on Play, but the Play delivery library adds a dependency and does not serve GitHub. A separate optional companion APK is more honest than dynamic code loading; do not load DEX/`.so` from app storage.

**R8 and resources are already near the easy limit.** Keep `isMinifyEnabled` and `isShrinkResources` enabled; keep the release lint in [build-apk.yml](../../.github/workflows/build-apk.yml). Resource shrinking cannot remove the table or most layout/string bytes, and `resources.arsc` is stored uncompressed. Use vectors for new icons (minSdk 21 supports them), system fonts, one locale, and no bundled fonts or web assets. Excluding the 284-byte Kotlin metadata file is tidy but immaterial. Do not accidentally disable compression of large assets; native libraries are often stored uncompressed for loading speed, so multi-ABI payloads hurt install size more than ZIP ratios suggest.

## 5. Verification under the CI-only rule

The GitHub Actions workflow is already the correct authority: it builds, runs `lintRelease`, verifies the signer/package/version, writes a SHA-256, and publishes. Extend it rather than adding local checks that cannot be trusted.

1. **JVM unit tests for pure Kotlin logic.** Make parser cores and archive ordering plain Kotlin with no `android.*` imports; run them on the Ubuntu runner via a CI Gradle task. Avoid Robolectric for everything: it is slow and tests stubs more than algorithms. Use small generated or permissively licensed fixtures, not copyrighted books.
2. **CI APK budget gate.** Fail when `stat -c%s LiteDocs.apk` exceeds 500,000 bytes. Print size, delta from 259,763, and ZIP breakdown; summing `compress_size` plus signing/ZIP overhead explains the bytes. Add a soft warning before the ceiling, fail on unexpected ABIs or non-allowlisted native libraries, and set a separate budget for optional modules.
3. **Behaviour tests in an emulator on CI only.** Test API 30 (owner-phone fallback), API 35 (PDF text/search), and a low-RAM profile. Assert PDF gating, MOBI order, manga spread/RTL, crop reset, rotation and process death. This is optional/nightly if costly, but API 35 PDF cannot be verified by JVM tests.
4. **Fidelity is not a unit-test property.** Use golden bitmaps on CI for a few EPUB/DOCX/PDF fixtures and verify export/search structurally. Check size on every PR, not only at tag time; retain signer and SHA-256 verification.

## 6. Size budget and prioritized roadmap

| Scenario | Estimated APK | Headroom to 500,000 B | Gate |
|---|---:|---:|---|
| **v1.9.0, measured** | 259,763 | 240,237 | Baseline |
| **v2.0 reading polish**, no new dependency | 300,000–360,000 | 140,000–200,000 | Comfortable; API 35 PDF text, manga controls, focused CSS/HTML/FODT |
| **v2.1 + narrow DRM-free MOBI/AZW3** | 335,000–430,000 | 70,000–165,000 | Target the 500 KB ceiling; measure before committing the format claim |
| **v2.x with CBR via Junrar** | 450,000–650,000 | −150,000 to 50,000 | CI spike, UnRAR notice, SLF4J accounted for; approve 1 MB ceiling if it crosses 500 KB |
| **Any Tesseract/ML Kit OCR or MuPDF-class engine** | Multiple MB above baseline | None | Optional companion/Play module only |

**Recommended sequence.**

- **v1.9.x — zero-byte wins and guardrails.** Add the CI size gate and per-entry report. Implement API 35-gated PDF text search/links over `PdfRenderer` and correct the PDF-search limitation text to state the Android version requirement. Keep everything else stable.
- **v2.0 — close the main book gap.** Clean-room MOBI/AZW3 for DRM-free files, reusing the document model. In parallel, add manga RTL, spread pair/cover offset, and non-destructive crop. Both are pure Kotlin. Keep a 500 KB hard gate.
- **v2.1 — reading quality and lightweight formats.** HTML/MHTML/FODT and improved EPUB CSS/RTL fixtures; tune memory and lazy loading on Android 11-class hardware. Only then consider opt-in WebDAV metadata sync via `HttpURLConnection`.
- **Conditional fork — CBR.** If CBR is a launch requirement, test Junrar in CI immediately, including R8, SLF4J, extraction correctness and licence notices. If the total stays under 500 KB, it could replace lower-value work; if it pushes to 500 KB–1 MB, ask the owner to approve that tradeoff. Do not quietly bundle it behind the “zero dependencies” promise.
- **Separate track — Extras.** A companion app or Play on-demand feature can own offline OCR and other genuinely multi-MB capabilities. Keep the base downloadable from GitHub, offline, private, and under 500 KB.

**What “under 500 KB universal reader” should mean:** everything a normal text-first document or book collection needs, opened locally, smoothly, with good RTL and manga reading; not DRM removal, scanned-document OCR, archival DjVu/CHM fidelity, or desktop-grade CSS. That is a defensible, testable promise. “Opens anything readable” is the product ambition, but its architecture must distinguish the tiny universal core from optional heavy decoders.
