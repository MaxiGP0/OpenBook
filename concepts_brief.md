# OpenBook

* **Author:** Máximo Gomez Pessoa
* **Date:** 2026-12-08
* **Status:** Concept reviewed by 7 Goldfish lenses. Scope and navigation confirmed. Design proposed in `docs/designs/openbook.md`; MuPDF + AGPL-3.0, Compose + View and SQLite WAL adopted. Palm measurement remains the Phase 0 gate.
* **Reviews:** 7/7 completed — architecture, local diagnostics, YAGNI, UX, implementation readiness, maintainability, inventive contradictions.

## Overview (Resumen)

OpenBook is a native Android handwriting notebook for a generic 10-inch tablet (800x1280, 4 GB RAM, Android 15) with a passive capacitive stylus. Android reports the pen as a finger: no pressure, no hover, no buttons and no eraser end. The app is local-only: no cloud, no account, no internet permission and no telemetry. It uses no decorative animations; scrolling and UI state changes are immediate.

The product follows the Samsung Notes shape: colored folders and notebooks, fixed-size pages (A4 by default or a chosen size), ruled/grid/plain templates, layers, pen and highlighter, whole-stroke eraser, lasso selection, text boxes, images, and PDF pages that can be annotated without modifying the original file. Pages are stacked vertically in an endless ribbon: a new page of the chosen template is prepared below the last one, and pages can be reordered. Export produces a PNG by default; PDF is assembled from rendered pages. Manual backup is a separate, verifiable archive.

The review found the concept viable, but not with its current assumptions unexamined. Four decisions dominate: (1) software-only palm rejection is an unmeasured hypothesis and may be impossible with this hardware; (2) the document must be vector-authoritative with stable IDs and an operation journal; (3) infinite scroll needs a sentinel page and virtualization, not append on overscroll; (4) five layers, text boxes and stroke rotation multiply cost and need either a specific rendering architecture or a staged cut.

## Analysis (Análisis)

### 1. Palm rejection is the viability gate

Android reports the passive pen as a finger. The only usable signals are contact size, movement, arrival order and whatever the panel reports for major/minor axes. The planned rule "small contact draws, large contact is ignored, lock the pointer until the stroke ends" has a concrete flaw: if the palm lands first, it becomes the active pointer and blocks the pen until it lifts. A later palm-sized contact can also draw a long unwanted stroke.

The design must classify contacts by role and context, not by a single threshold:

- A small contact that starts in the writing area and moves can become the pen.
- A simultaneous large, stationary contact is positive evidence that the small moving contact is the pen; it is not only noise to discard.
- A palm-sized contact must never lock out a later pen-sized contact.
- Rejected contacts stay inert: they cannot tap the toolbar or trigger buttons.
- During an active stroke, other contacts are ignored until the pen lifts.
- Ambiguous contacts are accepted and can be removed with one visible undo action; their outcome feeds calibration.

This is a hypothesis until measured with the real pen. Phase 0 must log, for the pen tip, fingertip, palm, palm edge and both hands, with and without a screen protector: contact size, major/minor axes, movement and arrival order. The design requires non-overlapping distributions with hysteresis. If the distributions overlap, software-only palm rejection is not viable and the brief must say so; the fallback is a drawing glove or a different device.

Acceptance criteria for the gate:

- At least 99% of pen attempts start on first contact.
- Fewer than one palm mark per 10 minutes of writing; each removed with one undo.
- No classification delay added to ink latency.
- A rejected pen contact produces an immediate visible cue and a one-step retry or recalibration path.

Calibration is a short guided test with live contact feedback and a visible threshold. It is stored as a record with timestamp, device, pen description, sample count, min/median/p95/max size, chosen accept and reject thresholds, gap, glove mode and app build. The rejection toggle has an explicit meaning: off means no size filtering, so any single contact can draw; it exists for diagnosis and glove use. The user can reset calibration and recalibrate after changing pen, protector or hand.

### 2. The document model must be vector-authoritative

Strokes and objects are the only source of truth. They live in a resolution-independent page coordinate space, not in screen pixels. Bitmaps are derived caches that can be discarded and rebuilt at any time. This is what makes whole-stroke erase, recolor, lasso transforms, layer reorder, undo and export at another resolution possible.

