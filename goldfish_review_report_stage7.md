# Goldfish Annotated Review Report

**Target:** `docs/designs/openbook.md` (`FeatureRange 1..539`)
**Status:** resolved

## Prioritized Findings & AI Suggestions

### 1. Alternatives Rule incumplida [`egm-design` + `egm-structural` + `egm-style`] - Severity: Blocker

* **Affected Scope:** `## Alternatives Considered` (líneas 367–499), entradas 1–6 y 20; §1 tabla PDF (línea 110); Alternatives 5 y 6 (líneas 397, 403).
* **Discrepancy Description:** Siete rechazos usan "Rechazada por el autor" sin trade-off técnico ni enlace; la entrada 20 no ofrece trade-off; la justificación de Pdfium confunde licencias; "mejor compatibilidad y calidad" no tiene baseline ni métrica.
* **Rationale:** La Alternatives Rule exige trade-offs concretos y prohíbe atribuir rechazos a un maintainer sin evidencia. La calidad de MuPDF es una hipótesis, no un hecho medido.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** El documento tiene 22 alternativas, así que el problema es la forma del rechazo, no la falta de opciones. Se puede corregir sin cambiar la arquitectura elegida.
* ***Proposed Edit:***
    * Location: reemplazar cada `Reason for Rejection` por el texto de la tabla siguiente.
    * Change:

| Alternativa | Nuevo `Reason for Rejection` |
| --- | --- |
| 1. Compose puro | Rechazada por el autor tras evaluar el trade-off: Compose puro reduce código y una sola pila, pero no permite controlar dirty rects ni el pipeline de input del canvas. La View aislada conserva ese control; el costo aceptado es el interop Compose/View y dos paradigmas. La decisión se valida en el spike de render de Fase 0. |
| 2. Vistas Android puras | Rechazada por el autor: las Vistas puras dan control y rendimiento predecible, pero el costo de boilerplate, theming y componentes de biblioteca/ajustes es mayor. Compose para el chrome y una View para el canvas concentra el costo en el canvas y mantiene la UI más barata de escribir. Riesgo aceptado: dos paradigmas. |
| 3. Journal append-only + snapshots | Rechazada por el autor: el journal append-only da escritura secuencial y recovery determinista, pero exige formato propio, compactación, índice de biblioteca y más código. SQLite WAL da transacciones, migraciones y consultas con menos superficie propia. Riesgo aceptado: latencia de commit y write amplification, medidas en Fase 0; si fallan, se reconsidera el journal. |
| 4. Híbrido SQLite + journal | Rechazada por el autor: el híbrido da escritura rápida y consultas, pero introduce dos stores, orden de recovery y consistencia entre ambos. Para un solo usuario y una sola app, ese costo de mantenimiento no se justifica. Riesgo aceptado: si SQLite no cumple el tail de commit, se evalúa un hot log append-only compactado a SQLite. |
| 5. `PdfRenderer` del sistema | Rechazada por el autor: `PdfRenderer` evita dependencias nativas, Ghostscript, R8/JNI y AGPL, pero su compatibilidad con PDFs complejos o malformados es menor y no extrae texto. El autor prioriza compatibilidad/calidad y acepta el costo de MuPDF. La diferencia se mide en el corpus PDF de Fase 0. |
| 6. Pdfium | Rechazada por el autor: Pdfium ofrece Apache-2.0, AAR listo y extracción de texto, pero agrega APK más grande, empaquetado nativo y mantenimiento. El autor prioriza la calidad de render de MuPDF y acepta AGPL-3.0 para todo el proyecto. Corrección: Apache-2.0 es compatible con AGPL; el trade-off real es tamaño, empaquetado y mantenimiento, no la compatibilidad de licencias. |
| 20. Una o dos capas | Rechazada por el autor: una o dos capas reducen UI y memoria, pero el caso de uso pide separar anotaciones. Se conservan cinco con fallback a tres si el spike de render falla. El costo aceptado es la complejidad de UI y el presupuesto de composición; el trade-off se re-evalúa con el spike. |

    * Location: §1 tabla, fila PDF.
    * Change: "Mejor compatibilidad y calidad; librerías nativas y obligaciones AGPL" → "Compatibilidad y calidad a verificar en el corpus PDF de Fase 0; librerías nativas y obligaciones AGPL".

