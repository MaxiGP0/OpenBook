# OpenBook — Concept Anchor

**Author:** Máximo Gomez Pessoa
**Date:** 2026-12-08
**Status:** Upstream concept, before formal design.

## Problem

The author wants a Samsung Notes-style handwriting app for a low-end 10-inch Android tablet. Existing apps either depend on cloud accounts, animate heavily, or assume an active stylus with palm rejection. The goal is a local, fast, open-source app that works with a generic capacitive stylus and keeps original PDFs untouched.

## Hardware and input constraints

- Generic 10-inch tablet, 800x1280 px, 4 GB RAM, Android 15.
- Passive capacitive stylus. Android sees it as a finger: no pressure, no hover, no buttons, no eraser end. The pen arrives 2026-12-09; its contact-size reporting has not been measured.
- Palm rejection must be software-only. Planned approach: accept contacts below a calibrated size as pen, reject palm-sized contacts, lock the active pointer during a stroke, ignore new contacts until the stroke ends, provide a calibration screen and an on/off toggle. This is heuristic and can fail; quick undo is required. A drawing glove is a possible fallback.
- No animations or decorative transitions. User-driven scrolling and instant UI changes are allowed.

## Product scope (v1)

### Library

- Folders with colors; notebooks with colors/covers.
- Local storage, no cloud, no accounts, no sync, no internet permission.
- App-private files plus manual export/backup. No requirement for files to be visible in the system file manager.
- Spanish and English UI; light and dark themes; left-handed layout.

### Notebook and pages

- Fixed-size pages, A4 by default, other sizes selectable per notebook.
- Vertically stacked pages with infinite scroll: scrolling past the last page appends a new page of the notebook's chosen template.
- Pages can be reordered, inserted, deleted, and duplicated. The page manager must make this practical.
- Templates: ruled, grid, plain. Paper color may be white or cream (to be decided).
- Per-page layers: assumed maximum 5, with visibility, order, opacity, and an active layer.
- Autosave and crash recovery. Undo/redo.

### Writing tools

- Ballpoint pen and highlighter; color palette; stroke widths.
- Stroke eraser (deletes the whole stroke). No pixel-level eraser in v1.
- Shape correction: while drawing a line, curve, or figure, holding the pen still at the end snaps it to a clean geometric shape. A separate shape tool also exists.
- No pressure or tilt simulation in v1.

### Objects

- Lasso selection: move, scale, rotate, duplicate, delete, recolor selected strokes.
- Text boxes: system font, font size, color, move, scale, rotate, edit.
- Images: insert from gallery; move, scale, rotate, delete.
- PDF:
  - Import a whole PDF or selected pages as page backgrounds in a notebook.
  - The original PDF is never modified. The app keeps a private copy; annotations are stored separately and remain editable when the notebook is reopened.
  - Crop any region of a PDF page and place it as an image object anywhere on a page.
  - Rendering uses MuPDF `fitz` 1.28.5 under AGPL-3.0 (this superseded the earlier PdfRenderer assumption during design); PDF text extraction and search are out of scope.
- Export/share: PNG image of a page is the default because it is the cheapest conversion. A PDF assembled from rendered page images is optional.

## Performance targets

- 60 fps while scrolling and writing on the target tablet.
- Fast notebook open; lazy page rendering with a small cache; no full-document bitmap.
- No lost strokes on crash; bounded memory; small APK.
- No background services, no analytics, no network.

## Non-goals for v1

- Cloud sync, accounts, collaboration.
- Handwriting OCR or search.
- Audio recording.
- Camera capture.
- Pressure/tilt support.
- Pixel eraser.
- Infinite canvas in all directions (only vertical page stacking).
- Rich-text documents beyond simple text boxes.
- Play Store monetization or telemetry.

## Open decisions for design

- On-disk format and schema versioning for notebooks, pages, layers, strokes, objects, and PDF references.
- Rendering architecture (custom View vs Compose canvas vs hybrid), page virtualization, caching, and invalidation.
- Whether layers are bitmap-backed or vector-backed, and the real memory cost of 5 layers per page at 800x1280.
- PDF page rasterization resolution and crop quality.
- Exact palm-rejection algorithm and calibration UX, pending measurement with the real pen.
- Export format details and fidelity.
- License, minSdk, module structure, testing strategy.

## Success criteria

- The author can write a multi-page notebook with the generic pen, rest the palm, and correct occasional false touches without losing work.
- Scrolling through many pages stays responsive; appending pages feels immediate.
- PDF pages can be annotated, reopened, and edited without altering the source file.
- The UI is usable in Spanish and English, light and dark, left- and right-handed.
- Everything works offline, and a backup/export can be restored on another device.