Every persistent entity needs a stable ID: notebook, page, layer, element and asset. A notebook stores an ordered list of page IDs. Each layer stores an ordered list of element IDs. Page order and element order never rely on array positions, because insert, delete, reorder, duplicate, undo and PDF anchors would break. The layer field exists in every stroke record from the first build, even if the first UI exposes fewer layers.

Page size is stored as physical dimensions plus render DPI plus orientation. A4 is the default; other sizes are selected per notebook. A page's background is one of: template, PDF asset reference, or image asset reference.

All mutations pass through one command/transaction layer. A command produces both the undo entry and the persistence record. Compound actions — shape snap, lasso move of many strokes, page insert — are one command and one undo step. Undo and redo are in-memory, bounded to 50 steps, and reset when the app restarts. Crash recovery restores the committed document, not the undo history. Persisting undo is explicitly out of scope for v1.

Durability is append-oriented. The recommended model is an append-only per-notebook journal or SQLite WAL, with one writer off the main thread. A finished stroke is committed before the next stroke is accepted. If "no lost strokes" includes the stroke in progress, a checkpoint is written every 500 ms or 64 points. Snapshots and compaction are periodic. Atomic replacement, schema version and checksums are required. Lifecycle callbacks such as `onDestroy` are not a durability mechanism.

PDFs and imported images live in a content-addressed asset store keyed by SHA-256, with reference counts and garbage collection. A page background stores asset ID, PDF page index, crop box and rotation, never an absolute path or a baked bitmap. A cropped PDF region stored as an image object keeps the source asset reference plus crop rectangle, so it can be re-rendered at higher quality. Duplicating a page shares the asset reference. A backup includes the source assets; raster caches are excluded.

Backup is one versioned archive with a manifest: format version, app build, schema version, notebook and asset inventories, counts and per-file checksums. Export is written to a temporary file, flushed and atomically renamed. Restore runs a read-only dry run and shows a verified summary (pages, strokes, text boxes, images, PDF references) before writing. Older archives pass through the migration chain; a newer archive is refused with a clear message. Export is one-way and is not a backup.

### 3. Rendering and memory need a budget, not an aspiration

The working budget is 48 MB of resident bitmap memory for notebook content. Only the active page may retain per-layer caches. At most two adjacent pages may be flattened. Everything else is evicted. The 4 GB device RAM is shared with Android; the process limit must be measured, not assumed, and `largeHeap` is not a mitigation.

The rendering pipeline is two-level:

- All inactive visible layers and the template or PDF background are pre-composited into one underlay bitmap.
- The active layer is drawn live over that underlay.
- On pen-up, layer change or visibility/order/opacity change, the underlay is flattened again.
- The active stroke path uses dirty rectangles or tiles, not a full-page redraw.
- `saveLayer` is not used in the active-stroke path.
- Idle state issues zero draw calls and has no Choreographer loop.

At 800x1280, one ARGB_8888 page is about 4.1 MB. Five independent bitmap layers would be about 20.5 MB per page; a page window plus PDF background, undo snapshots and images can exceed the process limit. That is why vectors are authoritative and only the underlay plus active layer are retained.

Page virtualization uses a fixed page stride. Only visible pages plus one neighbor on each side are materialized. All pages keep metadata, but off-screen pages do not retain per-layer bitmaps. The page manager is virtualized. The page cache key is page ID plus an immutable page version; a mutation invalidates only that page. A memory ceiling and eviction rule are part of the design, not discovered during implementation.

PDF backgrounds render on demand, one background executor, with cancellation when a page is recycled. The cache key is document hash + page index + scale. The PDF bitmap cap is 24 MB. Start at 1x display resolution; 2x is allowed for a bounded zoom or crop region if legibility demands it. Never pre-rasterize a whole PDF. A template placeholder is shown until the render arrives. First PDF page becomes interactive in under 500 ms. Annotations are stored in PDF page coordinates, including rotation and crop box, so they survive re-render, export and restore.

Performance budgets:

| Metric | Budget |
| --- | --- |
| Cold start to first frame | under 1 s |
| Library interactive | under 1.5 s |
| Notebook first page interactive | under 500 ms |
| Appended page ready | under 100 ms |
| PDF background fill | under 1 s |
| Writing and scrolling | 60 fps, 16.6 ms per frame |
| Page draw during active stroke | under 8 ms |
| Resident bitmap budget | 48 MB for notebook content |

