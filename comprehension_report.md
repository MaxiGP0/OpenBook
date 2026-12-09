# Comprehension Report

**Target:** `docs/designs/openbook.md` (FeatureRange 1..539, DetailedRange 540..799)
**Reviewer:** `egm-comprehension` — completed

**What this proposes**

OpenBook is a local-only native Android handwriting app for a 10-inch tablet whose passive capacitive stylus is reported by Android as a finger. It aims to reproduce a Samsung Notes-like workflow—folders, colored notebooks, fixed A4/custom pages, templates, up to five layers, pen/highlighter/stroke eraser/lasso/text/image/shape tools, and annotatable PDFs whose originals remain immutable. The overview and goals call for a vector document with stable IDs and an operation journal, a custom `PageCanvasView` with underlay/active caches, SQLite WAL persistence and crash recovery, software palm rejection plus calibration, PNG/PDF export, a verifiable `.openbook` backup, local diagnostics, and Phase 0 spikes. The detailed plan is greenfield and lists the files and tests to build; no production code exists yet.

**How the existing system works, per this document**

There is no existing OpenBook implementation; this is a greenfield design. The only existing system it describes is the target Android tablet and input stack: the stylus has no pressure, hover, buttons, or eraser and is reported as `TOOL_TYPE_FINGER`, so software can use only contact size, movement, ordering, and panel axes. It also treats PDFs as immutable source assets, and treats existing note apps as unsuitable mainly because they require cloud/accounts, animate on a 4 GB device, or assume an active stylus.

## Findings

1. **Severity:** Blocker
   **Affected Scope:** Overview line 15; The Problem line 25; Goals #7 line 35; CUJ 1 line 70; Technical Plan §1 line 109; Alternatives #3 lines 381–385
   **Discrepancy Description & Rationale:** The prose treats “journal de operaciones” as a fixed design decision and requires a “journal reproducible” that “confirma cada trazo.” The Technical Plan never defines or allocates a journal; it selects SQLite WAL plus an in-memory 50-command stack, and Alternative #3 explicitly rejects an append-only journal as the persistence model. A fresh reader cannot tell whether “journal” means SQLite’s WAL, a separate operation log that must still be built, or stale text from an earlier concept. This is central to durability and must be reconciled before implementation.

2. **Severity:** Major
   **Affected Scope:** Goals #7 line 35; Technical Plan §5 line 208; §8 line 271
   **Discrepancy Description & Rationale:** Goal 7 says every finished stroke is confirmed before the next stroke is accepted. §5 says the UI may accept the next stroke when the writer has confirmed the previous one **or** when the queue has space. Under the second rule, a second stroke can start before the first is committed, so “confirmed” changes meaning. The document does not define whether confirmation is a SQLite commit or queue admission; this directly affects the “zero confirmed strokes lost” criterion and crash recovery.

3. **Severity:** Major
   **Affected Scope:** §6 “Presupuesto de memoria” lines 239–248; §13 lines 335–336; Non-Functional Requirements lines 505–506
   **Discrepancy Description & Rationale:** The listed caps sum to 60 MB (16 + 12 + 24 + 8), but the table’s “Total de bitmaps de contenido” is 48 MB. The same 48 MB + 24 MB split is repeated as normative. The document does not say which rows are included in the 48 MB cap, whether caps can be reached simultaneously, or whether PDF and image caches are outside “content.” An implementer cannot know which limit to enforce or verify.

4. **Severity:** Major
   **Affected Scope:** §3 model line 159; §4 rules line 199; §10 “Recorte” line 307; CUJ 3 line 82
   **Discrepancy Description & Rationale:** The model declares both `ImageElement` and `PdfCropElement`, and the schema lists `pdf_crop` as an element type. Section 10 says a crop is stored as an `ImageElement` with an asset, page index, and rectangle, and CUJ 3 calls it an image object. A reader cannot determine whether a crop is a distinct `PdfCropElement`/`type=pdf_crop` or a normal image with extra metadata. That choice changes table rows, rendering, export, and migration.

5. **Severity:** Major
   **Affected Scope:** Goals #7 line 35; §12 “Diagnóstico” line 329; §15 pass criteria line 365; detailed plan `DiagnosticsModels.kt` line 742
   **Discrepancy Description & Rationale:** “Cero trazos confirmados perdidos” is a pass/fail criterion, and diagnostics must include a “definición escrita de ‘trazo perdido’,” but the document never defines it. It is unclear whether a stroke is lost when ink is visible but the writer never commits, when it exists only in `draft_strokes`, or when it was committed and then dropped by recovery. Without a definition, the spike cannot apply the criterion consistently and the recovery guarantee is ambiguous.

6. **Severity:** Major
   **Affected Scope:** §2 dependency rule line 155; detailed plan `domain/service/ExportService.kt` line 632; `export/ShareFileProvider.kt` line 736
   **Discrepancy Description & Rationale:** The architecture says `domain` has no Android dependency except annotations, and the dependency graph has no `domain -> export` edge. The detailed plan places `ExportService` in `domain.service` and says it orchestrates `FileProvider`, while `ShareFileProvider` lives in the export package. This is either a contradiction or an undocumented port. A reader cannot tell whether domain owns sharing orchestration or whether the platform adapter belongs in export/UI.

7. **Severity:** Nit
   **Affected Scope:** §2 line 155; §3 lines 159–173; detailed plan `render/CanvasController.kt` line 685, `ui/editor/EditorControllerImpl.kt` line 717, `domain/policy/Policies.kt` line 630
   **Discrepancy Description & Rationale:** The architecture names `EditorController` as the command target, but no boundary defines it; the detailed plan instead defines `CanvasController` and `EditorControllerImpl`. Separately, `LayerScope` is listed as a `domain.policy` but is never defined and is missing from `Policies.kt`. These may be renamed, missing, or stale concepts; a fresh implementer cannot tell which names are authoritative.

8. **Severity:** Nit
   **Affected Scope:** §6 lines 219–223
   **Discrepancy Description & Rationale:** The text says each visible page uses “dos bitmaps” and then lists three items: underlay, active cache, and live stroke. The live stroke is redrawn per frame and is not a bitmap; the first two are. This makes the cache model and the memory count ambiguous. Reword as “two cached bitmaps plus a live path” or remove the count.