### 2. "Confirmado" no está definido y Goal 7 contradice §5 [`egm-design` + `egm-style`] - Severity: Blocker

* **Affected Scope:** Goal 7 (línea 35); §5 (líneas 208–210); §8 (línea 271); CUJ 6 (línea 100); §12 (línea 329); §15 (línea 365).
* **Discrepancy Description:** "Confirmado" sostiene la garantía de durabilidad pero no está definido. Goal 7 exige commit antes del siguiente trazo; §5 acepta el siguiente si hay espacio en cola, es decir, antes del commit.
* **Rationale:** Sin una definición única, "cero trazos confirmados perdidos" y "trazo perdido" no son evaluables.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** La arquitectura ya tiene la distinción correcta: commit SQLite, cola acotada y drafts. Solo falta nombrarla y alinear las promesas.
* ***Proposed Edit:***
    * Location: §5, después del bullet "Commit por trazo".
    * Change: agregar:
      > **Definición de trazo confirmado:** un trazo está confirmado cuando la transacción SQLite que lo inserta commitea. La cola del writer es acotada; la UI puede aceptar el siguiente trazo mientras haya espacio. Si la cola se llena, se aplica backpressure visible y no se descarta tinta. Tras un crash se recuperan los trazos confirmados; el último trazo no confirmado se promueve o descarta desde `draft_strokes` y puede quedar parcial. **Garantía:** ningún trazo confirmado se pierde; el trazo en curso puede recuperarse parcialmente.
    * Location: Goal 7 (línea 35).
    * Change: reemplazar la primera oración y "journal reproducible" por:
      > Cada trazo terminado se encola en un writer único y queda confirmado cuando su transacción SQLite commitea. La UI puede aceptar el siguiente trazo mientras la cola acotada tenga espacio; si se llena, hay backpressure visible sin descartar tinta. Tras un crash se recuperan los trazos confirmados y el último trazo no confirmado se promueve o descarta desde `draft_strokes`, posiblemente parcial. Hay marca de caída, aviso de recuperación y definición escrita de "trazo perdido".
    * Location: CUJ 6 (línea 100).
    * Change: "no se pierde ningún trazo confirmado" → "no se pierde ningún trazo confirmado; el trazo en curso puede recuperarse parcialmente desde el draft".
    * Location: §12 Diagnóstico (línea 329).
    * Change: agregar después de "definición escrita de 'trazo perdido'":
      > Trazo perdido: un trazo terminado que no puede recuperarse ni como elemento confirmado ni como draft promovible. Un trazo en `draft_strokes` no es un trazo perdido; es un trazo no confirmado recuperable, posiblemente parcial.
    * Location: §15 criterios de pase (línea 365).
    * Change: agregar "cero trazos confirmados perdidos; los drafts recuperados pueden ser parciales y se informan en el aviso de recuperación" y un kill test con trazos en cola y drafts parciales.

### 3. "Journal" designa mecanismos que no existen en la arquitectura [`egm-style`] - Severity: Blocker