These budgets are targets for a Phase 0 spike, not guarantees. The spike must run on the target tablet with five layers, a 10,000-stroke page, a PDF background, 100 pages and 60 seconds of continuous writing. It measures process PSS, heap class, frame times, cold start and PDF first-page latency.

Startup loads the library window first, then the notebook manifest plus the target page and its strokes. Page offsets are computed arithmetically. Thumbnails are generated after the first frame, debounced, never on the open critical path. No database migration, file scan or full notebook deserialization runs on the main thread.

### 4. Infinite scroll, page identity and layers

"Scrolling past the last page appends a page" converts a layout gesture into a write. The review rejects append on overshoot or fling: one gesture can create several blank pages, change the scroll extent mid-gesture and pollute undo.

The replacement is a sentinel page:

- One prepared blank slot exists beyond the last durable page.
- It has no durable record and no bitmap; it is a template instance.
- It is promoted to a real page when it receives ink or when the user deliberately scrolls into it.
- At most one page is created per gesture, after the scroll settles; creation is debounced and idempotent.
- An unused sentinel is discarded.
- The sentinel is excluded from page count, export and the page manager until materialized.
- Promotion is one undoable command. A page with content is never auto-deleted; empty-page cleanup is explicit.
- A visible "add page" control and a page count are always available, so auto-append is not the only way to create a page.

Pages are identified by stable IDs, and the notebook stores an ordered list. Reorder, insert, delete and duplicate preserve the scroll anchor by page ID plus offset. The page manager uses a thumbnail grid with page numbers, visible templates and PDF backgrounds, move up/down actions, optional drag with a drop indicator and edge auto-scroll, multi-select for bulk move/delete, a delete confirmation and a "move to page" action for long notebooks. All page operations are undoable.

Layers are required by the author. The YAGNI lens would cut them to one or two; the architecture lens shows that five can fit only with the underlay-plus-active-layer pipeline. The recommendation is to keep a five-layer cap in the v1 UI, keep the format open to more, and fall back to three layers if the Phase 0 rendering spike fails. Each layer has visibility, order, opacity and an active state. Empty layers allocate nothing. The eraser and lasso act on the active layer by default; lasso can optionally include all visible layers. Hidden layers are never edited. Hitting the cap produces a clear message, not a silent failure.

### 5. The UX has hidden modes and undefined gestures

The largest UX gap is navigation. The pen is reported as a finger, yet the app must scroll. The document never says whether a one-finger drag draws or scrolls, whether two fingers scroll, what happens if a scroll starts mid-stroke, or whether pinch zoom exists.

The recommended gesture set:

- Two-finger drag scrolls; two-finger pinch zooms.
- One small contact draws with the active pen or highlighter.
- One large contact is ignored.
- Any contact that arrives during an active stroke is ignored until the pen lifts.
- To scroll mid-writing, lift the pen and use two fingers.
- An optional "hand" tool allows one-finger navigation for users who prefer it; it is a visible mode, not a hidden modifier.
- The active tool and active layer are always visible in a labeled indicator.
- Navigation never leaves marks on the page.

Calibration failure feedback is mandatory. If a palm is accepted as a stroke, one visible undo action removes it. If a pen contact is rejected, the user sees an immediate cue and can retry or recalibrate in one step. The rejection toggle's effect is stated in the UI.

Page creation is a deliberate, bounded action. The sentinel append is confirmed with an instant, non-animated page number or thumbnail. The visible add-page control and page count make the behavior discoverable. A fling or palm swipe cannot create multiple pages.

PDF has one entry flow with two explicit choices: "use pages as backgrounds" and "crop region to image." The flow states whether pages are inserted at the current position or into a new notebook. PDF-backed pages are identified in the page manager. Annotation is not a separate mode: it is the normal writing tools over a PDF background. The crop flow defines the selection rectangle, preview, destination page and whether the crop remains re-editable. Because the crop keeps the source reference and rectangle, it does.

The page manager is the single place to reorder, insert, delete, duplicate and move pages. It is reachable from the editor toolbar, shows page numbers and backgrounds, and makes destructive actions undoable.

