# ReadEra for Android: Deep-Dive Research

**Prepared:** 26 December 2026 · **Scope:** Android, with other-platform evidence where useful  
**Method:** Live first-party pages and store listings were read on the access date; no device test was performed. “Documented” means a first-party page states it, not that I exercised it. “Observed” means store metadata. “Vendor claim” flags promotional, performance or privacy assertions. “User signal” marks review text; “unavailable” means evidence was not found.

ReadEra has no public help/FAQ corpus that I could locate: the homepage links only Home, Premium, Contacts, Terms and Privacy; `readera.org/help` and `readera.org/faq` returned 404, and `help.readera.org` did not resolve on 26 December 2026 [1]. This inventory therefore relies on official marketing pages, current store descriptions/release notes, the OpenReadEra component page, and privacy/terms pages [1–7].

## Snapshot

| Attribute | Observed evidence (26 Dec 2026) |
|---|---|
| Product / publisher | ReadEra – book reader pdf epub; READERA LLC / READERA EOOD [6, 8] |
| Android install base | **50M+ downloads** for the free app [6] |
| Android rating | **4.9/5**, about **1.62M ratings** (JSON-LD: 4.8553 from 1,618,824; the page body rendered “1.4M reviews”, so the count is inconsistent across fields) [6] |
| Free app price / monetisation | Free; Google Play shows no in-app purchase offer and the description says no ads or internal purchases [6] |
| Premium app | Separate paid listing, **US$10.49** on the US storefront; **4.8/5** with about 50K–68K ratings depending on the displayed field; updated 4 Dec 2026 [7] |
| Last free-app update | **5 December 2026** [6] |
| Size / minimum Android version / version code | **Unavailable** in the retrieved Play listing; third-party mirrors were inaccessible. Do not quote a size or API level from this report. |
| Languages | Official site claims **57+ languages**; the current release notes add an **Amharic interface** [1, 6] |
| Other platforms | Official links point to the Apple App Store and Huawei AppGallery [1]. The App Store listing was readable (4.2/5, 256 ratings); AppGallery content was not retrievable. Cross-platform feature parity was not audited. |

## Formats and documented limits

ReadEra splits rendering among five OpenReadEra components: EraPDF for PDF; EraEPUB for EPUB, FB2, FB3, DOC, DOCX, ODT, RTF, CHM and TXT; EraDjVu for DJVU; EraMOBI for MOBI, AZW and AZW3; and EraComic for CBR and CBZ [3]. Marketing names a smaller set, so this inventory does not by itself establish UI-level support for every extension.

| Family | Named formats | What is documented — and the boundary |
|---|---|---|
| Fixed-layout documents | **PDF, DJVU** | Zoom and margin adjustment; PDF margin cropping; a PDF single-column mode splits a scanned double-page spread into separate pages; “opens large pdf documents” (no file-size threshold stated) [1, 6]. No OCR, text reflow, form filling, digital-signature, or ink-layer support is documented. |
| Reflowable books | **EPUB, FB2, MOBI, AZW3**; **FB3 and AZW** appear in the official renderer inventory [3] | Typography controls are explicitly claimed for EPUB, FB2, Kindle (MOBI/AZW3), Word, TXT and ODT [1, 6]. Footnotes are printed at the page bottom for FB2, EPUB, MOBI and DOCX [1]. FB3 and bare AZW are not named in current store copy, so treat them as component-documented rather than clearly marketed. |
| Office and text | **DOC, DOCX, RTF, ODT, TXT, CHM** | Word headings can build a contents list even without an author-supplied TOC [1]. Typography is claimed for Word formats, ODT and TXT; CHM is named only as a supported format, not for those controls [1, 3, 6]. |
| Markdown | **.md** | Added in the current December 2026 release: search, TTS, and text formatting styles [6, 7]. This is newer than the website’s format list, which does not mention Markdown. |
| Comics | **CBR, CBZ** | Supported by the dedicated EraComic renderer [1, 3]. No manga-specific right-to-left pagination, panel zoom, spread handling, or upscaling is documented in the sources examined. |
| Archives | **ZIP and RAR** | Documented specifically for FB2 inside ZIP/RAR and for Word/PDF files from ZIP/RAR without manual unpacking [1]. This is not a blanket claim that every supported format can be browsed inside an archive. Password-protected archives are unaddressed. |

**Important limits.** No official source claims OCR, DRM removal or DRM-protected Kindle/Adobe/EPUB support, fixed-layout EPUB controls, handwriting annotation, PDF reflow, or a complete compatibility matrix. Treat those areas as **uncertain/unavailable**, not supported. “Tested against a library of over 500,000 books and documents” is a vendor reliability claim, not a published size cap [1].

