# Goldfish Annotated Review Report

**Target:** `docs/designs/openbook.md` (`DetailedRange 590..1358`, Stage 9 Implementation Readiness Test, second pass)
**Status:** resolved

## Prioritized Findings & AI Suggestions

### 1. El plan de fases no es ejecutable: 0A, wiring de Fase 1 y 0B - Severity: Blocker

* **Affected Scope:** Phased Execution (596–609); Phase 0A/1/2/5 (598–604); `AppContainer`/`OpenBookApplication`/`OpenBookApp` (697–701); `PalmArbiterTest` (858); `CalibrationTest` (859); `domain/service/*` (721–724); `app/service/*` (722–723, 760); `TransactionCommandExecutor` (718); 0B tests (870–874); Verification Plan (1352).
* **Discrepancy Description:** 0A no puede compilar: manifest con `FileProvider`/locale sin XML, `SpikeActivity` no lanzable, faltan `EditorController`/`PageId`/`PageSize`/`StrokeStyle`, subset no enumerado, harness con PDFs. Phase 1 `AppContainer`/`Application`/`OpenBookApp` referencian tipos de Fases 3/4/6/7. Phase 2 exige `PalmArbiterTest` (Fase 5) y `CalibrationTest` (servicio sin fase). Servicios sin fase; `TransactionCommandExecutor` sin fase. 0B usa tests/crash marker de Fase 7 y no tiene comandos filtrados; el Verification Plan no está partido.
* **Rationale & Recommendation:** Es el Blocker de ejecutabilidad de la segunda pasada; sin reordenar fases/stubs, ningún implementador puede empezar.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Reordenar fases y mover wiring resuelve la circularidad sin cambiar la arquitectura.
* ***Proposed Edit:***
    * Phase 0A: crear un `app/src/main/AndroidManifest.xml` mínimo (sin `FileProvider`/locale), `app/src/debug/AndroidManifest.xml` con `SpikeActivity exported=true`, y stubs locales de `PageId`/`PageSize`/`StrokeStyle`/`EditorController` en `app/src/debug`; el harness usa fondos sintéticos, no PDFs. `scripts/phase0.ps1` usa `adb shell am start -n <pkg>/<activity>`.
    * Phase 1: solo build skeleton + `MainActivity` vacía/`OpenBookApp` placeholder; sin `AppContainer`/`OpenBookApplication`/`OpenBookApp` reales.
    * Phase 2: dominio/model/command/policy/port + `PdfCrop.kt`/`Selection.kt`; `CalibrationService` con `CalibrationPort`; sin `PalmArbiterTest`.
    * Phase 3: SQLite/assets/backup + `TransactionCommandExecutor` + `CrashMarker` mínimo + `TestDatabase`/`TestAssetStore`; tests instrumentados con `connectedDebugAndroidTest`.
    * Phase 4: PDF + `PdfImportService` (app.service).
    * 0B: `BackupRestoreTest`/`CrashRecoveryTest`/`DatabaseTest`/`PdfRenderTest` con comandos `connectedDebugAndroidTest` filtrados y kill orchestration en `scripts/phase0.ps1`.
    * Phase 5: render/input + `PalmArbiterTest`/`InputGateTest`/`PageCanvasRenderTest`.
    * Phase 6: UI + `AppContainer`/`OpenBookApplication`/`OpenBookApp`/`RecoveryScreen`.
    * Phase 7: export/backup UI/diag; Phase 8: release.
    * Asignar `domain/service` a Fase 2/3 y `app/service` a Fase 4/6/7; listar todos los archivos en la fila de su fase.
    * Partir el Verification Plan en 0A/0B con comandos/artefactos exactos.

### 2. El DDL no puede implementar tombstones, GC/undo ni calibración por protector - Severity: Blocker

