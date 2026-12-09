# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (`DetailedRange 590..1358`, second review pass, Stage 9 Implementation Readiness Test)
**Verdict:** NOT implementation-ready. Five Blockers, seven Majors and three Nits remain; several Stage 8 Majors are still open.

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-implementation-readiness` | completed |
| `egm-codebase-details` | completed |
| `egm-style` | completed |

## Blockers

### 1. La Fase 0A no es self-contained - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` (hallazgos fusionados)
* **Affected Scope:** Phase 0A (line 598); `AndroidManifest.xml` (665); `res/xml/file_paths.xml` (676); `res/xml/locales_config.xml` (677); `PageCanvasView`/`PageRenderCache`/`InkRenderer` (767–772); B.2 `EditorController` (1181–1192); Phase 5 (604).
* **Discrepancy Description:** 0A no puede correr `assembleDebug`: el manifest usa `FileProvider` y locale config cuyos XML no están en 0A; `MainActivity` es Fase 1 y `SpikeActivity` no se declara lanzable/exported; `PageCanvasView`, `PageRenderCache` e `InkRenderer` necesitan `EditorController`, `PageId`/`PageSize` y `StrokeStyle` de Fases 2/5; no hay stub policy; el subset de 0A no está enumerado; `SpikeHarness` genera PDFs sintéticos aunque 0A dice no depender de PDF.
* **Recommendation:** Elegir (a) 0A-only resources/manifest + `SpikeActivity` exported con comando `adb am start`, (b) stubs de 0A para EditorController/IDs/geometría/estilo con archivos de reemplazo, o (c) módulo `:spike` con manifest/resources propios. Listar los archivos exactos y el subset.

### 2. La tabla de fases no cubre el inventario ni deja cada fase compilable - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** Phased Execution (596–607); Phase 1 (599); `AppContainer`/`OpenBookApplication`/`OpenBookApp` (697–701); Phase 2 exit (600); `PalmArbiterTest` (858); `CalibrationTest` (859); `domain/service/*` (721–724); `app/service/*` (722–723, 760); `TransactionCommandExecutor` (718); Phase 5 (604).
* **Discrepancy Description:** Phase 1 `AppContainer` construye DB/assets/PDF/backup/settings/diagnostics (Fases 3/4/7); `OpenBookApplication` inicializa crash marker/logging (Fase 7); `OpenBookApp` hostea screens (Fase 6); no hay stubs. Phase 2 exige `PalmArbiterTest` (clase en Fase 5) y `CalibrationTest` (servicio sin fase/puerto). `domain/service/*` y `app/service/*` no están en ninguna fase; `TransactionCommandExecutor` no está en Fase 2/3. La promesa "cada fase compila" no se sostiene.
* **Recommendation:** Mover el wiring a la fase donde existen las dependencias o declarar stubs con remoción; asignar cada archivo a una fase; mover `PalmArbiterTest` a Fase 5 o `PalmArbiter` a Fase 2; asignar `CalibrationService`/puerto; listar `TransactionCommandExecutor`; dar campos/orden/lifecycle de `AppContainer` en B.3.

### 3. La compuerta 0B depende de tests y crash marker de Fase 7, y no tiene comandos propios - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** 0B (603); Phase 7 (606); `BackupRestoreTest` (870), `CrashRecoveryTest` (871), `TestDatabase` (873), `TestAssetStore` (874), `CrashMarker` (830); C.6 (1300); Verification Plan (1352); Phase 3/4/5 commands (601–604).
* **Discrepancy Description:** 0B corre antes de Fase 5 pero sus criterios usan `BackupRestoreTest`/`CrashRecoveryTest` y `CrashMarker` (Fase 7); `TestDatabase`/`TestAssetStore` no tienen fase; 0B no lista tests ni `connectedDebugAndroidTest`; no hay comando filtrado ni orquestación de kill. El Verification Plan sigue con una sola "Fase 0" que mezcla 0A (input/render) y 0B (persistencia/backup/corpus hostil). Phase 3/4/5/7 listan tests instrumentados bajo `testDebugUnitTest`.
* **Recommendation:** Mover `BackupRestoreTest`, `CrashRecoveryTest` (o subset 0B), `TestDatabase`, `TestAssetStore` y un crash marker mínimo a Fases 3–4/0B; listar archivos en 0B; agregar comandos `connectedDebugAndroidTest` filtrados y la orquestación `am force-stop`/kill en `scripts/phase0.ps1`; partir el Verification Plan en 0A/0B.

