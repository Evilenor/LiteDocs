# Android reading apps: competitive matrix and the 260KB opportunity

**Research date:** 26 December 2026. **Scope:** Android readers used for ebooks, documents and comics; the owner’s device is a Galaxy A20 on Android 11. This is desk research on official product pages, Google Play descriptions, source repositories and F-Droid listings, not hands-on benchmarking.

**Evidence rule.** A tick means the cited primary source explicitly advertises or implements the format/feature. A dash means it was not advertised in the sources inspected; it is not proof that the app rejects the file. Ratings are Google Play aggregates on the access date, not independent scores. No install counts are reported. The only size figure quoted is F-Droid’s dated 122 MiB Librera build, which directly qualifies that app’s “lightweight” positioning.

## What each product is really selling

**ReadEra** is the mass-market “free, quiet library” benchmark: no ads, no registration, and automatic discovery of local books without copying them into an app library [1][2]. It advertises PDF, EPUB, FB2, MOBI/AZW3, DOC/DOCX/RTF, ODT, TXT, CHM, DJVU, and—on the official site—CBR/CBZ comics and ZIP/RAR archives [1][2]. Other strengths are collections, author/series grouping, highlights/notes, multi-document mode, PDF margin cropping and scanned-spread splitting, plus device dictionary/translation intents [1][2]. Free ReadEra does **not** advertise built-in TTS or cloud sync; both are Premium benefits, alongside Google Drive sync and page thumbnails [3][4]. Its privacy policy says files are not collected and anonymous diagnostics may be disabled [5]. The friction is not ads but **feature gating**: TTS, sync and some comfort features require a one-time purchase (list $14.99; promo $10.49 on the access date) [4]. It is proprietary; PDF strength is viewing/cropping, not editing or reflow.

**Moon+ Reader Pro** is the power-user’s customisation engine. Its official list emphasises fonts, spacing, themes, gestures, hardware keys, auto-scroll, reading statistics, highlights and offline/online dictionaries [6]. Formats are exceptionally broad: EPUB, PDF, DJVU, AZW3, MOBI, FB2, CHM, CBZ, CBR, DOCX, ODT, RTF, TXT, HTML, Markdown, ZIP and more [7]. TTS, ad removal, PDF forms/highlight/handwriting, annotations, dual-page landscape mode and Dropbox/WebDAV sync are Pro benefits [6][7]. Its PDF story is unusually complete for an ebook-first app, though it is not positioned as an OCR, repair or office-layout tool. Bookshelf favourites, authors, tags and custom covers are supported [6]. Trade-offs are proprietary licensing, a paid Pro tier, broad “all files” access explained in its listing, and a dense controls surface: the official site enumerates 24 customisable operations across 15 events [6]. That is capability, but also configuration burden. Play rating: 4.2/5 [7].

**Librera Reader** is the broadest open-source generalist. Advertised formats include PDF, EPUB/EPUB3, MOBI, DJVU, FB2, TXT, RTF, AZW/AZW3, HTML, CBZ/CBR, DOC/DOCX and ODT; the free listing also names XPS, TIFF, PDB and MHT [8][9][10]. Strengths include TTS, offline dictionaries, translation links, PDF text reflow, page splitting, annotations/drawings, password-protected PDFs, RTL support, RSVP reading, musician auto-scroll and settings export/import [8][9]. The free Play build contains ads; Pro is paid, while the F-Droid build removes Google services and therefore loses Google Drive sync [9][10][11]. The repository is GPL-3.0-or-later but relies on MuPDF, DjVuLibre, libmobi and libarchive—large native dependencies [8][11]. Its README says development/support is “frozen for an unpredictable time”, although releases continue through 2026; maintenance confidence is mixed [8]. F-Droid showed a **122 MiB** 10.3.0-fdroid package added 20 December 2026 [11]. That is the clearest evidence that “all formats” is not a small-app strategy. Play rating: 4.0 free, 4.4 Pro [9][10].

