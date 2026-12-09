# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (`FeatureRange 1..539`, Stage 7 Critic Review)

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-design` | completed |
| `egm-structural` | completed |
| `egm-style` | completed |

## Prioritized Findings (Blockers -> Major -> Nits)

### 1. Alternatives Rule incumplida - Severity: Blocker

* **Reviewer Lens:** `egm-design` + `egm-structural` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** `## Alternatives Considered` (lines 367–499); entradas 1–6 y 20 (lines 373, 379, 385, 391, 397, 403, 487)
* **Discrepancy Description:** Siete rechazos se justifican como "Rechazada por el autor: ..." sin enlace a issue, discusión o PR, y la entrada 20 no ofrece trade-off, solo la preferencia de conservar cinco capas. La Alternatives Rule del estándar exige trade-offs técnicos o de alcance concretos y prohíbe atribuir un rechazo a un maintainer sin evidencia. La justificación de Pdfium además dice que el usuario "tendría que aceptar una licencia permisiva en lugar de AGPL", lo cual es técnicamente confuso: Apache-2.0 es compatible con un proyecto AGPL; el trade-off real es tamaño de APK, empaquetado nativo, mantenimiento y calidad de render. La frase "mejor compatibilidad y calidad" de MuPDF no tiene baseline, métrica, corpus ni evidencia y se usa para sostener dos rechazos.
* **Rationale & Recommendation:** Reescribir cada rechazo con un trade-off técnico o de alcance concreto y medible, o enlazar la decisión al issue/PR correspondiente. Corregir la justificación de Pdfium. Para las alternativas de UI, citar el prototipo/medición o el riesgo aceptado. Agregar un trade-off real a la entrada 20. Para MuPDF, nombrar el baseline y los criterios (fallos por N PDFs de fixture, diff visual, lista de features no soportadas) y marcarlos pendientes de la Fase 0, o reducir el claim a "compatibilidad/calidad a verificar".

### 2. "Confirmado" no está definido y Goal 7 contradice §5 - Severity: Blocker

* **Reviewer Lens:** `egm-design` + `egm-style`
* **Affected Scope:** Goals #7 (line 35); §5 "Commit por trazo" (line 208); §5 "Recuperación" (line 210); §8 (line 271); CUJ 6 (line 100); §12 Diagnóstico (line 329); §15 (line 365)
* **Discrepancy Description:** "Confirmado" se usa como estado técnico que sostiene la garantía de durabilidad, pero nunca se define. Goal 7 exige que cada trazo terminado se confirme antes de aceptar el siguiente; §5 permite aceptar el siguiente trazo cuando el writer confirmó el anterior **o cuando la cola tiene espacio**, es decir, antes del commit. Un trazo aceptado pero no commiteado que se pierde en un crash es un defecto o un comportamiento esperado según la definición que falta. "Cero trazos confirmados perdidos" y la "definición escrita de trazo perdido" no se pueden evaluar.
* **Rationale & Recommendation:** Definir "trazo confirmado" una sola vez (por ejemplo, transacción SQLite commiteada) y reconciliar Goal 7 con la regla de cola. Elegir y documentar una garantía única: (a) commit antes de aceptar el siguiente, con presupuesto de latencia y backpressure acotado; o (b) "no se pierde ningún trazo confirmado; como máximo el último trazo no confirmado se recupera desde `draft_strokes`, posiblemente parcial". Ajustar recovery, Goal 7, CUJ 6 y el criterio del spike. Agregar un test de kill con trazos en cola y drafts parciales.

### 3. "Journal" designa mecanismos que no existen en la arquitectura - Severity: Blocker

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** Overview (line 15); The Problem (line 25); Goal 7 (line 35); CUJ 1 (line 70); §1 (line 109); Alternatives #3 (lines 381–385); Risks (line 349)
* **Discrepancy Description:** "Journal de operaciones" y "journal reproducible" se presentan como una decisión de diseño y prometen que "el journal confirma cada trazo". La arquitectura no tiene un journal: usa SQLite WAL, un `CommandStack` en memoria de 50 pasos y `draft_strokes`. La alternativa 3 rechaza explícitamente un journal append-only como modelo de persistencia. Un lector nuevo no puede saber si la durabilidad viene del WAL, de los drafts o de un log de operaciones que todavía hay que construir. Se confirma el hallazgo de la Etapa 6.
* **Rationale & Recommendation:** Reemplazar el término por los mecanismos precisos: "transacción SQLite por trazo", "WAL" y "checkpoint de draft". Definir recovery como "promover o descartar drafts sobre elementos confirmados". Si realmente se requiere replay de operaciones, agregar una tabla `operations` con secuencia, tipo/payload, payload inverso y compactación, y versionarla con el esquema; si no, eliminar las promesas de journal del overview y los goals.

