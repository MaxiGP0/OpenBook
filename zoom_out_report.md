# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (full file, lines 1–1277, second review pass, Stage 5 Initial Zoom Out)
**Verdict:** The document is materially better, but one Blocker and eight Majors remain. Prior settled items (journal terminology, "confirmado", Alternatives Rule, NFR duplication, Recovery route) should not be reopened.

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-zoom-out` | completed |
| `egm-inventive-catalyst` | completed |

## Blocker

### 1. La Fase 0 no puede ser standalone y a la vez cubrir persistencia, PDF y backup - Severity: Blocker

* **Reviewer Lens:** `egm-zoom-out` + `egm-inventive-catalyst` (hallazgos fusionados)
* **Affected Scope:** `### Phased Execution` Phase 0/1 (lines 585, 595); §15 Phase 0 (lines 401–411); Verification Plan Phase 0 (line 1271); Phase 0 file table (lines 822–827).
* **Discrepancy Description:** La Fase 0 está antes de la Fase 1, pero su lista de archivos omite el build skeleton (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, wrapper, manifest) que crea la Fase 1. Igual corre `assembleDebug` y `SpikeActivity`, así que no compila como está escrita. Además, la línea 595 dice que la Fase 0 "no depende de DB, PDF ni UI", pero §15 le pide 1.000 trazos confirmados, kill/recovery, backup/restore, `NORMAL` vs `FULL` y corpus hostil PDF/ZIP. Esos componentes son Fase 3/4/7. El lector debe mover la Fase 1 antes (contradiciendo la compuerta) o crear archivos de build fuera del inventario.
* **Rationale & Recommendation:** Dividir la compuerta en **0A** (harness standalone de input/render, sin DB/PDF/UI: palma, frame time, memoria viva y 5 vs 3 capas) y **0B** (sonda de persistencia/PDF/backup después de Fase 3/4, antes de cualquier UI: `NORMAL` vs `FULL`, kill/recovery, backup/restore, corpus hostil). Ambas son stop/go. Actualizar la tabla de fases, §15 y el Verification Plan con los artefactos exactos de cada gate. Si 0B debe ir antes de Fase 1, agregar los archivos mínimos de `data/db`, `pdf`, `data/backup` y `BitmapBudget` y eliminar la frase "no depende de DB/PDF".

## Majors

### 2. El presupuesto de 72 MB no cierra con los topes de página, PDF e imagen - Severity: Major

* **Reviewer Lens:** `egm-zoom-out` + `egm-inventive-catalyst` (hallazgos fusionados)
* **Affected Scope:** §6 memory budget (lines 271–282, especially "Tope de página" 282); §10 PDF cache (line 346); §13 memory (line 376); `PageRenderCache`/`BitmapBudget` (lines 748, 751); Appendix A.5 (lines 1058–1062).
* **Discrepancy Description:** Una página custom de 2000×2800 px a 2x es 22.4 MB por caché ARGB_8888; tres cachés activos son 67.2 MB, antes de 8 MB de vecinos, 12 MB de PDF y 6 MB de imágenes (93.2 MB). Aun evictando PDF/imágenes, 67.2 + 8 = 75.2 MB > 72 MB. Los vecinos a 1x de una página custom son ~5.6 MB cada uno, 11.2 MB por dos. Un PDF A4 a 2x (~13.8 MiB) no cabe en la cuota de 12 MB, pero 2x se usa para zoom/crop. `PageRenderCache` sigue diciendo "LRU de 72 MB que incluye PDF e imágenes", mientras PDF/imágenes tienen cuotas separadas: se lee como 72 + 12 + 6 = 90 MB. El dueño único está nombrado, pero no se deriva de él el tope de página.
* **Rationale & Recommendation:** Derivar el máximo de píxeles de página de `42 MB / 3 / 4` (~3.6 MP, A4 a 2x); limitar páginas custom a ese máximo a 2x o bajar render scale/tilear. Tratar 12 MB/6 MB como sub-cuotas suaves bajo el tope duro de 72 MB; un PDF/imagen 2x debe ser transitorio o tileado. Definir la escalera de `tryReserve`: trim PDF → vecinos → imágenes → bajar render scale → 1x, sin rechazar una página válida ni fallar un frame. `BitmapBudget` es el único dueño; quitar "incluye PDF e imágenes" de `PageRenderCache`; normalizar MB/MiB a bytes. Agregar fixture de página custom a Fase 0.