**PocketBook Reader** is the ecosystem reader: local files plus a store, cloud library and cross-device continuation. Official documentation names PDF/EPUB with Adobe DRM, DJVU, FB2/FB2.zip, MOBI, DOCX, RTF, TXT, CHM, basic HTML and CBZ/CBR/CBT, plus OPDS, audiobooks, TTS and dictionaries [12]. Play adds Readium LCP, a “comfortable mode” for comics/manga and free cloud storage; it claims offline reading without ads or registration [13]. Its clearest advantages are DRM/LCP support and sync with PocketBook hardware/other devices [12]. Comic support is asserted, but detailed RTL, spread and webtoon controls are undocumented; PDF is listed as supported, not as an annotation/reflow leader. It is proprietary and naturally pulls users toward the vendor’s store/cloud: ecosystem convenience for less control. Play rating: 4.2 [13].

**FBReader** is a veteran lightweight reflowable-ebook reader with an optional book network. Current Play claims EPUB/EPUB3, PDF, AZW3, FB2, CBZ/CBR, DOC, RTF, HTML and plain text, plus Readium LCP; dictionary lookup is delegated to the user’s preferred dictionary app [15]. Differentiators are custom fonts/backgrounds, hyphenation, e-ink optimisation, OPDS and optional Google Drive sync, disabled by default [14][15]. TTS is not advertised. Free FBReader contains ads; the developer says the app has **not been open source since 2015** [14]. PDF is a basic supported format without advertised reflow, annotation or editing. Its low Play rating (2.7/5) is a strong satisfaction warning, though the listing does not expose review text sufficient to attribute it to a specific defect [15].

**Xodo PDF Reader** is the document-workflow specialist, not an ebook reader. Play advertises viewing, highlight/underline/draw/text annotation, forms, e-signing, scanner OCR, crop/compress/merge/split/redact and conversion among PDF, Office, image and HTML formats [16]. It is strongest where a user must **act on** a PDF. It does not advertise EPUB, FB2, comics or ebook-library organisation. Xodo is proprietary Apryse software with in-app purchases and a cloud/productivity orientation [16]. Its pricing page returned HTTP 403 here, so subscription cost and free-tier limits are **not verified**. Its 4.1/5 rating is respectable but below ReadEra’s; broad document tools carrying onboarding, account and purchase surface is a plausible explanation, not a quoted complaint.

**KOReader** is the e-ink power tool and the strongest open-source answer for hard documents. Its repository lists PDF, DJVU, CBT/CBZ, EPUB, FB2, MOBI, DOC, RTF, HTML, CHM and TXT; scanned PDF/DJVU reflow uses bundled K2pdfopt [17]. It offers StarDict dictionaries, Wikipedia/Google Translate integration, Calibre/OPDS, plugins and deep typography/margin controls [17]. The trade-off is visible: volunteer-built, e-ink-first, dense menus, Android installation outside Play, and an interface optimised for page-turn efficiency over mainstream Android polish [17][18]. It is AGPL-licensed, free and donation-supported, with no ads or paid tier [17]. Comic coverage is CBZ/CBT rather than CBR; webtoon-specific controls are not advertised. It is the best “I will configure it” option, not the low-friction option.

**Mihon** is the maintained Tachiyomi successor and the category’s best manga-reading UX. It is Apache-2.0, free, Android 8+, with no Play Store distribution [19][23]. The reader explicitly supports paged right-to-left, left-to-right and vertical modes, long-strip webtoon and long-strip-with-gaps, crop borders, split/rotate wide pages, wide-image zoom/pan, tap zones and custom brightness/colour filters [20][21][25]. Local source accepts folders, ZIP/CBZ, RAR/CBR, EPUB and more; its archive whitelist also includes 7z/CB7 and TAR/CBT [20][24]. Crucially, EPUB is one image-based chapter, not a reflowable book; the FAQ says Mihon “can’t read light novels; it’s an image parser, not a text parser” [20][23]. TTS, translation and dictionaries are not advertised in the inspected documentation. Library categories, trackers, scheduled updates and automatic backups exist, but **cross-device sync is unavailable**; downloaded chapters are excluded from backups and users are directed to third-party FolderSync [21][22]. Extension repositories and content sources are user-supplied and can disappear. Its local-folder structure is fussy compared with opening a file [20].