### 4. El render de dos bitmaps rompe el orden de capas al editar una capa intermedia - Severity: Blocker

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** §6 (lines 215–237, especially 219–225); §3 (line 166); Goal 4 (line 32); CUJ 4 (lines 84–88)
* **Discrepancy Description:** El modelo define `underlay` = fondo más **todas las capas inactivas visibles** compuestas, y `active cache` = elementos de la capa activa. Al dibujar, el active cache queda siempre por encima del underlay. Si el usuario elige una capa intermedia (por ejemplo, L3 de L1..L5), las capas superiores L4/L5 quedan dentro del underlay y se dibujan **debajo** de L3: se rompe el orden de capas, que es un requisito explícito. No hay un underlay "debajo de la activa" y otro "encima de la activa", ni una restricción de que la capa activa sea la superior. Corregirlo con dos underlays cambia el presupuesto de memoria.
* **Rationale & Recommendation:** Definir la composición para capas arbitrarias: caché debajo de la activa, caché de la activa y caché encima; o aplanar todas las capas al confirmar y mantener solo la activa separada para edición. Actualizar el presupuesto de memoria y agregar un test de edición de una capa intermedia con verificación visual y de exportación.

### 5. Presupuesto de memoria y criterios de rendimiento no verificables - Severity: Blocker

* **Reviewer Lens:** `egm-design` + `egm-style`
* **Affected Scope:** Goal 2 (line 30); §6 (lines 233–248); §13 (lines 335–336); `## Non-Functional Requirements` (line 505); §15 (lines 362–365); Alternatives 7/8
* **Discrepancy Description:** Las filas de la tabla suman 16 + 12 + 24 + 8 = 60 MB, pero la fila "Total de bitmaps de contenido" declara 48 MB. §13 dice "48 MB de bitmaps de contenido, 24 MB de PDF", lo que implicaría 72 MB si el PDF es adicional, o un total de 48 que no incluye el PDF. Los 16 MB de underlay + active cache no alcanzan con la estrategia de zoom: una A4 a 2x (aproximadamente 1600x2263 px) ocupa unos 13.8 MiB por bitmap ARGB; dos bitmaps son unos 27.6 MiB, sin vecinos, PDF, imágenes, undo, exportación ni restore. Los objetivos de rendimiento se presentan como medibles pero no están definidos operacionalmente: "arranque en frío <1 s" (¿hasta primer frame o `fully drawn`?), "biblioteca <1.5 s" (¿con cuántos cuadernos?), "primera página <500 ms" (¿tap a commit o a frame?), "dibujo de página <8 ms" (¿`onDraw`, stroke-to-photon o render de página?), "primer PDF <1 s" (¿1 página o 100?), y 60 fps (¿percentil? ¿con qué fixture?). El spike no mide cold start, scroll ni picos de exportación/restore.
* **Rationale & Recommendation:** Unificar un presupuesto de pico concurrente con dimensiones por zoom, incluyendo PDF, undo, export y restore. Definir cada métrica con evento de inicio/fin, herramienta, percentil, estado del dispositivo y fixture. Agregar cold start, scroll y export/restore al spike. Si 48 MB es un límite duro, cambiar la arquitectura de render antes de aprobar: tiling de página, underlay a 1x con active cache a 2x, o límite de zoom. Publicar un solo número: 48 MB totales incluyendo PDF, o 48 MB de contenido + 24 MB de PDF = 72 MB de pico.

### 6. Los criterios de palma no son medibles y la garantía "nunca" no está respaldada - Severity: Major

* **Reviewer Lens:** `egm-design` + `egm-style`
* **Affected Scope:** Goal 6 (line 34); Open Questions (line 60); §7 (lines 252–267); §15 (lines 361–365)
* **Discrepancy Description:** "Al menos 99% de los intentos de lápiz empiezan al primer contacto" no define "intento", "primer contacto" ni muestra/intervalo de confianza; "menos de una marca de palma cada 10 minutos" no se puede estimar con 60 segundos de escritura ni con el registro de calibración, que guarda agregados y decisiones pero no la etiqueta de ground truth de cada contacto; "sin latencia agregada" no define baseline ni método. La ventana de clasificación "corta de movimiento y tamaño" antes de comprometer el contacto agrega latencia al inicio del trazo salvo que se retro-dibuje desde el punto de bajada, y no se especifica la ventana ni el backfill. La frase "una palma que llega primero nunca bloquea un lápiz que llega después" es una garantía absoluta sobre una heurística que el propio documento llama no medida. Los criterios de pase del spike omiten los objetivos 99%/10 min y solo piden "una decisión explícita sobre palma".
* **Rationale & Recommendation:** Definir un protocolo etiquetado (solo lápiz, solo palma, mixto, borde, con/sin protector), tamaño de muestra y confianza para 99%, cálculo de falsos aceptados/rechazados y latencia de inicio; agregar estos criterios a la compuerta de Fase 0. Especificar la ventana de clasificación y cómo se pinta el trazo desde `ACTION_DOWN` para no violar el objetivo de latencia; definir el trazo provisional, su descarte y su undo. Reformular "nunca" como intención de diseño y medir la tasa de no bloqueo.