Handedness is a global setting, not RTL. It moves the toolbar, undo/redo and page controls to the opposite edge and adjusts edge-draw guards. Page content, PDF backgrounds and reading direction never mirror. A quick toggle is available in the writing toolbar, and the setting can be changed on first run. It does not change palm calibration by default; calibration is per hand.

Shape correction has two paths. The explicit shape tool is primary and discoverable: line, rectangle, ellipse, triangle, arrow, drag to size. Hold-to-snap is an optional accelerator: hold still at the end of a drawn stroke for about 400–500 ms, see a static preview, lift to commit, move to cancel. One undo restores the raw stroke. It applies to the pen, not the highlighter, and does not interact with lasso. Freehand curves are smoothed, not forced into a canonical shape; the review found no defensible target for "perfect curve" snapping.

Text boxes are deliberately minimal in v1: tap to place, edit in a dialog, move, scale, rotate, change font size and color, delete. No rich text, inline cursor editing or styled runs. A bundled font is used so line breaks and export metrics do not change with the device font. Images are inserted from the gallery with move, scale, rotate and delete; camera capture is out of scope. Imported images decode subsampled to at most twice their maximum on-page display size.

Lasso selects strokes and objects on the active layer by default, with an option to include all visible layers. It supports move, scale, rotate, duplicate, delete and recolor. Rotation is kept but is the first action to defer if the rendering or gesture work threatens quality.

### 6. Local evidence replaces telemetry

With no network, no analytics and no background services, local diagnostics are the only evidence that will ever exist. The v1 requirements are:

- An append-only journal per notebook with monotonic sequence numbers, committed before the next stroke is accepted.
- A crash marker written at first activity and cleared on clean exit.
- On next open, a recovery notice stating notebook, page count, stroke count, journal sequence range and timestamp of the last durable write, with keep/discard.
- The replay result (replayed / skipped / truncated at record N) recorded in diagnostics.
- A diagnostics screen with build, device model, RAM class, schema version, per-notebook stats, active palm thresholds, last error and crash-marker state.
- An export diagnostics bundle: bounded structured logs (about 1–2 MB across the last five runs), manifest, redaction rules, calibration record and session counters. Export is user-initiated and local-only.
- Palm-rejection decision records containing only timestamp, the size fields the platform reports, the decision (accepted as pen / rejected as palm / ignored because pointer locked), the threshold in force and a coarse page zone. No stroke paths, point coordinates, ink bitmaps, page images, PDF text or file paths outside app storage.
- Counters for contacts received, strokes rendered, strokes committed, commit latency, frames over budget during an active stroke, page-append failures and page-structure operations.
- A written definition of "lost stroke" that those counters implement.
- Persisted undo history is out of scope; post-crash state is the committed document.

Corruption handling is explicit. Each object has integrity data (checksum or length-prefixed record) so a failure is localized. The degradation ladder is: open read-only, skip the failing page and report which pages were skipped, open the journal for salvage, offer "export salvage" of everything that parsed. The app never silently rewrites an unparsed notebook. Diagnostics record notebook, page, record index and stage.

Schema handling is forward-safe. Every notebook and backup manifest carries a format version. An older app refuses a newer format in write mode with a clear, translated message and offers read-only open plus export. A migration log records from-version, to-version, app build, timestamp and outcome. The pre-migration copy is retained until the migrated notebook passes a verification pass. Diagnostics display the current schema and migration history.

Backup verification is a first-class flow. The manifest carries counts and checksums. Export writes to a temporary file and finalizes atomically. Restore performs a dry run and shows a verified summary or an explicit mismatch list before writing. Export and restore outcomes are recorded with counts, so a later "my backup was empty" report is answerable from the bundle.

### 7. Contradictions and resolutions