* **Affected Scope:** Overview (línea 15); The Problem (línea 25); Goal 7 (línea 35); CUJ 1 (línea 70); §5 (línea 210); §14 riesgo (línea 349).
* **Discrepancy Description:** El documento promete un "journal de operaciones" y un "journal reproducible"; la arquitectura usa SQLite WAL, `CommandStack` en memoria y `draft_strokes`. La alternativa 3 rechaza el journal append-only.
* **Rationale:** Un lector nuevo no puede saber si la durabilidad viene del WAL, de los drafts o de un log que falta construir.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** El mecanismo real ya está diseñado; el problema es el vocabulario. Se corrige sin agregar una tabla de operaciones.
* ***Proposed Edit:***
    * Location: línea 15.
    * Change: "IDs estables y journal de operaciones" → "IDs estables, transacciones SQLite por trazo y checkpoint de drafts".
    * Location: línea 25.
    * Change: "documento vectorial, journal de operaciones, render de PDF" → "documento vectorial, transacciones SQLite por trazo, checkpoint de drafts, render de PDF".
    * Location: Goal 7 (línea 35).
    * Change: "journal reproducible" → "transacción SQLite por trazo, WAL y checkpoint de draft" (ver también el hallazgo 2).
    * Location: CUJ 1 (línea 70).
    * Change: "el journal confirma cada trazo" → "la transacción SQLite confirma cada trazo".
    * Location: §5 Recuperación (línea 210).
    * Change: agregar "La recuperación no reproduce comandos: SQLite reproduce el WAL y la app promueve o descarta `draft_strokes` sobre elementos confirmados."
    * Location: §14 riesgo SQLite (línea 349).
    * Change: "se evalúa journal append-only" → "se evalúa un hot log append-only compactado a SQLite".

### 4. El render de dos bitmaps rompe el orden de capas al editar una capa intermedia [`egm-design`] - Severity: Blocker

* **Affected Scope:** §6 (líneas 215–237, especially 219–225); §3 (línea 166); §1 capas (línea 115); §14 riesgo (línea 348); plan de archivos de render (líneas 679–681, 774).
* **Discrepancy Description:** `underlay` contiene todas las capas inactivas y el `active cache` se dibuja siempre encima. Si la capa activa es intermedia, las capas superiores quedan debajo de ella.
* **Rationale:** El orden de capas es un requisito; la corrección cambia el presupuesto de memoria y los tests.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se resuelve con tres cachés (below/active/above) o con un aplanado completo. Se elige three-cache porque permite editar cualquier capa sin reconstruir todas las capas superiores en cada trazo.
* ***Proposed Edit:***
    * Location: §6, reemplazar los bullets de "Underlay" y "Active cache".
    * Change:
      > - **`below`:** fondo (plantilla, PDF o imagen) más las capas visibles por debajo de la capa activa, ya compuestas.
      > - **`active`:** los elementos ya terminados de la capa activa.
      > - **`above`:** las capas visibles por encima de la capa activa, ya compuestas.
      > - **Trazo vivo:** solo el trazo en curso se redibuja por frame.
      > - Se dibujan en orden `below` → `active` → `above`.
      > - Al cambiar de capa activa se reconstruyen `below` y `above`; el `active` se reutiliza si la capa no cambió. Al cambiar visibilidad, orden u opacidad se reconstruyen los cachés afectados.
    * Location: §1, fila Capas.
    * Change: "Requiere underlay más capa activa" → "Requiere cachés below/active/above".
    * Location: §14, fila cinco capas.
    * Change: "Underlay más capa activa" → "Cachés below/active/above".
    * Location: plan de archivos, líneas 679–681 y 774.
    * Change: `PageRenderer` "compone below, active, above y trazo vivo"; `PageRenderCache` "bitmaps below/active/above"; `UnderlayRenderer` "dibuja below/above y fondo"; `PageCanvasRenderTest` "render below/active/above".
    * Location: §15 y `PageCanvasRenderTest`.
    * Change: agregar test "editar una capa intermedia y verificar que las capas superiores siguen encima, en pantalla y en exportación".

### 5. Presupuesto de memoria y criterios de rendimiento no verificables [`egm-design` + `egm-style`] - Severity: Blocker

