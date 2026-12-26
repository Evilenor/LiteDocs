# LiteDocs 2.0 — Verification Record

**Date:** 2026-12-26  
**Owner:** Evilenor / LiteDocs  
**Rule followed:** every compile, test, APK build, emulator run and release happened on GitHub Actions; the local machine was used only for git, editing, artifact inspection and verification.

## 1. Release identity: v2.0.0

| Item | Verified value |
|---|---|
| Tag / commit | `v2.0.0` → `a2d6fef7f84b9478bdf874bef139561a610654e8` |
| Tag workflow | [run 51885643267](https://github.com/Evilenor/LiteDocs/actions/runs/51885643267) — **success** (build + publish) |
| Release | <https://github.com/Evilenor/LiteDocs/releases/tag/v2.0.0> — published, non-draft, non-prerelease |
| Published APK | `LiteDocs.apk`, **302,708 bytes** (downloaded from the release for independent inspection) |
| SHA-256 | `719104bc68e86306818db17b24b503b3216d584a72915a2feb56d6c0580d959c` |
| SHA check | GitHub asset digest, sidecar file and locally computed SHA-256 all match |
| Package | `com.litepptx.viewer` |
| Version | `versionCode=16`, `versionName=2.0.0` |
| SDK | minSdk **21** (Android 5.0), targetSdk/compileSdk 35 |
| Signature | `apksigner verify` succeeds; signer SHA-256 `94cf90ef432c1bab53915ddd08f6678ed9d02d78821d2a501cc77a085d149442` — **identical to v1.9.0**, so it installs as an update |
| Native payload | `lib/` entries: **0** |
| CI size gate | hard limit 500,000 bytes; release is ~197 KB below it |
| R8/resource shrinking | enabled; JUnit is test-only, no runtime dependency |

The sidecar command users can run is `sha256sum -c LiteDocs.apk.sha256`.

## 2. Automated checks

### JVM unit tests — 45 tests

| Test class | Tests | What it protects |
|---|---:|---|
| `ReadingSettingsTest` | 4 | text-size clamp, invalid font/margin fallbacks, line spacing, margin presets |
| `ComicLayoutTest` | 8 | cover-aware spread grouping, odd/even final pages, next/previous boundaries, RTL visual order, fit scale, tap zones, sanitizers |
| `TextFormatsTest` | 4 | bidi first-strong detection, RFC 4180 CSV quotes/newlines, Office format name routing |
| `BookOrderTest` | 3 | natural page ordering, whitespace collapsing |
| `HtmlTextTest` | 5 | headings/TOC, emphasis, script/style/head stripping, entities/RTL, malformed input, table rows |
| `TextDecodingTest` | 4 | UTF-8 BOM/no BOM, UTF-16 LE/BE, Windows-1252 meta charset, unknown charset fallback, empty input |
| `MobiParserTest` | 17 | PalmDOC compression 1/2, overlapping copies, UTF-8/CP1252, EXTH precedence, cover extraction, text-length trim, malformed/truncated input, DRM, HUFF/CDIC, KF8 signals, size caps |

`./gradlew testReleaseUnitTest assembleRelease lintRelease` succeeded on every final green run. Android Lint is abort-on-error in release.

### Main-branch CI (before tag)

- [run 51885262005](https://github.com/Evilenor/LiteDocs/actions/runs/51885262005) — **success**, commit `a2d6fef` (2.0.0 docs/version); CI-built APK 302,643 bytes; 197,357-byte headroom reported.
- [run 51882813781](https://github.com/Evilenor/LiteDocs/actions/runs/51882813781) — **success**, commit `11570eb` (MOBI, HTML, PDF search, manga, tests); 45 tests; 302,636-byte APK.
- A prior CI failure on the MOBI copy test (`MobiParserTest`) was a fixture mistake (one literal `a` plus a length-4 copy yields five `a`s). The fixture was corrected, and the MOBI extra-record-data flags field was also corrected from a 16-bit read at 0xF2 to the spec 32-bit read at 0xF0. The next run passed all 45 tests.

### Emulator smoke on GitHub Actions

Workflow: `.github/workflows/android-smoke.yml` (`workflow_dispatch`), [run 51886722915](https://github.com/Evilenor/LiteDocs/actions/runs/51886722915) — **success on both API levels**.

| | Android 11 / API 30 | Android 15 / API 35 |
|---|---|---|
| Device | clean `google_apis` x86_64 Pixel 2 emulator | clean `google_apis` x86_64 Pixel 2 emulator |
| Debug APK built on GitHub | yes | yes |
| `adb install` | success | success |
| Cold launch of `.MainActivity` | `Status: ok`, launch state COLD | success |
| Process alive after 4 s | yes | yes |
| UI hierarchy labels | Open / Library / Quotes found | Open / Library / Quotes found |
| Fatal exception scan | none | none |
| Screenshot + UI XML + PID artifacts | uploaded | uploaded |

The first smoke attempt exposed only a workflow shell-script formatting problem (multi-line `if` passed line-by-line by the emulator action), not an app crash. The script was corrected on a single line; the rerun passed. Screenshots from the passing run were visually inspected on both API 30 and API 35: the new home UI renders, is scrollable and shows the modern card hierarchy with no clipping of the top actions.

## 3. Scenario coverage matrix

| Scenario | Evidence | Status |
|---|---|---|
| Fresh install → home screen renders on Android 11-class OS | API 30 emulator smoke | Passed |
| Fresh install → home screen renders on Android 15 | API 35 emulator smoke | Passed |
| Home labels and clickable hierarchy present | UI XML grep of Open/Library/Quotes on both APIs | Passed |
| No startup crash / process survives first 4 s | PID, `AndroidRuntime:E` scan, screenshots | Passed |
| Reading panel text/font/margin/spacing ranges and bad values | JVM tests + code review; compile/lint | Passed at unit/static level |
| Cancel/Back rollback in reading/layout panels | code review: shared rollback function invoked by Cancel and dialog cancel listener | Implemented; not automated on device |
| Manga spreads/edge pages/RTL order/fit/tap zones | JVM tests; compile/lint | Passed at unit/static level |
| Webtoon ↔ paged position continuity | code review (group start normalization, persistence) | Implemented; not automated on device |
| HTML scripts/styles/head removed; entities/RTL; headings/TOC; tables | JVM tests | Passed at unit level |
| Windows-1252 / UTF-16 / BOM / unknown charset | JVM tests | Passed at unit level |
| MOBI compression 1/2, metadata, cover, malformed/DRM/KF8 rejection, limits | 17 JVM tests | Passed at unit level |
| HTML/MOBI/FODT and macro-enabled OOXML integration in picker, manifest, library, global search | code review + compile/lint + unit routing tests | Passed at compile/static level; not exercised end-to-end in emulator |
| PDF search API 35 gate and stale-renderer guard | compile/lint against API 35 SDK; code review | Implemented; not exercised on emulator |
| Release package identity, version, signature continuity, SHA-256 | downloaded release asset inspected with aapt/apksigner/ZIP/hash | Passed |
| 500,000-byte hard budget | CI size gate on every build | Passed (302,643 B on main; 302,708 B published) |

## 4. Remaining risks / not yet verified

- **No physical phone test** (including the owner's Galaxy A20) was run. API 30 emulator is the closest proxy; performance, memory pressure, OEM file pickers and hardware TTS were not measured.
- Emulator smoke covers launch/home only. Reader gestures (pinch, pan, swipe, double-page paging), actual HTML/MOBI opening from a file manager, PDF search results and process-death recovery are implemented and statically/unit-tested, but have not been automated in an instrumented test.
- No large-file/soak benchmark on a low-RAM device was recorded; cache and sample caps were reviewed and unit-tested where pure logic allowed.
- MOBI support is DRM-free PalmDOC/MOBI 6 only. Real-world corpus coverage (images, malformed EXTH, hybrid KF8 files) still needs real-file testing; unsupported cases are intentionally rejected rather than guessed.
- Android 5–10 devices have no emulator smoke in this round; minSdk 21 is compiled against the API 35 SDK, but runtime verification stops at API 30 and 35.
- CBR/RAR, DJVU, CHM, OCR, DRM removal and KF8/AZW3 remain explicitly out of scope for the 500KB base release (see research report for size/licence rationale).

## 5. Follow-up release: v2.0.1

The 2.0.0 artwork review found the primary home label still said “Open PowerPoint (.pptx)”; v2.0.1 changes the primary action to **Open a file** with universal-reader descriptions for the home document tile and Library, and adds this verification record plus the emulator smoke workflow to the release. Functional code is otherwise unchanged from 2.0.0.

| Item | Verified value |
|---|---|
| Tag / commit | `v2.0.1` → `2b3fd1720fa5957c8a9042157582d9e310994cb6` |
| Main-branch CI | [run 51887900587](https://github.com/Evilenor/LiteDocs/actions/runs/51887900587) — **success** (build, 45 tests, lint, size gate) |
| Tag workflow | [run 51888431347](https://github.com/Evilenor/LiteDocs/actions/runs/51888431347) — **success** (build + publish) |
| Release | <https://github.com/Evilenor/LiteDocs/releases/tag/v2.0.1> — published, non-draft, non-prerelease |
| Published APK | `LiteDocs.apk`, **302,700 bytes** (downloaded and inspected independently) |
| SHA-256 | `1564cb3c2903751db938f01df43d932e0aecfa1035a13e9440fda00a9baca586`; computed, sidecar and GitHub asset digest all match |
| Package / version | `com.litepptx.viewer`, `versionCode=17`, `versionName=2.0.1` |
| SDK | minSdk 21, targetSdk/compileSdk 35 |
| Signer | same SHA-256 `94cf90…9442` as v1.9.0 and v2.0.0 |
| Native payload | 0 `lib/` entries; 79 ZIP entries total |
| Emulator smoke (this commit) | [run 51888315006](https://github.com/Evilenor/LiteDocs/actions/runs/51888315006) — **success on API 30 and API 35** |
| Updated home screenshot | inspected: “Open a file — Books, Office, HTML & more”, Library “Books, documents and comics”, document tile “Books, HTML, Office & text” |

### Final status

- Local `main`, `origin/main` and the release tag commit match; no tracked local changes exist (only the owner's untracked `CLAUDE.md` is preserved).
- The latest published release is v2.0.1, built and signed by GitHub Actions, below the 500,000-byte hard budget, with 45 passing JVM tests and green launch smoke on API 30 and API 35.
- No physical-device test, gesture automation, PDF-search runtime test or long soak benchmark has been performed; these remain the explicitly listed verification gaps in section 4.