| Tension | Real contradiction? | Resolution | Secondary cost |
| --- | --- | --- | --- |
| Accept pen contacts vs reject palm contacts | Yes, while the classifier is unmeasured | Pointer arbitration using size, movement, arrival order and context; palm contacts are inert evidence; measured calibration gate | Calibration friction, more input states, possible hardware limit |
| Five independent layers vs 60 fps and 4 GB RAM | Yes, if layers are bitmap-backed | Vector-authoritative layers; underlay composite plus active layer; dirty tiles; lazy caches | Recompositing on layer change; cache invalidation |
| Crash durability vs frame latency | Yes | Append-only journal with one writer; commit at pen-up; checkpoint in-progress stroke | Compaction, fsync cost, recovery complexity |
| PDF quality vs memory | Yes | Render visible tiles on demand from the private PDF; source plus crop rectangle is durable | Re-render on zoom; tile bookkeeping |
| Seamless append vs instant response | Yes at the page boundary; the memory half is false under virtualization | Sentinel page prepared beyond the last durable page; promote on ink or deliberate scroll | Sentinel lifecycle; promotion semantics |
| Hold-to-snap vs accidental snapping | Yes, minor | Static preview on dwell; lift commits; move cancels; one undo restores raw | Preview state machine; classification heuristics |
| Editable PDF annotations vs untouched original | No | Separate stores: immutable PDF asset, mutable annotation overlay; stable page IDs and PDF coordinates | Backup must include the private PDF |
| No animations vs clear feedback | No | Feedback is an instant state change, not interpolation; local invalidation only | None |
| Page reordering vs stable identity | No | Stable page IDs plus a separate order list | None |
| Highlighter blending vs whole-stroke erasing | No, under vector-authoritative strokes | Highlighter is a path with a blend mode; eraser removes the path; recomposite | Recompositing |

Ideal final results:

- **Palm:** the device classifies contacts by role and context; the user rests the palm and writes without thinking about a threshold; ambiguous contacts are accepted with one-tap undo and feed calibration; no stroke is silently blocked or added.
- **Layers:** a page is one cached composite plus a live active layer; empty layers cost nothing; five layers fit the same frame budget as one because four are pre-composited; caches are evicted under pressure without losing data.
- **Autosave:** the durable unit is the finished stroke, not the page; the UI never waits for a full-document save; recovery replays the journal and discards incomplete records; the notebook is always crash-consistent.
- **PDF:** the private PDF and crop rectangles are the only durable data; the viewport requests exactly the tiles it needs; export re-renders from the source at the requested resolution; quality is not limited by resident memory.
- **Append:** the notebook is an endless ribbon of fixed-size page slots; one prepared blank slot follows the last durable page; a slot becomes real only when it receives ink; memory grows with written pages, not with scrolling distance.
- **Snap:** a stroke is never silently replaced; a dwell shows a static preview; lifting commits; moving cancels; one undo restores the raw stroke.

### 8. Scope: keep, pay, or cut

The author requested all of the following. The review does not remove them silently; it stages them and states the cost.

| Feature | Decision | Cost / condition |
| --- | --- | --- |
| Five layers | Keep, with fallback to three | Requires underlay + active layer pipeline and a successful rendering spike |
| Text boxes | Keep, minimal | No rich text; bundled font; edit dialog; move/scale/rotate; second object system |
| Lasso rotate | Keep, first to defer | Rotation breaks axis-aligned assumptions in hit-testing and export |
| Hold-to-snap | Keep, with preview | Dwell competes with stroke-end detection; explicit shape tool remains primary |
| PDF region crop | Keep, source reference | Adds an image-like object pipeline; re-render on demand |
| Gallery images | Keep | Adds decode, transform, storage and export paths |
| Infinite scroll auto-append | Keep, sentinel model | Needs sentinel lifecycle, debounce and promotion semantics |
| Page reorder | Keep, simple grid | Drag is optional; move up/down is the baseline |
| Dark mode | Keep, chrome only | Paper stays white or cream; inverting paper harms legibility and PDF backgrounds |
| Spanish/English | Keep | String resources; document content stays locale-independent |
| Left-handed layout | Keep, boolean | Moves chrome only; not RTL; content never mirrors |
| PNG export | Keep, default | Raster output; not a backup |
| PDF export | Keep, optional | Assembled from rendered page images; one-way |

The YAGNI lens would cut five layers, text boxes, lasso rotation, hold-to-snap, PDF crop and gallery images. The author confirmed keeping all requested features for v1. The order above is the recommended cut order only if Phase 0 or Phase 2 exposes a real limit; removal is gradual, feature by feature, with the brief updated each time.

## Goals vs. Non-Goals (Objetivos y no objetivos)

### In-Scope Goals

