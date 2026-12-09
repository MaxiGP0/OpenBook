# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (full file, lines 1–799)

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-zoom-out` | completed |
| `egm-inventive-catalyst` | completed |

## Prioritized Findings (Blockers -> Major -> Nits)

### 1. El orden de implementación contradice la compuerta de Fase 0 - Severity: Blocker

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Detailed Implementation Plan (line 542); Technical Plan §15 (lines 357–365); Risks table (line 348); Open Questions (line 60)
* **Discrepancy Description:** El plan ordena build → dominio → SQLite → PDF → render/input → UI → export/backup → "tests y spike". Eso contradice §15, que dice que las tres pruebas de la tablet se ejecutan antes de construir la UI completa, y la tabla de riesgos, que dice que el spike decide antes de la UI. Si se implementa literalmente, la app entera se construye antes de medir las hipótesis de palma y de memoria, que son la mitigación principal de la apuesta central del producto.
* **Rationale & Recommendation:** Mover los harnesses de Fase 0 al frente como compuerta dura. No empezar dominio, PDF ni UI hasta cumplir los criterios de pase de §15. Reconciliar las tres secciones en un solo orden autoritativo. El contenido del diseño es claro; el bloqueo es el orden de ejecución, y el arreglo es reordenar, no rediseñar.

### 2. El alcance de v1 es el producto completo y el recorte es reactivo - Severity: Major

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Goals (lines 27–38); Risks (line 355); Detailed Implementation Plan (lines 540–795)
* **Discrepancy Description:** El alcance incluye cinco capas, lazo con mover/escalar/rotar/duplicar, figuras con hold-to-snap, cuadros de texto, imágenes, recorte de PDF, cinta con centinela, backup verificado, diagnóstico, calibración, UI bilingüe y cerca de 140 archivos. El documento admite que el alcance es grande para un maintainer y ofrece un orden de recorte, pero ese orden solo se aplica después de un spike fallido; todo sigue especificado como v1. El estándar pide la solución más simple al problema raíz.
* **Rationale & Recommendation:** Definir un vertical slice explícito de v1: bolígrafo, resaltador, borrador, undo, cinta con centinela, una capa, fondos PDF, exportación PNG/PDF, backup y calibración. Dejar capas adicionales, rotación de lazo, texto, figuras, imágenes y diagnóstico extendido detrás de una release posterior a la Fase 0. Si el alcance completo es intencional, declarar el supuesto de tiempo/personal y convertir el orden de recorte en parte del contrato de alcance, no en una contingencia.

### 3. La topología de caché de render está sobre-especificada y el cambio de capa activa reconstruye todo - Severity: Major

* **Reviewer Lens:** `egm-zoom-out` + `egm-inventive-catalyst` (hallazgos fusionados)
* **Affected Scope:** §6 "Render, memoria y páginas" (lines 215–248); §1 decisión UI/render (line 108); plan de archivos de render (lines 675–689); §7–§8 (lines 252–284)
* **Discrepancy Description:** El diseño fija de antemano underlay bitmap, active-cache bitmap, dirty regions, LRU de 48 MB, caché separado de PDF e imágenes y re-render a 2x al superar 1.5x de zoom, antes de medir. La línea base más simple —un bitmap compuesto por página visible más el trazo vivo, reconstruido desde vectores solo en ediciones estructurales o cambios de capa— no está entre las alternativas ni es lo que medirá el prototipo de Fase 0. Además, cambiar la capa activa reconstruye underlay y active cache aunque el compuesto visible no cambie; con cinco capas, PDF y 10.000 trazos eso puede exceder los 8 ms y hacer fallar el spike por CPU, no por memoria.
* **Rationale & Recommendation:** Hacer que el prototipo de Fase 0 implemente primero la línea base simple y agregue el split underlay/active o las dirty regions solo si falla. Mantener los trazos vectoriales y el modelo de comandos como invariantes; tratar la topología de caché y los umbrales como salidas del spike. Para el cambio de capa activa, intercambiar qué capa alimenta el active cache sin reconstruir el underlay; reconstruir solo ante cambio de visibilidad u orden; aplicar opacidad al componer, no re-rasterizando. Si se necesita un compositor asíncrono, declarar su costo de doble buffer y su política de stale frame. Secondary liabilities: los bitmaps por capa reintroducen el costo de memoria rechazado en Alternatives 7; las display lists agregan CPU/memoria; el doble buffer suma un bitmap de página; el alpha al componer puede cambiar el blending entre trazos superpuestos.

### 4. El presupuesto de bitmaps no suma y no tiene un dueño único - Severity: Major

* **Reviewer Lens:** `egm-zoom-out` + `egm-inventive-catalyst` (hallazgos fusionados)
* **Affected Scope:** §6 presupuesto de memoria (lines 239–249); Goal 2 (line 30); §13 (line 336); §15 criterion (line 365)
* **Discrepancy Description:** Las filas suman 60 MB (16 + 12 + 24 + 8), pero la fila "Total de bitmaps de contenido" dice 48 MB. El texto llama "independiente" al caché de PDF con tope de 24 MB, mientras §13 dice "48 MB de bitmaps de contenido; 24 MB de PDF", lo que se lee como 72 MB de pico. Hay cuatro consumidores aditivos sin un dueño ni una política global de evicción. Tampoco se declara el formato de píxel ni las dimensiones de página usadas para derivar los topes; a 2x, dos bitmaps ARGB de página completa pueden acercarse o superar los 16 MB de la página activa.
* **Rationale & Recommendation:** Un `BitmapBudget` único de proceso con un tope duro y cuotas suaves/preempción por consumidor: página activa y trazo vivo reservados; páginas vecinas después; caché PDF evictado primero; imágenes submuheadas más agresivamente bajo presión. Publicar un solo número: 48 MB totales incluyendo PDF, o 48 MB de contenido + 24 MB de PDF = 72 MB de pico, y validarlo con PSS en Fase 0. Si un árbitro central es demasiado para v1, usar un presupuesto cerrado explícito (por ejemplo, activa 16, vecinas 10, PDF 16, imágenes 6), pero la aritmética y la regla de ownership deben quedar escritas. Secondary liabilities: contención de locks y thrashing de evicción en el render thread; priorizar la página activa puede dejar sin prefetch al PDF; menos páginas PDF cacheadas implican más re-render y CPU; el downsampling bajo presión puede degradar imágenes visibles.

### 5. Clasificación de palma en el primer contacto contra tinta sin latencia - Severity: Major

* **Reviewer Lens:** `egm-inventive-catalyst` (con la lente de `egm-zoom-out` sobre la compuerta de palma)
* **Affected Scope:** §7 `PointerClassifier` / `PalmArbiter` (lines 252–267); Goal 6; CUJ 1; §14 riesgo de palma
* **Discrepancy Description:** El documento pide no comprometer el contacto al bajar y clasificarlo con una ventana corta, pero también promete 99% de intentos de lápiz al primer contacto y "sin latencia agregada". Una ventana de compromiso difiere la tinta de todo contacto que la necesite; la regla de contacto ambiguo acepta como lápiz y deja un undo, pero no elimina la demora ni la fuga de marcas de palma. La regla "una palma que llega primero nunca bloquea un lápiz que llega después" no tiene un mecanismo explícito de preempción si la palma ya fue aceptada como puntero activo.
* **Rationale & Recommendation:** Capturar puntos desde `ACTION_DOWN` en un trazo provisional y clasificar en paralelo; si el veredicto es lápiz, promover los puntos ya bufferizados en el mismo frame; si es palma, descartar antes del commit y alimentar la calibración. Usar ventana cero para contactos pequeños inequívocos y ventana acotada solo en la banda de solapamiento. Agregar una regla de preempción para un contacto pequeño que llega después de una palma. Reemplazar "sin latencia agregada" por un SLO de latencia de primera tinta y un contador de fugas de palma. Sumar señales temporales (persistencia, varianza de tamaño, co-ocurrencia, geometría de borde) y adaptación local desde undo; el fallback de hardware debe ser la conclusión de la fusión multi-señal, no la premisa. Secondary liabilities: el trazo provisional puede parpadear; el estado provisional y su undo agregan complejidad; el buffer transitorio consume memoria; el aprendizaje online puede derivar y el undo es una etiqueta sesgada; la privacidad exige features agregadas, sin coordenadas ni texto.

### 6. La durabilidad mete backpressure de storage en el camino crítico del lápiz - Severity: Major

* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** §5 commit por trazo y recuperación; §4 writer/queue y `synchronous=NORMAL`; Goal 7; §14 riesgo de latencia SQLite; procedimiento de backup
* **Discrepancy Description:** "La UI puede aceptar el siguiente trazo solo cuando el writer confirmó el anterior o cuando la cola tiene espacio; si la cola se llena, se aplica backpressure visible." Bajo saturación, la latencia de storage se convierte en latencia del lápiz. El backup pausa al writer y hace `wal_checkpoint(FULL)` sin definir si el editor queda quiescente; si no lo está, la cola se llena, y si lo está, el usuario queda bloqueado. No hay presupuesto numérico de latencia de commit, profundidad de cola ni política de saturación más allá de "backpressure visible". `synchronous=NORMAL` deja ambiguo qué significa "confirmado" entre muerte del proceso y corte de energía.
* **Rationale & Recommendation:** Insertar un ring acotado de trazos en memoria entre input y storage; la UI admite trazos a la tasa de entrada y un writer único hace group commits por deadline para amortizar frames WAL. Usar `draft_strokes` como colchón de recuperación; definir "confirmado" como "commiteado dentro del deadline del grupo" y exponer un estado no bloqueante de guardado. Si el ring se satura, degradar primero admisiones que no son tinta —append de página, importación, exportación—, no el lápiz. Para backup, quiescer el editor con progreso visible o hacer snapshot desde una conexión de solo lectura/checkpoint sin pausar input. Si el group commit no cumple el tail budget, el fallback es un hot log append-only compactado a SQLite, que reintroduce el costo de consistencia de dos stores rechazado en Alternatives 4. Secondary liabilities: el group commit ensancha la ventana de pérdida al último batch; el draft checkpoint debe cubrirla o la promesa de no pérdida se debilita; el ring consume memoria y puede ocultar un writer enfermo; crece la matriz de tests; un indicador de "no guardado" puede sorprender al usuario.

### 7. La restauración se verifica en staging pero se aplica sin atomicidad - Severity: Major

* **Reviewer Lens:** `egm-zoom-out` + `egm-inventive-catalyst` (hallazgos fusionados)
* **Affected Scope:** §5 backup/restore (line 211); §12 (line 328); CUJ 5 (lines 90–94)
* **Discrepancy Description:** La exportación usa temp + fsync + rename atómico, pero la restauración "cierra la base, reemplaza los archivos y reabre" sin swap de staging ni marcador de restore. Hay una ventana en la que la DB está cerrada, la vieja se fue y la nueva está parcialmente en su lugar; un kill o un corte de energía ahí deja una instalación mixta o inabrible. El dry-run valida el archivo, no la fase destructiva. Es inconsistente con "un crash no pierde trazos confirmados" y "nunca se reescribe en silencio".
* **Rationale & Recommendation:** Restaurar en un directorio de generación (`data/gen/<id>/`) y cambiar un puntero/manifiesto chico de forma atómica solo después de verificar; conservar la generación anterior hasta que la nueva abra correctamente. Escribir un marcador de restore antes de cerrar la DB para que el próximo arranque pueda hacer roll-forward o roll-back determinista. Un `DataRoot`/generation manager esconde la indirección; si el swap de directorio no es atómico en el filesystem objetivo, usar dos renames más journal/marcador, nunca un overwrite in-place de la DB viva. Secondary liabilities: las generaciones requieren cerca de 2x de espacio libre durante el restore; el "payload + 10%" y el piso de 500 MB no lo cubren; las rutas se vuelven indirectas; la GC debe borrar generaciones viejas con seguridad; el restore es más lento y necesita progreso/abort; hace falta crash injection en cada paso.

### 8. El motor PDF se elige sin medir la diferencia de compatibilidad - Severity: Nit

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §1 tabla de decisiones (line 110); §10 pipeline PDF (lines 300–309); Alternatives 5 (lines 393–397)
* **Discrepancy Description:** Las únicas capacidades PDF usadas son abrir, contar/tamaño de página, rasterizar como fondo y recortar; la extracción de texto es no-goal. `PdfRenderer` de plataforma evita ABIs nativas, el repositorio Ghostscript, reglas R8/JNI y la obligación AGPL sobre todo el proyecto. MuPDF puede ser la elección correcta, pero "mejor compatibilidad y calidad" no está medido y la Fase 0 no prueba compatibilidad PDF.
* **Rationale & Recommendation:** Agregar un corpus PDF a la Fase 0 comparando `PdfRenderer` y MuPDF en documentos escaneados, mal formados, rotados y grandes; conservar MuPDF solo si la diferencia medida justifica el costo cierto. Si se queda, registrar la decisión y las obligaciones de distribución AGPL de forma explícita.

### 9. La capa de datos se construye a mano cuando Room reduce el riesgo - Severity: Nit

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §1 (line 109); §4 (lines 175–204); plan de archivos de datos (lines 640–648)
* **Discrepancy Description:** El plan construye a mano `SQLiteOpenHelper`, DAOs, entity mappers, migraciones y transaction runner. Room da chequeo de queries en compile-time, export de schema, soporte de tests de migración y mucho menos boilerplate, lo que sirve al Goal 10 y reduce el riesgo de migración que el propio documento marca. La filosofía "sin frameworks" es coherente para DI y navegación, pero una capa de datos propia es más código y más superficie de fallo, no menos.
* **Rationale & Recommendation:** Adoptar Room salvo que exista un bloqueo concreto (por ejemplo, un patrón de writer/transacción que Room no exprese). Si se mantiene SQLite crudo, justificarlo contra Room y mantener `Schema.kt` como fuente única de verdad.

### 10. El plan técnico baja demasiado al detalle y fija constantes sin medir - Severity: Nit

* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** §6 reglas de performance (lines 227–237); §7 (lines 252–267); §8 (lines 273–284); §9 política de centinela (lines 290–298)
* **Discrepancy Description:** El plan técnico prescribe código ("onDraw no asigna objetos", reutilizar `Paint`/`Path`/`Rect`, `postInvalidateOnAnimation`, curvas cuadráticas) y presenta constantes de interacción no medidas (300 ms de dwell de centinela, 500 ms de debounce, 400–500 ms de hold-to-snap, 1.5x/2x de zoom) como decisiones fijas. Eso pertenece al protocolo de Fase 0 o a notas de implementación, donde la medición puede confirmar o cambiar.
* **Rationale & Recommendation:** Mantener las secciones de diseño en pipeline, interfaces, invariantes y presupuestos; marcar las heurísticas como parámetros ajustables con el spike como punto de decisión.

### 11. Un solo módulo deja la dirección de dependencias como convención, no como regla - Severity: Nit

* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** §1 "Módulos" (line 109); Goal 10; §3 límites; §14 riesgo de monolito en `PageCanvasView`
* **Discrepancy Description:** Un solo módulo `app` con "interfaces estrictas" acepta que `ui -> domain/data/render/pdf`, el `domain` sin Android y "PageCanvasView no muta el documento" no se puedan imponer en compile-time. `internal` de Kotlin es module-wide y la privacidad de paquete no se impone, así que un contribuidor puede invertir una flecha o importar Android en `domain` sin que el build falle; los tests de límites prueban comportamiento, no dirección de dependencias.
* **Rationale & Recommendation:** Segmentación mínima enforceable: `:domain` como módulo Kotlin/JVM puro sin Android y `:app` dependiendo de él; opcionalmente `:pdf` después. Eso impone el límite más importante por construcción con costo de runtime casi nulo. Si el split es demasiado para un maintainer solo, agregar un architecture test (Konsist o forbidden-import) en CI; es más barato que el split y sigue siendo enforceable. Secondary liabilities: el split agrega archivos de build, tiempo de configuración y overhead de cambios; `:domain` puede necesitar facades sin Android para tiempo/IDs/logging; el test de arquitectura agrega mantenimiento, falsos positivos y un nuevo modo de fallo de CI.

### 12. "Journal de operaciones" no describe el mecanismo que implementa el esquema - Severity: Nit

* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** Overview; Goals 7 y 10; §4 schema; §5 recuperación; §8 `CommandStack`; Alternatives 3 y 4
* **Discrepancy Description:** El overview y los goals prometen un "journal de operaciones" y un "journal reproducible", pero la persistencia es una tabla de elementos más `draft_strokes`; el undo es un `CommandStack` de 50 pasos en memoria y explícitamente no persistido. La única secuencia es `meta.last_commit_seq`, una marca de agua, no un log de operaciones replayable. La recuperación promueve o descarta drafts sobre elementos confirmados; no reproduce comandos. La ambigüedad puede llevar a un implementador a construir semántica de replay que el esquema no soporta, o a un reviewer a sobreestimar la recuperación.
* **Rationale & Recommendation:** Nombrar el mecanismo con precisión: "element store durable + WAL + draft checkpoint", y definir la recuperación como "promover o descartar drafts sobre elementos confirmados". Si realmente se requiere replay de operaciones, Segmentación: agregar una tabla `operations` con secuencia monotónica, tipo/payload de comando, payload inverso o deltas before/after, y política de compactación; mantenerla separada del snapshot de elementos y versionarla con el esquema. Si no, quitar "journal de operaciones" y "journal reproducible" del overview/goals y reemplazarlos por el contrato real de recuperación.

## Notas de síntesis

- Los hallazgos 3 y 4 fusionan las lentes de Zoom Out e Inventive Catalyst sobre render y memoria; los hallazgos 5, 6 y 7 fusionan las lentes sobre palma, durabilidad y restore.
- No se detectaron problemas de contexto: el documento define objetivo, problema, no-goals, CUJs y presupuestos medibles.
- El hallazgo 1 es el único Blocker y no requiere rediseño: requiere mover la Fase 0 al frente y unificar el orden de ejecución en el documento.