* **Affected Scope:** Goal 2 (línea 30); §6 (líneas 233–248); §13 (líneas 335–336); NFR (línea 505); §15 (líneas 362–365); plan `PageRenderCache` (línea 680).
* **Discrepancy Description:** Las filas suman 60 MB pero el total declarado es 48 MB; §13 dice 48 + 24 = 72 si el PDF es adicional; los 16 MB de la página activa no alcanzan para dos bitmaps A4 a 2x (~27.6 MiB). Las métricas no tienen definición operacional.
* **Rationale:** Sin un tope único y métricas definidas, el spike no puede aprobar ni reprobar.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se fija un presupuesto de pico explícito de 72 MB incluyendo PDF e imágenes, undo aparte, y se definen las métricas. Es consistente con la tablet de 4 GB y con el three-cache del hallazgo 4.
* ***Proposed Edit:***
    * Location: §6 tabla de presupuesto (líneas 243–248).
    * Change: reemplazar la tabla por:

| Elemento | Presupuesto |
| --- | --- |
| `below` + `active` + `above` de la página activa a 2x | hasta 42 MB |
| Páginas vecinas aplanadas a 1x | hasta 8 MB |
| Caché PDF | 12 MB |
| Imágenes decodificadas | 6 MB |
| **Total de bitmaps de contenido (incluye PDF e imágenes)** | **72 MB** |
| Undo en memoria (aparte, no es bitmap) | 8–16 MB |

    * Location: Goal 2, §6 LRU, §13, NFR, §15, plan `PageRenderCache`.
    * Change: "48 MB" → "72 MB" en todas las apariciones; agregar "incluye PDF e imágenes; undo 8–16 MB aparte".
    * Location: §6, después de la tabla.
    * Change: agregar:
      > **Definiciones de medición:** cold start = inicio del proceso a primer frame de Library, p95 de 20 arranques en frío, 100 cuadernos; library interactive = primer frame a respuesta al touch, p95; notebook first page = tap a primer frame de la página, p95; page draw = tiempo de `onDraw` p95 durante un trazo activo con 10.000 trazos, 5 capas y PDF, frame total <16.6 ms; first PDF = tap a primer fondo PDF visible, p95, una página; 60 fps = frame time p95 durante 60 s de escritura/scroll con el fixture. El spike mide cold start, scroll y export/restore además de los valores ya listados.
    * Location: §15.
    * Change: agregar cold start, scroll y export/restore al protocolo y al criterio de pase; si el pico de 72 MB no se cumple, aplicar el recorte de capas o el límite de zoom antes de continuar.

### 6. Los criterios de palma no son medibles y la garantía "nunca" no está respaldada [`egm-design` + `egm-style`] - Severity: Major

* **Affected Scope:** Goal 6 (línea 34); Open Questions (línea 60); §7 (líneas 252–267); §15 (líneas 361–365).
* **Discrepancy Description:** 99%/10 min no tienen definición, muestra ni confianza; "sin latencia agregada" no tiene baseline; la ventana de clasificación agrega latencia salvo backfill; "nunca bloquea" es una garantía absoluta sobre una heurística no medida; el spike omite 99%/10 min.
* **Rationale:** Sin protocolo etiquetado y métricas, la compuerta de palma no puede aprobar ni reprobar.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se puede definir el protocolo y el trazo provisional sin cambiar la arquitectura del `PalmArbiter`; el `RootInputGate` se trata en el hallazgo 7.
* ***Proposed Edit:***
    * Location: §7, después de las reglas del `PalmArbiter`.
    * Change: agregar:
      > **Protocolo de medición:** se prueban cinco condiciones (solo lápiz, solo palma, mixto, borde de pantalla, con/sin protector) con al menos 300 intentos por condición. "Intento de lápiz" = contacto con movimiento mayor al slop; "primer contacto" = primer pointer down; éxito = el trazo empieza sin reintento. "Marca de palma" = trazo confirmado cuyo contacto de origen fue clasificado como palma; se mide en una sesión guiada de 10 minutos, no en 60 segundos. Se registran falsos aceptados, falsos rechazados y latencia de primera tinta p50/p95 desde `ACTION_DOWN`. El trazo provisional se dibuja desde el down y se descarta antes del commit si el veredicto es palma; el backfill no puede agregar latencia visible. "Nunca bloquea" se reformula como intención de diseño: el arbitraje está diseñado para no bloquear un lápiz posterior; la tasa de no bloqueo se mide en Fase 0.
    * Location: §15 criterios de pase.
    * Change: agregar "99% de intentos de lápiz empiezan al primer contacto; menos de una marca de palma por 10 minutos; primera tinta p95 ≤16.6 ms; tasa de no bloqueo medida".
    * Location: Open Questions (línea 60).
    * Change: mantener la viabilidad como abierta, pero aclarar que el protocolo y los criterios ya están definidos en §7/§15.