### 3. El draft-first no tiene puente definido entre render, comando y undo - Severity: Major

* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** §5 commit/recovery (lines 238–240); §6 render order (lines 252–257); Appendix B.1 (line 1098); `PageRenderCache`/`EditorController` (lines 748, 754); Goal 7 (line 56); CUJ 1/6 (lines 91, 121).
* **Discrepancy Description:** El diseño dice que el trazo "se dibuja en `active`" y que el elemento se confirma cuando commitea el `AddElement` posterior, pero no define el estado intermedio. `active` son "elementos ya terminados"; un trazo con draft durable no es un elemento, y el trazo vivo ya terminó. No se dice si el pendiente se dibuja en `active`, en un overlay separado o recién al promover; tampoco cuándo entra al modelo/command stack. B.1 dice que `submit` persiste el draft y retorna, así que el comando se ejecuta después; el undo solo aplica a comandos ejecutados, así que el último trazo visible no se puede deshacer hasta la promoción, y un undo puede borrar un trazo anterior debajo. §6 sigue diciendo "se confirma en la base" al levantar el lápiz, contradiciendo la definición nueva.
* **Rationale & Recommendation:** Hacer del pendiente un objeto de primera clase (`PendingStroke` con id, página, capa, puntos, estilo y draft state), dibujado sobre `active` hasta la promoción y plegado en `active` en el mismo frame. Registrar el `AddElement` en el command stack al submit como comando optimista; el undo de un pendiente cancela el draft y quita el overlay (o deshabilita undo con estado `Pending` visible). Definir rollback ante fallo de commit. Corregir la frase "se confirma en la base" al pen-up.

### 4. El draft sigue compitiendo con la cola de elementos en el mismo writer - Severity: Major

* **Reviewer Lens:** `egm-inventive-catalyst` + `egm-zoom-out` (hallazgos fusionados)
* **Affected Scope:** §4 writer (line 231); §5 commit (lines 238–239); §13 commit SLO (line 375); Appendix A.5 queue/deadline (lines 1059–1060); Appendix B.1 (lines 1086–1098); §14 writer risk (line 390); Phase 0 criteria (line 411).
* **Discrepancy Description:** El draft durable se escribe por el mismo writer único y la misma cola FIFO de hasta 64 elementos. La UI bloquea hasta que el draft commitea; una cola de elementos llena retrasa el siguiente trazo, y el SLO p95 de 50 ms no está aislado del backlog. Se usa un solo "deadline de commit p95 50 ms" para dos transacciones distintas (draft input-blocking y promoción background), así que el implementador no sabe qué etapa posee el número ni cómo `SaveState.Pending(count)` mapea drafts vs elementos.
* **Rationale & Recommendation:** Agregar dos carriles o priority drain: en cada ciclo, commitear el draft pendiente primero en una transacción corta y luego un lote acotado de promociones; nunca dejar que una transacción larga bloquee un draft. Definir dos SLO: `draftCommitDeadlineMs = 50` (input-blocking, p95) y `elementDrainTarget` (p95/throughput, e.g., 64 comandos en ≤2 s) más un tamaño máximo de transacción. Mapear `SaveState` a `PendingDraft`, `PendingElements(count)`, `Blocked`. Si el writer no puede preemptar, usar una conexión separada para drafts con `busy_timeout` y un invariante de un solo writer. Test con cola de 64 elementos y escritura continua.

### 5. `RootInputGate` enruta todos los toques pero su política sigue siendo ink-centric - Severity: Major

* **Reviewer Lens:** `egm-zoom-out` + `egm-inventive-catalyst` (hallazgos fusionados)
* **Affected Scope:** §7 palm rules/`RootInputGate` (lines 290–307); §3 `render.input` (line 195); Appendix B.4 (lines 1123–1132); `InputGateTest` (line 846); `MainActivity` (line 677).
* **Discrepancy Description:** La colocación en la raíz es correcta, pero un mismo `PalmArbiter` con reglas de canvas no alcanza para todos los toques. Un tap pequeño y estacionario de dedo en un botón y un tap pequeño de lápiz en el canvas son indistinguibles por tamaño/movimiento; la regla "contacto ambiguo: se acepta como lápiz" puede robar botones o mandar taps de lápiz al canvas. La compuerta intercepta scroll Compose, dos dedos, accesibilidad y gestos del sistema sin definir cómo pasan. `InputGateTest` afirma que taps de dedo y dos dedos pasan, pero ninguna regla produce esos resultados.
* **Rationale & Recommendation:** Routing surface-first: hit-test de la jerarquía (chrome vs `PageCanvasView`) y política distinta por superficie. En chrome, pass-through para taps pequeños/cortos y rechazo solo de contactos grandes/ambiguos salvo trazo activo; en canvas, reglas de palma. Alternativa más simple: "pen-down shields the chrome": mientras hay trazo activo, descartar palma; si no, dejar que Compose maneje todo. Definir pass-through de dos dedos, accesibilidad y back; tests de tap de lápiz en canvas, tap de dedo en botón, pan de dos dedos en Library y TalkBack.