- Native Android app, Kotlin, local-only, no internet permission, no cloud, no account, no telemetry.
- Library of colored folders and notebooks, with local app-private storage and a manual backup/export path.
- Fixed-size pages, A4 by default or a chosen size, with ruled, grid and plain templates.
- Vertical endless ribbon with a sentinel page that becomes real on ink or deliberate scroll; visible add-page control; page count.
- Page manager: reorder, insert, delete, duplicate, move to page; undoable; thumbnails show templates and PDF backgrounds.
- Up to five layers per page in the v1 UI, with visibility, order, opacity and active layer; format supports more; fallback to three if the rendering spike fails.
- Pen and highlighter, color palette, stroke widths, whole-stroke eraser, undo/redo.
- Shape tools plus hold-to-snap with static preview, cancel and raw-stroke undo.
- Lasso: move, scale, rotate, duplicate, delete, recolor; active layer by default, all visible layers optional.
- Text boxes: place, edit, move, scale, rotate, font size, color, delete; no rich text.
- Images from the gallery: insert, move, scale, rotate, delete.
- PDF: import whole PDF or selected pages as backgrounds; original never modified; private copy; annotations separate and editable; crop a region as an image object; asynchronous render.
- Export/share: PNG per page by default; PDF from rendered pages optional; export is one-way and is not a backup.
- Manual backup archive with manifest, checksums, counts, dry-run restore and migration handling.
- Crash-safe journal, crash marker, recovery notice, diagnostics screen and exportable diagnostics bundle.
- Palm rejection with guided calibration, live feedback, persisted record, on/off toggle, quick undo and a documented hardware fallback.
- Spanish and English UI; light and dark themes; left-handed chrome layout.
- Performance budgets and Phase 0 spikes on the target tablet.

### Out-of-Scope Non-Goals

- Cloud sync, accounts, collaboration, shared notebooks.
- Handwriting OCR, text search, PDF text extraction.
- Audio recording, camera capture.
- Pressure and tilt support.
- Pixel-level eraser.
- Infinite canvas in all directions; only vertical page stacking.
- Rich-text documents beyond simple text boxes.
- Persisted undo history across app restarts.
- RTL support; handedness is not RTL.
- Telemetry, analytics, crash reporting over the network.
- Play Store monetization.
- Auto-delete of pages that contain content.

## Alternatives Weighed (Alternativas evaluadas)

- **Five bitmap-backed layers.** Rejected: each ARGB_8888 layer at 800x1280 is about 4.1 MB; five layers per page plus PDF background, page cache and undo snapshots exceed a safe process budget, and whole-stroke erase/recolor/export still need vectors. Chosen: vector-authoritative layers with one underlay composite plus the active layer.
- **Full-page undo snapshots.** Rejected: 4.1 MB per step, about 205 MB for 50 steps. Chosen: command-based undo with an 8–16 MB cap.
- **Positional page identity.** Rejected: insert, delete, reorder, duplicate, undo and PDF anchors break when pages are identified by array index. Chosen: stable page IDs plus an ordered list.
- **Append on overscroll or fling.** Rejected: a fling or palm swipe can create several blank pages and change the scroll extent mid-gesture. Chosen: sentinel page, promotion on ink or deliberate scroll, at most one page per gesture.
- **Single contact-size threshold with pointer lock.** Rejected: a palm that lands first becomes the active pointer and blocks the pen; a palm that passes the filter draws a long stroke. Chosen: pointer arbitration plus a measured calibration gate.
- **Pre-rasterize the whole PDF at import.** Rejected: a 100-page PDF at 4.1 MB per page is about 410 MB and import becomes slow. Chosen: on-demand visible-page rendering, bounded cache, source PDF as durable data.
- **One private PDF copy per notebook.** Rejected: a 100 MB PDF imported into three notebooks costs 300 MB. Chosen: content-addressed SHA-256 asset store with reference counts.
- **Custom drag-reorder engine.** Rejected: unnecessary engine and gesture surface. Chosen: thumbnail grid with move up/down as the baseline; optional drag with a maintained library or a simple implementation after the baseline works.
- **Handedness as RTL.** Rejected: Spanish and English are left-to-right; RTL flips text alignment and layout semantics. Chosen: one handedness boolean that moves chrome only.
- **Dark mode that inverts paper.** Rejected: harms legibility and misrepresents PDF backgrounds. Chosen: dark chrome, white or cream paper.
- **Export as backup.** Rejected: export is raster and one-way; it cannot restore editable annotations or layers. Chosen: separate versioned backup archive.
- **Full rich text boxes in v1.** Rejected: a second object system with inline editing, styled runs and font metrics. Chosen: minimal text boxes with a bundled font and an edit dialog.
- **Hold-to-snap as the primary shape path.** Rejected: a natural pause is the same signal as an intentional dwell, so the explicit shape tool stays primary and hold-to-snap is an accelerator with preview and cancel.
- **One or two layers only.** Rejected by the author's requirement, but kept as a fallback: the format supports more, the UI can drop to three if the rendering spike fails.
- **Persisted undo history.** Rejected for v1: adds format and recovery complexity. Chosen: in-memory undo, committed-document recovery.
- **Baked bitmap for PDF crops.** Rejected: freezes crop quality and duplicates storage. Chosen: source asset reference plus crop rectangle, re-rendered on demand.

