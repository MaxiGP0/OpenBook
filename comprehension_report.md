# Comprehension Report

**Target:** `docs/designs/openbook.md` (FeatureRange 1..576, DetailedRange 577..1277, second review pass)
**Reviewer:** `egm-comprehension` — completed

**What this proposes**

OpenBook is a native, offline Android note-taking app for a 10-inch tablet whose passive capacitive stylus Android reports as a finger. It proposes a vector document stored in SQLite with durable per-stroke drafts and crash recovery; a custom hardware-accelerated canvas with `below`/`active`/`above` caches, dirty regions, and virtualized pages; a calibratable software palm arbiter; immutable PDF assets with re-renderable crops; and manual PNG/PDF export plus a verified `.openbook` backup. It also defines performance and memory budgets, a Phase 0 spike to decide palm rejection, layer count, and SQLite durability, and a phased implementation plan backed by data, interface, build, and component-file appendices. The design explicitly excludes cloud, accounts, internet permission, telemetry, decorative animation, and pixel-level erasing.

**How the existing system works, per this document**

The document is explicitly greenfield: it states that no production files exist, and the Detailed Implementation Plan creates the build, domain, data, PDF, render, UI, export, diagnostics, and tests from scratch. The only pre-existing artifacts it explicitly marks as Modify/Replace are `LICENSE`, `docs/designs/openbook.md`, `docs/designs/SITEMAP.md`, `.gitignore`, and `README.md`; it links `concepts_brief.md` and `concept_anchor.md` as background. The architecture described in the Technical Plan—Compose chrome plus `PageCanvasView`, `RootInputGate`/`PalmArbiter`, SQLite WAL, MuPDF, `AssetStore`, and `BackupManager`—is the intended target, not current behavior.

## Findings

1. **Severity:** Blocker
   **Affected Scope:** Detailed Implementation Plan → Phased Execution, Phases 0 and 1 (lines 579–595); Target Files "Shell de la app" (lines 676–678).
   **Discrepancy Description & Rationale:** The phase prerequisites are circular. Phase 0 is declared a hard gate "antes de Fase 1", but its verification is `assembleDebug` and it needs a debug manifest, `SpikeActivity`, and a build target; the Gradle wrapper, settings, root build, and `app/build.gradle.kts` are Phase 1. Conversely, Phase 1's `AppContainer` is described as constructing the database, asset store, PDF renderer, backup, settings, and diagnostics, and `OpenBookApplication` initializes the crash marker and logging—yet those types are created in Phases 3, 4, and 7. The claim that "cada fase deja el repositorio compilable y testeable" cannot hold without an unstated stub strategy or a phase reorder. A fresh implementer cannot start Phase 0 or finish Phase 1 as written.

2. **Severity:** Major
   **Affected Scope:** Phased Execution Phase 2 (line 587) versus Phase 5 (line 590); test table line 836; §3 `render.input` (line 195); Appendix D line 1249.
   **Discrepancy Description & Rationale:** Phase 2's exit criterion requires `PalmArbiterTest`, but `PalmArbiter` is a `render.input` class scheduled for Phase 5, and Phase 2's scope lists only `domain/model/*`, `domain/command/*`, `domain/policy/*`, and `NotebookDocument.kt`. Either the test cannot compile or `render/input/PalmArbiter.kt` must be pulled into Phase 2, which the phase table does not say. In addition, target files such as `domain/port/Ports.kt`, `domain/service/NotebookService.kt`, `domain/service/CalibrationService.kt`, and the three `app/service/*.kt` files are not assigned to any phase's scope or file list, so the phase table does not actually cover the target inventory.

3. **Severity:** Major
   **Affected Scope:** Open Questions → "Recorte por rendimiento" (line 83); Phased Execution Phase 2 (line 587).
   **Discrepancy Description & Rationale:** The recorte trigger says "si el spike o la Fase 2 no cumplen", but in the new phase table Phase 2 is domain/model/commands/policies and contains no performance measurement; performance is measured in Phase 0 and Phase 5 (render). A reader cannot tell whether a second performance gate exists or which failure actually triggers the recorte. This reads as a stale reference to an older phase numbering and should be replaced with the real gate or the missing gate should be defined.