### 7. `PalmArbiter` no puede proteger la toolbar ni el resto de la UI Compose - Severity: Major

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** §2 (lines 126–135); §7 (line 261); §11 (lines 314–317)
* **Discrepancy Description:** `PalmArbiter` vive dentro de `PageCanvasView`, que solo recibe los `MotionEvent` que el hit-testing de Android le entrega. La barra de herramientas, el panel de capas y los diálogos son Compose, fuera de esa View. Una palma que toca esos controles no pasa por el árbitro y puede activar botones, cambiar herramienta o borrar. La afirmación "los contactos rechazados no pueden tocar la barra de herramientas ni activar botones" no se sostiene con la arquitectura descrita. Una palma que baja sobre un botón antes de que llegue el lápiz se procesa como un toque normal.
* **Rationale & Recommendation:** Agregar una compuerta de input a nivel raíz/ventana (por ejemplo, `dispatchTouchEvent` en el contenedor raíz o un `pointerInput` raíz en Compose) que clasifique todos los contactos antes de despacharlos a Compose o al canvas, con una política de "pen down bloquea UI" y re-despacho seguro; o recortar la afirmación y aceptar el riesgo. Probar palma sobre toolbar y panel de capas en el spike.

### 8. Backup/restore no es consistente ni atómico, y el rollback no está cerrado - Severity: Major

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** §5 (line 211); §12 (line 328); §13 (line 339); NFR (line 507)
* **Discrepancy Description:** El backup pausa al writer de SQLite y ejecuta `wal_checkpoint(FULL)`, pero no define una barrera para las escrituras de `AssetStore` (importaciones concurrentes de PDF/imágenes) ni verifica que todo `asset_refs` tenga su asset completo. Si la escritura de assets no es atómica o no se quiesce, el ZIP puede contener un asset a medio copiar o una fila que lo referencia. La restauración verifica manifiesto y checksums en un directorio temporal, pero luego cierra la base y reemplaza los archivos in situ sin swap atómico ni rollback; un fallo de I/O o un crash deja una instalación mixta. Tampoco se manejan `library.db-wal`/`-shm` ni los assets viejos que no están en el backup. El dry-run valida el archivo, no la transacción de restore. §5 dice que una app vieja ofrece "solo lectura" de un esquema nuevo, lo que no es posible sin una capa de compatibilidad y contradice "no se promete downgrade de APK".
* **Rationale & Recommendation:** Quiescer DB y assets o tomar un snapshot con write barrier; verificar integridad referencial y checksums antes de finalizar el backup. Restaurar en staging con swap atómico, copia pre-restore y marcador de recuperación al arrancar. Aclarar que el downgrade requiere restore de un backup compatible. Probar kill en cada fase de backup y restore.

### 9. Falta modelo de amenaza para entradas no confiables - Severity: Major

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** §10 (lines 304–309); §12 (line 328); §13 (line 338); §14 (line 354)
* **Discrepancy Description:** La sección de seguridad solo cubre "sin red, sin secretos, archivos privados"; no hay modelo de amenaza para PDFs, imágenes y backups `.openbook` no confiables. MuPDF es un parser nativo expuesto a entradas arbitrarias; un PDF malformado puede provocar un crash nativo que no se captura como excepción Java, y la explotación es un riesgo adicional. Páginas con dimensiones enormes o contenido comprimido pueden agotar memoria o almacenamiento. La restauración de un ZIP no menciona canonicalización de rutas (zip-slip), límites de tamaño descomprimido/número de entradas ni una allowlist de `library.db` y `assets/`; los checksums no evitan zip-slip. Tampoco se especifica cifrado del backup: si se comparte, expone todas las notas.
* **Rationale & Recommendation:** Agregar límites de entrada (páginas, dimensiones máximas de página, píxeles de imagen, tamaño/número de entradas del ZIP), decodificación con bounds primero, canonicalización y allowlist de rutas, verificación de tamaño/checksums antes de extraer, y considerar aislar el parseo de PDF en un proceso separado para contener crashes nativos. Documentar explícitamente el riesgo aceptado de backups sin cifrar.

### 10. Los requisitos no funcionales están duplicados y mal jerarquizados - Severity: Major