### 7. `PalmArbiter` no puede proteger la toolbar ni el resto de la UI Compose [`egm-design`] - Severity: Major

* **Affected Scope:** §2 (líneas 126–135); §7 (línea 261); §11 (líneas 314–317); plan de archivos de input (líneas 690–696) y shell (líneas 535–537).
* **Discrepancy Description:** El árbitro vive en `PageCanvasView`; la toolbar, el panel de capas y los diálogos son Compose y no pasan por él. Una palma puede activar controles.
* **Rationale:** La afirmación "los contactos rechazados no pueden tocar la barra de herramientas" no se sostiene con la arquitectura.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se agrega una compuerta de input en la raíz de la actividad, con la misma clasificación, sin duplicar la lógica del canvas.
* ***Proposed Edit:***
    * Location: §7, después del protocolo.
    * Change: agregar:
      > **Compuerta raíz:** `RootInputGate` intercepta `dispatchTouchEvent` en la raíz de la actividad antes de Compose y del canvas. Usa la misma instancia de `PalmArbiter` y decide si el evento va a la UI, al canvas o se descarta. Mientras hay un trazo activo, un contacto de palma no puede activar toolbar, panel de capas ni diálogos. La compuerta se prueba con palma sobre la toolbar y el panel de capas.
    * Location: plan de archivos, después de `render/input/SelectionController.kt`.
    * Change: agregar fila `app/src/main/java/io/github/maxigp0/openbook/render/input/RootInputGate.kt` (Create, input) con rationale "clasifica todos los contactos antes de despacharlos a Compose o al canvas; evita que la palma active la UI".
    * Location: `MainActivity.kt` (línea 537) y `OpenBookApp.kt` (línea 538).
    * Change: agregar "delega `dispatchTouchEvent` en `RootInputGate`" al rationale.
    * Location: tests.
    * Change: agregar `InputGateTest.kt` (instrumented) o extender `PageCanvasRenderTest` para palma sobre toolbar/panel.

### 8. Backup/restore no es consistente ni atómico, y el rollback no está cerrado [`egm-design`] - Severity: Major

* **Affected Scope:** §5 (línea 211); §12 (línea 328); §13 (línea 339); NFR (línea 507); §15.
* **Discrepancy Description:** El backup pausa SQLite pero no los assets; no verifica `asset_refs`; el restore reemplaza in situ sin swap atómico ni rollback; no maneja `-wal`/`-shm`; el "solo lectura" de esquema nuevo contradice "no se promete downgrade".
* **Rationale:** Un crash en restore deja una instalación mixta; el backup puede contener assets a medio copiar.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se puede cerrar con write barrier, staging, copia pre-restore y marcador, sin cambiar el esquema de datos.
* ***Proposed Edit:***
    * Location: §5 Backup.
    * Change: agregar:
      > El backup adquiere un `writeBarrier` que bloquea el writer de SQLite y las importaciones/GC de `AssetStore`; verifica que cada `asset_refs` tenga su archivo y checksum; ejecuta `wal_checkpoint(FULL)`; copia `library.db` sin `-wal`/`-shm` y los assets; escribe el manifiesto; hace fsync y rename atómico.
    * Location: §5 Restore / §12.
    * Change: agregar:
      > El restore verifica el ZIP en staging, canonicaliza rutas y aplica allowlist `library.db` + `assets/`; crea una copia pre-restore; cierra DB, documentos MuPDF y cachés; escribe `restore.marker`; mueve DB/assets actuales a `backup/`; mueve staging a su lugar; reabre y verifica. Si falla, hace rollback desde la copia. Al arrancar, si `restore.marker` existe, completa o revierte. Una app vieja no abre un esquema nuevo en solo lectura sin capa de compatibilidad: ofrece exportar desde la versión nueva o restaurar un backup compatible; no se promete downgrade de APK.
    * Location: §15.
    * Change: agregar kill test en cada fase de backup y restore, y verificación de integridad referencial de assets.