**Perfect Viewer** is the long-running local comic specialist. Play advertises CBZ/ZIP, CBR/RAR, 7Z/CB7, LZH, CBT/TAR, folders and images; PDF/XPS/DJVU require a PDF plugin; EPUB, HTML and TXT are also listed [26]. It has LTR/RTL reading, paged/vertical/horizontal modes, auto single/dual-page layout, crop-white-border, brightness/contrast/gamma, upscaling filters, bookmarks, favourites/bookshelf, archive extraction and network shares [26]. Four-colour conversion is a paid donation feature; TTS, dictionary, translation and sync are not advertised [26]. It is proprietary and free to use; reliance on plugins for PDF/DJVU/XPS and optional sources makes the “one app” experience conditional. Play rating: 4.3 [26].

**Secure PDF Viewer (GrapheneOS)** is the smallest-scope important comparator: an MIT-licensed Android PDF viewer using pdf.js in a sandboxed WebView, requesting **no permissions** and isolating PDF data from network/files/content-provider access [27][28]. Its features are narrow—paging, jump-to-page, rotation, outline, properties, password entry, save/share—not a library, annotator or ebook/comic reader [27][28]. It proves a security-first PDF niche can be won with deliberately constrained functionality. **ComicScreen** is a relevant lightweight analogue: Play advertises ZIP/RAR/CBZ/CBR/PDF, dual-page/vertical modes, crop, image filtering, SMB/FTP and chapter drawers, but it has ads and in-app purchases [29]. Its 4.7/5 rating signals demand for a comic-first interface.

## Comparison matrix

| App | Model, platform, licence | TTS / translation / dictionary | PDF and comics position | Library, sync, backup | Strongest win / friction |
|---|---|---|---|---|---|
| ReadEra | Free + one-time Premium; Android/iOS; proprietary | Free: device dictionary/translation intents; **Premium: TTS** [2][3] | PDF crop/split/zoom; CBZ/CBR advertised, few specialist controls | Auto-detect, collections, highlights; **Premium Drive sync** [1][3] | Trustworthy no-ads generalist / sync and TTS gated |
| Moon+ Pro | Paid Pro; Android; proprietary | TTS, offline/online dictionaries, translation in Pro [6][7] | PDF annotations/forms/dual page; CBZ/CBR; no detailed RTL/webtoon controls advertised | Covers/tags/favourites; Dropbox/WebDAV sync [6][7] | Deepest customisation / dense controls and Pro gating |
| Librera | Ads + paid Pro; F-Droid variant; GPL-3.0+ | TTS, dictionaries, translation, PDF text reflow [8][9][10] | Reflow, drawings, password PDFs; CBZ/CBR | Collections, notes, settings export; Pro Drive sync, absent in F-Droid [9][11] | Format breadth and reflow / ads, huge native stack, mixed maintenance signal |
| PocketBook | Free, cloud/store, IAP; proprietary | TTS and dictionaries; audiobooks [12] | PDF/EPUB with Adobe DRM; CBZ/CBR/CBT “manga mode” [12][13] | Strong cross-device library/progress sync | DRM + ecosystem continuity / store-cloud coupling; specialist controls undocumented |
| FBReader | Ads + paid options; proprietary since 2015 | Dictionary-app lookup; TTS not advertised [15] | Basic PDF; CBZ/CBR; no advertised PDF reflow | OPDS; optional Drive sync off by default [14][15] | Lightweight reflow heritage / 2.7 rating, ads, closed now |
| Xodo | Free + IAP/subscription; proprietary | Not advertised | Broad annotate/forms/OCR/convert; no ebooks/comics | File/cloud workflow, not reader collections [16] | PDF productivity / cost unverified, off-scope for ebooks/comics |
| KOReader | Free/donations; AGPL; Android via releases | StarDict/Wikipedia/Google Translate [17] | PDF/DJVU reflow, CBZ/CBT; no CBR advertised | File browser/Calibre/OPDS; plugin-based, no managed consumer cloud | Hard-document power / steep, e-ink-first UI; sideloading |
| Mihon | Free; Apache-2.0; Android 8+ | None advertised | Image/manga leader: RTL, webtoon, filters; no PDF/text reflow; EPUB image-only [20][23][25] | Categories, trackers, automatic backups; **no cross-device sync** [21] | Best manga reader / not a general reader; local-source and extension friction |
| Perfect Viewer | Free + donation/plugin purchases; proprietary | Not advertised | Comic specialist; PDF/DJVU/XPS only with plugin | Bookshelf/favourites, bookmarks; no sync advertised [26] | Fast, granular image control / fragmented plugin UX, local-only |
| Secure PDF Viewer | Free; MIT; no permissions | Not advertised | Security-focused PDF viewing only | None; open/share one document [27][28] | Minimal permission surface / very limited scope |