## Key Decisions & Staging for Next Steps (Decisiones clave y siguientes pasos)

### Confirmed by the author

1. **Palm gate.** Accepted. The rejection feature must remain visible and reversible with an on/off toggle. The Phase 0 measurement decides whether software-only rejection is viable; if the size distributions overlap, the glove or another device is the fallback. This gates the input UX, not the document model.
2. **Scope.** Keep all requested features for v1. Apply the cut order in section 8 only if Phase 0 or Phase 2 performance evidence requires it. Removal is gradual, feature by feature, with the brief updated each time.
3. **Navigation.** Approved: two-finger pan/zoom, one small contact draws, large contacts are inert, an optional hand tool exists, and mid-stroke contacts are ignored.
4. **Page append.** Approved: sentinel model, promotion on ink or deliberate scroll, one page per gesture, visible add-page control and undoable promotion.

### Design decisions adopted during drafting

5. **UI and render.** Compose for screens and a custom `PageCanvasView` for the canvas, input and virtualization.
6. **Storage.** SQLite WAL with content-addressed SHA-256 assets, `.openbook` backup archive, minSdk 26 and target 35; package `io.github.maxigp0.openbook`.
7. **PDF.** MuPDF `fitz` 1.28.5 from the Ghostscript repository; the project license is AGPL-3.0, with no proprietary dependencies.
8. **Undo and typography.** 50 in-memory undo steps, no persistence across restarts; Noto Sans bundled under OFL; PNG export at 200 DPI.
9. **Structure.** One Gradle `app` module with strict package boundaries; the split can happen later if the build grows.
10. **Performance.** The budgets in section 3 stand; Phase 0 measures them before the full UI.

### Staging

- **Phase 0 — spikes on the target tablet.** Pen contact-size study and calibration prototype; rendering spike with five layers, 10,000 strokes, PDF background, 100 pages and 60 seconds of writing; cold start, notebook open, append and PDF first-page measurements. No production UI yet.
- **Phase 1 — document and storage.** Versioned document model, stable IDs, command layer, journal/WAL, autosave, crash recovery, content-addressed assets, backup/restore, diagnostics skeleton.
- **Phase 2 — canvas and tools.** Page virtualization, sentinel append, page manager, layers, pen/highlighter/eraser, lasso, text boxes, images, PDF backgrounds and crops.
- **Phase 3 — correction and polish.** Shape tools, hold-to-snap, export, Spanish/English, light/dark, left-handed chrome, final performance pass.

### Open risks

- The pen's contact-size distributions may overlap with the palm, making software-only rejection infeasible.
- Five layers plus PDF plus 60 fps may exceed the target tablet's process budget; the fallback is three layers or pre-compositing.
- PDF first-page latency and crop quality may need a 2x render path.
- The requested scope is large for a single-maintainer open-source project; the cut order protects the core.
- Android 15 storage and app-private external files must be validated on the device, including backup export and restore.
- The pen arrives 2026-12-09; every input decision before that date is an assumption.

### Handoff

`egm-draft` turns this brief into the formal design document. No production code is written while the design workflow is active. The author can publish this brief as an RFC, proceed to `egm-draft`, refine the brief in ideation, or keep it for later.