### 6. El restore no quiesce `AssetStore`, imports/exports ni render de fondo - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §5 restore (line 242); §12 backup/restore (line 368); §13 storage (line 377); `BackupManager`/`RestoreVerifier` (lines 720–723).
* **Discrepancy Description:** El restore por fases es atómico para DB, documentos MuPDF y cachés, pero no quiesce `AssetStore`, import/export jobs ni render de fondo. Un import concurrente de PDF/imagen puede escribir un asset nuevo después de la verificación de staging y antes/durante el move, así que el set viejo se mueve mientras se crea una referencia nueva; la copia pre-restore puede quedar inconsistente. El backup tiene `writeBarrier`; restore necesita la misma barrera para DB + assets + imports/exports, o un modo cold-start/restore-only. Además, hay dos fuentes de rollback (copia pre-restore y datos viejos movidos a `backup/`); elegir una para simplificar el state machine y el storage.
* **Rationale & Recommendation:** Aplicar `writeBarrier` de restore a DB, assets, imports/exports y render; o entrar en modo restore-only sin editor. Elegir una sola fuente de rollback. Agregar kill/disk-full tests con import concurrente.

### 7. El dominio todavía filtra `PdfCrop` y `Transaction` - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §2 dependency rule (line 181); §3 `domain.model`/`pdf` (lines 185, 197); Appendix A.2 (lines 993–1030); Appendix B.1 (lines 1069–1098); Appendix D (line 1246).
* **Discrepancy Description:** `PageBackground.crop` y `PdfCropElement.crop` referencian `PdfCrop`, que Appendix D pone en `pdf/`; `domain.model` depende del paquete respaldado por MuPDF, contra la regla de dominio puro. `Command.execute(tx: Transaction)` usa un `Transaction` indefinido; el puerto es `TransactionPort` y la implementación es `data.db.TransactionRunner`. `TransactionWriter` en B.1 no está en el component map.
* **Rationale & Recommendation:** Mover `PdfCrop` a `domain.model` (o usar un rectángulo de dominio) y que `pdf` lo consuma. Definir `Transaction` como alias del `TransactionPort` o mover la interfaz de ejecución a data/app. Agregar `TransactionWriter` al mapa de componentes.

### 8. El recorte PDF sigue siendo `PdfCropElement` e `ImageElement` a la vez - Severity: Major

* **Reviewer Lens:** `egm-zoom-out` (hallazgo previo que no aterrizó)
* **Affected Scope:** §10 "Recorte" (line 347); CUJ 3 (line 103); §3/§4 model/schema (lines 185, 227); Appendix A.2 (line 1030).
* **Discrepancy Description:** §10 dice que el recorte se guarda como `ImageElement` con asset, page index y rectángulo, pero `ImageElement` no tiene `pageIndex`; §3/§4/Appendix A definen `PdfCropElement`/`pdf_crop`. CUJ 3 dice "objeto imagen".
* **Rationale & Recommendation:** Elegir `PdfCropElement` de forma consistente (recomendado: el DDL y el modelo ya lo tienen) y actualizar §10/CUJ 3; o eliminar `pdf_crop` y agregar `pageIndex` a `ImageElement`. Test de que un crop sobrevive restore y re-renderiza a resolución de exportación.

### 9. El contrato de release no define feature flags ni una única fuente del orden de recorte - Severity: Major