## Format coverage: what users expect, and what it costs

`✓` = advertised or implemented; `◐` = conditional/limited; `—` = not advertised in the inspected sources.

| Format | RE | Moon+ | Librera | PocketBook | FBReader | KOReader | Xodo | Mihon | Perfect Viewer | Secure PDF |
|---|---|---|---|---|---|---|---|---|---|---|
| PDF | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | ◐ plugin | ✓ |
| EPUB | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | ◐ image book | ✓ | — |
| FB2 | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | — | — | — |
| MOBI / KF8 / AZW3 | ✓ | ✓ | ✓ | ✓ MOBI | ✓ AZW3 | ✓ MOBI | — | — | — | — |
| DOCX | ✓ | ✓ | ✓ | ✓ | ◐ DOC | ◐ DOC | — | — | — | — |
| XLSX / PPTX | — | — | — | — | — | — | — | — | — | — |
| ODT / ODS | ✓ ODT | ✓ ODT | ✓ ODT | — | — | — | — | — | — | — |
| TXT / MD / RTF / HTML | TXT, RTF | all four | TXT, RTF, HTML | TXT, RTF, basic HTML | TXT, RTF, HTML | TXT, RTF, HTML | — | — | TXT, HTML | — |
| CBZ / CBR | ✓ | ✓ | ✓ | ✓ | ✓ | ◐ CBZ, CBT | — | ✓ + more | ✓ | — |
| DJVU | ✓ | ✓ | ✓ | ✓ | — | ✓ | — | — | ◐ plugin | — |
| CHM | ✓ | ✓ | — | ✓ | — | ✓ | — | — | — | — |
| XPS | — | — | ✓ | — | — | — | — | — | ◐ plugin | — |

Sources for the table: ReadEra [1][2]; Moon+ [6][7]; Librera [8][9][10]; PocketBook [12][13]; FBReader [15]; KOReader [17]; Xodo [16]; Mihon [20][23][24]; Perfect Viewer [26]; Secure PDF Viewer [27][28].

**Strong expectations.** PDF, EPUB, FB2 and MOBI/AZW3/KF8 are table stakes: every generalist covers PDF/EPUB, and all five cover FB2 and at least one Kindle format. TXT/RTF/HTML and DOCX are convenience expectations; four of five advertise DOCX. Comics need CBZ/CBR plus PDF, but controls matter more than file count: direction, spreads, crop and long-strip [20][26]. ReadEra shows that “free and calm” can win without free TTS.

**Conditional expectations.** DJVU is a differentiator for technical/academic libraries and is supported by four of five generalists plus KOReader; CHM by three generalists plus KOReader. XPS is rare (Librera; Perfect Viewer plugin). EPUB3 multimedia, Readium LCP and Adobe DRM are ecosystem features, not simple parsers; DRM conflicts with a tiny, auditable offline app. Mihon’s EPUB support shows the limit: it opens the container as images, not as a reflowable book [20][23].

**Weak expectations / platform limits.** XLSX, PPTX and ODS were not advertised by any reader here; even Xodo treats Office formats mainly as conversion targets. Spreadsheet/slide fidelity needs a layout engine far beyond a reader. ODT has modest support; Markdown is essentially a Moon+ extra. Android constraints include SAF/content:// URI lifetimes, archive filename encodings, fonts and RTL/CJK shaping, password PDFs, scan memory and WebView availability [27][28]. These define the subset a 260KB app can guarantee.

## Opportunities for a 260KB offline-first LiteDocs

1. **Make “small, silent, local” the product, not a disclaimer.** ReadEra earns trust with no ads/no account; Secure PDF Viewer with zero permissions. LiteDocs can combine both: no account, no telemetry by default, no network permission, and plain-language copy about what stays on the phone. Network translation/catalogs should be explicit or absent [1][2][27].

