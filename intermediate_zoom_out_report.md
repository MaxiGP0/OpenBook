# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (full file, lines 1–821, Stage 8 Intermediate Zoom Out)

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-zoom-out` | completed |

## Context Read

- `zoom_out_report.md` (Stage 5)
- `comprehension_report.md` (Stage 6)
- `critic_report.md` (Stage 7)
- `goldfish_review_report.md` (resolution)

## Status of Prior Findings

| Prior finding | Status after the fixes |
| --- | --- |
| Phase 0 gate vs implementation order (Stage 5 Blocker 1) | Still open. The plan order is unchanged. |
| Writer queue and durability (Stage 7 Major 6) | Still open. Queue depth and commit deadline are undefined. |
| Memory budget arithmetic (Stage 7 Blocker 5) | Partially fixed. 72 MB is declared, but 42 MB is not derived from page dimensions and there is no single owner. |
| `RootInputGate` (Stage 7 Major 7) | Added, but placement is inconsistent between the diagram, §7 and `MainActivity`. |
| Restore atomicity (Stage 7 Major 8) | Improved, but restore peak storage and marker phases are incomplete. |
| Threat model (Stage 7 Major 9) | Added as a list, but no numeric caps, enforcement point or hostile-input test. |
| Layer opacity and layer-switch cost | New gap introduced/exposed by the three-cache model. |
| Full v1 scope and cut order (Stage 5 Major 2) | Still open. No vertical slice or staffing assumption. |

## Prioritized Findings

### 1. La compuerta de Fase 0 sigue contradicha por el orden de implementación - Severity: Blocker

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Detailed Implementation Plan (line 562); Technical Plan §15 (lines 386–394); §14 risks (line 374); Open Questions (line 78).
* **Finding & Recommendation:** El plan sigue ordenando build → dominio → SQLite → PDF → render/input → UI → export/backup → "tests y spike". §15 dice que las tres pruebas de la tablet se ejecutan antes de construir la UI completa, y §14 dice que el spike decide antes de la UI. Los archivos del harness debug están al final de las tablas. Un implementador que siga la línea 562 construye la app entera antes de medir las hipótesis de palma y memoria que justifican la arquitectura. Es el Blocker 1 de la Etapa 5; se agregó §15 pero no se reordenó el plan.
* **Recomendación:** Hacer de Fase 0 una compuerta dura: crear primero el harness, los fixtures y el protocolo de medición; correr input/render/persistencia; registrar pass/fail contra §15; recién entonces empezar dominio/PDF/UI. Si se necesita un esqueleto mínimo de producción para el harness, decirlo y poner un checkpoint stop/go antes de la UI completa. Reconciliar línea 562, §15 y §14 en un solo orden autoritativo.

### 2. La cola del writer sigue metiendo latencia de storage en el camino del lápiz y deja trazos terminados en riesgo - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §5 "Commit por trazo" y recovery (lines 226–228); §4 writer (line 221); Goal 7 (line 52); §12 "Trazo perdido" (line 355); §14 SQLite risk (line 375); §15 persistence test (line 392); backup (line 229).
* **Finding & Recommendation:** La UI puede aceptar el siguiente trazo mientras la cola acotada del writer tenga espacio, y la recuperación promete solo "el último trazo no confirmado" desde `draft_strokes`. La cola puede contener más de un trazo terminado; un trazo corto puede terminar antes del checkpoint de 500 ms/64 puntos y no tener fila en `draft_strokes`. En un crash, esos trazos terminados pero no commiteados no son elementos confirmados ni drafts promovibles. El criterio "cero trazos confirmados perdidos" igual pasa, así que el spike no lo detecta. El `writeBarrier` del backup bloquea writer e importaciones/GC de assets sin política de quiesce o progreso; escribir durante el backup llena la cola y aplica backpressure al lápiz. No hay target de latencia de commit ni profundidad de cola.
* **Recomendación:** Definir profundidad de cola y deadline de commit; o profundidad 1 con estado de guardado medido, o un ring/draft batch acotado que cubra cada trazo aceptado y se recupere. Para backup, quiescer el editor con progreso o snapshot sin bloquear al writer. Agregar kill test con varios trazos terminados en cola y trazos cortos, más un target de latencia de commit en §15.

### 3. El presupuesto de 72 MB y la cifra de 42 MB por página activa siguen sin ser ejecutables, y el recorte de memoria de Fase 0 no reduce memoria - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §6 render y memoria (lines 238–270, table 261–268); Goal 2 (line 47); §13 memory (line 362); §15 pass criteria (line 394); §14 layers risk (line 374); Open Questions cut order (line 79); Alternatives 7 (line 434).
* **Finding & Recommendation:** Las filas suman 68 MB (42 + 8 + 12 + 6) contra un total de 72 MB, lo que es aceptable como slack, pero la fila de 42 MB no está atada a dimensiones de página ni formato de píxel. El producto permite A4 o tamaños custom y fondos PDF de dimensiones arbitrarias; a 2x, tres bitmaps ARGB_8888 de A4 son ~41.4 MiB, así que 42 MB casi no tiene headroom. Una página custom más grande o un PDF con otra relación de aspecto excede el presupuesto en un documento válido. El tope tampoco tiene un dueño único: `PageRenderCache` se describe como LRU de 72 MB que "incluye PDF e imágenes", mientras `PdfBitmapCache` tiene cuota separada de 12 MB y las imágenes decodificadas un LRU de 6 MB. Un lector no puede saber si 72 es el tope global o solo el page cache (que totalizaría 90). No hay un `BitmapBudget` ni un coordinador de evicción compartido en §3 ni en el plan de archivos. Si la compuerta de 72 MB falla, el orden de recorte (rotación de lazo, rotación de texto, capas adicionales) no reduce los tres cachés full-page; la cantidad de capas no cambia el número de bitmaps de página. Las palancas efectivas —bajar zoom máximo, bajar render scale, menos cachés, tiling o un tope de tamaño de página— no están en el orden de recorte.
* **Recomendación:** Declarar el tamaño de página de referencia y sus dimensiones (A4 a 2x = 1600×2263, ARGB_8888, ~13.8 MiB por caché), derivar el tope de página activa de un máximo de píxeles, y limitar dimensiones custom o adaptar el render scale. Agregar un `BitmapBudget` único o una regla explícita de evicción compartida que consulten todos los cachés, y publicar la suma de filas y el slack. Agregar "bajar zoom / bajar render scale / tope de tamaño de página" como recorte explícito de memoria en §15.

### 4. `RootInputGate` está colocado de forma inconsistente y su política global de routing no está definida - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §7 "Compuerta raíz" (line 293); §2 architecture diagram (line 151); §3 `render.input` (line 185); detailed plan `RootInputGate.kt` (line 722) and `MainActivity.kt` (line 631); §14 palm-on-UI risk (line 379); `InputGateTest` (line 796).
* **Finding & Recommendation:** El diagrama de arquitectura todavía pone `RootInputGate` dentro de `PageCanvasView`, mientras §7 y `MainActivity` lo ponen en la raíz de la actividad antes de Compose. Si el diagrama es autoritativo, la compuerta no ve la toolbar ni el panel de capas y el hallazgo de palma sobre la UI no está resuelto. En la raíz de la actividad, la compuerta se vuelve un chokepoint para todo el touch de la app; el documento no define cómo distingue un tap de dedo en un botón de un candidato a lápiz, cómo reenvía gestos Compose (scroll, pinch, drag, selección de texto), cómo maneja accesibilidad y gestos del sistema, ni cómo una instancia de `PalmArbiter` conserva contexto de página/editor para toques fuera del canvas. Una compuerta que descarta contactos "palma" puede romper el input normal de la UI; una que reenvía contactos ambiguos puede dejar que una palma active la toolbar. La compuerta está scopeada a toda la actividad, no solo al editor.
* **Recomendación:** Elegir una sola colocación y hacer que diagrama, §7 y el plan de archivos coincidan. Scopear la compuerta a la superficie del editor, definir su política de hit-test/routing y el contexto del árbitro por superficie, y probar taps normales de dedo, gestos de dos dedos, diálogos y accesibilidad, no solo palma sobre toolbar. Si se mantiene una compuerta global de actividad, documentar su fallback y su máquina de estados; si no, un escudo de UI mientras hay un trazo o deshabilitar el chrome durante el trazo es la mitigación más simple.

### 5. El restore en staging es atómico en principio, pero el presupuesto de storage y el estado del marker están incompletos - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §5 "Restore" (line 230); §12 backup (line 354); §13 storage (line 363); §15 pass criteria (line 394); §14 restore risk (line 382); plan `BackupManager` (line 672), `BackupArchive` (line 674), `RestoreVerifier` (line 675).
* **Finding & Recommendation:** El restore ahora verifica en staging, crea copia pre-restore, escribe `restore.marker`, mueve DB/assets actuales a `backup/`, mueve staging a su lugar y hace rollback desde la copia. Eso cierra el reemplazo in-place, pero el pico de storage ahora es extracción staging + copia pre-restore + datos actuales + ZIP entrante (y posiblemente una segunda copia si la copia pre-restore es separada de los datos actuales movidos). §13 todavía presupuesta solo "backup con espacio para payload más 10% y piso de 500 MB" y no exige chequeo de espacio libre antes del restore ni reserva para la copia de rollback. Un backup grande puede llenar el disco a mitad del restore, y el rollback no tiene lugar, dejando la instalación mixta que el fix quería evitar. `restore.marker` se escribe, pero el documento no dice que registre la fase (staging verificado / viejo movido / nuevo movido) ni que el marker y las entradas de directorio se hagan fsync; "completa o revierte" queda sub-especificado para un move multi-paso.
* **Recomendación:** Agregar chequeo de espacio libre para restore (payload extraído + copia pre-restore + margen de seguridad), actualizar §13 storage y definir fases/rutas/fsync del marker. Agregar kill tests en cada move y un disk-full test a §15.

### 6. El modelo de amenaza es una lista de categorías, no un modelo ejecutable, y el contenido restaurado de la DB no se valida - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §13 "Seguridad" (line 364); §10 PDF pipeline (lines 330–335); §5 restore (line 230); §14 risks (lines 381–383); §15 Phase 0 (lines 386–394); plan `RestoreVerifier` (line 675), `PdfImportService` (line 690).
* **Finding & Recommendation:** "Entradas no confiables" enumera máximo de páginas, dimensiones, píxeles de imagen, entradas/tamaño del ZIP, canonicalización y checksums, pero no da valores numéricos, punto de enforcement ni test de entrada hostil en Fase 0. Más importante: un backup se trata como hostil, pero la validación se detiene en el contenedor ZIP y los checksums; el contenido semántico de `library.db` no se valida. Un backup manipulado o corrupto con checksums válidos puede fijar una página de 100.000×100.000 mm, millones de elementos, payloads de puntos enormes, miles de capas o `background_crop` fuera de rango, y la app intentará abrirlo/renderizarlo. La DB es formato propio, pero el backup es compartible y explícitamente no confiable. La decisión de aislar MuPDF sigue como "se evalúa aislarlo en un proceso separado" sin dueño, criterio ni test de Fase 0; un crash nativo in-process puede matar la app con un PDF malformado.
* **Recomendación:** Agregar topes numéricos (dimensiones/píxeles de página, elementos por página, capas por página, puntos por trazo, longitud de texto, tamaño total de assets) y una pasada de validación semántica sobre la DB restaurada antes del swap. Agregar un corpus hostil de PDF/ZIP y un native-crash test a Fase 0. O comprometerse con el aislamiento en proceso separado, o registrar el riesgo aceptado in-process con rationale y una garantía de pérdida acotada.

### 7. El modelo de tres cachés corrige el orden de capas, pero deja indefinidos la opacidad y el costo de cambio de capa - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §6 render caches (lines 238–245); Goal 4 (line 49); §4 `layers.opacity` (line 204); §14 layers risk (line 374); §15 render test (line 391); plan `PageRenderer` (line 699), `PageRenderCache` (line 700), `UnderlayRenderer` (line 701).
* **Finding & Recommendation:** `below` y `above` son compuestos de varias capas, así que una capa con opacidad <1 no se puede group-componer a esa opacidad sin un buffer por capa; aplicar alpha por elemento cambia el comportamiento de superposición (los trazos superpuestos se oscurecen), y aplicar opacidad al compuesto final la aplica a todas las capas. El documento dice que los cambios de opacidad reconstruyen los cachés afectados, pero no define la semántica. Por separado, cambiar la capa activa reconstruye `below` y `above` —dos recomposiciones full-page a 2x—; con 10.000 trazos y un PDF esto puede ser un freeze visible, y §15 no tiene criterio de latencia de cambio de capa. El hallazgo previo de Zoom Out pedía intercambiar la fuente activa sin reconstruir; el fix no lo hizo. La topología de tres cachés también está fijada antes del spike, así que una línea base más simple de un solo compuesto no se mide.
* **Recomendación:** Definir la semántica de opacidad de capa (buffer por capa, aproximación por elemento documentada, u opacidad limitada a la capa activa) y agregar un budget/test de latencia de cambio de capa a Fase 0. Hacer que el prototipo compare el modelo de tres cachés con la línea base correcta más simple; si el rebuild es demasiado lento, usar una display list por capa o un buffer temporal solo para la capa cambiada.

### 8. El alcance completo de v1 sigue sin vertical slice y el orden de recorte es reactivo - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Goals (lines 46–55); Risks (line 384); Open Questions cut order (line 79); Detailed Implementation Plan (line 562 and file tables); Alternatives 20 (line 512).
* **Finding & Recommendation:** v1 sigue siendo el producto completo: cinco capas, lazo con mover/escalar/rotar/duplicar, texto, imágenes, figuras, recortes PDF, cinta con centinela, backup/restore, diagnóstico, calibración, UI bilingüe, ~140 archivos. El Major 2 de Zoom Out pedía un vertical slice explícito y un orden de recorte contractual; el documento todavía trata el recorte como contingencia reactiva después de un spike fallido, y la única admisión es "La scope es grande para un maintainer". La construcción del alcance completo antes de la compuerta de Fase 0 (hallazgo 1) agrava el riesgo. El documento no declara el supuesto de tiempo/personal que hace viable el alcance completo.
* **Recomendación:** O definir un vertical slice de v1 (bolígrafo, resaltador, borrador, undo, cinta, una capa, fondos PDF, exportación PNG/PDF, backup, calibración) y mover capas/texto/figuras/imágenes/rotación de lazo a v1.1, o aceptar explícitamente el alcance completo con un supuesto de staffing/tiempo y convertir el orden de recorte en parte del contrato de release, con feature flags o un build variant para que el recorte no sea una reescritura.

## Synthesis Notes

- El Blocker 1 es el mismo de la Etapa 5: el documento agregó la compuerta de Fase 0 pero no cambió el orden de implementación.
- Las mitigaciones de las Etapas 5–7 mejoraron el documento, pero varias quedaron incompletas: el presupuesto de memoria, `RootInputGate`, el restore y el modelo de amenaza.
- La corrección de orden de capas introdujo dos preguntas nuevas: semántica de opacidad y costo de cambio de capa.
- El alcance completo sigue siendo el riesgo de producto dominante; el orden de recorte actual no reduce los cachés de página.