## Feature matrix

Legend: **✓** documented for that tier; **P** explicitly Premium-only; **△** documented, but tier or exact boundary is unclear; **—** not documented in the sources examined. The absence of a feature here is not proof that it is technically absent.

| Capability | Free | Premium | Evidence and omitted detail |
|---|---:|---:|---|
| Read the named formats and Markdown | ✓ | ✓ | Free and Premium share the core reader; Markdown is in both December 2026 updates [1, 6, 7]. |
| Typography: font, size, boldness, line spacing, alignment, indentation, hyphenation | ✓ | ✓ | Claimed for reflowable formats; explicit format list varies slightly between pages [1, 6]. |
| Reading themes and orientation | ✓ | ✓ | Day, night, sepia, twilight and console-like modes; portrait, landscape and auto-rotate [1]. |
| Horizontal/vertical page turning, progress line, page pointer, page history, total and chapter page counts | ✓ | ✓ | Core reading chrome [1, 6]. |
| Auto-save last page; retain data when a file is moved or deleted | ✓ | ✓ | ReadEra says it does not copy books into its store, detects duplicates, and can restore reading position if a file is moved/deleted or downloaded again [1, 6]. This is a vendor claim. |
| In-book text search, TOC, bookmarks, quotes and notes | ✓ | ✓ | Search results are highlighted and navigable; annotations collect in the document’s section [1, 6]. |
| Additional highlight colours; all quotes/notes/bookmarks from all documents in one place | ✓ basic | **P** | Premium explicitly adds colours and a cross-library section; a recent free-tier review also reports colour limits [2, 7, 6]. |
| Read aloud (TTS) | △ | **P** background | Free listing now cites TTS for Markdown [6]; Premium explicitly adds background playback with the screen locked [2, 7]. The free listing gives no complete TTS control matrix. |
| Word lookup, translation | △ | **P** global word collection | Official site describes device dictionary/translator integrations, not server-hosted services [1]. Premium adds one Dictionary section for words collected across books [7]. |
| Library: auto-detect, sort, Authors, Series, Favorites / To Read / Have Read, Collections, Downloads | ✓ | ✓ | Collections allow one item in multiple collections [1, 6]. No user-defined “tags” are documented. |
| In-library search and sorting/filtering by metadata | △ | ✓ | Premium listing documents search by title, author, series, format and language, and sort by filename, format, size, modification date and reading date [7]. Free boundary is not clearly tabulated. |
| Library display modes | — | **P** | Full, brief, thumbnail and grid views are listed as Premium-exclusive [2, 7]. |
| Page thumbnails | — | **P** | Visual page navigation is Premium-only [2, 7]. |
| Custom / uploaded fonts | △ | **P** | **Conflict:** the homepage advertises uploaded fonts as a general feature, while the Premium page and Premium Play listing explicitly reserve “My fonts” [1, 2, 7]. Treat it as Premium-only pending an in-app check. |
| File/folder management; edit title, author, series and annotation | △ | ✓ | The Premium listing documents copy, rename, delete, move, share, folder creation, and metadata/annotation editing [7]. Whether any subset is free is not clearly stated in the sources examined. |
| Cross-device sync / cloud backup | — | **P** | Google Drive sync of books, documents, progress, bookmarks and quotes; automatic upload and new-device transfer [2]. No account-free sync is documented. Free offerings beyond local state are unclear. |
| Kids mode | △ | △ | Simple interface, large covers, parental control and filtered kids collections; turned on from a section/book three-dot menu [1]. Tier not stated. |
| Multi-document reading | ✓ | △ | Split-screen with two documents and switching through Android’s recent apps [1, 6]; not separately priced in Premium copy. |

### Requested areas with no documented answer

- **Tags:** only Collections, Author and Series grouping are documented; no tag system is described [1, 6, 7].
- **Calibre import/catalog connection:** no Calibre connector or catalog format is mentioned in the pages examined; only local-file discovery and folder management [1, 6, 7].
- **Widgets and launcher shortcuts:** none documented in the examined sources.
- **Accessibility:** no WCAG conformance statement, TalkBack guide, or accessibility page was found. Adjacent strengths are reflow controls, high-contrast reading modes, custom fonts, and TTS; a user testimonial on ReadEra’s site mentions OpenDyslexic, but that is not a conformance test [1]. Treat formal screen-reader accessibility as unverified.
- **Android permissions:** the desktop Play listing did not expose a readable permission checklist. The privacy policy says files remain under the user’s control [4], but exact storage, notification, and Google Drive-related permissions were not verified.

## Free, Premium, privacy and offline behaviour