### 4. El DDL no puede implementar tombstones, GC/undo ni calibración por protector - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` (hallazgos fusionados)
* **Affected Scope:** §4 (236); §8 (320); §9 (348); A.1 `pages`/`layers`/`elements`/`asset_refs` (922–972); A.2 `CalibrationRecord` (1059–1069); §7 (310); `Migrations.kt` (732).
* **Discrepancy Description:** `pages`/`layers`/`elements` no tienen `deleted_at` ni tabla pending-deletion; `asset_refs` no tiene FK al owner ni cleanup de hard delete; el undo es en memoria (process death pierde el tombstone); `pages.background_asset_id` es segunda fuente de fondo; `calibration` no tiene session key y `classStats` no separa protector; `Migrations.kt` sigue diciendo "rechaza esquemas nuevos en escritura" contra "en cualquier modo".
* **Recommendation:** Agregar tombstone/pending-deletion y purga ligada al horizonte de 50 comandos; cleanup transaccional de refs; raíces de GC de filas vivas+tombstoned+undo; documentar la FK de fondo como integridad o eliminarla; `calibration.id`/`session_id` y stats por `(ContactClass, protector)`; corregir `Migrations.kt`.

### 5. `TransactionPort` y las interfaces de ports/assets/backup/budget/input no cubren los contratos declarados - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` (hallazgos fusionados)
* **Affected Scope:** `Commands.kt` (716); B.1 `TransactionPort`/`SaveState`/`CommandExecutor` (1129–1174); `NotebookService` (721); `CalibrationService` (724); `Ports.kt` (720); `AssetStore`/`BackupManager`/`RestoreVerifier`/`BitmapBudget` (739–745, 773); `RootInputGate`/`PalmArbiter` (787, 793); B.4 (1205–1210).
* **Discrepancy Description:** `TransactionPort` no tiene folder/notebook CRUD/orden, draft insert/update/delete ni calibración; `Commands.kt` promete esos comandos. `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort` no tienen miembros; AssetStore/BackupManager/RestoreVerifier/BitmapBudget no tienen firmas, tipos de error ni threading; `RootInputGate` no tiene instalación/hit-test/bypass; `PalmArbiter` no tiene config/contexto de superficie; `CommandExecutor`/`SaveState`/`RoutingDecision`/`PalmState` no tienen archivo dueño en Appendix D.
* **Recommendation:** Extender Appendix B con firmas exactas y ownership; agregar folder/notebook CRUD/orden y draft/calibración al port; definir errores, threading y owner de cada interfaz; agregar `CommandExecutor.kt`/`RoutingDecision.kt` o ubicarlos en archivos existentes; documentar instalación de `RootInputGate` y config de `PalmArbiter`.

## Majors