### 9. Falta modelo de amenaza para entradas no confiables [`egm-design`] - Severity: Major

* **Affected Scope:** §10 (líneas 304–309); §12 (línea 328); §13 (línea 338); §14 (línea 354).
* **Discrepancy Description:** No hay modelo de amenaza para PDFs, imágenes y backups no confiables; MuPDF es un parser nativo; faltan límites de tamaño, canonicalización, zip-slip y cifrado.
* **Rationale:** Un PDF malformado puede tumbar el proceso; un ZIP manipulado puede escribir fuera del directorio.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se agrega una sección de límites y allowlist; no requiere cambiar el motor PDF.
* ***Proposed Edit:***
    * Location: §13 Seguridad o nueva subsección bajo NFR.
    * Change: agregar:
      > **Entradas no confiables:** PDFs, imágenes y backups se tratan como datos hostiles. Límites: máximo de páginas y dimensiones de página; máximo de píxeles de imagen; máximo de entradas y tamaño descomprimido del ZIP; decodificación con bounds primero; canonicalización de rutas y allowlist `library.db`/`assets/`; verificación de tamaño y checksums antes de extraer. El parseo de MuPDF se considera superficie de crash nativo; se evalúa aislarlo en un proceso separado. El backup no está cifrado: compartirlo expone todas las notas, riesgo aceptado y documentado.
    * Location: §14 riesgos.
    * Change: agregar fila "PDF malformado / ZIP malicioso" con la mitigación anterior.
    * Location: plan de archivos `data/backup/RestoreVerifier.kt`.
    * Change: agregar "canonicalización, allowlist, límites de tamaño y número de entradas".

### 10. Los requisitos no funcionales están duplicados y mal jerarquizados [`egm-structural` + `egm-style`] - Severity: Major

* **Affected Scope:** §13 (líneas 333–341); `## Non-Functional Requirements` (líneas 501–514); `### Additional Resources` (línea 516); `### Future Improvements` (línea 526).
* **Discrepancy Description:** Los mismos criterios se declaran dos veces; `Additional Resources` y `Future Improvements` cuelgan de NFR pero son áreas de primer nivel.
* **Rationale:** Dos fuentes de verdad derivan; la jerarquía semántica confunde el outline.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se deja §13 como fuente canónica y la sección NFR pasa a ser una referencia corta; los anexos se promueven a H2.
* ***Proposed Edit:***
    * Location: `## Non-Functional Requirements` (líneas 501–514).
    * Change: reemplazar el contenido por:
      > Los requisitos no funcionales canónicos son los del Technical Plan §13: rendimiento, memoria, almacenamiento, privacidad, licencia, compatibilidad, accesibilidad y testing. Esta sección no repite sus números para evitar dos fuentes de verdad. Ver "Technical Plan §13".
    * Location: §13.
    * Change: agregar al inicio "Esta sección es la fuente canónica de los requisitos no funcionales."
    * Location: `### Additional Resources` y `### Future Improvements`.
    * Change: promover a `## Additional Resources` y `## Future Improvements` (H2), después de NFR.

### 11. Navegación y formato del documento [`egm-structural`] - Severity: Nit