What stays free is the strongest product choice. ReadEra markets the free app as “without ads and without registration,” offline-capable, and without internal purchases [1, 6]. The basic reading loop — open, customise, navigate, search, bookmark, quote, annotate — is presented as free. Premium is positioned around scale and convenience: cross-library retrieval, Google Drive sync, background TTS, more highlight colours, page thumbnails, uploaded fonts, library layouts and consolidated vocabulary [2, 7]. The website frames Premium as a **one-time purchase**, installable on all the user’s devices, with settings/data copied from the free version [2]; the US Play offer was US$10.49. A 30-day money-back guarantee is a vendor claim [7]. Regional pricing and discounts were not audited.

**Privacy.** ReadEra’s policy states that it does not require personal information, does not collect or transmit user files or file information, and does not transfer anonymous statistics to third parties. It does collect anonymous crash, performance and feature-use statistics, with an opt-out in settings [4]. Google Play’s Data safety disclosure says “No data shared with third parties,” may collect **App activity** and **App info and performance**, encrypts data in transit, and says data cannot be deleted [6, 7]. These are developer declarations, not an independent security audit. The policy’s no-file-transmission wording does not reconcile how opt-in Google Drive sync works; sync necessarily sends selected library data to the user’s Drive, so treat it as a separate Google-hosted flow [2, 4]. The Terms also say independent OpenReadEra renderer processes are installed and used only for rendering [5].

**Offline:** the free reader’s core is documented offline; no registration is required [1, 6]. Premium’s Google Drive sync needs a connection, but its need for continuous connectivity was not documented. Core reading, dictionaries and translation depend on locally installed capability/apps; cloud quality was not tested [1].

## UX, navigation and user sentiment

The documented interaction model is low-chrome and gesture-led: tap the upper-right corner to bookmark; tap the left corner to cycle colour mode; drag along the left edge for brightness; a reader menu gathers search, contents, quotes, bookmarks, history, progress and display controls [1]. The library is organised by user job — Books & Documents, Authors, Series, Collections, Downloads, Folders — with reading-status lists alongside [6, 7]. Inside a book, navigation uses a TOC, progress line, page pointer and page history; footnotes can appear at the bottom of the page [1]. Premium’s view modes and page thumbnails are visual wayfinding, not new reading capability [2]. No-account startup plus automatic detection of downloaded files makes first run “put files on device → open app → they appear”; no import wizard or mandatory setup is described [1, 6]. Kids mode offers larger covers and a simpler interface [1]. Exact spacing, iconography and colours were not independently inspected.

**User sentiment — limited evidence.** Google Play labels displayed reviews as verified. In the three reviews rendered on the free listing on the access date:

- An April 2026 reviewer valued broad format support, customisation, remembering the last page, bookmarks, and easy word lookup, and said “You don't even need to pay for those best features” [6].
- An April 2026 reviewer liked offline use, the ad-free simple interface and features, but complained that **highlight colours require payment** and reported that a note was **not saved** when returning to it [6]. This is one report, not a reproduced defect study.
- A 2019 review complained about the lack of sync. Premium now documents Google Drive sync, so that is historical feedback rather than evidence of the current paid product [2, 6].

The testimonials on ReadEra’s homepage are selected marketing content, not independent sampling [1]. No statistically meaningful complaint ranking, independent editorial review, or large recent review sample could be verified in this pass. The defensible read is therefore: **rating sentiment is very positive, while the visible critical signals centre on paywalled extras, annotation reliability, and historically cross-device continuity** [6, 7]. Do not generalise these three reviews into prevalence estimates.

## Recent changes (2025–2026)

The current free listing (updated **5 Dec 2026**) announces: Markdown support with search, TTS and formatting; improved backup for large and very large libraries; and Amharic interface language [6]. The Premium listing (updated **4 Dec 2026**) carries the same notes [7]. Those are the only dated 2025–26 change details exposed by the live store pages. A complete month-by-month changelog was not found, so earlier 2025 changes remain **unavailable**; older APK release-note mirrors could not be retrieved.

## Implications for LiteDocs

LiteDocs should copy **workflows**, not ReadEra’s surface area. The useful lesson is a thin, dependable spine: *find local files → open with the right renderer → resume instantly → adjust legibility → navigate → annotate → find it again*.