* **Reviewer Lens:** `egm-structural` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** `### 13. Requisitos no funcionales` (lines 333–341); `## Non-Functional Requirements` (lines 501–514); `### Additional Resources` (line 516); `### Future Improvements` (line 526)
* **Discrepancy Description:** Los mismos criterios normativos se declaran dos veces con distinto nivel de detalle y deriva terminológica: "página agregada por debajo de 100 ms" frente a "append por debajo de 100 ms". Son dos fuentes de verdad que pueden divergir. Además, `Additional Resources` y `Future Improvements` son H3 colgados de NFR, pero conceptualmente son áreas de primer nivel; la jerarquía es válida a nivel de saltos pero semánticamente falsa y perjudica el outline.
* **Rationale & Recommendation:** Designar una sección canónica (la detallada, §13) y reemplazar la otra por una referencia explícita, o fusionarlas. Promover `Additional Resources` y `Future Improvements` a H2 independientes, o colgarlas de un padre adecuado.

### 11. Navegación y formato del documento - Severity: Nit

* **Reviewer Lens:** `egm-structural`
* **Affected Scope:** Risks (lines 343–355); documento completo (539 líneas); referencias de línea 365 y 503; viñetas 3–5, 68–70, 371–373, 519–524 frente a 42–56, 159–173, 216–237, 274–282; Additional Resources (lines 516–524); Non-Goals (lines 42–55) y Future Improvements (lines 526–536)
* **Discrepancy Description:** `Risks & Mitigations` es un área de primer orden del estándar, pero queda enterrada como H3 del Technical Plan y no aparece en el outline H2. No hay tabla de contenidos pese a nueve H2 y 37 subsecciones numeradas; hay dos secuencias que reinician en 1 (Technical Plan 1–15 y Alternatives 1–22), así que referencias como "la sección 13" solo se resuelven por contexto. Se mezclan `*` y `-` como marcador de lista sin regla. `concepts_brief.md` y `concept_anchor.md` se citan por nombre suelto, sin ruta relativa ni enlace, y las URLs van desnudas. Seis ítems aparecen en Non-Goals y Future Improvements con la misma formulación (OCR, sincronización/colaboración, presión/tilt, cámara/audio, escritorio/web, widgets), lo que deja ambiguo qué está comprometido.
* **Rationale & Recommendation:** Promover `Risks & Mitigations` a H2 o referenciarla desde Overview. Agregar un ToC con anchors y numeración única o prefijos estables (`TP-13`, `ALT-1`). Estandarizar un marcador de lista por nivel. Usar enlaces Markdown y rutas relativas (`../../concepts_brief.md`, etc.). Consolidar o diferenciar explícitamente los ítems de Non-Goals y Future Improvements ("no en v1, posible en v2").

### 12. La caveat de `synchronous=NORMAL` no tiene dueño ni criterio - Severity: Nit

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** §4 (line 202)
* **Discrepancy Description:** "Si se exige durabilidad ante corte de energía, el spike evalúa `FULL`" es una caveat especulativa sin requisito nombrado, dueño de la decisión ni criterio correspondiente en §15. Deja al lector sin saber si la durabilidad ante power loss está en alcance.
* **Rationale & Recommendation:** RELOCATE a §15 como una decisión medida explícita (`NORMAL` versus `FULL`, con dueño y condición de pase); si no está en alcance, DROP la condicional.

### 13. Claim subjetivo sobre apps existentes - Severity: Nit

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** The Problem, primer párrafo (line 19)
* **Discrepancy Description:** "Muchas apps … animan transiciones que en una tablet de 4 GB se sienten lentas" es un claim subjetivo y no cuantificado sobre aplicaciones sin nombre. "Se sienten lentas" es una percepción sin evidencia de frame time, y "muchas" no tiene denominador.
* **Rationale & Recommendation:** CALIBRATE: nombrar las apps y el comportamiento medido, o reformularlo explícitamente como supuesto de diseño, no como hecho observado.

## Notas de síntesis

- Se fusionaron los hallazgos duplicados de diseño, estructura y estilo sobre Alternatives Rule, "confirmado", memoria/rendimiento, palma, backup/restore y NFR.
- Los Blockers 2 y 3 confirman hallazgos de la Etapa 6; se mantienen porque las lentes de diseño y estilo los volvieron a encontrar de forma independiente.
- El Blocker 4 (orden de capas con capa intermedia) es nuevo y afecta la arquitectura de render, no solo la redacción.
- El Major 7 (PalmArbiter fuera de la UI Compose) es nuevo y afecta la afirmación de que la palma no puede tocar controles.
- El Major 9 (modelo de amenaza) es nuevo y cubre PDFs, imágenes y backups no confiables.
- La cobertura de alternativas es amplia (22 entradas), pero la Alternatives Rule se incumple por la forma de los rechazos, no por falta de opciones.