2. **Optimise for the “I just want to read this file” flow.** Adopt ReadEra’s auto-discovery and no-copy references, not mandatory import [1]. Restore exact position after move/rename via document identity, and make first launch a file picker plus a small library. Avoid onboarding carousels, storefronts and account prompts—surfaces that make Xodo and PocketBook feel larger than their reading job [12][16].

3. **Win comics with UX, not archive breadth.** CBZ/ZIP, image folders and PDF-to-comic are cheaper, higher-value paths than building CBR/CB7 support immediately. Copy Mihon’s patterns: RTL/LTR paging, long-strip with optional gaps, crop borders, split wide pages, fit width/height, tap zones and volume-key paging [20][21]. Add cover-aware spreads, natural filename sorting and per-series direction defaults. Perfect Viewer shows the value of brightness/contrast/gamma and upscaling filters; Mihon’s custom brightness/colour filters deliver image comfort without an editor [25][26]. **Cost flag:** RAR/CBR requires a decompressor and extra attack surface; defer it or isolate it, and do not promise it without the cost.

4. **Treat PDF honestly in two tiers.** View fixed pages, remember position, crop/zoom, rotate, night dimming and split scanned spreads. These features feel useful while ReadEra and Xodo compete on annotation workflows [1][16]. **Engineering inference:** Android’s platform `PdfRenderer` can rasterise basic pages without bundling an engine, but offers no text layer, highlights, reflow or forms; validate passwords and malformed files first. If searchable text, TTS or reflow is required, price a real engine: Librera’s MuPDF stack is AGPL/commercial-licensed and its F-Droid build is 122 MiB [8][11]. Do not advertise “advanced PDF” on a render-only foundation.

5. **Use system integration instead of bundled dictionaries and voices.** ReadEra calls installed translators/dictionaries; FBReader uses the user’s dictionary app; Moon+ supports external dictionaries [2][6][15]. Expose selected text through Android intents and use the system `TextToSpeech` engine, keeping dictionaries and voice data out of the APK. Be explicit that offline voices depend on the installed engine. Avoid cloud TTS, OCR and translation SDKs in the core.

6. **Keep the ebook core small and make format boundaries visible.** EPUB (a constrained reflowable subset), FB2 (XML), TXT and basic HTML are low-dependency targets. ZIP/XML reuse can cover basic DOCX and ODT; Moon+ and ReadEra show demand [1][6]. **Cost flags:** MOBI/KF8/AZW3 is a complex parser for one family; DJVU/CHM/XPS add specialist decoders; EPUB3 scripting, fixed layout, multimedia and DRM pull in a browser engine or proprietary stack. Honest “supported / partial / not yet” labels beat a long list that sometimes opens.

7. **Make local library state portable and durable.** ReadEra’s no-copy, duplicate-aware model and automatic position saving are a good baseline [1]. Add collections, simple tags, continue-reading, Recently Read, list/grid covers and search. Store progress, bookmarks, notes and highlights locally; offer export/import of a human-readable JSON backup. Mihon’s docs expose the gap: backups exclude downloaded chapters and there is no cross-device sync [21]. Promise a **backup file**, not silent sync, and state what is included.

8. **Design a calm default with optional depth.** ReadEra’s strength is a visible library with few immediate choices; Moon+’s is configurability on request. Offer a clean reader canvas, a bottom sheet for TOC/bookmarks/appearance, day/night/sepia themes, brightness, margins and fonts, plus progressive settings for direction, spreads and auto-scroll. Adopt per-series reading settings without Mihon’s long taxonomy [21]. Look premium through typography, spacing and restrained motion—not a compressed clone of Moon+’s control wall.

9. **Skip parity traps deliberately.** Do not build OCR, handwriting, PDF editing/forms, e-signature, conversion, cloud sync, a store, social tracking or an extension marketplace. Xodo owns document workflows; PocketBook and Moon+ own ecosystems; Mihon owns extensible manga sources [12][16][19]. Those features add megabytes, permissions, legal exposure or backend obligations [11][17]. The open position is a private, dependable, fast **core reader** with a short, defensible list of what it refuses to fake.