* **Affected Scope:** §4 (236); §8 (320); §9 (348); A.1 `pages`/`layers`/`elements`/`asset_refs` (922–972); A.2 `CalibrationRecord` (1059–1069); §7 (310); `Migrations.kt` (732).
* **Discrepancy Description:** pages/layers/elements no tienen `deleted_at` ni pending-deletion; `asset_refs` no tiene FK/cleanup; el undo es en memoria; `pages.background_asset_id` es segunda fuente; `calibration` no tiene session key y `classStats` no separa protector; `Migrations.kt` dice "en escritura".
* **Rationale & Recommendation:** Sin tombstone/GC/session, el contrato de assets y calibración no se puede implementar.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Cambios de esquema acotados y una regla de purga.
* ***Proposed Edit:***
    * Agregar `deleted_at INTEGER` a `pages`, `layers`, `elements`; purga ligada al horizonte de 50 comandos; `asset_refs` con cleanup transaccional y raíces de GC de filas vivas+tombstoned+undo.
    * `pages.background_asset_id` documentada como integridad, no como fuente de GC; `asset_refs` incluye `page_background`.
    * `calibration` con `session_id TEXT` y `class_stats` por `(ContactClass, protector)`; `calibration_samples.session_id` FK.
    * `Migrations.kt`: "rechaza en cualquier modo (lectura y escritura), muestra el mensaje y no exporta".

### 3. `TransactionPort` y las interfaces de ports/assets/backup/budget/input no cubren los contratos - Severity: Blocker

* **Affected Scope:** `Commands.kt` (716); B.1 `TransactionPort`/`SaveState`/`CommandExecutor` (1129–1174); `NotebookService` (721); `CalibrationService` (724); `Ports.kt` (720); `AssetStore`/`BackupManager`/`RestoreVerifier`/`BitmapBudget` (739–745, 773); `RootInputGate`/`PalmArbiter` (787, 793); B.4 (1205–1210).
* **Discrepancy Description:** `TransactionPort` no tiene folder/notebook CRUD/order, draft insert/update/delete ni calibración; `Commands.kt` promete folder/notebook. Ports sin miembros; AssetStore/Backup/BitmapBudget sin firmas/errores/threading; RootInputGate sin instalación/hit-test/bypass; PalmArbiter sin config/contexto; `CommandExecutor`/`SaveState`/`RoutingDecision`/`PalmState` sin archivo dueño.
* **Rationale & Recommendation:** El implementador tendría que inventar APIs y concurrencia.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Extender el apéndice de interfaces y agregar los archivos dueños.
* ***Proposed Edit:***
    * `TransactionPort`: agregar folder/notebook CRUD/order, `insertDraft/updateDraft/deleteDraft`, `calibration`/session y `assetRef`.
    * Agregar `domain/command/CommandExecutor.kt` (interfaz `CommandExecutor`/`SaveState`) y `render/input/PalmTypes.kt` (`RoutingDecision`/`PalmState`), o declararlos en `PalmArbiter.kt`.
    * B.6: firmas de `AssetPort` (import/hash/resolve/gc/freeSpace), `BackupPort`, `ExportPort`, `ClockPort`, `BitmapBudget` (`tryReserve/release/trimTo/peakBytes` con unidades y eviction), `RootInputGate` (`attach`, `hitTest`, `bypass`), `PalmArbiter` (`config`, `surface`).
    * `NotebookService`/`CalibrationService` usan `NotebookPort`/`CalibrationPort`; agregar esos puertos.

### 4. El resaltador sigue sin dueño de caché/z-order/opacidad - Severity: Major

* **Affected Scope:** §6 (260, 264, 270); §8 (325); A.3 (1093); `PageRenderer`/`PageRenderCache`/`UnderlayRenderer`/`InkRenderer` (769–772); `BitmapBudget` (773); memory table (282–289); `layers.opacity` (219).
* **Rationale & Recommendation:** El fix separó el resaltador pero no asignó buffer, z-order ni opacidad.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Elegir un pipeline concreto y un dueño.
* ***Proposed Edit:***
    * `PageRenderCache` agrega `multiplyBuffer` por capa activa con cuota en `BitmapBudget`; `UnderlayRenderer`/`PageRenderer` dibujan elementos en orden de posición, aplicando multiply solo al backdrop debajo del resaltador.
    * `layers.opacity` se aplica a la capa compuesta, no por elemento; documentar.
    * Golden tests: pen-over-highlighter, highlighter en capa no activa, opacidad, export.

### 5. `PdfCrop`/`Selection`/`RectF` tienen dueños duplicados y tipos Android en dominio - Severity: Major

