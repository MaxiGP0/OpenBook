# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (full file, lines 1–1358, second review pass, Stage 8 Intermediate Zoom Out)
**Verdict:** No new Blocker. Four Majors and four Nits remain; each is a residual contradiction or a side effect of a fix.

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-zoom-out` | completed |

## Convergence

Applied and verified: power-loss/`NORMAL` split, ground-truth palm metric and samples, draft `sequence`/`PendingStroke`, surface-first `RootInputGate`, `PdfCrop` in domain/`PdfCropElement`, 92 MB + 20 MB transient budget, asset pinning, highlighter separation, canonical schema-new paragraph, NFR/ToC levels, sentinel velocity, backup write rejection, Release Contract/FeatureFlags, and the 0A/0B split. Settled items are not reopened.

## Majors

### 1. La separación del resaltador deja la composición, el z-order y la opacidad sin dueño - Severity: Major

* **Affected Scope:** §6 (lines 260, 264, 270); §8 (line 325); Appendix A.3 (line 1093); §6 memory table (lines 280–289); §4 `layers.opacity` (line 219).
* **Discrepancy Description:** El resaltador se excluye de `active` y se dibuja en una pasada multiply separada después de `below`/`active`, pero `active` se define como "elementos ya terminados de la capa activa", así que excluirlo contradice el contrato del caché. Un trazo de bolígrafo posterior al resaltador en la misma capa se pinta en `active` y queda cubierto por la pasada multiply; un resaltador en otra capa no tiene z-order definido. Un lote de resaltador terminado no tiene caché dueño: o se redibuja con `saveLayer` por frame (contra 8 ms) o necesita un cuarto bitmap no previsto en los 72 MB. Tampoco se define `layers.opacity <1` por capa vs por elemento.
* **Recommendation:** Definir composición por capa y posición de elemento: buffer multiply por capa con cuota explícita en `BitmapBudget`, o precomponer el resaltador en `below` cuando queda debajo de la tinta, con runs en `active` cuando corresponda. Definir opacidad de capa por capa (no por elemento) o restringirla. Golden tests de bolígrafo sobre resaltador, resaltador en capa no activa, opacidad y export.

### 2. El tombstone de assets no existe en el esquema y `asset_refs` no tiene dueño - Severity: Major

* **Affected Scope:** §4 (line 236); §8 (line 320); §9 (line 348); Appendix A.1 `pages`/`layers`/`elements`/`asset_refs` (lines 922–972); §3 `data.asset` (line 196).
* **Discrepancy Description:** El fix de ciclo de vida dice que `asset_refs` es la única fuente de referencias y que `DeletePage`/`DeleteLayer` usan tombstone/soft delete hasta que el undo expire, pero el esquema no tiene `deleted_at` ni tombstone en pages/layers/elements; solo notebooks lo tiene. `asset_refs` no tiene FK al owner ni regla de limpieza en hard delete. Ante muerte de proceso y reapertura dentro del horizonte de undo, una página soft-deleted o reaparece o se borra de verdad y sus refs quedan huérfanas. `pages.background_asset_id` con `ON DELETE SET NULL` es una segunda fuente de referencia de fondo.
* **Recommendation:** Agregar tombstone persistido (`deleted_at` o tabla pending-deletion) y limpieza transaccional de refs en hard delete; derivar raíces de GC de filas vivas + tombstoned + undo en memoria; documentar la FK de fondo como integridad solamente o eliminarla. Tests de borrar página/capa con assets, GC, undo/redo y kill antes de la purga.

### 3. El plan de fases sigue sin ser ejecutable después del split 0A/0B - Severity: Major

* **Affected Scope:** Phased Execution (lines 596–607); `AppContainer`/`OpenBookApplication` (lines 697, 699); Phase 2 (line 600); Phase 5 (line 604); target files (lines 721–724, 760); `PalmArbiterTest` (line 858); "cada fase compilable" (line 592).
* **Discrepancy Description:** La Fase 1 `AppContainer` construye DB, asset store, PDF renderer, backup, settings y diagnóstico, que se crean en Fases 3/4/7; `OpenBookApplication` inicializa crash marker/logging (Fase 7). La Fase 2 exige `PalmArbiterTest`, pero `PalmArbiter` es `render.input` de la Fase 5. `domain/service` y `app/service` no están asignados a ninguna fase.
* **Recommendation:** Mover el wiring de `AppContainer`/`OpenBookApplication` a la fase donde existen sus dependencias, o declarar stubs/interfaces en Fase 1; asignar cada archivo a una fase; mover `PalmArbiterTest` a Fase 5 o `PalmArbiter` a Fase 2; agregar `connectedDebugAndroidTest` donde el criterio de salida es instrumentado.

### 4. El Verification Plan todavía mezcla 0A y 0B - Severity: Major

* **Affected Scope:** Verification Plan (line 1352); §15 (lines 414–424); phase table 0A/0B (lines 598, 603); Phase 3/4 commands (lines 601–602).
* **Discrepancy Description:** El split 0A/0B no se propagó al Verification Plan: sigue diciendo "Fase 0" y junta input/render, 1.000 trazos con kills, backup/restore y corpus hostil en una sola compuerta. 0A no puede correr DB/PDF/backup, y 0B va después de Fases 3–4. Las filas de Phase 3/4 listan `DatabaseTest`, `PdfRenderTest`, `BackupRestoreTest` y `CrashRecoveryTest` sin `connectedDebugAndroidTest`.
* **Recommendation:** Partir el Verification Plan en 0A y 0B con comandos/artefactos exactos, referenciando §15; agregar `connectedDebugAndroidTest` a las compuertas; mantener 0A standalone.

## Nits

### 5. `Migrations.kt` conserva la política vieja "en escritura" - Severity: Nit

* **Affected Scope:** `Migrations.kt` row (line 732); §5 Restore/Migraciones (lines 249, 251); §13 Rollout (line 389).
* **Recommendation:** Cambiar la fila a "rechaza en cualquier modo (lectura y escritura), muestra el mensaje y no exporta", y referenciar §5.

### 6. `PdfCrop` tiene mapa de archivos y serialización inconsistentes - Severity: Nit

* **Affected Scope:** Appendix A.2 (lines 1042–1048, 1089); A.3 (line 1098); Appendix D (line 1313); target files (lines 715, 758).
* **Recommendation:** Elegir un solo archivo por clase (`PdfCrop.kt` vs `Models.kt`; `Selection.kt` vs `Models.kt`); dejar `pageIndex` en un solo dueño (`CropRect` sin page index y owner); serializar `rotation` en el payload `pdf_crop`; test de restore/re-render.

### 7. El resumen de calibración no se une a las muestras ni separa protector - Severity: Nit

* **Affected Scope:** `calibration`/`calibration_samples` (lines 224–225); Appendix A.2 `CalibrationRecord`/`CalibrationSample` (lines 1059–1069); §7 (line 310); `CalibrationService` (line 724).
* **Recommendation:** Agregar clave/FK de sesión (o usar `calibration.id` como session id) e indexar stats por `(ContactClass, protector)` o calcularlas desde las muestras; test con ambas condiciones de protector y solapamiento.

### 8. El modo sin rechazo sigue siendo un "o" sin regla para el chrome - Severity: Nit

* **Affected Scope:** §7 (lines 308, 316); Appendix B.4 (line 1210); `InputGateTest` (line 869).
* **Recommendation:** Elegir canvas-only (recomendado) y declarar que los taps del chrome pasan en modo guante; agregar caso de `InputGateTest` para tap de toolbar en modo guante y dibujo de un dedo en canvas; eliminar el "o".

## Notes

- No new Blocker. The 0A/0B split, domain `PdfCrop`, 92 MB budget, asset pinning, highlighter separation, NFR/ToC, sentinel velocity, backup write rejection and Release Contract landed.
- The remaining Majors are side effects of fixes: highlighter cache ownership, asset tombstone, phase wiring, and Verification Plan split.
- Phase 0A/0B is now structurally present; the Verification Plan still needs to reflect it.