* **Reviewer Lens:** `egm-inventive-catalyst` + `egm-zoom-out` (hallazgos fusionados)
* **Affected Scope:** `Global Constraints` (line 606); Open Questions cut order (lines 81–83); Risks cut row (line 399); §8 (line 309); schema `layers` (lines 914–924); §13 layer cap (line 378); `Capas` table (line 136); backup/restore (lines 241–244); Goal 4 (line 53).
* **Discrepancy Description:** El alcance completo y el staffing están aceptados, pero el "release contract" apunta a §8 (Commands/tools), donde no está el orden; el orden vive en Open Questions y en otra forma en la risk table (tres fuentes). No hay `FeatureFlags.kt`, `BuildConfig` field, product flavor, `cutRelease` variant ni test en el inventario. La compatibilidad 5→3 capas no está definida: el esquema permite 8, un backup puede traer 5 y un build de 3 promete anotaciones editables sin decir si las capas 4–5 se renderizan read-only, se ocultan o se rechazan.
* **Rationale & Recommendation:** Agregar un `FeatureFlags` compile-time o `buildConfigField`/flavor con un flag por recorte (lasso rotation, text rotation, extra layers, max zoom, render scale, page cap), un variant/task `cutRelease` y un CI check que compile y pase backup/restore. Poner el orden de recorte en una sección canónica y referenciarlo desde §8, §14 y Global Constraints. Definir semántica de flags: un build recortado renderiza todas las capas guardadas read-only más allá de su límite de edición, nunca borra datos; backups siguen siendo schema-compatible; si no puede renderizar, sube el formato y rechaza con mensaje claro.

## Nits

### 10. Los topes hostiles no tienen enforcement asignado para PDF import en vivo - Severity: Nit

* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** §13 caps (line 378); §10 PDF import/render (lines 344–349); §5 restore validation (line 242); `PdfImportService`/`PdfPageInfo`/`PdfBitmapCache` (lines 732–739); `ImageDecoder` (line 719); Phase 0 corpus (line 409); `PdfRenderTest` (line 844).
* **Rationale & Recommendation:** Asignar cada tope a un punto de enforcement: `PdfImportService` rechaza >500 páginas o página >dimensión antes de crear filas (o importa las primeras N con mensaje, nunca truncamiento silencioso); `PdfPageInfo.isSupported`; `MuPdfPageRenderer` clampa render scale y devuelve `PdfError`; `ImageDecoder` rechaza >40 MP; `RestoreVerifier` valida los mismos topes. Tests: PDF 501 páginas, página 100k×100k pt, imagen 41 MP, ZIP 10.001 entradas/2 GB+1; error tipado, sin filas/assets y sin crash nativo.

### 11. El `restore.marker` es demasiado grueso para un move multi-artefacto - Severity: Nit

* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** §5 restore (line 242); §12 backup (line 368); §14 restore risk (line 397); `BackupManager`/`RestoreVerifier` (lines 720, 723); Verification Plan (line 1271).
* **Rationale & Recommendation:** Mover un único `data/` root con `library.db` y `assets/` con un solo rename, o registrar flags por artefacto (`old_db_moved`, `old_assets_moved`, `new_db_moved`, `new_assets_moved`) con fsync del marker y del directorio padre tras cada move. Recovery idempotente por existencia en ambos paths; kill test entre cada rename. Mantener el chequeo de espacio actual.

### 12. `archived_at` y `page_dpi` son especulativos - Severity: Nit

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Appendix A.1 v1→v2 (line 989); Appendix A.2 `Notebook` (lines 993–999); §A.4 `page_dpi` (line 1045).
* **Rationale & Recommendation:** La migración v1→v2 con `archived_at` agrega una columna ausente del modelo y de cualquier feature; usarla como fixture de test o documentar su uso. `page_dpi` se persiste fijo en 72; eliminarlo o documentar por qué se guarda. Mantener el resto de los appendices: son contratos de implementación necesarios, no weeds.

## Convergence Notes

- **Settled and not repeated:** journal terminology, "confirmado", Alternatives Rule, NFR duplication, Recovery route, file-action inventory, appendices as implementation contracts, and the full-scope decision.
- **Still open/partial:** Phase 0 executability (Blocker), 72 MB arithmetic, restore asset quiescence, `PdfCropElement`/`ImageElement`, `RootInputGate` routing, domain boundary leaks, draft-first writer priority.
- **New in this pass:** Phase 0's dual scope, the missing pending-stroke state, the single-writer contention for drafts, and the release-flag mechanism.
- **Full-scope staffing:** accepted as an explicit author decision; only the release-contract reference and flag mechanism remain.