* **Affected Scope:** `Models.kt` (713); `Selection.kt` (715); `PdfCrop.kt` (758); A.2 `Element` (1089); A.3 `pdf_crop` (1098); Appendix D (1313).
* **Rationale & Recommendation:** Duplicar archivos/tipos y omitir `rotation` rompe restore/render.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Un dueño por clase, rect de dominio y payload completo.
* ***Proposed Edit:***
    * Quitar `PdfCrop`/`Selection` de `Models.kt`; dejarlos en `PdfCrop.kt`/`Selection.kt` y actualizar Appendix D.
    * Usar `data class Rect(l,t,r,b)` de dominio o floats, no `RectF`; `pageIndex` solo en `PdfCropElement`/`PageBackground`, no en `PdfCrop`; `PdfCrop` guarda rect+rotation.
    * Payload `pdf_crop` incluye `rotation`; test restore/re-render.

### 6. Los artefactos de verificación no soportan las compuertas - Severity: Major

* **Affected Scope:** Phase 3/4/5 commands (601–604); C.2 (1254); C.3 (1260–1263); C.6 (1294–1307); CI row (654); Release Contract (626); `PageCanvasRenderTest` (868, 1277); `make_fixtures.ps1` (656, 1290); kill tests (870, 1279); Verification Plan (1352); ABI splits (1307/1350).
* **Rationale & Recommendation:** Tests instrumentados bajo `testDebugUnitTest`, cobertura/CI/fixtures/golden/kill/ABI no ejecutables.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Elegir herramientas y comandos exactos.
* ***Proposed Edit:***
    * Elegir Kover y ktlint (no "o"); agregar `connectedDebugAndroidTest` filtrado en Fases 3/4/5/0B; configurar cobertura instrumentada.
    * CI: `ktlintCheck`, `koverXmlReport`, fixture hash, `assembleCutRelease` y `BackupRestoreTest`; Phase 8 incluye `assembleCutRelease`.
    * Golden assets y `TestFixtures`/10k builder; `make_fixtures.ps1` con URL/herramienta/hash; PDF hostil generado.
    * ABI: seleccionar `app-arm64-v8a-debug.apk` explícito; no fallar por múltiples APKs.
    * Eliminar `CalibrationTest` duplicado.

### 7. El contrato de release tiene orden no canónico y `cutRelease` ambiguo - Severity: Major

* **Affected Scope:** Release Contract (624–626); Open Questions (88); Risks (412); CI row (654); Phase 8 (607); `app/build.gradle.kts` (663); C.6 (1302).
* **Rationale & Recommendation:** Nombres/orden variables y variante sin elegir; CI no corre cutRelease.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Canonizar nombres, elegir build type y agregar tareas.
* ***Proposed Edit:***
    * Nombres canónicos: "rotación de lazo, rotación de cuadros de texto, capas adicionales, bajar zoom máximo, bajar render scale, tope de tamaño de página"; orden secuencial, sin "o".
    * Elegir `cutRelease` como **build type**; `assembleCutRelease` y tests en CI/Phase 8.
    * Definir trigger de "no puede renderizar" (tipo de capa desconocido/esquema no soportado) en el build que posee el cap.

### 8. Nits de consistencia - Severity: Nit

* **Affected Scope:** `Migrations.kt` (732); `calibration`/`calibration_samples` (224–225); §7 (308, 316); B.4 (1210); `InputGateTest` (869); C.4 (1273/1283).
* **Rationale & Recommendation:** Política vieja, falta de session FK, "o" del modo guante, filas duplicadas.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Correcciones editoriales/esquema menores.
* ***Proposed Edit:***
    * `Migrations.kt`: política "en cualquier modo".
    * `calibration.session_id` FK y stats por `(ContactClass, protector)`; test con protector on/off.
    * Modo sin rechazo: canvas-only; taps de chrome pasan; test de toolbar en guante y dibujo de un dedo.
    * Una sola fila `CalibrationTest`; C.5 define sample.pdf pages/hostile PDF.

## Resolution Summary

- **PROPOSE FIX:** 8 findings agrupados (5 Blockers, 2 Majors de arquitectura, 1 grupo de Nits).
- **CONTEST:** 0.
- **ESCALATE:** 0.
- **DECLINE:** 0.
- **Aplicado:** 8 ediciones con `auto accept`; 0 escaladas, 0 contestadas, 0 declinadas.