## Gaps in this evidence

No hands-on testing was performed. Google Play review text was not retrievable without authentication, and the Xodo pricing page was region-blocked, so “complaint signals” here are limited to aggregate ratings plus documented product limits; they are not quoted user reviews. The format table reflects advertised capabilities, not exhaustive parser tests. App sizes were not systematically readable from Play, so none are inferred. Finally, Android 11 compatibility and real performance on the Galaxy A20 remain engineering verification tasks, not claims from this market scan.

## Sources (all accessed 26 December 2026)

1. ReadEra — Google Play listing, updated 5 Dec 2026: https://play.google.com/store/apps/details?id=org.readera
2. ReadEra — official product site: https://readera.org/
3. ReadEra Premium — official feature page: https://readera.org/premium
4. ReadEra Premium — Google Play listing and listed price: https://play.google.com/store/apps/details?id=org.readera.premium
5. ReadEra — Android privacy policy: https://readera.org/privacy
6. Moon+ Reader — official product site and Pro feature list: https://www.moondownload.com/
7. Moon+ Reader Pro — Google Play listing, updated 21 Dec 2026: https://play.google.com/store/apps/details?id=com.flyersoft.moonreaderp
8. Librera — official GitHub repository, README and dependencies: https://github.com/foobnix/LibreraReader
9. Librera: EPUB & PDF Reader — Google Play listing, updated 16 Dec 2026: https://play.google.com/store/apps/details?id=com.foobnix.pdf.reader
10. Librera PRO — Google Play listing: https://play.google.com/store/apps/details?id=com.foobnix.pro.pdf.reader
11. Librera Reader — F-Droid listing, licence, permissions and 20 Dec 2026 package size: https://f-droid.org/en/packages/com.foobnix.pro.pdf.reader/
12. PocketBook Reader — official app page, formats and features: https://pocketbook.ch/en-ch/app
13. PocketBook reader — Google Play listing, updated 16 Dec 2026: https://play.google.com/store/apps/details?id=com.obreey.reader
14. FBReader — official site, formats, platforms and closed-source statement: https://fbreader.org/
15. FBReader — Google Play listing, updated 2 Aug 2026: https://play.google.com/store/apps/details?id=org.geometerplus.zlibrary.ui.android
16. Xodo PDF Reader & Editor — Google Play listing, updated 3 Dec 2026: https://play.google.com/store/apps/details?id=com.xodo.pdf.reader
17. KOReader — official GitHub repository and feature list: https://github.com/koreader/koreader
18. KOReader — Android installation wiki: https://github.com/koreader/koreader/wiki/Installation-on-Android-devices
19. Mihon — official GitHub repository and README: https://github.com/mihonapp/mihon
20. Mihon — Local source guide: https://mihon.app/docs/guides/local-source
21. Mihon — Reader settings guide: https://mihon.app/docs/guides/reader-settings
22. Mihon — Backups guide (sync limitations and exclusions): https://mihon.app/docs/guides/backups
23. Mihon — General FAQ (not a text parser): https://mihon.app/docs/faq/general
24. Mihon — `Archive.kt` local archive whitelist: https://github.com/mihonapp/mihon/blob/main/source-local/src/main/kotlin/tachiyomi/source/local/io/Archive.kt
25. Mihon — `ColorFilterPage.kt` brightness/colour-filter controls: https://github.com/mihonapp/mihon/blob/main/app/src/main/java/eu/kanade/presentation/reader/settings/ColorFilterPage.kt
26. Perfect Viewer — Google Play listing, updated 12 Mar 2026: https://play.google.com/store/apps/details?id=com.rookiestudio.perfectviewer
27. GrapheneOS Secure PDF Viewer — official GitHub repository and security model: https://github.com/GrapheneOS/PdfViewer
28. Secure PDF Viewer — Google Play listing, updated 31 Jul 2026: https://play.google.com/store/apps/details?id=app.grapheneos.pdfviewer.play
29. ComicScreen - PDF, ComicReader — Google Play listing, updated 25 Dec 2026: https://play.google.com/store/apps/details?id=com.viewer.comicscreen