### 6. El resaltador sigue sin dueño de caché/z-order/opacidad - Severity: Major

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` (Stage 8 Major 1)
* **Affected Scope:** §6 (260, 264, 270); §8 (325); A.3 (1093); `PageRenderer`/`PageRenderCache`/`UnderlayRenderer`/`InkRenderer` (769–772); `BitmapBudget` (773); memory table (282–289); `layers.opacity` (219).
* **Recommendation:** Elegir un dueño y pipeline: buffer multiply por capa en `PageRenderCache` con cuota en `BitmapBudget`, o precomposición en `below` con invalidación; dibujar en orden de elemento; definir opacidad por capa; golden tests pen-over-highlighter, highlighter en capa no activa, opacidad y export.

### 7. `PdfCrop`/`Selection`/`RectF` tienen dueños duplicados y tipos Android en el dominio - Severity: Major

* **Reviewer Lens:** `egm-codebase-details` + `egm-style`
* **Affected Scope:** `Models.kt` (713); `Selection.kt` (715); `PdfCrop.kt` (758); A.2 `Element` (1089); A.3 `pdf_crop` (1098); Appendix D (1313).
* **Discrepancy Description:** `Models.kt` se declara sin Android pero usa `RectF`; `PdfCrop`/`Selection` están en `Models.kt` y en archivos separados; `pageIndex`/`rotation` se duplican y el payload `pdf_crop` no serializa `rotation`.
* **Recommendation:** Elegir un archivo por clase; usar un `Rect` de dominio o floats; dejar `pageIndex` en un solo dueño; serializar `rotation`; test de restore/re-render.

### 8. Tipos Android y tests JVM en dominio/policy - Severity: Major

* **Reviewer Lens:** `egm-codebase-details` + `egm-style`
* **Affected Scope:** `Policies.kt` (719); A.5 (1116); B.4 (1210); `PageAppendPolicyTest` (857); `TransformTest` (861); `TestFixtures` (865); C.3 (1260).
* **Discrepancy Description:** `PageAppendPolicy` usa `ViewConfiguration`; `PageAppendPolicyTest`/`TransformTest` son JVM sin Robolectric; C.3 solo asigna Robolectric a `SchemaMigrationTest`; Phase 2 no incluye esos tests.
* **Recommendation:** Inyectar el umbral de fling como parámetro/constante; usar tipos de dominio; agregar Robolectric o mover los tests a androidTest; actualizar la salida de Fase 2.

### 9. Los artefactos de verificación no soportan las compuertas - Severity: Major

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** Phase 3/4/5 commands (601–604); C.2 (1254); C.3 (1260–1263); C.6 (1294–1307); CI row (654); Release Contract (626); `PageCanvasRenderTest` (868, 1277); `make_fixtures.ps1` (656, 1290); kill tests (870, 1279); Verification Plan (1352); ABI splits (1307/1350).
* **Discrepancy Description:** tests instrumentados listados bajo `testDebugUnitTest`; 85% de `data.db` no se puede medir con Kover unitario; Kover/JaCoCo y ktlint/Spotless quedan como "o"; CI no corre ktlint/coverage/fixture-hash/cutRelease; no hay golden assets/10k fixture builder; `make_fixtures.ps1` no tiene URL/herramienta/hash fijado; kill tests sin orquestación; ABI splits produce varios APKs y el script "falla si hay más de uno".
* **Recommendation:** Elegir herramientas y comandos exactos; agregar `connectedDebugAndroidTest` filtrado; configurar cobertura instrumentada; actualizar CI con ktlint/coverage/fixtures/cutRelease; definir golden assets y fixture builder; orquestar kills; seleccionar el APK arm64 explícito.

### 10. El contrato de release tiene orden no canónico y `cutRelease` ambiguo - Severity: Major

* **Reviewer Lens:** `egm-style` + `egm-implementation-readiness`
* **Affected Scope:** Release Contract (624–626); Open Questions (88); Risks (412); CI row (654); Phase 8 (607); `app/build.gradle.kts` (663); C.6 (1302).
* **Discrepancy Description:** "rotación de texto" vs "rotación de cuadros de texto", "bajar zoom" vs "bajar zoom máximo", "tope de página" vs "tope de tamaño de página"; Open Questions presenta "o" entre zoom/render scale/page cap; `cutRelease` es "flavor/build type" sin elegir; CI/Phase 8 no corren `assembleCutRelease`/backup.
* **Recommendation:** Canonizar los nombres y el orden; elegir flavor o build type; agregar `assembleCutRelease` y tests a CI/Phase 8; definir el trigger de "no puede renderizar" o moverlo a la fase que posee el cap.

### 11. El test contract tiene filas duplicadas y fixtures indefinidos - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** target table 859/864; C.4 1273/1283, 1276–1277; C.5 1287–1290; `make_fixtures.ps1` (656).
* **Discrepancy Description:** `CalibrationTest` aparece dos veces con descripciones distintas; `PageCanvasRenderTest` golden diff sin golden asset; `PdfRenderTest` "PDF hostil" sin fixture; `sample.pdf` "A4/Letter" sin mapeo; C.2 "Kover o JaCoCo"/"ktlint o Spotless" y C.6 hardcodea Kover/ktlint.
* **Recommendation:** Una fila por test; definir golden assets/generation; generar PDF hostil; mapear páginas; elegir herramientas.

## Nits

### 12. `Migrations.kt` conserva "en escritura" - Severity: Nit

* **Affected Scope:** `Migrations.kt` (732); §5 (249/251); §13 (389).
* **Recommendation:** "Rechaza en cualquier modo (lectura y escritura), muestra el mensaje y no exporta"; referenciar §5.

### 13. La calibración no une resumen y muestras - Severity: Nit

* **Affected Scope:** `calibration`/`calibration_samples` (224–225); A.2 (1059–1069); §7 (310); `CalibrationService` (724).
* **Recommendation:** `calibration.id`/`session_id` FK; stats por `(ContactClass, protector)` o calcular desde muestras; test con ambas condiciones.

### 14. El modo sin rechazo sigue con "o" - Severity: Nit

* **Affected Scope:** §7 (308, 316); B.4 (1210); `InputGateTest` (869).
* **Recommendation:** Elegir canvas-only; taps del chrome pasan en modo guante; test de toolbar en guante y dibujo de un dedo; eliminar el "o".

## Cross-Stage

- Stage 8 Majors 1–4 remain: highlighter ownership (#6), asset tombstones (#4), phase wiring (#2), Verification 0A/0B (#3).
- New readiness gaps: 0A resources/stubs (#1), TransactionPort/ports (#5), domain Android types (#8), verification artifacts (#9), release variants (#10), duplicate test rows (#11).
- Settled items are not reopened.