4. **Severity:** Major
   **Affected Scope:** Detailed Implementation Plan → Global Constraints (line 606); Technical Plan §8 (lines 309–324), §14 (line 399), Open Questions (line 83).
   **Discrepancy Description & Rationale:** "El orden de recorte de §8 es el contrato de release" points to Technical Plan §8 ("Comandos, herramientas y selección"), which only says that lasso rotation is the first cut; it does not contain the full order. The full order is in Open Questions (three feature cuts plus three performance reductions), and §14 contains only a three-item subset. The same sentence introduces "feature flags/build variant" without naming or defining any flags. A fresh reader cannot locate the canonical release contract or know what to implement.

5. **Severity:** Major
   **Affected Scope:** Technical Plan §6 "Tope de página" and memory table (lines 271–284); §13 Security limits (line 378).
   **Discrepancy Description & Rationale:** The memory table allocates up to 42 MB to the active page's three caches, derived from A4 at 2x, and says the rows sum 68 MB with 4 MB of slack. But the custom-page cap is 2000×2800 px at 2x: ARGB_8888 is about 22.4 MB per cache, so three caches alone are roughly 64 MiB (67 MB), before the 8 MB neighbor, 12 MB PDF, and 6 MB image budgets. The stated cap therefore exceeds the 72 MB total by itself. The "si excede, se baja el render scale" clause does not resolve it, because the stated cap is already the exceedance. Either lower the cap to something like A4 at 2x or recompute the budget and allowance.

6. **Severity:** Major
   **Affected Scope:** Technical Plan §10 "Recorte" (line 347); Appendix A.2/A.3 (lines 1030, 1039); CUJ 3 (line 103).
   **Discrepancy Description & Rationale:** The crop pipeline says the crop is stored as an `ImageElement` with an asset reference, page index, and rectangle. In the model, `ImageElement` has `assetHash`, `crop: RectF?`, and `style`, but no page index; `PdfCropElement` is the type that carries `pageIndex` and `PdfCrop`. The JSON payloads also distinguish `image` (`assetHash`, optional crop) from `pdf_crop` (`assetHash`, `pageIndex`, crop). A reader cannot tell which element type the crop uses, which affects the schema, renderer, and export. Use `PdfCropElement` consistently or revise the model and payload contract.

7. **Severity:** Major
   **Affected Scope:** Technical Plan §15 "Criterios de pase" (line 411); §6 measurement definitions (line 284); §13 performance (line 375).
   **Discrepancy Description & Rationale:** Phase 0's pass criteria require "cold start/scroll/export/restore dentro de presupuesto", and §6 says the spike also measures export/restore "además de los valores ya listados". However, the §13 performance list defines budgets for cold start, library, first page, append, first PDF, and draft commit, but no export or restore time. "Dentro de presupuesto" has no number for those two dimensions, so the criterion cannot be evaluated. Add defined p95 export/restore budgets or remove them from the pass criteria.

8. **Severity:** Nit
   **Affected Scope:** Phased Execution Phases 3, 4, and 5 (lines 588–590); Appendix C.4/C.6 (lines 1189–1224).
   **Discrepancy Description & Rationale:** The phase table mixes instrumented tests into commands that do not run them. Phase 3 lists `testDebugUnitTest` plus `DatabaseTest`, but `DatabaseTest` is under `androidTest` and requires `connectedDebugAndroidTest`; Phase 4 lists `PdfRenderTest` and Phase 5 lists `PageCanvasRenderTest` and `InputGateTest` the same way. A reader following the phase commands could mark the exit criteria satisfied without executing those tests. Mark them explicitly as instrumented and add the `connectedDebugAndroidTest` task, or point to Appendix C.6.
