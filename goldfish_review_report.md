# Goldfish Annotated Review Report

**Target:** `docs/designs/openbook.md` (`DetailedRange 560..821`)
**Status:** resolved

## Prioritized Findings & AI Suggestions

### 1. El plan no tiene fases y la Fase 0 sigue al final [`egm-implementation-readiness`] - Severity: Blocker

* **Affected Scope:** Detailed Implementation Plan (lines 562–805); Verification Plan (lines 807–817); §15 (lines 386–394).
* **Discrepancy Description:** Hay una sola frase de secuencia y una lista plana de archivos; no hay fases, subconjunto de archivos por fase, comandos por fase ni criterios de salida. La Fase 0, que debe decidir palma y 5 vs 3 capas, está al final; el harness debug referencia clases que aún no existen.
* **Rationale:** Sin fases buildables, el plan no se puede ejecutar de a una y la compuerta de Fase 0 no se puede cumplir.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** La secuencia correcta ya está descrita en §15; hay que convertirla en la estructura del plan y mover el harness a un subconjunto que compile solo.
* ***Proposed Edit:***
    * Location: después del párrafo introductorio del Detailed Implementation Plan (línea 562), antes de las tablas.
    * Change: agregar `### Phased Execution` con esta tabla:

| Fase | Alcance | Archivos | Comando / verificación | Criterio de salida |
| --- | --- | --- | --- | --- |
| 0 | Spike de entrada, render y persistencia | `app/src/debug/.../SpikeHarness.kt`, `SpikeActivity.kt`, `PerformanceOverlay.kt`, `app/src/debug/AndroidManifest.xml`, `scripts/phase0.ps1`, `scripts/make_fixtures.ps1`, `docs/measurements/phase0.md`, subset mínimo de `render/PageCanvasView.kt`, `PageRibbonLayout.kt`, `PageRenderCache.kt`, `InkRenderer.kt`, modelos locales del harness | `assembleDebug`, `SpikeActivity`, `adb shell dumpsys meminfo`, `gfxinfo`, logcat, informe en `docs/measurements/phase0.md` | Palma viable o fallback documentado; 5 vs 3 capas; 72 MB; `NORMAL` vs `FULL`; go/no-go antes de Fase 1 |
| 1 | Build skeleton y app shell | `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `libs.versions.toml`, wrapper, `app/build.gradle.kts`, manifest, tema, `MainActivity`, `OpenBookApp`, `AppContainer`, `OpenBookApplication` | `assembleDebug`, `testDebugUnitTest`, `lintDebug` | App vacía abre; sin INTERNET; tests corren |
| 2 | Dominio, modelos, comandos y policies | `domain/model/*`, `domain/command/*`, `domain/policy/*`, `NotebookDocument.kt` | `testDebugUnitTest` | `CommandStackTest`, `PageOrderTest`, `PalmArbiterTest`, `ShapeSnapPolicyTest` pasan |
| 3 | SQLite, assets y backup | `data/db/*`, `data/asset/*`, `data/backup/*`, `data/settings/*` | `testDebugUnitTest`, `DatabaseTest`, `BackupManifestTest` | WAL, migraciones, assets, manifiesto y restore dry-run pasan |
| 4 | PDF | `pdf/*` | `PdfRenderTest` | Abrir, renderizar, crop y error por página pasan |
| 5 | Render e input | `render/*`, `render/input/*`, `render/tools/*` | `PageCanvasRenderTest`, `InputGateTest` | below/active/above, capa intermedia, RootInputGate y dirty region pasan |
| 6 | UI | `ui/*`, `navigation/*`, recursos | `connectedDebugAndroidTest` | Library/Editor/Settings/Calibration/Recovery funcionan |
| 7 | Export, backup y diagnóstico | `export/*`, `diag/*` | `ExportTest`, `BackupRestoreTest`, `CrashRecoveryTest` | PNG/PDF, restore, recovery y support bundle pasan |
| 8 | i18n, tema, pulido y release | recursos, docs, `README`, `LICENSE` | `lintDebug`, `assembleRelease`, `bundleRelease`, `aapt` | Firmado, sin INTERNET, licencias, tamaño medido |

    * Location: Phase 0.
    * Change: declarar que el harness usa un subset mínimo de main/debug que compila standalone; no depende de DB/PDF/UI. `scripts/phase0.ps1` debe imprimir los comandos `adb` exactos y guardar PSS, frame times y resultado en `docs/measurements/phase0.md`.
    * Location: Verification Plan.
    * Change: cada fase termina con su comando y criterio; la verificación global deja de ser la primera vez que se compila.

### 2. Los contratos de datos y coordenadas están incompletos [`egm-implementation-readiness` + `egm-codebase-details`] - Severity: Blocker

* **Affected Scope:** `Models.kt` (line 645); `Schema.kt`/`Migrations.kt` (lines 661–668); §4 (lines 193–222); `SchemaMigrationTest` (line 790); §6/§10 coordinate references (lines 217–219, 305, 669, 688, 754, 767).
* **Discrepancy Description:** §4 no tiene DDL, tipos, nullability, FKs, defaults, UNIQUE ni índices; `Models.kt` no tiene campos; `style`/`payload`/`transform`/`payload_crc32` no tienen formato; `PdfCrop` no tiene espacio de coordenadas; no hay baseline v1 ni migración v1→v2.
* **Rationale:** El implementador tendría que diseñar el esquema y las convenciones, lo que viola la Zero-Decision Rule.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se puede cerrar con un apéndice de contratos sin cambiar la arquitectura elegida.
* ***Proposed Edit:***
    * Location: agregar `## Appendix A: Data and Coordinate Contracts` después de las tablas del Detailed Implementation Plan, antes de Verification Plan.
    * Change: incluir:
      - DDL v1 por tabla con tipos SQLite, PK/FK, nullability, defaults, UNIQUE e índices. Tablas: `folders`, `notebooks`, `pages`, `layers`, `elements`, `assets`, `asset_refs`, `draft_strokes`, `calibration`, `settings`, `meta`.
      - Campos Kotlin exactos de `Notebook`, `Page`, `Layer`, `Element` y subtipos, `Transform`, `PageSize`, `PaperTemplate`, `CalibrationRecord`, `PageAnchor`, `NotebookDocument`.
      - JSON de `style` por tipo de elemento; JSON de `transform` con orden `[a,b,c,d,tx,ty]`, origen y composición; `payload` de stroke (puntos x,y en float32 little-endian, sin presión) y JSON de text/image/pdf_crop/shape.
      - `payload_crc32` calculado sobre `type + style + transform + payload` en ese orden.
      - `schema_version=1` y `user_version=1`; migración v1→v2 de ejemplo con DDL y resultado esperado; `SchemaMigrationTest` usa esa migración.
      - Coordenadas: página en puntos (1/72"), origen arriba-izquierda, y hacia abajo; `page_width_mm`/`page_height_mm` se convierten a puntos a 72 DPI; render scale = target_px / page_points; export 200 DPI = page_points * 200/72. `PdfCrop` en puntos de página, origen arriba-izquierda, rotación normalizada a 0/90/180/270; MuPDF convierte desde su origen bottom-left al importar.
      - `AssetStore` path `files/assets/<hash[0..2]>/<hash>`; `<prefijo>` = primeros dos hex.
      - Esquema del manifiesto `.openbook` y del `Json.kt` (`ignoreUnknownKeys=true`, `encodeDefaults=true`).
      - Constantes: hold-to-snap 450 ms, centinela 300 ms/500 ms debounce, gap de calibración mínimo 0.15 en tamaño normalizado, fallback 5→3 si el pico de página activa supera 42 MB o el frame p95 supera 16.6 ms en tres corridas.

### 3. Faltan firmas de interfaz y semántica de concurrencia [`egm-implementation-readiness` + `egm-codebase-details` + `egm-style`] - Severity: Blocker

* **Affected Scope:** lines 632, 647–649, 663–668, 705, 732–746; §2 (line 173); §8 (line 297).
* **Discrepancy Description:** `Command`, `CommandExecutor`, `CanvasController`, `EditorControllerImpl`, DAOs, `AppContainer`, ViewModels y composables no tienen firmas, threading, queue capacity, ordering, error contract ni semántica de undo/redo con escrituras pendientes. `EditorController` y `CanvasController` se contradicen.
* **Rationale:** El implementador tendría que diseñar las interfaces y la concurrencia.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se puede cerrar con un apéndice de interfaces y una decisión canónica de nombre.
* ***Proposed Edit:***
    * Location: agregar `## Appendix B: Interface Contracts` después de Appendix A.
    * Change: incluir:
      - `interface Command { val id: String; suspend fun execute(tx: Transaction): Result<Unit>; suspend fun undo(tx: Transaction): Result<Unit> }`.
      - `CommandExecutor`: `suspend fun submit(command: Command): Result<Unit>`; cola FIFO acotada a 64; un writer; `StateFlow<SaveState>` con `Saved`, `Pending(count)`, `Blocked`; deadline de commit p95 50 ms; al llenarse la cola, backpressure visible; undo/redo solo sobre comandos ya ejecutados; un comando pendiente no se puede deshacer; si la transacción falla, rollback y `Result.failure`; comandos idempotentes por `id`.
      - `EditorController` como interfaz canónica: `setDocument`, `setTool`, `setActiveLayer`, `submit`, `requestPage`, `selection`; `EditorControllerImpl` la implementa. Renombrar `CanvasController.kt` a `EditorController.kt` y actualizar §2/§14/tabla.
      - Firmas de DAOs (`suspend fun` con `Transaction`), `AppContainer`, `LibraryViewModel`, `EditorViewModel`, `SettingsViewModel`, `DiagnosticsViewModel` con clases de estado; entry points composables.
      - `PageAppendPolicy` y `PalmArbiter` con estado explícito y transiciones.
      - `AppRoute` y navegación con `Recovery`.
    * Location: §2/§14 y tabla de archivos.
    * Change: unificar `EditorController` + `EditorControllerImpl`; eliminar `CanvasController` como nombre canónico o declararlo alias.

### 4. La capa de dominio/aplicación contradice la dirección de dependencias y no tiene puertos [`egm-codebase-details`] - Severity: Blocker

* **Affected Scope:** §2 (line 173); §3 (lines 177–191); `domain/service/*` (lines 651–654); `CommandExecutor` (line 649); `PdfImportService` (line 690); `TransactionRunner` (line 668).
* **Discrepancy Description:** `domain.service` orquesta `FileProvider`, `data.backup`, consultas y persistencia; `CommandExecutor` corre SQLite; `PdfImportService` usa `AssetStore`. No hay puertos y `domain.service` falta en §3.
* **Rationale:** El implementador rompería la arquitectura o inventaría interfaces.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se puede preservar el dominio puro con puertos y mover la orquestación de plataforma a `app`/`data`.
* ***Proposed Edit:***
    * Location: §3 y tabla de archivos.
    * Change: agregar `domain.port.TransactionPort`, `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort`; mover `ExportService`/`BackupService` a `app.service`, `PdfImportService` a `app.service` o `data.pdf`, y `CommandExecutor` a `data.db` como `TransactionCommandExecutor`. `NotebookService` y `CalibrationService` quedan en `domain.service` usando puertos. Actualizar el diagrama de §2 y las filas de archivos.

### 5. `NotebookDocument` falta en componentes y en la tabla de archivos [`egm-codebase-details`] - Severity: Blocker

* **Affected Scope:** §9 (line 314); `PageOrderTest` (line 784); §3 (lines 177–191); tabla (lines 645–654).
* **Discrepancy Description:** §9 lo usa como agregado de `pageOrder`, metadatos y centinela; no existe archivo ni entrada de componente; `PageOrderTest` no tiene sujeto.
* **Rationale:** El implementador debe elegir dónde vive y cómo lo mutan los comandos.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Es una clase de dominio pequeña; se puede especificar sin cambiar la arquitectura.
* ***Proposed Edit:***
    * Location: §3 y tabla de archivos de dominio.
    * Change: agregar `domain/model/NotebookDocument.kt` con `notebook: Notebook`, `pages: Map<PageId, Page>`, `pageOrder: List<PageId>`, `sentinel: SentinelPage?`; invariantes: cada ID de `pageOrder` existe en `pages`, sin duplicados, la centinela no está en `pageOrder`; relación con `PageAnchor` y `PageAppendPolicy`. Agregar `NotebookDocumentTest` o hacer que `PageOrderTest` lo use como sujeto.

### 6. El plan de verificación y tests no es ejecutable [`egm-style` + `egm-implementation-readiness` + `egm-codebase-details`] - Severity: Blocker

* **Affected Scope:** Verification Plan (lines 807–817); test table (lines 779–805); build rows (573, 589, 596); `SchemaMigrationTest` (790); `BackupRestoreTest` (797); `RestoreVerifier` (675).
* **Discrepancy Description:** No hay plugin de cobertura, formatter, signing, splits/ABI checks ni comandos por test; los tests son nombres con una intención; faltan dependencias de test, fixtures/golden images, migración v2 y tests de restore hostil.
* **Rationale:** Las afirmaciones de verificación no se pueden ejecutar.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se puede cerrar con un apéndice de build/test y una tabla de casos.
* ***Proposed Edit:***
    * Location: agregar `## Appendix C: Build, Test and Verification Contract` después de Appendix B.
    * Change: incluir:
      - Versiones exactas: Gradle 8.11.1, AGP 8.7.3, Kotlin 2.1.0, Compose BOM 2024.12.01, Activity Compose 1.9.3, Lifecycle 2.8.7, Coroutines 1.9.0, Serialization 1.7.3, JUnit 4.13.2, AndroidX Test 1.6.1, Espresso 3.6.1, JDK 17, compile/target 35, minSdk 26, MuPDF `fitz` 1.28.5. Cualquier cambio se hace en `libs.versions.toml` y se re-ejecuta la Fase 1.
      - `signingConfigs` desde `keystore.properties` no commiteado; `assembleRelease`/`bundleRelease`; R8 keep de MuPDF/serializers; `kover` o JaCoCo para 85% en dominio; ktlint/Spotless para formato; `testInstrumentationRunner`.
      - Dependencias `testImplementation`/`androidTestImplementation`: coroutines-test, androidx.test, compose-ui-test-junit4, espresso, truth, junit.
      - Casos de test con setup/acciones/asserts/valores esperados para `CommandStackTest`, `PageOrderTest`, `PalmArbiterTest`, `ShapeSnapPolicyTest`, `DatabaseTest`, `PdfRenderTest`, `PageCanvasRenderTest`, `InputGateTest`, `BackupRestoreTest`, `CrashRecoveryTest`, `ExportTest`, `SchemaMigrationTest`.
      - Fixtures: `sample.pdf` con páginas A4/Letter, rotaciones 0/90/180/270 y hashes; `sample.png` 800×1280 con colores; `scripts/make_fixtures.ps1`.
      - Comandos exactos y artefactos: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `connectedDebugAndroidTest`, `koverXmlReport`, `ktlintCheck`, `assembleRelease`, `bundleRelease`, `aapt dump permissions app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (o la ruta que produzca el split).
      - Phase 0: comandos `adb` exactos, rutas de salida, thresholds y go/no-go.

### 7. Las acciones de archivo están desactualizadas y los binarios no tienen fuente [`egm-codebase-details` + `egm-implementation-readiness` + `egm-style`] - Severity: Blocker

* **Affected Scope:** line 562; rows 581, 586, 587, 621–623, 803–804.
* **Discrepancy Description:** `LICENSE`, `docs/designs/openbook.md` y `SITEMAP.md` ya existen pero están como Create; `design_draft.md` se nombra como delete pero no existe; fuentes/fixtures binarios no tienen fuente/hash/script.
* **Rationale:** La allowlist no distingue crear de sobrescribir; los binarios no se pueden producir.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Es una corrección de inventario y procedencia.
* ***Proposed Edit:***
    * Location: tabla de archivos y párrafo de la línea 562.
    * Change: `LICENSE` → `Modify`/`Replace` (existe); `docs/designs/openbook.md` → `Modify` (es este documento); `docs/designs/SITEMAP.md` → `Modify`; eliminar la frase de `design_draft.md` o agregar `Delete` solo si se restaura; agregar `scripts/make_fixtures.ps1` como Create; para Noto Sans y fixtures, indicar URL/versión/hash o script de generación.

### 8. La lista de componentes y la tabla de archivos no coinciden [`egm-codebase-details` + `egm-style`] - Severity: Major

* **Affected Scope:** §3 (184–190); tabla (645–725, 729–748, 786).
* **Discrepancy Description:** Faltan clases de render/export/diag/backup; `ui.diagnostics`/`ui.text` no coinciden con los paquetes de la tabla; `PalmArbiterTest` está en `domain` pero la clase está en `render/input`; `EditorController`/`CanvasController` se contradicen.
* **Rationale:** Un implementador no puede saber qué archivo contiene cada clase.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se resuelve con un mapa clase→archivo→paquete y nombres canónicos.
* ***Proposed Edit:***
    * Location: agregar `## Appendix D: Component-to-File Map` después de Appendix C.
    * Change: tabla con cada clase de §3, su archivo y su paquete; mover `PalmArbiterTest` a `render/input`; elegir `ui.diagnostics`/`ui.text` o los paquetes de la tabla (no ambos); `EditorController` canónico + `EditorControllerImpl`; `PageRenderer`/`UnderlayRenderer`/`ExportPageRenderer` con ownership explícito.

### 9. La propiedad del render y del presupuesto de 72 MB no está definida [`egm-codebase-details` + `egm-style` + `egm-implementation-readiness`] - Severity: Major

* **Affected Scope:** §3 (184); §6 (238–245); tabla (686, 699, 700, 701, 756); §15 (391).
* **Discrepancy Description:** `PageRenderer` y `UnderlayRenderer` reclaman below/above; `ExportPageRenderer` no tiene camino de fondo; `PageRenderCache`/`PdfBitmapCache`/imágenes no tienen un dueño único; "72 MB" se lee como PSS en la verificación.
* **Rationale:** Sin dueño, el tope no se puede imponer.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se agrega un `BitmapBudget` y se aclara la propiedad.
* ***Proposed Edit:***
    * Location: §3, §6, tabla de archivos y verificación.
    * Change: agregar `render/BitmapBudget.kt` con `tryReserve(bytes, priority)`, `release(bytes)`, `trimTo(bytes)`, `peakBytes`; `PageRenderCache`, `PdfBitmapCache` e imágenes lo consultan; `UnderlayRenderer` construye/dibuja below/above y fondo; `PageRenderer` compone y dibuja active/live; `ExportPageRenderer` usa un `PageRenderer` sin caché de pantalla. Escribir "72 MB de bitmaps de contenido (`byteCount`), no PSS del proceso" en §6, §13 y verificación; la cuota PDF de 12 MB es sub-cuota.

### 10. La superficie de recuperación no tiene ruta ni archivo [`egm-style`] - Severity: Major

* **Affected Scope:** lines 634, 758, 798; §5 (228).
* **Discrepancy Description:** Se habla de "pantalla de recuperación" y "aviso de recuperación", pero `AppRoute` no tiene Recovery y no hay archivo.
* **Rationale:** CUJ 6 no se puede implementar.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Es una pantalla pequeña; se puede especificar.
* ***Proposed Edit:***
    * Location: `AppRoute`, tabla de UI y §5.
    * Change: agregar `AppRoute.Recovery` y `ui/settings/RecoveryScreen.kt`; o un `RecoveryDialog` en `EditorDialogs.kt`/`Components.kt`. Elegir "pantalla" y usarlo en todo el documento.

### 11. "Fuente" en About es ambiguo entre tipografía y código fuente [`egm-style`] - Severity: Major

* **Affected Scope:** lines 747, 814, 817; 581–582, 624.
* **Discrepancy Description:** "fuente" puede ser tipografía o código fuente; la oferta AGPL puede omitirse.
* **Rationale:** Es precisión legal.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Cambio de redacción.
* ***Proposed Edit:***
    * Location: `AboutScreen.kt` y Verification Plan.
    * Change: "fuente tipográfica Noto Sans" y "enlace/oferta de código fuente AGPL"; usar "código fuente" en las líneas 814/817.

### 12. Las filas de "Cambio y motivo" no siempre explican el cambio ni el motivo [`egm-style`] - Severity: Major

* **Affected Scope:** Target Files tables, column "Cambio y motivo"; examples 606–608, 611–620, 631, 633, 635, 733, 740–741, 748, 762; shorthand 572, 649, 755.
* **Discrepancy Description:** Muchas filas solo nombran el artefacto; restricciones globales se repiten; hay shorthand indefinido.
* **Rationale:** El implementador no distingue una elección deliberada de contenido incidental.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se resuelve con un bloque de restricciones globales y una limpieza de filas.
* ***Proposed Edit:***
    * Location: después del intro del Detailed Implementation Plan.
    * Change: agregar `### Global Constraints` con no animaciones, sin red/telemetría, AGPL, almacenamiento privado, papel no invertido, sin `largeHeap`, sin permisos de storage. Renombrar la columna a "Cambio/Contenido" y eliminar las repeticiones de esas restricciones en las filas; reemplazar "backpressure", "una sola vía" y "estilo de Kotlin" por referencias a Appendix B/C.

### 13. `PalmArbiter` se presenta como garantía, no como hipótesis medida [`egm-style`] - Severity: Major

* **Affected Scope:** line 716; §7 (280); Goal 6 (51); §15 (391).
* **Discrepancy Description:** "evita el bloqueo por palma primero" se lee como propiedad; §7 lo baja a intención de diseño.
* **Rationale:** La hipótesis central no debe presentarse como garantía.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Cambio de redacción.
* ***Proposed Edit:***
    * Location: fila de `PalmArbiter.kt`.
    * Change: "Arbitra palma vs lápiz y decide aceptar/rechazar; está diseñado para no bloquear un lápiz posterior, tasa medida en Fase 0 (§7)".

### 14. El alcance completo de v1 sigue sin vertical slice [`egm-zoom-out` (Stage 8)] - Severity: Major

* **Affected Scope:** Goals 46–55; Risks 384; Open Questions 79; Detailed Plan 562; Alternatives 20 (512).
* **Discrepancy Description:** El reviewer pide un vertical slice o un supuesto de staffing; el autor ya confirmó el alcance completo en `concepts_brief.md` y en "Confirmed by the author".
* **Rationale:** El recorte a un vertical slice contradice una decisión registrada del autor; la falta de supuesto de staffing sí es un gap.
* ***AI Suggestion:*** CONTEST (recorte) + PROPOSE FIX (staffing/release contract)
* ***Justification:*** El autor confirmó "Keep all requested features for v1"; no se debe reabrir esa decisión sin evidencia nueva. Se puede aceptar el alcance completo y declarar el supuesto de tiempo/personal y el contrato de recorte.
* ***Proposed Edit:***
    * Location: Goals o Key Decisions.
    * Change: agregar "El alcance completo de v1 se acepta con un supuesto de un maintainer a tiempo parcial y un horizonte de X meses; el orden de recorte de §8 es el contrato de release y se implementa con feature flags/build variant, no como reescritura." (El autor debe confirmar el horizonte; si no, dejar el supuesto como declaración explícita.)
    * Location: Risks/Alternatives 20.
    * Change: mantener el alcance completo; no convertirlo en vertical slice sin una nueva decisión del autor.

## Resolution Summary

- **PROPOSE FIX:** 13 findings (1–13), con ediciones concretas.
- **CONTEST:** 1 finding (14) en la parte que pide recortar el alcance completo; se cita la decisión del autor.
- **PROPOSE FIX parcial:** 1 finding (14) en la parte de staffing/release contract.
- **DECLINE:** 0.
- **ESCALATE:** 0.
- **Aplicado:** 13 ediciones con `auto accept`; el recorte del alcance completo se CONTESTÓ y no se aplicó; se agregó el supuesto de staffing/release contract en `openbook.md`. 0 escaladas, 0 declinadas.