* **Affected Scope:** Risks (líneas 343–355); documento completo; referencias "sección 13" (líneas 365, 503); Additional Resources (516–524); Non-Goals (42–55) y Future Improvements (526–536).
* **Discrepancy Description:** Risks enterrado como H3; no hay ToC; dos secuencias numéricas; referencias ambiguas; enlaces no navegables; ítems duplicados entre Non-Goals y Future.
* **Rationale:** La navegación y la autocontención importan en un documento de 800 líneas.
* ***AI Suggestion:*** PROPOSE FIX (se DECLINE solo el cambio global de marcador de viñetas, por cosmético)
* ***Justification:*** Un ToC, enlaces relativos y referencias con prefijo resuelven la navegación sin reescribir el cuerpo.
* ***Proposed Edit:***
    * Location: después del header (línea 6).
    * Change: agregar `## Contents` con enlaces a Overview, The Problem, Goals, Non-Goals, Open Questions, CUJs, Technical Plan, Alternatives, NFR, Additional Resources, Future Improvements, Detailed Implementation Plan, Verification Plan, y una subentrada "Technical Plan §14 Risks".
    * Location: referencias "la sección 13" (líneas 365 y 503).
    * Change: "Technical Plan §13".
    * Location: Additional Resources (516–524).
    * Change: usar enlaces Markdown: `[concepts_brief.md](../../concepts_brief.md)`, `[concept_anchor.md](../../concept_anchor.md)`, `[MuPDF](https://mupdf.com/)`, `[Ghostscript Maven](https://maven.ghostscript.com)`, `[Noto Sans](https://fonts.google.com/noto)`, `[AGPL-3.0](https://www.gnu.org/licenses/agpl-3.0.html)`.
    * Location: Future Improvements.
    * Change: agregar "Estos ítems no están en v1; se listan como posibles v2" para diferenciarlos de Non-Goals.
    * Location: Risks.
    * Change: referenciarlo desde el ToC y desde Overview; no se mueve de nivel para no renumerar §15. (Si se prefiere H2, se reevalúa.)

### 12. La caveat de `synchronous=NORMAL` no tiene dueño ni criterio [`egm-style`] - Severity: Nit

* **Affected Scope:** §4 (línea 202); §15.
* **Discrepancy Description:** "Si se exige durabilidad ante corte de energía, el spike evalúa FULL" es especulativo y no tiene criterio.
* **Rationale:** Deja al lector sin saber si power-loss durability está en alcance.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se mueve a §15 como decisión medida; no se cambia el modo por defecto.
* ***Proposed Edit:***
    * Location: §4 (línea 202).
    * Change: "`synchronous=NORMAL`; la durabilidad ante power loss se decide en el spike (ver §15)." (Eliminar la condicional especulativa.)
    * Location: §15.
    * Change: agregar "Decisión de durabilidad: NORMAL vs FULL; se mide la pérdida ante power loss y se documenta si está o no en alcance."

### 13. Claim subjetivo sobre apps existentes [`egm-style`] - Severity: Nit

* **Affected Scope:** The Problem, primer párrafo (línea 19).
* **Discrepancy Description:** "Muchas apps … se sienten lentas" es subjetivo y no cuantificado.
* **Rationale:** El documento debe separar supuesto de hecho medido.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se reformula como supuesto de diseño, que es lo que realmente sostiene el requisito de no animaciones.
* ***Proposed Edit:***
    * Location: línea 19.
    * Change: "Muchas apps … animan transiciones que en una tablet de 4 GB se sienten lentas" → "La app parte del supuesto de que las transiciones animadas y las dependencias de cuenta agregan costo en una tablet de 4 GB; no se midió una app específica."

## Resolution Summary

- **PROPOSE FIX:** 13 findings (todos los Blocker, Major y Nits con edición concreta).
- **DECLINE:** solo el cambio global de marcador de viñetas dentro del hallazgo 11, por cosmético.
- **CONTEST:** 0.
- **ESCALATE:** 0.
- **Pendiente de aprobación:** todas las ediciones anteriores fueron aprobadas con `auto accept` y aplicadas a `openbook.md`. 0 contestadas, 0 escaladas, 1 declinada (marcador global de viñetas).