1. **Make opening local files the product, not an import project.** ReadEra’s strongest workflow is auto-discovery with no account, sync prompt, store or ads in the way [1, 6]. Ship a local-first library and reading loop first, with format adapters behind one reader shell. Validate PDF, EPUB, TXT and Markdown before claiming DOCX, MOBI, comics or archives. Do not advertise OCR, DRM, manga modes or archive breadth without tests and explicit limits; ReadEra’s own materials leave those boundaries vague.
2. **Preserve continuity as carefully as content.** ReadEra claims progress and bookmarks survive moved/deleted files and re-downloads, identifying documents rather than treating paths as identity [1]. LiteDocs should decouple document identity, annotation anchors and reading position from paths, and make autosave observable. The recent “note not saved” review shows how one reliability failure erodes an annotation feature’s value [6].
3. **Keep the free loop generous; charge for leverage, not literacy.** ReadEra gives away the act of reading and gates scale/convenience extras [1, 2, 7]. LiteDocs’ minimum complete experience should include themes, type controls, page/progress navigation, search, bookmarks, notes/highlights and basic read-aloud. If monetisation comes later, Premium-style value belongs in sync, background listening, cross-library retrieval and extra display options — not blocking ads or crippling core reading.
4. **Use direct gestures with a visible, accessible alternative.** Corner-tap bookmarks and themes, edge-slide brightness, and a progress scrubber make the reader feel immediate [1]. Copy the discoverability pattern, not gesture exclusivity: every gesture needs a labelled menu control, large targets, screen-reader names and keyboard/focus access. Formal accessibility is a gap in ReadEra’s public evidence, and therefore an opportunity for LiteDocs to do better and document it.
5. **Delegate dictionaries, translation and speech to the operating system.** ReadEra integrates translators/dictionaries already on the device rather than shipping a store or content network [1]. This is the right featherweight boundary: define a clean hand-off, handle “no app available” gracefully, and keep the reading position intact when the user returns. Background audio can remain optional later; it is a heavier lifecycle problem that ReadEra reserves for Premium [2, 7].
6. **Organise by reading intent with very few primitives.** Favorites, To Read, Have Read, Collections, Authors and Series cover the documented organisation model without a tag database or Calibre dependency [1, 6, 7]. Start with reading status plus collections; do not add tags, widgets, shortcuts or catalog sync until real usage demands them.
7. **Solve PDF’s mobile pain before adding PDF breadth.** Margin cropping, zoom, and splitting a scanned double-page spread are high-value, lightweight PDF workflows [1, 6]. They improve reading without pretending to reflow or OCR. Treat scanned documents honestly and leave OCR as a future capability.
8. **Make annotations portable and auditable.** ReadEra’s cross-device sync is proprietary and paid [2]. LiteDocs can differentiate with simple, documented export of highlights/notes (for example, Markdown or JSON) even before any cloud feature. Users should be able to see where annotation data lives, back it up, and leave without lock-in.

Avoid feature-breadth drift: ReadEra already carries kids mode, split screen, page thumbnails, rich file management and multiple layouts [1, 2, 7]. These are reasonable mature-product additions, but none is a prerequisite for a featherweight universal reader. The winning scope is a fast, local, forgiving reading loop with honest format limits and durable annotations.

## Sources

All sources accessed **26 December 2026**. Page dates are shown where the source supplies one; otherwise “undated”.

1. ReadEra, *ReadEra — Reading books is easy!* Official homepage, undated (footer © 2024). https://readera.org/
2. ReadEra, *ReadEra Premium* official page, undated (footer © 2024). https://readera.org/premium
3. ReadEra, *The OpenReadEra Project* official component/licence page, undated. https://readera.org/open-readera
4. ReadEra, *Privacy Policy for Android*, undated. https://readera.org/privacy (also retrieved at https://readera.org/en/book-reader/privacy)
5. ReadEra, *Terms of service ReadEra*, undated. https://readera.org/terms
6. Google Play, *ReadEra – book reader pdf epub* (org.readera), READERA LLC; listing updated 5 December 2026; US/English storefront. https://play.google.com/store/apps/details?id=org.readera&hl=en_US&gl=US
7. Google Play, *ReadEra Premium – ebook reader* (org.readera.premium), READERA LLC; listing updated 4 December 2026; US/English storefront. https://play.google.com/store/apps/details?id=org.readera.premium&hl=en_US&gl=US
8. Apple App Store, *ReadEra – book reader pdf epub*, id1669188337; listing retrieved 26 December 2026. https://apps.apple.com/us/app/readera-book-reader-pdf-epub/id1669188337
9. Huawei AppGallery, ReadEra app listing C101264221, linked from the official homepage; page content was not retrievable. https://appgallery.huawei.com/#/app/C101264221

**Unsuccessful official-help checks:** https://readera.org/help and https://readera.org/faq returned HTTP 404; `help.readera.org` returned a DNS failure on the access date. Third-party APK/mirror pages timed out or returned access-denied responses, so no size, API-level or historical-changelog figures from them were used.
