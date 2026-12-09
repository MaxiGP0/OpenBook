# OpenBook

* **Author:** Máximo Gomez Pessoa
* **Status:** Proposed
* **Date:** 2026-12-08

## Contents

- [Overview](#overview)
- [The Problem](#the-problem)
- [Goals](#goals)
- [Non-Goals](#non-goals)
- [Open Questions](#open-questions)
- [Critical User Journeys (CUJs)](#critical-user-journeys-cujs)
- [Technical Plan (Architecture)](#technical-plan-architecture)
  - [Technical Plan §14: Risks and Mitigations](#14-riesgos-y-mitigaciones)
- [Alternatives Considered](#alternatives-considered)
- [Non-Functional Requirements](#non-functional-requirements)
- [Additional Resources](#additional-resources)
- [Future Improvements](#future-improvements)
- [Detailed Implementation Plan](#detailed-implementation-plan)
- [Appendix A: Data and Coordinate Contracts](#appendix-a-data-and-coordinate-contracts)
- [Appendix B: Interface Contracts](#appendix-b-interface-contracts)
- [Appendix C: Build, Test and Verification Contract](#appendix-c-build-test-and-verification-contract)
- [Appendix D: Component-to-File Map](#appendix-d-component-to-file-map)
- [Verification Plan](#verification-plan)

--------------------------------------------------------------------------------

## Overview

OpenBook es una app Android nativa para tomar notas a mano en una tablet genérica de 10 pulgadas (800x1280, 4 GB de RAM, Android 15) con un lápiz capacitivo pasivo. Android reporta ese lápiz como un dedo: no hay presión, hover, botones ni borrador en el extremo. La app funciona sin nube, sin cuentas, sin permiso de internet y sin telemetría. No usa animaciones decorativas; el scroll y los cambios de estado de la interfaz son inmediatos.

El producto sigue la forma de Samsung Notes: carpetas y cuadernos con color, páginas fijas A4 o de tamaño elegido, plantillas rayada, cuadriculada y lisa, capas, bolígrafo, resaltador, borrador de trazo, lazo, cuadros de texto, imágenes y PDF anotables sin modificar el original. Las páginas se apilan verticalmente en una cinta continua: se prepara una página nueva del tipo elegido debajo de la última y las páginas se pueden reordenar. La exportación produce PNG por defecto; el PDF se arma desde las páginas renderizadas. El backup manual es un archivo aparte y verificable.

La revisión del concepto encontró que la idea es viable, pero no con sus supuestos actuales sin examinar. Las decisiones que dominan el diseño son: el rechazo de palma solo-software es una hipótesis sin medir; el documento debe ser vectorial con IDs estables, transacciones SQLite por trazo y checkpoint de drafts; el scroll infinito necesita una página centinela y virtualización; y cinco capas, cuadros de texto y rotación multiplican el costo y necesitan una arquitectura de render específica o un recorte por etapas.

## The Problem

Las apps de notas para Android que dependen de una cuenta o de la nube no encajan con este caso de uso. La app parte del supuesto de que las transiciones animadas y las dependencias de cuenta agregan costo en una tablet de 4 GB; no se midió una app específica. La tablet objetivo no tiene digitizador activo: el lápiz es capacitivo y el sistema lo trata como un dedo. Sin una capa de software, la palma apoyada dibuja trazos o bloquea la punta.

El problema central es de entrada, no de dibujo. La app solo puede usar tamaño de contacto, movimiento, orden de llegada y los ejes que reporte el panel. Un umbral único no alcanza: una palma que llega primero puede convertirse en el puntero activo y bloquear el lápiz; una palma que pasa el filtro puede dibujar un trazo largo. La propuesta es arbitrar contactos por rol y contexto, calibrar con el lápiz real y aceptar que la heurística puede fallar; por eso el deshacer inmediato y el interruptor de rechazo son parte del producto, no extras.

El segundo problema es el PDF. El usuario necesita importar hojas enteras, hojas seleccionadas o una parte de una hoja, y anotar encima sin que el archivo original cambie. Muchas apps reescriben el PDF o aplanan las anotaciones. OpenBook separa el PDF inmutable de la capa de anotaciones editable, y guarda los recortes como referencias a la página original más un rectángulo, no como bitmaps horneados.

El tercer problema es la organización y la expresión. El usuario quiere carpetas y cuadernos con color, páginas fijas con plantillas, capas, bolígrafo, resaltador, borrador de trazo, lazo con transformaciones, cuadros de texto, imágenes, figuras, exportación y backup. Todo debe funcionar sin conexión, en español e inglés, con modo claro/oscuro y diseño para zurdos. La solución propuesta es una app Kotlin nativa, con documento vectorial, transacciones SQLite por trazo, checkpoint de drafts, render de PDF en el dispositivo, virtualización de páginas, calibración de palma, backup verificable y diagnóstico local. Esta etapa produce el diseño; no escribe código de producción.

## Goals

1. **App nativa y local.** Kotlin sobre Android, sin permiso de internet, sin cuentas, sin nube y sin telemetría. Todos los datos viven en almacenamiento privado de la app y se exportan por un backup manual.
2. **Rendimiento medible en la tablet objetivo.** 60 fps al escribir y hacer scroll; `onDraw` de página por debajo de 8 ms p95; arranque en frío por debajo de 1 s p95; biblioteca interactiva por debajo de 1.5 s p95; primera página del cuaderno por debajo de 500 ms p95; página agregada por debajo de 100 ms p95; primer PDF por debajo de 1 s p95; presupuesto de bitmaps residentes de 72 MB (incluye PDF e imágenes), con undo de 8–16 MB aparte. Las definiciones operacionales están en §6.
3. **Escribir y organizar.** Carpetas y cuadernos con color; páginas A4 o de tamaño elegido; plantillas rayada, cuadriculada y lisa; cinta vertical continua con página centinela; gestor de páginas para reordenar, insertar, borrar y duplicar.
4. **Herramientas de expresión.** Bolígrafo, resaltador, borrador de trazo completo, colores, grosores, deshacer y rehacer; hasta cinco capas con visibilidad, orden, opacidad y capa activa, con fallback a tres si el spike de rendimiento falla; figuras; corrección al mantener presionado con vista previa; lazo con mover, escalar, rotar, duplicar, borrar y recolorear; cuadros de texto mínimos; imágenes desde la galería.
5. **PDF sin modificar el original.** Importar un PDF entero o páginas seleccionadas como fondos; mantener el archivo original intacto; guardar las anotaciones aparte y seguir editándolas al reabrir; recortar una región de una página y colocarla como imagen en cualquier página; render asíncrono por página visible.
6. **Rechazo de palma calibrable.** Calibración guiada con feedback en vivo, registro persistido, interruptor de encendido/apagado y deshacer inmediato. Criterios medidos con el protocolo de §7 y §15: al menos 99% de los intentos de lápiz empiezan al primer contacto; menos de una marca de palma por cada 10 minutos de escritura; primera tinta p95 ≤16.6 ms. El arbitraje está diseñado para no bloquear un lápiz posterior; la tasa de no bloqueo se mide en Fase 0. Si las distribuciones de tamaño se solapan, el diseño debe declarar el guante o el cambio de hardware como fallback.
7. **Durabilidad y recuperación.** Cada trazo terminado escribe primero un draft durable y luego se encola para convertirse en elemento; la UI acepta el siguiente trazo cuando el draft está commiteado. El trazo en curso se checkpointa cada 500 ms o 64 puntos. Hay marca de caída, aviso de recuperación y una definición escrita de "trazo perdido". Un crash no pierde trazos confirmados; todos los drafts promovibles se recuperan y pueden quedar parciales. El backup lleva manifiesto, checksums, conteos y restauración con dry-run.
8. **Exportar y compartir.** PNG por página como opción por defecto; PDF armado desde páginas renderizadas como opción. La exportación es de una sola vía y no reemplaza al backup.
9. **Interfaz bilingüe y accesible.** Español e inglés; modo claro y oscuro solo en el chrome, con papel blanco o crema; diseño para zurdos que mueve la barra de herramientas y los controles, sin espejar el contenido; indicador visible de herramienta y capa activas; sin animaciones decorativas.
10. **Mantenibilidad open source.** Esquema versionado, IDs estables, trazos vectoriales como fuente de verdad, capa de comandos, migraciones documentadas y fixtures de prueba. El proyecto debe poder recibir contribuciones sin depender del contexto de una sola sesión.

## Non-Goals

- Sincronización en la nube, cuentas, colaboración o cuadernos compartidos.
- OCR, búsqueda de texto manuscrito o extracción de texto de PDF.
- Grabación de audio y captura con cámara.
- Presión y tilt.
- Borrador a nivel de píxel.
- Lienzo infinito en todas las direcciones; solo apilado vertical de páginas.
- Documentos de texto enriquecido más allá de cuadros de texto simples.
- Historial de deshacer persistido entre reinicios.
- Soporte RTL; la lateralidad no es RTL.
- Telemetría, analytics o reporte de crashes por red.
- Monetización en Play Store.
- Borrado automático de páginas con contenido.
- Importación de formatos distintos de PDF e imágenes.
- App de escritorio, web o widgets.
- Relleno de formularios PDF o firma digital.

## Open Questions

- **Viabilidad del rechazo de palma:** se mide con el lápiz real el 2026-12-09. Si las distribuciones de tamaño de punta y palma se solapan, el plan B es guante o cambio de tablet. Hasta entonces, el algoritmo del plan es una hipótesis.
- **Límite de capas:** cinco con fallback a tres; la decisión final depende del spike de Fase 0.
- **Recorte por rendimiento:** si el spike o la Fase 2 no cumplen, el orden de recorte es rotación de lazo, rotación de cuadros de texto, capas adicionales, y después bajar zoom máximo, bajar render scale o aplicar un tope de tamaño de página.

## Critical User Journeys (CUJs)

### CUJ 1: Escribir una página con la palma apoyada

* **Given**: La app está instalada, el cuaderno tiene una página A4 rayada y la herramienta activa es bolígrafo.
* **When**: El usuario apoya la palma y escribe una frase; levanta el lápiz y sigue escribiendo.
* **Then**: Los trazos aparecen a 60 fps; la palma no deja trazos; si aparece una marca de palma, un solo deshacer la quita; la transacción SQLite confirma cada trazo; al cerrar y reabrir, todo sigue ahí.

### CUJ 2: Scroll continuo, página nueva y reordenamiento

* **Given**: Un cuaderno con tres páginas, la última con contenido.
* **When**: El usuario hace scroll hacia abajo, ve la página centinela, escribe en ella y luego abre el gestor de páginas para mover la página 2 al final.
* **Then**: La centinela se convierte en página 4 al recibir tinta; el contador de páginas sube; el reordenamiento es deshacible; el ancla de scroll se conserva; un fling no crea páginas en blanco.

### CUJ 3: Importar y anotar un PDF

* **Given**: Un PDF está en el almacenamiento y hay un cuaderno abierto.
* **When**: El usuario importa las páginas 2 a 4 como fondos, escribe y resalta en la página 2, reabre el cuaderno y recorta un diagrama de la página 3 para colocarlo en la página 1.
* **Then**: El PDF original queda byte a byte intacto; las anotaciones siguen editables; el recorte es un objeto imagen con referencia a la página y al rectángulo de origen; no se reescribe el PDF.

### CUJ 4: Capas, lazo, texto, imagen y figuras

* **Given**: Una página con trazos de bolígrafo.
* **When**: El usuario agrega una capa, dibuja una línea de resaltador, selecciona trazos con el lazo, los mueve, escala, rota y duplica, inserta un cuadro de texto y una imagen, y dibuja un rectángulo manteniendo presionado al final.
* **Then**: El indicador de capa activa se mantiene visible; las capas ocultas no se editan; las transformaciones del lazo se aplican al conjunto; el texto y la imagen se pueden mover y escalar; la figura muestra una vista previa y se confirma al levantar el lápiz; cada acción es un solo paso de undo.

### CUJ 5: Exportar y restaurar un backup

* **Given**: Un cuaderno con páginas, capas, fondos PDF, texto e imágenes.
* **When**: El usuario exporta la página 1 como PNG y el cuaderno como PDF, crea un backup y lo restaura en una instalación limpia.
* **Then**: PNG y PDF muestran las capas visibles; el backup verifica conteos y checksums; la restauración muestra un resumen antes de escribir; el cuaderno restaurado conserva las anotaciones editables; la exportación no se ofrece como backup.

### CUJ 6: Calibrar, desactivar el rechazo y recuperarse de un crash

* **Given**: El lápiz y la palma están disponibles; la app está abierta.
* **When**: El usuario corre la calibración, apaga y enciende el rechazo de palma, escribe, fuerza el cierre de la app y la vuelve a abrir.
* **Then**: El registro de calibración queda guardado; el interruptor muestra su efecto; al reabrir aparece el aviso de recuperación con los trazos confirmados; no se pierde ningún trazo confirmado; el trazo en curso puede recuperarse parcialmente desde el draft; el bundle de diagnóstico incluye la calibración y los contadores.

## Technical Plan (Architecture)

### 1. Decisiones fijadas

| Decisión | Elección | Consecuencia |
| --- | --- | --- |
| UI y render | Compose para pantallas y barras; `PageCanvasView` personalizada para el lienzo, el input y la virtualización | Control directo de invalidación, dirty rects y presupuesto de frame; dos paradigmas que hay que aislar con una interfaz angosta |
| Almacenamiento | SQLite WAL con assets direccionados por contenido (SHA-256) | Transacciones, migraciones y consultas; escritura de blobs y checkpoint que hay que medir |
| PDF | MuPDF `fitz` 1.28.5 desde `https://maven.ghostscript.com` | Compatibilidad y calidad a verificar en el corpus PDF de Fase 0; librerías nativas y obligaciones AGPL |
| Licencia | AGPL-3.0 | Todo el código distribuido queda bajo AGPL-3.0; sin Play Services, Crashlytics, ads ni componentes propietarios; se incluye `LICENSE` y oferta de código fuente |
| minSdk / target | 26 / 35 | Cobertura amplia sin depender de APIs de scoped storage; Android 15 como objetivo |
| Paquete | `io.github.maxigp0.openbook` | Identidad estable para el repo y el APK |
| Undo | 50 pasos en memoria, sin persistencia entre reinicios | Bajo consumo; un crash recupera el documento confirmado, no el historial |
| Capas | 5 en la UI, formato abierto a más, fallback a 3 | Requiere cachés below/active/above; el fallback se decide en el spike |
| Export | PNG a 200 DPI por defecto; PDF desde páginas renderizadas | Una sola vía; no reemplaza al backup |
| Fuente de texto | Noto Sans incluida (OFL) | Métricas estables entre dispositivos y en la exportación |
| Módulos | Un módulo Gradle `app` con paquetes y interfaces estrictas | Menos piezas de build para un maintainer solo; los límites se sostienen con interfaces y tests, y se pueden separar en módulos después |

No existen archivos de producción todavía. Todos los componentes de esta sección son nuevos. La estructura de carpetas y la lista completa de archivos se detallan en el Plan de Implementación.

### 2. Diagrama de arquitectura

```text
+------------------------------------------------------------------+
| RootInputGate -> PointerClassifier -> PalmArbiter -> Router      |
|  (activity root: UI / Canvas / Discard / Navigate)               |
+-------------------------------|----------------------------------+
                                | dispatch
+-------------------------------v----------------------------------+
| Compose UI                                                       |
|  Library | Editor shell | Settings | Diagnostics | Page manager  |
|  toolbar, layer panel, text overlay, dialogs, calibration screen |
+-------------------------------|----------------------------------+
                                | AndroidView
+-------------------------------v----------------------------------+
| PageCanvasView (custom View)                                     |
|  PageRibbonLayout -> PageRenderer -> below/active/above          |
|  GestureRouter -> Tool                                           |
+----------------|-------------------------------|-----------------+
                 |                               |
+----------------v----------------+   +----------v-----------------+
| Domain                          |   | PDF                        |
|  model, commands, ports, undo   |   |  MuPDF Document/Page/Pixmap|
|  page order, sentinel policy    |   |  bitmap cache, crop        |
+----------------|----------------+   +----------|-----------------+
                 |                               |
+----------------v-------------------------------v-----------------+
| Data                                                            |
|  SQLite WAL (library.db) | AssetStore SHA-256 | BackupManager    |
+----------------|-----------------------------------------------+
                 |
+----------------v-----------------------------------------------+
| Almacenamiento privado de la app                                |
|  databases/library.db | files/assets/<hash> | files/backups/     |
|  files/exports/ | files/diagnostics/                            |
+-----------------------------------------------------------------+
```

La dirección de dependencias es `ui -> app/domain/data/render/pdf`; `app.service -> domain/data/pdf/export`; `render -> domain/pdf`; `data -> domain`; `pdf` recibe un descriptor de archivo y no conoce la UI. `domain` no depende de Android salvo anotaciones; `domain.service` usa puertos y `app.service` hace la orquestación de plataforma. `PageCanvasView` no muta el documento: emite comandos a `EditorController`.

### 3. Límites de componentes

- **`domain.model`**: `Notebook`, `Page`, `Layer`, `Element` (`StrokeElement`, `TextElement`, `ImageElement`, `PdfCropElement`, `ShapeElement`), `PageSize`, `PaperTemplate`, `Transform`, `Tool`, `CalibrationRecord`, `PageAnchor`, `NotebookDocument`, `SentinelPage`, `Selection`.
- **`domain.command`**: `Command`, `CompositeCommand`, `CommandStack`, y los comandos de página, capa, elemento, estilo y transformación. Cada comando conoce su `execute` y su `undo`.
- **`domain.policy`**: `PalmPolicy` (umbrales y decisiones), `PageAppendPolicy` (centinela), `ShapeSnapPolicy`, `LayerScope`.
- **`domain.port`**: `TransactionPort`, `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort`.
- **`domain.service`**: `NotebookService`, `CalibrationService`; orquestan dominio puro a través de puertos.
- **`data.db`**: `OpenBookDatabase`, `Schema`, `Migrations`, DAOs, `TransactionRunner`, `TransactionCommandExecutor`. Un solo writer; lecturas en `Dispatchers.IO`.
- **`data.asset`**: `AssetStore` con SHA-256, rutas `files/assets/<hash[0..2]>/<hash>`, referencia por `asset_refs`, recolección de basura y comprobación de espacio libre.
- **`data.backup`**: `BackupManager`, `BackupManifest`, `BackupArchive`, `RestoreVerifier`, `Checksums`; exportación atómica, dry-run y migraciones.
- **`data.settings`**: `SettingsRepository`, `CalibrationRepository`; preferencias de lateralidad, tema, idioma, última página y calibración activa.
- **`render`**: `PageCanvasView`, `PageRibbonLayout`, `PageRenderer`, `PageRenderCache`, `UnderlayRenderer`, `InkRenderer`, `DirtyRegion`, `SelectionOverlay`, `TextLayoutRenderer`, `ImageRenderer`, `ShapeRenderer`, `PageThumbnailRenderer`, `BitmapBudget`, `EditorController`.
- **`render.input`**: `PointerClassifier`, `PalmArbiter`, `GestureRouter`, `ToolController`, `SelectionController`, `ContactSample`, `CalibrationProbeView`, `RootInputGate`.
- **`render.tools`**: `PenTool`, `HighlighterTool`, `EraserTool`, `LassoTool`, `ShapeTool`, `TextTool`, `ImageTool`, `HandTool`.
- **`pdf`**: `MuPdfDocument`, `MuPdfPageRenderer`, `PdfBitmapCache`, `PdfPageKey`, `PdfCrop`, `PdfPageInfo`, `PdfError`.
- **`ui.library`**, **`ui.editor`**, **`ui.settings`** (incluye Diagnostics, Calibration, About y Recovery), **`ui.components`**, **`ui.theme`**: pantallas y overlays Compose.
- **`export`**: `PngExporter`, `PdfExporter`, `ExportPageRenderer`, `ShareFileProvider`.
- **`diag`**: `CrashMarker`, `DiagnosticsLog`, `Counters`, `SupportBundle`, `PerformanceMonitor`, `DiagnosticsModels`.
- **`app`**, **`app.service`**: `Application`, `MainActivity`, navegación, `AppContainer`, wiring y servicios de plataforma (`ExportService`, `BackupService`, `PdfImportService`).

### 4. Modelo de datos y esquema SQLite

Base de datos única por instalación: `databases/library.db`. Un cuaderno no es un archivo separado; sus páginas y elementos son filas. Los assets son archivos inmutables fuera de la base.

Tablas principales:

| Tabla | Columnas clave | Propósito |
| --- | --- | --- |
| `folders` | `id` TEXT PK, `name`, `color`, `position`, `created_at`, `updated_at` | Carpetas con color y orden |
| `notebooks` | `id` TEXT PK, `folder_id`, `title`, `color`, `cover`, `position`, `default_template`, `page_width_mm`, `page_height_mm`, `page_dpi`, `orientation`, `created_at`, `updated_at`, `deleted_at` | Cuadernos, orden y tamaño de página |
| `pages` | `id` TEXT PK, `notebook_id`, `position`, `template`, `paper_color`, `background_asset_id`, `background_page_index`, `background_crop`, `background_rotation`, `created_at`, `updated_at` | Orden, plantilla y fondo PDF |
| `layers` | `id` TEXT PK, `page_id`, `position`, `name`, `visible`, `opacity`, `created_at`, `updated_at` | Capas y su orden |
| `elements` | `id` TEXT PK, `page_id`, `layer_id`, `position`, `type`, `style` TEXT, `transform` TEXT, `payload` BLOB, `payload_crc32`, `created_at`, `updated_at` | Trazos, texto, imágenes, recortes y figuras |
| `assets` | `hash` TEXT PK, `mime`, `byte_size`, `created_at` | PDFs e imágenes inmutables |
| `asset_refs` | `asset_hash`, `owner_type`, `owner_id`, PK compuesta | Referencias para recolección de basura |
| `draft_strokes` | `id` TEXT PK, `page_id`, `layer_id`, `points` BLOB, `style` TEXT, `updated_at` | Checkpoint del trazo en curso |
| `calibration` | `id` INTEGER PK, `created_at`, `device_model`, `pen_desc`, `sample_count`, `min_size`, `median_size`, `p95_size`, `max_size`, `accept_threshold`, `reject_threshold`, `gap`, `glove_mode`, `app_build` | Registro de calibración |
| `settings` | `key` TEXT PK, `value` TEXT | Lateralidad, tema, idioma, última página |
| `meta` | `key` TEXT PK, `value` TEXT | `schema_version`, `clean_exit`, `session_id`, `last_commit_seq` |

Reglas:

- IDs de texto UUID; el orden nunca se deduce de una posición temporal.
- `pages.position`, `layers.position` y `elements.position` son enteros con índice; reordenar usa una transacción en dos fases para evitar colisiones de unicidad.
- `elements.type` es `stroke`, `text`, `image`, `pdf_crop` o `shape`. `style` es JSON; `transform` es una matriz de 6 números; `payload` es binario para trazos y JSON para el resto.
- Los trazos guardan puntos en coordenadas de página, no en píxeles de pantalla. La presión no se guarda porque no existe.
- `payload_crc32` detecta corrupción localizada por elemento.
- `PRAGMA journal_mode=WAL`, `foreign_keys=ON`, `synchronous=NORMAL`, `busy_timeout=5000`. `synchronous=NORMAL` protege contra la muerte del proceso; una pérdida de energía puede perder la última transacción. La durabilidad ante power loss se decide en el spike (ver §15).
- Un solo `Writer` con cola acotada. Las lecturas no bloquean al writer.
- `meta.clean_exit` se pone en `0` al arrancar y en `1` cuando no hay escrituras pendientes ni trazo activo al pasar a segundo plano. No se usa `onDestroy` como garantía.

El DDL completo, los campos Kotlin, los esquemas JSON, las coordenadas y las constantes normativas están en Appendix A. Esta sección es el resumen de intención, no la fuente de implementación.

### 5. Durabilidad, recuperación y backup

- **Commit por trazo:** al levantar el lápiz se escribe primero una fila durable en `draft_strokes` y luego se encola el `AddElement` que la promueve a elemento. La UI acepta el siguiente trazo cuando el draft está commiteado; la cola de elementos finales puede tener varios. **Definición de trazo confirmado:** un trazo está confirmado cuando la transacción SQLite que inserta el elemento commitea; un trazo con draft durable pero sin elemento es recuperable, no confirmado. Tras un crash se recuperan todos los drafts promovibles, no solo el último; los drafts pueden ser parciales. **Garantía:** ningún trazo confirmado se pierde y todo trazo aceptado tiene draft durable o elemento confirmado.
- **Checkpoint del trazo en curso:** cada 500 ms o 64 puntos se actualiza `draft_strokes` con los puntos acumulados. Al confirmar el trazo se borra el draft y se inserta el elemento en la misma transacción.
- **Recuperación:** al abrir, SQLite reproduce el WAL. Si `clean_exit=0`, se ejecuta `PRAGMA quick_check` y se leen los drafts. El aviso muestra cuaderno, páginas, trazos confirmados, drafts, secuencia y timestamp. El usuario elige conservar los drafts (se promueven a elementos) o descartarlos. El resultado se registra en diagnóstico. La recuperación no reproduce comandos: SQLite reproduce el WAL y la app promueve o descarta `draft_strokes` sobre elementos confirmados.
- **Backup:** `BackupManager` adquiere un `writeBarrier` que bloquea el writer de SQLite y las importaciones/GC de `AssetStore`; el editor muestra progreso y queda en solo lectura durante el backup, y se reprograma si el usuario intenta escribir; verifica que cada `asset_refs` tenga su archivo y checksum; ejecuta `wal_checkpoint(FULL)`; copia `library.db` (sin `-wal`/`-shm`) y `files/assets/` a un ZIP temporal con `manifest.json` (versión de esquema, build, conteos, checksums); hace `fsync` y renombra atómicamente. Un backup de versión mayor se rechaza; uno menor pasa por migraciones.
- **Restore:** verifica el ZIP en staging, canonicaliza rutas y aplica allowlist `library.db` + `assets/`; valida semánticamente la DB restaurada (topes de página/elementos/capas, crop y refs) antes de mover; verifica espacio libre para staging + copia pre-restore + margen; crea una copia pre-restore; cierra DB, documentos MuPDF y cachés; escribe `restore.marker` con fase (`staging_verified`, `old_moved`, `new_moved`), rutas y timestamp, con fsync antes de cada move; mueve DB/assets actuales a `backup/`; mueve staging a su lugar; reabre y verifica. Si falla, hace rollback desde la copia. Al arrancar, si `restore.marker` existe, completa o revierte. Una app vieja no abre un esquema nuevo en solo lectura sin capa de compatibilidad: ofrece exportar desde la versión nueva o restaurar un backup compatible; no se promete downgrade de APK.
- **Corrupción:** `quick_check` en recuperación; CRC por elemento; escalera de degradación: abrir en solo lectura, saltar la página fallida e informar, abrir drafts para salvataje, exportar lo que parseó. Nunca se reescribe en silencio un cuaderno que no parsea.
- **Migraciones:** `schema_version` en `meta` y `PRAGMA user_version`; lista de migraciones; copia previa a migrar; verificación de conteos; log de migración en diagnóstico. Una app vieja rechaza un esquema nuevo en escritura; ofrece exportar desde la versión nueva o restaurar un backup compatible. No se promete downgrade de APK.

### 6. Render, memoria y páginas

`PageCanvasView` es una `View` hardware-acelerada dentro de `AndroidView`. `PageRibbonLayout` calcula los rectángulos de las páginas visibles a partir del tamaño físico, el zoom y el offset. Solo se materializan la página visible y un vecino a cada lado; el resto son metadatos.

Cada página visible usa tres cachés y un trazo vivo:

- **`below`:** fondo (plantilla, PDF o imagen) más las capas visibles por debajo de la capa activa, ya compuestas.
- **`active`:** los elementos ya terminados de la capa activa, dibujados una vez.
- **`above`:** las capas visibles por encima de la capa activa, ya compuestas.
- **Trazo vivo:** solo el trazo en curso se redibuja por frame.

Se dibujan en orden `below` → `active` → `above`. Al levantar el lápiz, el trazo se dibuja en `active` y se confirma en la base. Al cambiar de capa activa se reconstruyen `below` y `above`; `active` se reutiliza si la capa no cambió. Al cambiar visibilidad, orden u opacidad se reconstruyen los cachés afectados. Al editar o borrar un elemento, se invalida la región afectada o se reconstruye la página si la operación es masiva.

Reglas de rendimiento:

- `onDraw` no asigna objetos; `Paint`, `Path`, `Rect` y buffers se reutilizan.
- El trazo en vivo invalida solo su `DirtyRegion`; se usa `postInvalidateOnAnimation` únicamente mientras el puntero está abajo.
- No se usa `saveLayer` en el camino del trazo activo; el resaltador se dibuja con alpha y blend directo sobre el caché correspondiente.
- Sin fling, sin zoom animado y sin transiciones decorativas. El scroll sigue a los dedos; el zoom se aplica en el frame siguiente.
- El caché de páginas es un `LruCache<PageId, PageRenderCache>` con presupuesto de 72 MB (incluye PDF e imágenes); `sizeOf` suma `byteCount` de los bitmaps. Se evicta por página completa.
- El caché de PDF comparte el tope de 72 MB, con cuota de 12 MB y clave `(assetHash, pageIndex, scale, crop)`.
- Las imágenes importadas se decodifican subsampleadas a un máximo de 2x su tamaño de despliegue; su bitmap decodificado también vive en un LRU.
- El zoom máximo de v1 es 4x. La página se renderiza a 1x para lectura normal y se re-renderiza a 2x cuando el zoom supera 1.5x; a 2x solo la página activa retiene los tres cachés, y los vecinos se aplanan a 1x. Solo una página de alta resolución se retiene por vez.
- El estado idle no tiene draw calls ni loop de `Choreographer`.

Presupuesto de memoria:

| Elemento | Presupuesto |
| --- | --- |
| `below` + `active` + `above` de la página activa a 2x | hasta 42 MB |
| Páginas vecinas aplanadas a 1x | hasta 8 MB |
| Caché PDF | 12 MB |
| Imágenes decodificadas | 6 MB |
| **Total de bitmaps de contenido (incluye PDF e imágenes)** | **72 MB** |
| Undo en memoria (aparte, no es bitmap) | 8–16 MB |

**Tope de página:** la fila de 42 MB se deriva de A4 a 2x (1600×2263 px, ARGB_8888, ~13.8 MiB por caché). Una página custom se limita a 2000×2800 px a 2x; si excede, se baja el render scale o se recorta el zoom. Las filas suman 68 MB; los 4 MB restantes son slack para picos transitorios. `BitmapBudget` rechaza reservas que superen 72 MB.

**Definiciones de medición:** cold start = inicio del proceso a primer frame de Library, p95 de 20 arranques en frío, 100 cuadernos; library interactive = primer frame a respuesta al touch, p95; notebook first page = tap a primer frame de la página, p95; page draw = tiempo de `onDraw` p95 durante un trazo activo con 10.000 trazos, 5 capas y PDF, frame total <16.6 ms; first PDF = tap a primer fondo PDF visible, p95, una página; 60 fps = frame time p95 durante 60 s de escritura/scroll con el fixture. El spike mide cold start, scroll y export/restore además de los valores ya listados. `UnderlayRenderer` es el único que construye y dibuja `below`/`above` y el fondo; `PageRenderer` compone y dibuja `active`/live; `PageRenderCache` posee los bitmaps y `BitmapBudget` impone el tope de 72 MB.

### 7. Input y rechazo de palma

`PointerClassifier` lee de cada `MotionEvent` el tamaño, `major`, `minor`, tipo de herramienta, presión si existe, movimiento, orden de llegada y zona de la página. El lápiz se reporta como `TOOL_TYPE_FINGER`; el clasificador no depende de ese campo.

`PalmArbiter` es una máquina de estados con estas reglas:

- Al bajar un contacto se captura un trazo provisional desde `ACTION_DOWN`, pero no se confirma hasta clasificarlo. La ventana es cero para contactos pequeños inequívocos y acotada solo en la banda de tamaño donde la punta y el dedo se solapan.
- Contacto pequeño que se mueve: candidato a lápiz. Contacto grande: palma, inerte. Contacto ambiguo: se acepta como lápiz, se marca y alimenta la calibración; un solo undo lo quita.
- El arbitraje está diseñado para que una palma que llega primero no bloquee un lápiz posterior; la tasa de no bloqueo se mide en Fase 0.
- Una palma que llega durante un trazo se ignora; el puntero activo conserva el trazo hasta que se levanta.
- Dos contactos similares que se mueven juntos son navegación (pan/zoom). Un contacto pequeño que se mueve junto a uno grande y estacionario es lápiz, no navegación.
- Los contactos rechazados no activan toolbar, panel de capas ni diálogos; la compuerta raíz los descarta antes de Compose.
- La herramienta "mano" es un modo explícito para navegar con un dedo; no dibuja.
- El interruptor de rechazo apagado desactiva el filtro de tamaño: un contacto dibuja, dos navegan. Es el modo de diagnóstico y de guante.

Calibración: pantalla dedicada con un `View` de prueba que muestra en vivo tamaño, `major`, `minor`, cantidad de contactos y la decisión. Guía al usuario a dibujar con la punta, tocar con el dedo, apoyar la palma y repetir con y sin protector. Calcula min/mediana/p95/max, sugiere umbrales con una brecha y guarda el registro. El usuario puede ajustar los umbrales, resetear y recalibrar. El registro viaja en el bundle de diagnóstico.

Registro de decisiones: timestamp, tamaños reportados, decisión, umbral vigente y zona gruesa de la página. Nunca se guardan coordenadas de tinta, paths, bitmaps ni texto del PDF.

**Protocolo de medición:** se prueban cinco condiciones (solo lápiz, solo palma, mixto, borde de pantalla, con/sin protector) con al menos 300 intentos por condición. "Intento de lápiz" = contacto con movimiento mayor al slop; "primer contacto" = primer pointer down; éxito = el trazo empieza sin reintento. "Marca de palma" = trazo confirmado cuyo contacto de origen fue clasificado como palma; se mide en una sesión guiada de 10 minutos, no en 60 segundos. Se registran falsos aceptados, falsos rechazados y latencia de primera tinta p50/p95 desde `ACTION_DOWN`. El trazo provisional se dibuja desde el down y se descarta antes del commit si el veredicto es palma; el backfill no puede agregar latencia visible. La garantía de no bloqueo se reformula como intención de diseño: el arbitraje está diseñado para no bloquear un lápiz posterior; la tasa de no bloqueo se mide en Fase 0.

**Compuerta raíz:** `RootInputGate` intercepta `dispatchTouchEvent` en la raíz de la actividad antes de Compose y del canvas. Usa la misma instancia de `PalmArbiter` y decide si el evento va a la UI, al canvas o se descarta. Mientras hay un trazo activo, un contacto de palma no puede activar toolbar, panel de capas ni diálogos. La compuerta se prueba con palma sobre la toolbar y el panel de capas.

### 8. Comandos, herramientas y selección

`CommandStack` guarda hasta 50 comandos en memoria. Cada comando se ejecuta en una transacción y actualiza el modelo en memoria; `undo` aplica la operación inversa y `redo` la vuelve a ejecutar. Las acciones compuestas (mover un lazo con varios elementos, insertar páginas, snap de figura) son un solo comando.

Herramientas:

- **Bolígrafo:** acumula puntos con distancia mínima; ancho fijo; sin presión. El trazo se suaviza al dibujar con curvas cuadráticas, pero se guardan los puntos crudos.
- **Resaltador:** mismo trazado con alpha y blend; ancho mayor; se dibuja en el orden de la capa.
- **Borrador:** hit-test por bounds y puntos; borra el trazo completo; actúa sobre la capa activa; un gesto de borrado continuo se agrupa en un comando compuesto.
- **Lazo:** polígono; selecciona elementos que intersectan; manijas para mover, escalar y rotar; duplicar, borrar y recolorear. Por defecto actúa sobre la capa activa; opción "todas las visibles". La rotación es el primer recorte si el rendimiento o la calidad se resienten.
- **Figuras:** línea, rectángulo, elipse, triángulo y flecha; arrastre para dimensionar. El hold-to-snap es un acelerador: tras 400–500 ms sin movimiento al final de un trazo, se muestra una vista previa estática; levantar confirma, mover cancela; un undo restaura el trazo crudo. Aplica al bolígrafo, no al resaltador. Las curvas libres se suavizan, no se fuerzan a una figura canónica.
- **Texto:** tap para colocar; overlay Compose con `BasicTextField`; se confirma al perder foco o tocar "Listo". Fuente Noto Sans, tamaño, color y rotación; sin texto enriquecido. El texto terminado se dibuja con `StaticLayout` en el bitmap de la capa.
- **Imagen:** selector del sistema; se copia al `AssetStore`; se inserta con transformación; se decodifica subsampleada; se puede mover, escalar, rotar y borrar.
- **Mano:** navegación de un dedo; no dibuja.

La selección se dibuja como overlay en `PageCanvasView`; las manijas y el lazo no se guardan en el documento. El texto en edición vive en Compose; el resto de la selección vive en el canvas.

### 9. Páginas, scroll infinito y gestor

`NotebookDocument` mantiene `pageOrder: List<PageId>`, metadatos por página y una página centinela. `PageRibbonLayout` calcula posiciones con un stride fijo (alto de página más separación), sin fling y sin snap animado.

Promoción de la centinela:

- La centinela se dibuja después de la última página durable con la plantilla y el color del cuaderno.
- Se promueve cuando recibe el primer trazo u objeto, o cuando el usuario la revela con un scroll deliberado: el gesto termina, la velocidad es baja, al menos 50% de la centinela está visible y se mantiene 300 ms. Como máximo se promueve una página por gesto; hay debounce de 500 ms.
- Un arrastre rápido no promueve. El botón "Agregar página" promueve de inmediato.
- La promoción es un comando deshacible. Una página con contenido nunca se borra automáticamente; el borrado de páginas vacías es explícito.
- La centinela no cuenta en el total, no se exporta y no aparece en el gestor hasta materializarse.

El gestor de páginas es una pantalla/overlay Compose con `LazyVerticalGrid` de miniaturas, número de página, plantilla y fondo PDF visibles. Acciones: mover arriba/abajo, arrastrar opcional, insertar, duplicar, borrar con confirmación, selección múltiple y "mover a página". Todas las operaciones son deshacibles. Al reordenar se conserva el ancla por `PageAnchor(pageId, offset)`.

### 10. Pipeline PDF con MuPDF

Dependencia: `com.artifex.mupdf:fitz:1.28.5` desde `https://maven.ghostscript.com`, licencia AGPL-3.0. La app incluye `LICENSE` AGPL-3.0, el aviso de MuPDF y una oferta de código fuente. No se agregan Play Services, Crashlytics, ads ni librerías propietarias.

- **Importación:** `OpenDocument` con MIME `application/pdf`; se copia el stream al `AssetStore` calculando SHA-256; el original no se toca. Se abre el documento con MuPDF, se leen cantidad y tamaños de página, y se insertan las páginas seleccionadas como fondos (`background_asset_id`, `background_page_index`, crop y rotación).
- **Render:** `MuPdfPageRenderer` usa `Document`, `Page` y `Pixmap` de MuPDF. Serializa el acceso por documento porque MuPDF no es thread-safe. Renderiza en un ejecutor de fondo, una página a la vez por documento, con cancelación al reciclar la vista.
- **Caché:** `PdfBitmapCache` con clave `(assetHash, pageIndex, scale, crop)`, cuota de 12 MB dentro del tope global de 72 MB. Se empieza a 1x; 2x solo para zoom o recorte acotado. Mientras no hay bitmap se dibuja la plantilla.
- **Recorte:** se renderiza la página a 2x del ancho de despliegue, se recorta el rectángulo y se guarda como `ImageElement` con referencia al asset, índice de página y rectángulo. Para exportar se vuelve a renderizar a la resolución de salida, así que la calidad no queda congelada.
- **Exportación:** `PdfExporter` usa `android.graphics.pdf.PdfDocument`, dibuja cada página renderizada a 200 DPI y guarda un PDF de una sola vía. No conserva texto seleccionable.
- **ABIs:** `arm64-v8a` y `armeabi-v7a`; se usan splits o App Bundle para no duplicar el peso. El APK final se mide en el spike.

### 11. UI, tema, idioma y lateralidad

- **Library:** grilla de carpetas y cuadernos, chips de color, creación/renombrado/borrado, última página. Sin búsqueda en v1.
- **Editor:** barra superior con volver, título, undo/redo, gestor de páginas y compartir; riel de herramientas a un lado; panel de capas; contador de páginas; indicador de herramienta y capa activas.
- **Settings:** lateralidad, tema, idioma, calibración, diagnóstico, backup/restore.
- **Diagnostics:** build, dispositivo, RAM, esquema, estadísticas por cuaderno, umbrales, último error, crash marker, exportar bundle.
- **Sin animaciones:** no se usan `animate*`, `AnimatedVisibility`, `OverScroller`, fling, zoom animado ni transiciones. Los overlays aparecen y desaparecen en un frame. El scroll lo mueve el dedo.
- **Tema:** Material 3; paleta fija; modo claro/oscuro solo en el chrome; el papel queda blanco o crema; el PDF no se invierte.
- **Idioma:** `values/strings.xml` en inglés y `values-es/strings.xml` en español; contenido del documento independiente del locale; fechas y números localizados.
- **Lateralidad:** booleano global; mueve barra, riel, undo/redo y controles de página al lado opuesto; ajusta los guards de borde; nunca espeja el contenido ni usa RTL. Se puede cambiar en primera ejecución y desde el editor.
- **Fuente:** Noto Sans incluida en `assets/fonts` con su licencia OFL; se usa para cuadros de texto y exportación.
- **Accesibilidad:** content descriptions, tamaños táctiles y navegación por teclado en diálogos; el canvas expone una descripción por página.

### 12. Export, backup y diagnóstico

- **PNG:** renderiza la página a 200 DPI (A4: 1654x2339), fondo más capas visibles, texto rasterizado, capas ocultas excluidas; `Bitmap.compress(PNG, 100)`; se comparte con `FileProvider`. Se procesa una página a la vez.
- **PDF:** `PdfDocument` con tamaño A4 o el de la página; dibuja el bitmap de cada página; todas o seleccionadas; una sola vía.
- **Backup:** archivo `.openbook` (ZIP) con `manifest.json`, `library.db` checkpointed y `assets/`; manifiesto con versión, build, conteos, checksums y lista de assets; `writeBarrier` de DB/assets, verificación de `asset_refs`, escritura temporal, `fsync`, rename atómico; restauración en staging con `restore.marker`, allowlist de rutas y dry-run; migraciones; rechazo de versiones nuevas.
- **Diagnóstico:** logs rotativos de 1–2 MB en las últimas cinco ejecuciones; crash marker; contadores de contactos recibidos, trazos renderizados, trazos confirmados, latencia de commit, frames fuera de presupuesto, fallos de append y operaciones de página; registro de calibración; definición escrita de "trazo perdido". **Trazo perdido:** un trazo terminado que no puede recuperarse ni como elemento confirmado ni como draft promovible; un trazo en `draft_strokes` no es un trazo perdido, es un trazo no confirmado recuperable, posiblemente parcial. El bundle se exporta a un ZIP local, sin tinta ni texto del PDF.
- **Privacidad:** sin permiso de INTERNET; datos en almacenamiento privado; sin telemetría; el diagnóstico es iniciado por el usuario.
- **Corrupción:** `quick_check`, CRC por elemento y escalera de salvataje; log de página, registro y etapa.

### 13. Requisitos no funcionales

- **Rendimiento:** 60 fps al escribir y hacer scroll; `onDraw` p95 por debajo de 8 ms; arranque en frío p95 por debajo de 1 s; biblioteca p95 por debajo de 1.5 s; primera página p95 por debajo de 500 ms; append p95 por debajo de 100 ms; primer PDF p95 por debajo de 1 s; commit de draft p95 por debajo de 50 ms. Se miden con `FrameMetrics`, `Choreographer`, PSS y tiempos de apertura; el spike mide cold start, scroll y export/restore. Las definiciones operacionales están en §6.
- **Memoria:** 72 MB de bitmaps de contenido (incluye PDF e imágenes); undo de 8–16 MB aparte; LRU y evicción por página; sin `largeHeap`.
- **Almacenamiento:** assets por hash y refcount; recolección de basura; chequeo de espacio libre antes de importar y exportar; backup con espacio para payload más 10% y piso de 500 MB; restore exige espacio para staging + copia pre-restore + margen; `writeBarrier` de DB/assets y restauración en staging con rollback.
- **Seguridad:** sin red; sin secretos; sin permisos de almacenamiento compartido; archivos privados; el PDF original queda fuera del alcance de escritura. **Entradas no confiables:** PDFs, imágenes y backups se tratan como datos hostiles. Límites: máximo de páginas y dimensiones de página; máximo de píxeles de imagen; máximo de entradas y tamaño descomprimido del ZIP; decodificación con bounds primero; canonicalización de rutas y allowlist `library.db`/`assets/`; verificación de tamaño y checksums antes de extraer. Topes numéricos: 500 páginas por PDF; página ≤2000×2800 px a 2x o 5000×5000 pt; 50.000 elementos por página; 8 capas por página; 100.000 puntos por trazo; 10.000 caracteres por texto; 10.000 entradas y 2 GB descomprimidos por ZIP; 500 MB por asset; 40 MP por imagen. El parseo de MuPDF se considera superficie de crash nativo; se evalúa aislarlo en un proceso separado. El backup no está cifrado: compartirlo expone todas las notas, riesgo aceptado y documentado.
- **Rollout/rollback:** esquema versionado; copia previa a migrar; rechazo de esquema nuevo en escritura; restauración en staging con `restore.marker`; backup/restore como rollback manual; no se promete downgrade de APK.
- **Compatibilidad:** minSdk 26, target 35; MuPDF 1.28.5; Compose; ABIs arm64-v8a y armeabi-v7a.
- **Testing:** unitarios de comandos, undo, orden de páginas, PalmArbiter, protocolo de palma, manifiesto y migraciones; instrumentados de SQLite, MuPDF, canvas, capas intermedias, RootInputGate, migración v1→v2, backup/restore hostil, corpus PDF hostil, crash nativo y exportación; fixture de cuaderno v1; kill en cada fase de escritura, con trazos en cola y drafts parciales; kill durante backup y restore; prueba de restore en instalación limpia; spike manual en la tablet.

### 14. Riesgos y mitigaciones

| Riesgo | Mitigación |
| --- | --- |
| Las distribuciones de tamaño de punta y palma se solapan | Compuerta de medición; si se solapan, guante o cambio de hardware; el modo de umbral manual queda disponible |
| Cinco capas no sostienen 60 fps | Cachés below/active/above; fallback a tres capas; el spike decide antes de la UI completa |
| SQLite WAL no cumple la latencia de commit | Un writer, transacciones por trazo, checkpoint medido; si falla, se evalúa un hot log append-only compactado a SQLite antes de cambiar el modelo |
| La cola del writer se llena y bloquea el lápiz | Draft durable por trazo, deadline p95 50 ms, editor en solo lectura durante backup; medir en Fase 0 |
| MuPDF AGPL limita dependencias | La app es AGPL-3.0; se excluyen Play Services, ads y telemetría; se incluye LICENSE y oferta de fuente |
| El APK crece por las librerías nativas | Splits por ABI o App Bundle; medir en el spike |
| El `PageCanvasView` se vuelve un monolito | Interfaz angosta con `EditorController`; render, input y comandos separados; tests de cada boundary |
| La palma toca la toolbar o el panel de capas | `RootInputGate` clasifica antes de Compose; test de palma sobre toolbar y panel |
| El scroll infinito crea páginas en blanco | Centinela con velocidad, visibilidad y debounce; una por gesto; undo; botón explícito |
| PDFs raros fallan en MuPDF | Manejo de error por página, placeholder y diagnóstico; el archivo original no se toca; límites de entrada y proceso aislado a evaluar |
| Restore interrumpido deja una instalación mixta | Staging, `restore.marker`, copia pre-restore y rollback; kill test en cada fase |
| ZIP manipulado escribe fuera del directorio | Canonicalización, allowlist `library.db`/`assets/`, límites de tamaño y checksums antes de extraer |
| La scope es grande para un maintainer | Orden de recorte: rotación de lazo, rotación de texto, capas adicionales; se actualiza el brief en cada recorte |

### 15. Spike de Fase 0

Antes de construir la UI completa se ejecutan tres pruebas en la tablet:

1. **Entrada:** pantalla de prueba que registra tamaño, `major`, `minor`, presión, tipo de herramienta y orden de llegada para punta, dedo, palma, borde de palma y ambas manos, con y sin protector. Se calculan distribuciones y se decide si el rechazo solo-software es viable. Si no, se documenta el guante o el cambio de hardware. Se aplica el protocolo de §7: 300 intentos por condición, falsos aceptados/rechazados, latencia de primera tinta p50/p95 y tasa de no bloqueo.
2. **Render y memoria:** prototipo de `PageCanvasView` con cinco capas, 10.000 trazos, fondo PDF, 100 páginas y 60 segundos de escritura continua. Se miden PSS, tiempos de frame, latencia de trazo, cold start, apertura de cuaderno, scroll, append y primer PDF. Se verifica el pico de 72 MB (incluye PDF e imágenes; undo aparte) y se corre el test de capa intermedia.
3. **Persistencia:** 1.000 trazos confirmados, kill del proceso en 100 puntos aleatorios, recuperación, backup y restore en instalación limpia; se incluyen kills con trazos en cola y drafts parciales, y kills en cada fase de backup/restore. Se mide la latencia de commit y el crecimiento del WAL. Se decide `NORMAL` vs `FULL` para power loss.

También se corre un corpus hostil de PDFs/ZIPs (malformados, oversized, path traversal) y un test de crash nativo; se registra si MuPDF queda in-process o se aísla.

Criterios de pase: presupuestos del Technical Plan §13, cero trazos confirmados perdidos (los drafts recuperados pueden ser parciales y se informan), recuperación menor a 500 ms para una página típica, pico de 72 MB de bitmaps de contenido (no PSS), commit de draft p95 ≤50 ms, cold start/scroll/export/restore dentro de presupuesto, 99% de intentos de lápiz al primer contacto, menos de una marca de palma por 10 minutos, primera tinta p95 ≤16.6 ms, y una decisión explícita sobre palma y capas. Si un criterio falla, se aplica el recorte correspondiente antes de continuar.

## Alternatives Considered

### 1. Compose puro para UI y lienzo

* **Pros**: una sola pila, menos código, iteración de UI más rápida y menos interop.
* **Cons**: menos control de invalidación y dirty rects; el dibujo de trazos largos y la virtualización de la cinta dependen del pipeline de Compose; el riesgo de frame en la tablet es mayor.
* **Reason for Rejection**: Rechazada por el autor tras evaluar el trade-off: Compose puro reduce código y una sola pila, pero no permite controlar dirty rects ni el pipeline de input del canvas. La View aislada conserva ese control; el costo aceptado es el interop Compose/View y dos paradigmas. La decisión se valida en el spike de render de Fase 0.

### 2. Vistas Android puras para toda la UI

* **Pros**: rendimiento predecible, sin runtime de Compose, control directo del lienzo y de `RecyclerView`.
* **Cons**: más boilerplate, theming y componentes más lentos de escribir; menos flexibilidad para la UI de biblioteca, ajustes y overlays.
* **Reason for Rejection**: Rechazada por el autor: las Vistas puras dan control y rendimiento predecible, pero el costo de boilerplate, theming y componentes de biblioteca/ajustes es mayor. Compose para el chrome y una View para el canvas concentra el costo en el canvas y mantiene la UI más barata de escribir. Riesgo aceptado: dos paradigmas.

### 3. Journal append-only + snapshots

* **Pros**: escritura secuencial rápida, recuperación determinista, formato simple de copiar y sin motor de base de datos.
* **Cons**: formato propio, compactación, control de corrupción, índice de biblioteca propio y más código de mantenimiento.
* **Reason for Rejection**: Rechazada por el autor: el journal append-only da escritura secuencial y recovery determinista, pero exige formato propio, compactación, índice de biblioteca y más código. SQLite WAL da transacciones, migraciones y consultas con menos superficie propia. Riesgo aceptado: latencia de commit y write amplification, medidas en Fase 0; si fallan, se reconsidera el journal.

### 4. Híbrido SQLite + journal

* **Pros**: escritura rápida de trazos y consultas de metadatos; lo mejor de ambos modelos.
* **Cons**: dos sistemas, orden de recuperación, consistencia entre base y journal y el mayor costo de mantenimiento de las tres opciones.
* **Reason for Rejection**: Rechazada por el autor: el híbrido da escritura rápida y consultas, pero introduce dos stores, orden de recovery y consistencia entre ambos. Para un solo usuario y una sola app, ese costo de mantenimiento no se justifica. Riesgo aceptado: si SQLite no cumple el tail de commit, se evalúa un hot log append-only compactado a SQLite.

### 5. `PdfRenderer` del sistema

* **Pros**: sin dependencias extra, APK chico, sin licencia adicional y API estable.
* **Cons**: compatibilidad limitada con PDFs complejos o mal formados; solo rasteriza y no extrae texto; los PDFs que fallan no se pueden mostrar.
* **Reason for Rejection**: Rechazada por el autor: `PdfRenderer` evita dependencias nativas, Ghostscript, R8/JNI y AGPL, pero su compatibilidad con PDFs complejos o malformados es menor y no extrae texto. El autor prioriza compatibilidad/calidad y acepta el costo de MuPDF. La diferencia se mide en el corpus PDF de Fase 0.

### 6. Pdfium

* **Pros**: compatibilidad potencialmente mejor que `PdfRenderer` (a verificar en Fase 0), licencia Apache-2.0, extracción de texto posible y AAR listo para Android.
* **Cons**: APK más grande, librerías nativas por ABI, empaquetado y mantenimiento adicionales; Apache-2.0 es compatible con AGPL, y el trade-off real es tamaño, empaquetado y calidad de render a verificar.
* **Reason for Rejection**: Rechazada por el autor: Pdfium ofrece Apache-2.0, AAR listo y extracción de texto, pero agrega APK más grande, empaquetado nativo y mantenimiento. El autor elige MuPDF por su calidad de render esperada y acepta AGPL-3.0 para todo el proyecto; la diferencia se verifica en Fase 0. Corrección: Apache-2.0 es compatible con AGPL; el trade-off real es tamaño, empaquetado y mantenimiento, no la compatibilidad de licencias.

### 7. Cinco capas bitmap independientes

* **Pros**: composición simple por capa, opacidad directa y edición de una capa sin tocar las demás.
* **Cons**: cada capa ARGB de 800x1280 ocupa unos 4.1 MB; cinco capas por página más PDF, caché y undo superan el presupuesto; el borrado de trazo completo y el recoloreo siguen necesitando vectores.
* **Reason for Rejection**: Descartada en la revisión del concepto: los trazos vectoriales son la fuente de verdad y solo se cachean `below`, `active` y `above`.

### 8. Snapshots de página completa para undo

* **Pros**: implementación directa; restaurar un snapshot es una copia de bitmap.
* **Cons**: 4.1 MB por paso; 50 pasos son unos 205 MB; el snapshot no captura el modelo vectorial ni los assets.
* **Reason for Rejection**: Descartada en la revisión del concepto: la pila de comandos con undo inverso usa 8–16 MB y mantiene el documento como fuente de verdad.

### 9. Identidad de página por posición

* **Pros**: orden trivial, sin IDs adicionales, consultas simples.
* **Cons**: insertar, borrar, reordenar, duplicar, deshacer y anclar PDFs rompe las referencias; el contenido puede quedar en la página equivocada.
* **Reason for Rejection**: Descartada en la revisión del concepto: IDs estables más una lista ordenada; las posiciones son solo orden.

### 10. Append por overscroll o fling

* **Pros**: sensación de cinta infinita sin un control extra; una página nueva aparece al llegar al final.
* **Cons**: un fling o un gesto de palma puede crear varias páginas en blanco, cambiar la extensión del scroll y ensuciar el undo.
* **Reason for Rejection**: Descartada en la revisión del concepto: página centinela con promoción por tinta o scroll deliberado, una por gesto y con debounce.

### 11. Umbral único de tamaño con pointer lock

* **Pros**: pocas reglas, fácil de explicar y de calibrar con un solo número.
* **Cons**: una palma que llega primero se convierte en puntero activo y bloquea el lápiz; una palma que pasa el filtro dibuja un trazo largo; el tamaño varía con la mano, el ángulo y el protector.
* **Reason for Rejection**: Descartada en la revisión del concepto: arbitraje por rol y contexto, palma inerte, lápiz posterior habilitado y calibración medida.

### 12. Pre-rasterizar el PDF completo al importar

* **Pros**: lectura de páginas inmediata después de importar; no hay render bajo demanda.
* **Cons**: un PDF de 100 páginas a 4.1 MB por página ocupa unos 410 MB; la importación se vuelve lenta y el almacenamiento crece.
* **Reason for Rejection**: Descartada en la revisión del concepto: render por página visible, caché acotado y PDF fuente como dato durable.

### 13. Una copia privada del PDF por cuaderno

* **Pros**: aislamiento simple; borrar un cuaderno borra su copia.
* **Cons**: un PDF de 100 MB importado en tres cuadernos ocupa 300 MB; la deduplicación y el backup se complican.
* **Reason for Rejection**: Descartada en la revisión del concepto: `AssetStore` direccionado por SHA-256 con referencias y recolección de basura.

### 14. Motor propio de drag-reorder

* **Pros**: control total de la animación y del gesto; integración exacta con la cinta.
* **Cons**: gesto, autoscroll, drop indicator y estados de borde desde cero; más superficie de bugs para una acción poco frecuente.
* **Reason for Rejection**: Descartada en la revisión del concepto: grilla de miniaturas con mover arriba/abajo como base; drag opcional después.

### 15. Lateralidad como RTL

* **Pros**: reutiliza el soporte de layout direction del sistema.
* **Cons**: RTL es para árabe y hebreo; invertiría alineación de texto y semántica de layout; el contenido no debe espejarse.
* **Reason for Rejection**: Descartada en la revisión del concepto: un booleano que mueve solo el chrome y los guards de borde.

### 16. Modo oscuro invirtiendo el papel

* **Pros**: coherencia visual con el resto de la UI oscura.
* **Cons**: baja la legibilidad de la tinta y de los PDFs; el color del papel deja de representar el documento.
* **Reason for Rejection**: Descartada en la revisión del concepto: chrome oscuro y papel blanco o crema.

### 17. Exportación como backup

* **Pros**: un solo flujo para compartir y guardar; el usuario ya conoce el archivo exportado.
* **Cons**: el PNG/PDF es raster y de una sola vía; no conserva capas, anotaciones editables ni assets; no se puede restaurar.
* **Reason for Rejection**: Descartada en la revisión del concepto: backup `.openbook` con manifiesto y checksums, separado de la exportación.

### 18. Cuadros de texto enriquecidos en v1

* **Pros**: más expresión; texto con estilos, listas y alineación.
* **Cons**: segundo sistema de objetos con edición inline, métricas de fuente, runs y exportación; mucho costo para una app de manuscrito.
* **Reason for Rejection**: Descartada en la revisión del concepto: cuadros mínimos con Noto Sans, edición en diálogo y transformaciones básicas.

### 19. Hold-to-snap como camino principal de figuras

* **Pros**: una sola interacción; no hay que cambiar de herramienta.
* **Cons**: una pausa natural es el mismo gesto que un dwell intencional; los falsos positivos interrumpen la escritura; no hay un objetivo canónico para "curva perfecta".
* **Reason for Rejection**: Descartada en la revisión del concepto: herramienta de figuras primaria y hold-to-snap como acelerador con vista previa, cancelación y undo del trazo crudo.

### 20. Una o dos capas en v1

* **Pros**: menos UI, menos memoria y menos estados; el caso de uso principal no requiere capas.
* **Cons**: el autor pidió capas para separar anotaciones; limitar a dos obliga a un recorte de producto.
* **Reason for Rejection**: Rechazada por el autor: una o dos capas reducen UI y memoria, pero el caso de uso pide separar anotaciones. Se conservan cinco con fallback a tres si el spike de render falla. El costo aceptado es la complejidad de UI y el presupuesto de composición; el trade-off se re-evalúa con el spike.

### 21. Undo persistido entre reinicios

* **Pros**: el usuario puede deshacer después de cerrar o de un crash.
* **Cons**: el historial se vuelve parte del formato, crece el almacenamiento y la recuperación debe reconciliar comandos con el documento confirmado.
* **Reason for Rejection**: Rechazada en la revisión del concepto: 50 pasos en memoria; el crash recupera el documento, no el historial.

### 22. Recorte PDF como bitmap horneado

* **Pros**: el recorte se dibuja como una imagen común, sin volver a abrir el PDF.
* **Cons**: congela la calidad, duplica almacenamiento y pierde la posibilidad de re-renderizar a otra resolución.
* **Reason for Rejection**: Descartada en la revisión del concepto: el recorte guarda asset, índice de página y rectángulo, y se re-renderiza a demanda.

## Non-Functional Requirements

Los requisitos no funcionales canónicos son los del Technical Plan §13: rendimiento, memoria, almacenamiento, privacidad, licencia, compatibilidad, accesibilidad y testing. Esta sección no repite sus números para evitar dos fuentes de verdad. Ver "Technical Plan §13".

## Additional Resources

- [concepts_brief.md](../../concepts_brief.md) — brief revisado por siete lentes, con decisiones y alternativas.
- [concept_anchor.md](../../concept_anchor.md) — ancla inicial; su supuesto de `PdfRenderer` quedó marcado como superseded por MuPDF.
- [MuPDF](https://mupdf.com/) `fitz` 1.28.5 y [Ghostscript Maven](https://maven.ghostscript.com) para la dependencia y su licencia.
- Android `SQLiteOpenHelper`, WAL y `FileProvider`: documentación oficial de Android.
- Jetpack Compose, Material 3 y AndroidX: documentación oficial.
- [Noto Sans](https://fonts.google.com/noto), licencia OFL.
- [GNU AGPL-3.0](https://www.gnu.org/licenses/agpl-3.0.html).

## Future Improvements

Estos ítems no están en v1; se listan como posibles mejoras de v2.

- OCR y búsqueda de texto manuscrito.
- Sincronización opcional y colaboración.
- Presión y tilt con un lápiz activo.
- Extracción de texto de PDF y búsqueda dentro del documento.
- Capas adicionales o grupos de capas.
- Captura de cámara y grabación de audio.
- Exportación con texto seleccionable.
- App de escritorio o web para lectura.
- Widgets y atajos del sistema.

--------------------------------------------------------------------------------

## Detailed Implementation Plan

Este es un proyecto greenfield: no hay archivos de producción que modificar. La implementación crea el esqueleto de build, el dominio, la capa de datos, el motor PDF, el render, la UI, la exportación, el diagnóstico y los tests. El plan se ejecuta en fases incrementales; cada fase deja el repositorio compilable y testeable. La Fase 0 es una compuerta dura: se corre antes de la UI completa y decide palma, capas y durabilidad. No se elimina ningún archivo existente; `LICENSE`, `docs/designs/openbook.md` y `docs/designs/SITEMAP.md` ya existen y se tratan como Modify/Replace.

### Phased Execution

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

Phase 0 usa un subset mínimo de main/debug que compila standalone: no depende de DB, PDF ni UI. `scripts/phase0.ps1` imprime los comandos `adb` exactos y guarda PSS, frame times y resultado en `docs/measurements/phase0.md`.

### Global Constraints

- Sin animaciones decorativas; el scroll lo mueve el dedo y los cambios de UI son instantáneos.
- Sin permiso de INTERNET, sin cuentas, sin telemetría y sin nube.
- AGPL-3.0 por MuPDF; se incluye `LICENSE`, aviso de terceros y oferta de código fuente.
- Almacenamiento privado de la app; sin permisos de almacenamiento compartido; backup manual verificado.
- Papel blanco o crema en claro/oscuro; el tema no invierte el contenido.
- Sin `largeHeap`; el presupuesto de bitmaps es de contenido, no de PSS del proceso.
- Los binarios (Noto Sans y fixtures) se generan o descargan con `scripts/make_fixtures.ps1` y se verifican por hash.
- **Alcance y staffing:** el alcance completo de v1 se mantiene por decisión del autor; el supuesto es un maintainer a tiempo parcial y sin plazo. El orden de recorte de §8 es el contrato de release y se implementa con feature flags/build variant, no como reescritura.

### Target Files to Create/Modify

#### Build, licencias y documentación

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `settings.gradle.kts` | Create | Gradle settings | Declara `:app`, el repositorio de Google, Maven Central y `https://maven.ghostscript.com` para MuPDF. |
| `build.gradle.kts` | Create | Gradle raíz | Declara los plugins de Android, Kotlin, Compose y serialización con `apply false`; mantiene el build raíz sin lógica. |
| `gradle.properties` | Create | Gradle config | AndroidX, JVM args, `nonTransitiveRClass` y estilo de Kotlin. |
| `gradle/libs.versions.toml` | Create | Version catalog | Fija las versiones exactas de Appendix C (Gradle, AGP, Kotlin, Compose BOM, coroutines, serialización, test) y MuPDF `1.28.5`; evita versiones dinámicas. |
| `gradlew` | Create | Gradle wrapper | Wrapper reproducible generado por Gradle; se commitea. |
| `gradlew.bat` | Create | Gradle wrapper | Wrapper para Windows; se commitea. |
| `gradle/wrapper/gradle-wrapper.properties` | Create | Gradle wrapper | Distribución y checksum del wrapper. |
| `gradle/wrapper/gradle-wrapper.jar` | Create | Gradle wrapper (binario) | Jar del wrapper; necesario para builds reproducibles. |
| `.gitignore` | Modify | Git config | Agrega `.kotlin/`, `.idea/`, `local.properties`, `build/`, APK/AAB, capturas y archivos de firma. |
| `.gitattributes` | Create | Git config | Normaliza LF y marca binarios (TTF, PDF, PNG, JAR) para evitar diffs corruptos. |
| `.editorconfig` | Create | Editor config | Indentación, charset UTF-8 y fin de línea para Kotlin, XML, Gradle y Markdown. |
| `LICENSE` | Modify | Legal | Verifica y actualiza el texto GNU AGPL-3.0 existente; obligatorio por MuPDF y por la licencia elegida. |
| `NOTICE` | Create | Legal | Copyright de MuPDF/Artifex, Noto Sans, AndroidX, Compose y Kotlin; enlaces a sus licencias. |
| `THIRD_PARTY_LICENSES.md` | Create | Legal | Detalle de dependencias, versiones, licencias y obligaciones de distribución. |
| `README.md` | Modify | Documentación | Estado del proyecto, hardware objetivo, build, tests, licencia AGPL y enlaces al brief y al diseño. |
| `CONTRIBUTING.md` | Create | Documentación | Cómo compilar, correr tests, estilo, límites de arquitectura y regla de licencia AGPL. |
| `docs/designs/openbook.md` | Modify | Documento de diseño | Este documento; se actualiza, no se crea. Es la fuente canónica para revisión e implementación. |
| `docs/designs/SITEMAP.md` | Modify | Índice de diseños | Actualiza el registro de `openbook.md` con fecha, autor, componentes y descripción. |
| `docs/measurements/phase0.md` | Create | Documentación de spike | Protocolo, comandos `adb`, tabla de resultados y plantilla de go/no-go de la Fase 0. |
| `.github/workflows/android.yml` | Create | CI | Checkout, JDK 17, Gradle cache, `lintDebug`, `testDebugUnitTest` y `assembleDebug`; sube reportes. |
| `scripts/phase0.ps1` | Create | Script de medición | Ejecuta el build debug, lanza el harness, recolecta `dumpsys meminfo`, `gfxinfo` y logcat, escribe resultados en `phase0.md` y falla si un umbral no se cumple. |
| `scripts/make_fixtures.ps1` | Create | Script de fixtures | Descarga Noto Sans, genera `sample.pdf`/`sample.png` y escribe `docs/measurements/fixtures.sha256`. |
| `docs/measurements/fixtures.sha256` | Create | Hashes | SHA-256 de las fuentes y fixtures binarios; se verifica en CI y en Fase 0. |

#### Configuración de la app

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/build.gradle.kts` | Create | Android build | `namespace` y `applicationId` `io.github.maxigp0.openbook`; compile/target 35; minSdk 26; Compose; ABI splits arm64/armv7; signingConfigs; Kover/JaCoCo; ktlint; R8; dependencias de MuPDF, Compose, coroutines, serialización y tests. |
| `app/proguard-rules.pro` | Create | R8 | Conserva clases y métodos nativos de `com.artifex.mupdf.fitz` y los serializers de Kotlin; evita romper el JNI. |
| `app/src/main/AndroidManifest.xml` | Create | Manifest | Sin permiso de INTERNET ni almacenamiento; `FileProvider`; `allowBackup=false`; `supportsRtl=false`; locale config; tema sin action bar; actividad principal. |

#### Recursos y assets

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/res/values/strings.xml` | Create | Strings EN | Todos los textos de UI en inglés; ninguna cadena hardcodeada en Kotlin. |
| `app/src/main/res/values-es/strings.xml` | Create | Strings ES | Traducción completa al español; mismas claves y plurals. |
| `app/src/main/res/values/themes.xml` | Create | Tema claro | Tema de ventana sin action bar, fondo y colores de sistema para el modo claro. |
| `app/src/main/res/values-night/themes.xml` | Create | Tema oscuro | Variante oscura del tema de ventana; el papel del canvas no se invierte. |
| `app/src/main/res/values/colors.xml` | Create | Colores | Colores de splash, icono y fondo de ventana. |
| `app/src/main/res/xml/file_paths.xml` | Create | FileProvider | Expone solo `exports/`, `backups/` y `diagnostics/` para compartir. |
| `app/src/main/res/xml/locales_config.xml` | Create | Locales | Declara `en` y `es` para el selector de idioma por app de Android 13+. |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | Create | Icono adaptativo | Icono de lanzador para API 26+. |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | Create | Icono adaptativo | Variante redonda del icono. |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | Create | Vector | Marca de OpenBook en primer plano. |
| `app/src/main/res/drawable/ic_launcher_background.xml` | Create | Vector | Fondo del icono adaptativo. |
| `app/src/main/res/drawable/ic_tool_pen.xml` | Create | Vector | Icono de bolígrafo para el tool dock. |
| `app/src/main/res/drawable/ic_tool_highlighter.xml` | Create | Vector | Icono de resaltador. |
| `app/src/main/res/drawable/ic_tool_eraser.xml` | Create | Vector | Icono de borrador de trazo. |
| `app/src/main/res/drawable/ic_tool_lasso.xml` | Create | Vector | Icono de lazo. |
| `app/src/main/res/drawable/ic_tool_shape.xml` | Create | Vector | Icono de figuras. |
| `app/src/main/res/drawable/ic_tool_hand.xml` | Create | Vector | Icono de herramienta mano. |
| `app/src/main/assets/fonts/NotoSans-Regular.ttf` | Create | Fuente (binario) | Noto Sans OFL 1.1 descargada de Google Fonts por `scripts/make_fixtures.ps1`; hash en `fixtures.sha256`. |
| `app/src/main/assets/fonts/NotoSans-Bold.ttf` | Create | Fuente (binario) | Variante bold de Noto Sans OFL 1.1, mismo origen y hash verificado. |
| `app/src/main/assets/licenses/OFL-NotoSans.txt` | Create | Licencia | Texto OFL 1.1 de Noto Sans. |
| `app/src/main/assets/licenses/AGPL-3.0.txt` | Create | Licencia | Copia de AGPL-3.0 para la pantalla About, disponible sin red. |

#### Shell de la app y navegación

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/OpenBookApplication.kt` | Create | Application | Crea el `AppContainer`, inicializa el crash marker, el logging y el observer de ciclo de vida; no usa `onDestroy` para durabilidad. |
| `app/src/main/java/io/github/maxigp0/openbook/MainActivity.kt` | Create | Activity | `ComponentActivity` con `setContent`; edge-to-edge; `dispatchTouchEvent` delegado en `RootInputGate`. |
| `app/src/main/java/io/github/maxigp0/openbook/AppContainer.kt` | Create | DI manual | Construye DB, asset store, PDF renderer, backup, settings, diagnóstico y dispatchers; evita un framework de DI. |
| `app/src/main/java/io/github/maxigp0/openbook/OpenBookApp.kt` | Create | Root composable | Aplica tema, navegación por estado y host de pantallas; usa navegación propia sin dependencia de Navigation Compose. |
| `app/src/main/java/io/github/maxigp0/openbook/navigation/AppRoute.kt` | Create | Navegación | Rutas selladas: Library, Editor, Settings, Diagnostics, Calibration, About, PageManager, Recovery. |
| `app/src/main/java/io/github/maxigp0/openbook/navigation/AppNavigator.kt` | Create | Navegación | Pila de rutas en estado; push/pop instantáneos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Theme.kt` | Create | Tema Compose | Material 3 con paleta fija; claro/oscuro solo en chrome; papel independiente. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Color.kt` | Create | Tema | Paleta de UI, papel, tinta y estados; sin colores dinámicos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Type.kt` | Create | Tema | Tipografía de UI; Noto Sans reservada para contenido. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Handedness.kt` | Create | Tema | Enum y `CompositionLocal` de lateralidad; no usa RTL. |

#### Dominio

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/Models.kt` | Create | Modelo | `Notebook`, `Page`, `Layer`, `Element` y subtipos, `PageSize`, `PaperTemplate`, `Transform`, `Tool`, `CalibrationRecord`, `PageAnchor`, `Selection`; sin dependencias Android. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/NotebookDocument.kt` | Create | Modelo | Agregado `NotebookDocument` con `pages`, `pageOrder` y `sentinel`; invariantes de orden e IDs. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/Selection.kt` | Create | Modelo | IDs seleccionados, bounds y transformación en curso; separa selección de documento. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/Commands.kt` | Create | Comandos | Interfaz `Command` y comandos de carpeta, cuaderno, página, capa, elemento, estilo y transformación; cada uno con `execute` y `undo`. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/CommandStack.kt` | Create | Undo/redo | Pila de 50 comandos en memoria; descarta el más viejo y no persiste entre reinicios. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/TransactionCommandExecutor.kt` | Create | Ejecución | Cola FIFO acotada a 64, un writer, deadline de commit p95 50 ms, backpressure y actualización del modelo; punto único de mutación. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/policy/Policies.kt` | Create | Políticas | `PalmPolicy`, `PageAppendPolicy`, `ShapeSnapPolicy` y `LayerScope`; reglas puras y testeables. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/port/Ports.kt` | Create | Puertos | `TransactionPort`, `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort`; mantienen el dominio sin Android. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/NotebookService.kt` | Create | Servicio | Crear/abrir/renombrar/borrar cuadernos y carpetas; orquesta comandos y consultas a través de puertos. |
| `app/src/main/java/io/github/maxigp0/openbook/app/service/ExportService.kt` | Create | Servicio de plataforma | Orquesta PNG/PDF y el `FileProvider`; procesa una página a la vez. |
| `app/src/main/java/io/github/maxigp0/openbook/app/service/BackupService.kt` | Create | Servicio de plataforma | Orquesta backup, dry-run de restore y migraciones; no mezcla exportación con backup. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/CalibrationService.kt` | Create | Servicio | Calcula estadísticas, sugiere umbrales y guarda el registro de calibración. |

#### Datos: SQLite, assets y backup

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/OpenBookDatabase.kt` | Create | SQLite | `SQLiteOpenHelper`, pragmas WAL/foreign keys, writer executor, apertura y cierre; punto único de acceso. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/Schema.kt` | Create | Esquema | DDL de tablas, columnas, índices y constantes; refleja Appendix A y `user_version=1`. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/Migrations.kt` | Create | Migraciones | Lista ordenada de migraciones, baseline v1 y migración v1→v2 (`notebooks.archived_at`); rechaza esquemas nuevos en escritura. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/LibraryDaos.kt` | Create | DAOs | Folders, notebooks, settings y meta; consultas de biblioteca y crash marker. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/PageDaos.kt` | Create | DAOs | Pages y layers; orden, plantilla, fondo PDF y capas. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/ElementDaos.kt` | Create | DAOs | Elements y draft_strokes; inserción, actualización, borrado, orden y CRC. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/AssetDaos.kt` | Create | DAOs | Assets, asset_refs y calibration; referencias y recolección de basura. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/EntityMappers.kt` | Create | Mapeo | Cursor ↔ modelo; centraliza el formato de style/transform/payload. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/TransactionRunner.kt` | Create | Transacciones | Ejecuta bloques en `beginTransaction`/`setTransactionSuccessful`; evita transacciones anidadas accidentales. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/AssetStore.kt` | Create | Assets | Importa streams, calcula SHA-256, escribe `files/assets/<prefijo>/<hash>`, resuelve rutas, GC y espacio libre. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/AssetHasher.kt` | Create | Hash | SHA-256 en streaming; no carga el PDF completo en memoria. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/ImageDecoder.kt` | Create | Imágenes | `inJustDecodeBounds` y decodificación subsampleada a 2x del tamaño de despliegue. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupManager.kt` | Create | Backup | Write barrier de DB/assets, checkpoint WAL, verifica `asset_refs`, empaqueta DB + assets, escribe manifiesto y finaliza atómicamente. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupManifest.kt` | Create | Manifiesto | Modelo serializable con versión, build, conteos, checksums y lista de assets. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupArchive.kt` | Create | ZIP | Lectura/escritura del `.openbook`, temp + fsync + rename; no escribe en el archivo final hasta validar. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/RestoreVerifier.kt` | Create | Verificación | Dry-run, checksums, conteos, detección de versión nueva, canonicalización de rutas, allowlist `library.db`/`assets/` y límites de tamaño/entradas del ZIP; produce resumen o discrepancias. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/Checksums.kt` | Create | Integridad | CRC32 por elemento y SHA-256 por archivo; reutilizado por backup y diagnóstico. |
| `app/src/main/java/io/github/maxigp0/openbook/data/settings/SettingsRepository.kt` | Create | Ajustes | Lateralidad, tema, idioma y última página; respaldado por la tabla `settings`. |
| `app/src/main/java/io/github/maxigp0/openbook/data/settings/CalibrationRepository.kt` | Create | Calibración | Guarda/lee el registro activo y el historial; reset y cambio de dispositivo. |

#### PDF con MuPDF

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/MuPdfDocument.kt` | Create | Wrapper PDF | Abre/cierra `com.artifex.mupdf.fitz.Document`, expone cantidad y tamaños de página; serializa el acceso. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/MuPdfPageRenderer.kt` | Create | Render PDF | Convierte `Page` a `Pixmap` y Bitmap a la escala pedida; maneja rotación y crop. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfBitmapCache.kt` | Create | Caché | Cuota de 12 MB dentro del tope global de 72 MB, con clave documento/página/escala/crop; cancelación y placeholder. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfPageKey.kt` | Create | Clave | Value object de la clave de caché; evita strings ambiguos. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfCrop.kt` | Create | Recorte | Rectángulo, rotación y página de origen; se guarda como referencia, no como bitmap. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfPageInfo.kt` | Create | Metadatos | Tamaño en puntos, rotación y cantidad de páginas; usado al importar. |
| `app/src/main/java/io/github/maxigp0/openbook/app/service/PdfImportService.kt` | Create | Importación | Copia el PDF al `AssetStore`, lee páginas y crea los comandos de inserción; nunca escribe el original. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfError.kt` | Create | Errores | Errores tipados de apertura/render; se muestran por página y se registran en diagnóstico. |

#### Render

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageCanvasView.kt` | Create | Custom View | Dibuja la cinta, recibe touch, maneja scroll/zoom sin fling y delega mutaciones al `EditorController`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRibbonLayout.kt` | Create | Layout | Calcula rectángulos, stride, páginas visibles ±1 y anclas; no materializa todas las páginas. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRenderer.kt` | Create | Render | Compone y dibuja active/live; delega below/above y fondo a `UnderlayRenderer`; reutilizable por exportación. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRenderCache.kt` | Create | Caché | Bitmaps below/active/above por página/versión, LRU de 72 MB (incluye PDF e imágenes) y evicción; mide `byteCount`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/UnderlayRenderer.kt` | Create | Render | Construye y dibuja below/above y fondo (plantilla, PDF o imagen); único dueño de esos cachés; invalida por versión. |
| `app/src/main/java/io/github/maxigp0/openbook/render/InkRenderer.kt` | Create | Tinta | Paths, suavizado, resaltador y trazo vivo; sin allocations en `onDraw`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/BitmapBudget.kt` | Create | Memoria | Presupuesto único de bitmaps de contenido (72 MB) con `tryReserve`, `release`, `trimTo` y `peakBytes`; lo consultan page cache, PDF e imágenes. |
| `app/src/main/java/io/github/maxigp0/openbook/render/DirtyRegion.kt` | Create | Invalidación | Región mínima a repintar; evita redibujar la página completa. |
| `app/src/main/java/io/github/maxigp0/openbook/render/SelectionOverlay.kt` | Create | Overlay | Lazo, bounds y manijas de mover/escalar/rotar; no se guarda en el documento. |
| `app/src/main/java/io/github/maxigp0/openbook/render/EditorController.kt` | Create | Interfaz | API canónica entre la View y el editor: herramienta, capa, comandos, página y selección. |
| `app/src/main/java/io/github/maxigp0/openbook/render/TextLayoutRenderer.kt` | Create | Texto | `StaticLayout` para cuadros de texto; fuente y métricas estables. |
| `app/src/main/java/io/github/maxigp0/openbook/render/ImageRenderer.kt` | Create | Imágenes | Dibuja imágenes con transformación y bitmap cacheado. |
| `app/src/main/java/io/github/maxigp0/openbook/render/ShapeRenderer.kt` | Create | Figuras | Dibuja línea, rectángulo, elipse, triángulo y flecha; comparte estilo con el trazo. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageThumbnailRenderer.kt` | Create | Miniaturas | Render pequeño para el gestor de páginas; caché y cancelación. |

#### Input y herramientas

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/PointerClassifier.kt` | Create | Clasificación | Lee size/major/minor/pressure/orden/movimiento; no depende de `TOOL_TYPE_STYLUS`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/PalmArbiter.kt` | Create | Máquina de estados | Arbitra palma vs lápiz y decide aceptar/rechazar; está diseñado para no bloquear un lápiz posterior, tasa medida en Fase 0 (§7). |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/GestureRouter.kt` | Create | Gestos | Prioriza trazo activo, navegación de dos contactos, herramienta y contactos inertes. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/ContactSample.kt` | Create | Datos | Muestra inmutable de contacto para calibración y logging; sin coordenadas de tinta. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/CalibrationProbeView.kt` | Create | View de prueba | Superficie efímera que muestra tamaños y decisiones en vivo; no escribe en cuadernos. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/ToolController.kt` | Create | Coordinación | Traduce eventos normalizados a acciones de la herramienta activa; no muta el documento. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/SelectionController.kt` | Create | Selección | Lazo, hit-test, transformaciones y handles; emite comandos compuestos. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/RootInputGate.kt` | Create | Input | Intercepta `dispatchTouchEvent` en la raíz; clasifica con `PalmArbiter` antes de Compose/canvas y evita que la palma active la UI. |
| `app/src/main/java/io/github/maxigp0/openbook/render/tools/DrawingTools.kt` | Create | Herramientas | Bolígrafo, resaltador y borrador; comparten captura de puntos y estilo. |
| `app/src/main/java/io/github/maxigp0/openbook/render/tools/TransformTools.kt` | Create | Herramientas | Lazo y transformación; mover, escalar, rotar, duplicar, borrar y recolorear. |
| `app/src/main/java/io/github/maxigp0/openbook/render/tools/InsertTools.kt` | Create | Herramientas | Figuras, texto, imagen y mano; creación y preview. |

#### UI: biblioteca, editor, ajustes y diagnóstico

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/ui/library/LibraryScreen.kt` | Create | Pantalla | Grilla de carpetas y cuadernos, estados vacíos, crear/renombrar/borrar; sin búsqueda en v1. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/library/LibraryViewModel.kt` | Create | ViewModel | Carga la biblioteca, expone estado y ejecuta comandos de carpeta/cuaderno. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/library/LibraryComponents.kt` | Create | Componentes | Cards, selector de color, diálogos de creación y edición; reutilizables. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorScreen.kt` | Create | Pantalla | Layout del editor: chrome, `AndroidView(PageCanvasView)`, overlays y diálogos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorViewModel.kt` | Create | ViewModel | Documento abierto, página actual, herramienta, capa, selección, undo/redo y estado de guardado. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorChrome.kt` | Create | Componentes | Barra superior, tool dock, panel de capas, indicador de herramienta/capa y contador de páginas. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/PageManagerScreen.kt` | Create | Pantalla | Grilla de miniaturas, mover arriba/abajo, insertar, duplicar, borrar y mover a página. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorControllerImpl.kt` | Create | Controller | Implementa `EditorController`; conecta render/input con comandos y ViewModel. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/TextEditorOverlay.kt` | Create | Overlay | `BasicTextField` para editar texto; muestra/oculta teclado; confirma o cancela. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorDialogs.kt` | Create | Diálogos | Importar PDF, tamaño de página, plantilla y exportar; overlays instantáneos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/ShareLauncher.kt` | Create | Share | Construye el Intent de compartir con `FileProvider`; permisos temporales. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/SettingsScreen.kt` | Create | Pantalla | Lateralidad, tema, idioma, calibración, diagnóstico y backup/restore. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/SettingsViewModel.kt` | Create | ViewModel | Lee/escribe ajustes y dispara backup/restore/calibración. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/CalibrationScreen.kt` | Create | Pantalla | Guía de calibración con `CalibrationProbeView`, histograma, umbrales y guardado. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/DiagnosticsScreen.kt` | Create | Pantalla | Build, dispositivo, RAM, esquema, estadísticas, umbrales, crash marker y exportar bundle. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/DiagnosticsViewModel.kt` | Create | ViewModel | Recolecta contadores, logs y calibración; genera el ZIP de diagnóstico. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/AboutScreen.kt` | Create | Pantalla | Versión, licencia AGPL, aviso de MuPDF, fuente tipográfica Noto Sans, enlace/oferta de código fuente y licencias de terceros. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/RecoveryScreen.kt` | Create | Pantalla | Aviso de recuperación con conteos, secuencia, drafts y acciones keep/discard. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/components/Components.kt` | Create | Componentes | ConfirmDialog, ColorSwatch, EmptyState, InstantOverlay y SectionHeader. |

#### Exportación, diagnóstico y utilidades

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/export/PngExporter.kt` | Create | Export PNG | Render a 200 DPI, capas visibles, texto rasterizado, PNG y archivo temporal. |
| `app/src/main/java/io/github/maxigp0/openbook/export/PdfExporter.kt` | Create | Export PDF | `PdfDocument` con páginas renderizadas; todas o seleccionadas; una sola vía. |
| `app/src/main/java/io/github/maxigp0/openbook/export/ExportPageRenderer.kt` | Create | Render export | Reutiliza `PageRenderer` a escala de exportación; no usa la caché de pantalla. |
| `app/src/main/java/io/github/maxigp0/openbook/export/ShareFileProvider.kt` | Create | Share | Resuelve URIs de `FileProvider` y permisos temporales. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/CrashMarker.kt` | Create | Recuperación | Marca `clean_exit`, detecta cierre sucio y expone el estado a la pantalla de recuperación. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/DiagnosticsLog.kt` | Create | Logs | Logs rotativos de 1–2 MB por cinco ejecuciones; sin tinta ni texto del PDF. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/Counters.kt` | Create | Métricas | Contactos, trazos renderizados/confirmados, latencia de commit, frames y fallos de append. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/SupportBundle.kt` | Create | Bundle | ZIP con manifiesto, logs, calibración, contadores y estado de esquema; exportación local. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/PerformanceMonitor.kt` | Create | Medición | Frame timing, PSS y tiempos de apertura; solo debug/diagnóstico. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/DiagnosticsModels.kt` | Create | Modelos | DTOs serializables del bundle y definición escrita de "trazo perdido". |
| `app/src/main/java/io/github/maxigp0/openbook/util/AppDispatchers.kt` | Create | Coroutines | Dispatchers inyectables (main/io/default) para tests. |
| `app/src/main/java/io/github/maxigp0/openbook/util/AtomicFile.kt` | Create | Archivos | Escritura temp + fsync + rename para backup/export. |
| `app/src/main/java/io/github/maxigp0/openbook/util/FileUtils.kt` | Create | Archivos | Rutas relativas, tamaños, borrado seguro y espacio libre. |
| `app/src/main/java/io/github/maxigp0/openbook/util/Json.kt` | Create | JSON | Configuración única de `kotlinx.serialization`; ignora campos desconocidos para forward compatibility. |
| `app/src/main/java/io/github/maxigp0/openbook/util/Time.kt` | Create | Tiempo | Timestamps y formato; inyectable para tests. |

#### Debug y spike de Fase 0

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/SpikeHarness.kt` | Create | Harness debug | Genera 10.000 trazos, 100 páginas, capas y PDFs sintéticos para medir render, memoria y persistencia. |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/SpikeActivity.kt` | Create | Activity debug | Lanza el harness y muestra tiempos/PSS; no se incluye en release. |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/PerformanceOverlay.kt` | Create | Overlay debug | Frame time, PSS y contadores en pantalla durante el spike. |
| `app/src/debug/AndroidManifest.xml` | Create | Manifest debug | Declara `SpikeActivity` solo en debug; no afecta release. |

#### Tests y fixtures

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/test/java/io/github/maxigp0/openbook/domain/CommandStackTest.kt` | Create | Unit test | Undo/redo, límite de 50, comandos compuestos y orden. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/PageOrderTest.kt` | Create | Unit test | Reordenar, insertar, borrar, duplicar y anclas por ID. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/PageAppendPolicyTest.kt` | Create | Unit test | Centinela: tinta, scroll deliberado, fling, debounce y una por gesto. |
| `app/src/test/java/io/github/maxigp0/openbook/render/input/PalmArbiterTest.kt` | Create | Unit test | Palma primero, lápiz primero, contactos simultáneos, ambiguos y toggle off. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/ShapeSnapPolicyTest.kt` | Create | Unit test | Ajuste de línea, rectángulo, elipse, triángulo y flecha; cancelación. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/TransformTest.kt` | Create | Unit test | Matrices de mover/escalar/rotar; hit-test y bounds. |
| `app/src/test/java/io/github/maxigp0/openbook/data/BackupManifestTest.kt` | Create | Unit test | Serialización, checksums, conteos y rechazo de versión nueva. |
| `app/src/test/java/io/github/maxigp0/openbook/data/SchemaMigrationTest.kt` | Create | Unit test | Migración v1→v2 simulada, unknown fields y forward refusal. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/CalibrationTest.kt` | Create | Unit test | Estadísticas, umbrales, gap y reset por cambio de dispositivo. |
| `app/src/test/java/io/github/maxigp0/openbook/TestFixtures.kt` | Create | Test infra | Builders de modelos, páginas, capas y comandos; compartido por unit tests. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/DatabaseTest.kt` | Create | Instrumented | Creación, WAL, transacciones, FK, reorder, CRC y recuperación de drafts. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/pdf/PdfRenderTest.kt` | Create | Instrumented | Abre el PDF fixture, renderiza páginas, crop y verifica dimensiones/píxeles. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/render/PageCanvasRenderTest.kt` | Create | Instrumented | Render de below/active/above/live, dirty region, capa intermedia y comparación de bitmap de exportación. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/render/InputGateTest.kt` | Create | Instrumented | Palma sobre toolbar, panel de capas y diálogos; verifica que `RootInputGate` los descarta. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/BackupRestoreTest.kt` | Create | Instrumented | Backup, verificación, restore en base limpia, ZIP hostil/path traversal, checksum mismatch, conservación de assets y kill durante backup/restore. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/CrashRecoveryTest.kt` | Create | Instrumented | Simula `clean_exit=0`, drafts, trazos en cola y aviso de recuperación; conserva/descarta. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/export/ExportTest.kt` | Create | Instrumented | PNG 200 DPI, PDF, capas ocultas excluidas y tamaño de archivo. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/TestDatabase.kt` | Create | Test infra | Base en memoria/archivo temporal y helpers de transacción. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/TestAssetStore.kt` | Create | Test infra | Assets temporales y hashes deterministas. |
| `app/src/test/java/io/github/maxigp0/openbook/TestDispatcherRule.kt` | Create | Test infra | Dispatcher de test para coroutines; se comparte con `androidTest` mediante copia mínima o módulo de test. |
| `app/src/androidTest/assets/fixtures/sample.pdf` | Create | Fixture (binario) | PDF de 4 páginas A4/Letter con rotaciones 0/90/180/270; generado por `scripts/make_fixtures.ps1`; hash en `fixtures.sha256`. |
| `app/src/androidTest/assets/fixtures/sample.png` | Create | Fixture (binario) | PNG 800×1280 con bloques rojo/azul/verde; generado por el script; hash en `fixtures.sha256`. |
| `app/src/test/resources/fixtures/backup_manifest.json` | Create | Fixture | Manifiesto de backup con checksums y conteos para tests de compatibilidad. |

## Appendix A: Data and Coordinate Contracts

### A.1 SQLite v1 DDL

```sql
PRAGMA foreign_keys = ON;

CREATE TABLE folders (
  id TEXT PRIMARY KEY NOT NULL,
  name TEXT NOT NULL,
  color INTEGER NOT NULL,
  position INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX idx_folders_position ON folders(position);

CREATE TABLE notebooks (
  id TEXT PRIMARY KEY NOT NULL,
  folder_id TEXT REFERENCES folders(id) ON DELETE SET NULL,
  title TEXT NOT NULL,
  color INTEGER NOT NULL,
  cover TEXT,
  position INTEGER NOT NULL,
  default_template TEXT NOT NULL,
  page_width_mm REAL NOT NULL,
  page_height_mm REAL NOT NULL,
  page_dpi INTEGER NOT NULL DEFAULT 72,
  orientation TEXT NOT NULL DEFAULT 'portrait',
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER
);
CREATE INDEX idx_notebooks_folder_position ON notebooks(folder_id, position);

CREATE TABLE assets (
  hash TEXT PRIMARY KEY NOT NULL,
  mime TEXT NOT NULL,
  byte_size INTEGER NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE pages (
  id TEXT PRIMARY KEY NOT NULL,
  notebook_id TEXT NOT NULL REFERENCES notebooks(id) ON DELETE CASCADE,
  position INTEGER NOT NULL,
  template TEXT NOT NULL,
  paper_color INTEGER NOT NULL,
  background_asset_id TEXT REFERENCES assets(hash) ON DELETE SET NULL,
  background_page_index INTEGER,
  background_crop TEXT,
  background_rotation INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  UNIQUE(notebook_id, position)
);

CREATE TABLE layers (
  id TEXT PRIMARY KEY NOT NULL,
  page_id TEXT NOT NULL REFERENCES pages(id) ON DELETE CASCADE,
  position INTEGER NOT NULL,
  name TEXT NOT NULL,
  visible INTEGER NOT NULL DEFAULT 1,
  opacity REAL NOT NULL DEFAULT 1.0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  UNIQUE(page_id, position)
);

CREATE TABLE elements (
  id TEXT PRIMARY KEY NOT NULL,
  page_id TEXT NOT NULL REFERENCES pages(id) ON DELETE CASCADE,
  layer_id TEXT NOT NULL REFERENCES layers(id) ON DELETE CASCADE,
  position INTEGER NOT NULL,
  type TEXT NOT NULL CHECK(type IN ('stroke','text','image','pdf_crop','shape')),
  style TEXT NOT NULL,
  transform TEXT NOT NULL,
  payload BLOB NOT NULL,
  payload_crc32 INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  UNIQUE(page_id, layer_id, position)
);
CREATE INDEX idx_elements_page ON elements(page_id);
CREATE INDEX idx_elements_page_layer_position ON elements(page_id, layer_id, position);

CREATE TABLE asset_refs (
  asset_hash TEXT NOT NULL REFERENCES assets(hash) ON DELETE CASCADE,
  owner_type TEXT NOT NULL,
  owner_id TEXT NOT NULL,
  PRIMARY KEY(asset_hash, owner_type, owner_id)
);
CREATE INDEX idx_asset_refs_owner ON asset_refs(owner_type, owner_id);

CREATE TABLE draft_strokes (
  id TEXT PRIMARY KEY NOT NULL,
  page_id TEXT NOT NULL REFERENCES pages(id) ON DELETE CASCADE,
  layer_id TEXT NOT NULL REFERENCES layers(id) ON DELETE CASCADE,
  points BLOB NOT NULL,
  style TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX idx_draft_strokes_page ON draft_strokes(page_id);

CREATE TABLE calibration (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  created_at INTEGER NOT NULL,
  device_model TEXT NOT NULL,
  pen_desc TEXT NOT NULL,
  sample_count INTEGER NOT NULL,
  min_size REAL NOT NULL,
  median_size REAL NOT NULL,
  p95_size REAL NOT NULL,
  max_size REAL NOT NULL,
  accept_threshold REAL NOT NULL,
  reject_threshold REAL NOT NULL,
  gap REAL NOT NULL,
  glove_mode INTEGER NOT NULL DEFAULT 0,
  app_build TEXT NOT NULL
);

CREATE TABLE settings (
  key TEXT PRIMARY KEY NOT NULL,
  value TEXT NOT NULL
);

CREATE TABLE meta (
  key TEXT PRIMARY KEY NOT NULL,
  value TEXT NOT NULL
);
```

`PRAGMA user_version = 1` y `meta['schema_version'] = '1'` en la creación. Migración v1→v2: `ALTER TABLE notebooks ADD COLUMN archived_at INTEGER; PRAGMA user_version = 2;` y `SchemaMigrationTest` verifica que la columna exista, que las filas viejas tengan `NULL` y que `user_version=2`.

### A.2 Kotlin model fields

```kotlin
data class Notebook(
    val id: NotebookId, val folderId: FolderId?, val title: String,
    val color: Int, val cover: String?, val position: Int,
    val defaultTemplate: PaperTemplate, val pageSize: PageSize,
    val createdAt: Long, val updatedAt: Long, val deletedAt: Long?
)
data class Page(
    val id: PageId, val notebookId: NotebookId, val position: Int,
    val template: PaperTemplate, val paperColor: Int,
    val background: PageBackground?, val createdAt: Long, val updatedAt: Long
)
data class PageBackground(
    val assetHash: AssetHash, val pageIndex: Int,
    val crop: PdfCrop?, val rotation: Int
)
data class Layer(
    val id: LayerId, val pageId: PageId, val position: Int,
    val name: String, val visible: Boolean, val opacity: Float,
    val createdAt: Long, val updatedAt: Long
)
data class Transform(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float)
data class PageSize(val widthMm: Float, val heightMm: Float, val dpi: Int, val orientation: Orientation)
data class PageAnchor(val pageId: PageId, val offsetPx: Float)
data class CalibrationRecord(
    val id: Long, val createdAt: Long, val deviceModel: String, val penDesc: String,
    val sampleCount: Int, val minSize: Float, val medianSize: Float, val p95Size: Float,
    val maxSize: Float, val acceptThreshold: Float, val rejectThreshold: Float,
    val gap: Float, val gloveMode: Boolean, val appBuild: String
)
data class NotebookDocument(
    val notebook: Notebook, val pages: Map<PageId, Page>,
    val pageOrder: List<PageId>, val sentinel: SentinelPage?
)
data class SentinelPage(val template: PaperTemplate, val paperColor: Int)
```

`Element` es sealed: `StrokeElement(id, pageId, layerId, position, style: StrokeStyle, transform, points: FloatArray, createdAt, updatedAt)`, `TextElement(..., text: String, style: TextStyle)`, `ImageElement(..., assetHash, crop: RectF?, style: ImageStyle)`, `PdfCropElement(..., assetHash, pageIndex, crop: PdfCrop, style: ImageStyle)`, `ShapeElement(..., shape: ShapeType, rect: RectF, style: ShapeStyle)`.

### A.3 JSON, payload and CRC

- `style` de trazo: `{"color":-16777216,"width":2.5,"alpha":255,"blend":"src_over"}`; resaltador: `blend:"multiply"`, `alpha:128`.
- `style` de texto: `{"font":"NotoSans-Regular","sizePt":11,"color":-16777216,"align":"left"}`.
- `style` de imagen/pdf_crop: `{"alpha":255}`; `shape`: `{"color":...,"width":2.0,"fill":null}`.
- `transform`: `[a,b,c,d,tx,ty]`; la matriz se compone como `M = T(tx,ty) * R(θ) * S(sx,sy)`; la rotación usa el centro del bounds del elemento; las coordenadas son de página.
- `payload` de stroke: `version:u8`, `pointCount:u32`, luego `x:float32,y:float32` little-endian; no hay presión.
- `payload` de text: JSON UTF-8 `{"text":"..."}`; image: `{"assetHash":"...","crop":[l,t,r,b]?}`; pdf_crop: `{"assetHash":"...","pageIndex":0,"crop":[l,t,r,b]}`; shape: `{"shape":"rect","rect":[l,t,r,b]}`.
- `payload_crc32` se calcula sobre los bytes UTF-8 de `type + style + transform` concatenados con `payload` en ese orden, usando CRC32 estándar.
- Manifiesto `.openbook`: `formatVersion`, `schemaVersion`, `appBuild`, `createdAt`, `notebooks[]`, `assets[{hash,mime,byteSize,sha256}]`, `counts{pages,elements,assets}`. `Json.kt` usa `ignoreUnknownKeys=true`, `encodeDefaults=true`.

### A.4 Coordinate systems

- **Página:** puntos de 1/72 de pulgada, origen arriba-izquierda, `x` a la derecha e `y` hacia abajo. A4 = 595.28×841.89 pt. `page_width_mm`/`page_height_mm` se convierten con `pt = mm * 72 / 25.4`; `page_dpi` queda en 72 como base de v1.
- **Pantalla:** `screen = (pagePoint - scrollOffset) * zoom * renderScale`; `renderScale = targetPx / pagePoints`; el zoom máximo es 4x y el re-render a 2x se activa por encima de 1.5x.
- **Exportación:** 200 DPI = `pagePoints * 200 / 72`; el render de exportación no usa la caché de pantalla.
- **PdfCrop:** rectángulo en puntos de página con origen arriba-izquierda, rotación normalizada a 0/90/180/270 y página de origen. Al importar desde MuPDF se convierte desde su origen bottom-left y se normaliza la rotación.
- **Hit-testing y bounds:** siempre en puntos de página; las transformaciones se invierten para probar el punto contra el elemento.

### A.5 Constants

| Constante | Valor |
| --- | --- |
| Hold-to-snap dwell | 450 ms |
| Centinela: visibilidad / dwell / debounce | 50% / 300 ms / 500 ms |
| Gap mínimo de calibración | 0.15 en tamaño normalizado |
| Fallback 5→3 capas | pico de página activa >42 MB o frame p95 >16.6 ms en 3 corridas |
| Cola del writer | 64 comandos |
| Deadline de commit | p95 50 ms |
| Zoom máximo | 4x |
| Umbral de re-render 2x | 1.5x |
| Asset path | `files/assets/<hash[0..2]>/<hash>` |

## Appendix B: Interface Contracts

### B.1 Command and executor

```kotlin
interface Command {
    val id: String
    suspend fun execute(tx: Transaction): Result<Unit>
    suspend fun undo(tx: Transaction): Result<Unit>
}
sealed interface SaveState {
    data object Saved : SaveState
    data class Pending(val count: Int) : SaveState
    data object Blocked : SaveState
}
interface CommandExecutor {
    val state: StateFlow<SaveState>
    suspend fun submit(command: Command): Result<Unit>
    suspend fun undo(): Result<Unit>
    suspend fun redo(): Result<Unit>
}
class TransactionCommandExecutor(
    private val writer: TransactionWriter,
    private val capacity: Int = 64,
    private val commitDeadlineMs: Long = 50
) : CommandExecutor {
    override val state: StateFlow<SaveState>
    override suspend fun submit(command: Command): Result<Unit>
    override suspend fun undo(): Result<Unit>
    override suspend fun redo(): Result<Unit>
}
```

Semántica: cola FIFO acotada a 64 para elementos finales; un solo writer; deadline de commit p95 50 ms; si la cola se llena, `Pending(64)` y backpressure visible sin descartar tinta; para `AddElement`, `submit` primero persiste un draft durable y devuelve, y el elemento final se encola; la UI no acepta el siguiente trazo hasta que el draft anterior esté commiteado; los drafts cubren todos los trazos aceptados; `undo`/`redo` solo sobre comandos ya ejecutados; un comando pendiente no se puede deshacer; si la transacción falla, rollback y `Result.failure`; los comandos son idempotentes por `id`; el orden de commits es el orden de `submit`.

### B.2 Editor controller

```kotlin
interface EditorController {
    fun setDocument(document: NotebookDocument)
    fun setTool(tool: Tool)
    fun setActiveLayer(layerId: LayerId)
    fun requestPage(pageId: PageId)
    suspend fun submit(command: Command): Result<Unit>
    val selection: StateFlow<Selection>
}
class EditorControllerImpl(...) : EditorController
```

`PageCanvasView` emite comandos a `EditorController`; `EditorControllerImpl` vive en `ui/editor` y conecta render/input con el `EditorViewModel`. `CanvasController` se elimina como nombre canónico.

### B.3 DAOs, container and view models

- DAOs: `suspend fun` con `Transaction` explícita; `FolderDao`, `NotebookDao`, `PageDao`, `LayerDao`, `ElementDao`, `AssetDao`, `DraftStrokeDao`, `CalibrationDao`, `SettingsDao`, `MetaDao`.
- `AppContainer`: `database`, `assetStore`, `pdfRenderer`, `backupManager`, `settingsRepository`, `calibrationRepository`, `commandExecutor`, `diagnostics`, `dispatchers`.
- ViewModels: `LibraryViewModel` (`LibraryUiState`), `EditorViewModel` (`EditorUiState`), `SettingsViewModel` (`SettingsUiState`), `DiagnosticsViewModel` (`DiagnosticsUiState`).
- Composables: `LibraryScreen(state, actions)`, `EditorScreen(state, actions)`, `SettingsScreen(state, actions)`, `CalibrationScreen(state, actions)`, `DiagnosticsScreen(state, actions)`, `AboutScreen(state)`, `RecoveryScreen(state, actions)`.

### B.4 Palm and page append

```kotlin
sealed interface PalmState { object Idle; object Pending; object Drawing; object Navigating; object Blocked }
class PalmArbiter {
    fun onTouch(event: MotionEvent): RoutingDecision
    fun sample(): ContactSample?
}
```
`RoutingDecision` es `Ui`, `Canvas`, `Discard` o `Navigate`. `RootInputGate` intercepta `dispatchTouchEvent` en la raíz y delega en `PalmArbiter`; la misma instancia se usa para canvas y chrome. `PageAppendPolicy.shouldPromote(visibleFraction, velocity, dwellMs): Boolean` devuelve true solo si `visibleFraction >= 0.5`, `velocity <= umbral` y `dwellMs >= 300`.

### B.5 Routes

```kotlin
sealed interface AppRoute {
    data object Library; data class Editor(val notebookId: NotebookId)
    data object Settings; data object Diagnostics; data object Calibration
    data object About; data class PageManager(val notebookId: NotebookId)
    data object Recovery
}
```

## Appendix C: Build, Test and Verification Contract

### C.1 Versions and toolchain

| Componente | Versión |
| --- | --- |
| JDK | 17 |
| Gradle | 8.11.1 |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.1.0 |
| Compose BOM | 2024.12.01 |
| Activity Compose | 1.9.3 |
| Lifecycle | 2.8.7 |
| Coroutines | 1.9.0 |
| Serialization | 1.7.3 |
| JUnit | 4.13.2 |
| AndroidX Test | 1.6.1 |
| Espresso | 3.6.1 |
| Kover | 0.8.3 |
| ktlint | 1.5.0 |
| Robolectric | 4.14.1 |
| compileSdk / targetSdk | 35 / 35 |
| minSdk | 26 |
| MuPDF `fitz` | 1.28.5 |

Cualquier cambio de versión se hace en `gradle/libs.versions.toml` y se re-ejecuta la Fase 1. El wrapper fija `distributionSha256Sum`.

### C.2 Signing, R8 and quality gates

- `keystore.properties` no se commitea; `app/build.gradle.kts` lee `storeFile`, `storePassword`, `keyAlias`, `keyPassword` y falla el release si faltan.
- R8: `-keep class com.artifex.mupdf.fitz.** { *; }`, `-keepclassmembers class com.artifex.mupdf.fitz.** { native <methods>; }`, reglas de `kotlinx.serialization` y `-dontwarn com.artifex.mupdf.fitz.**`.
- Cobertura: Kover o JaCoCo; tarea `koverXmlReport`/`jacocoTestReport`; 85% de líneas en `domain.command`, `domain.policy` y `data.db`.
- Formato: ktlint o Spotless; tarea `ktlintCheck`/`spotlessCheck`; se ejecuta en CI y en Fase 1.
- Lint: `lintDebug` sin errores; los warnings se justifican en el PR.

### C.3 Test dependencies

`testImplementation`: JUnit 4.13.2, Truth, `kotlinx-coroutines-test`, `turbine` (opcional), `app.cash.turbine`, Robolectric 4.14.1 para `SchemaMigrationTest`.
`androidTestImplementation`: AndroidX Test runner/rules, Espresso, `compose-ui-test-junit4`, `compose-ui-test-manifest`, `androidx.test:core-ktx`, `kotlinx-coroutines-test`.
`testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`.
`TestDispatcherRule` se mueve a `src/test` y se comparte con `src/androidTest` mediante un módulo de test o una copia mínima.

### C.4 Test cases

| Test | Setup | Acciones | Assertions |
| --- | --- | --- | --- |
| `CommandStackTest` | 51 comandos fake | submit, undo 50, redo | orden FIFO, límite 50, compuesto = 1 undo |
| `PageOrderTest` | `NotebookDocument` con 3 páginas | reorder, insert, delete, duplicate | `pageOrder` e IDs estables, ancla preservada |
| `PalmArbiterTest` | contactos sintéticos | palma primero, lápiz primero, ambiguo, toggle off | rol, no bloqueo, decisión esperada |
| `ShapeSnapPolicyTest` | puntos de línea/rect/elipse | hold 450 ms, mover, levantar | figura ajustada o cancelada |
| `DatabaseTest` | DB temporal | insert/reorder/delete, CRC, draft | WAL, FK, CRC, draft recuperable |
| `PdfRenderTest` | `sample.pdf` | abrir, renderizar 0/90/180/270, crop | dimensiones y píxeles esperados |
| `PageCanvasRenderTest` | 10k trazos, 5 capas | render below/active/above, capa intermedia | orden visual, golden diff <= 1% |
| `InputGateTest` | editor con toolbar | palma sobre toolbar, tap de dedo, dos dedos | palma descartada, tap y gestos normales pasan |
| `BackupRestoreTest` | notebook con assets y backup manipulado | backup, restore limpio, checksum mismatch, zip-slip, página oversized/DB inválida, kill | resumen, rechazo, rollback, sin pérdida |
| `CrashRecoveryTest` | `clean_exit=0`, drafts y trazos en cola | abrir, keep/discard | aviso, drafts parciales, sin pérdida confirmada |
| `ExportTest` | página con capas ocultas | PNG 200 DPI y PDF | dimensiones, capas visibles, tamaño |
| `SchemaMigrationTest` | DB v1 | migrar a v2 | `archived_at` existe, filas viejas NULL, `user_version=2` |
| `CalibrationTest` | muestras sintéticas | calcular, guardar, reset | min/mediana/p95/max, gap, reset |

### C.5 Fixtures

- `app/src/androidTest/assets/fixtures/sample.pdf`: 4 páginas A4/Letter, rotaciones 0/90/180/270; generado por `scripts/make_fixtures.ps1`; hash en `docs/measurements/fixtures.sha256`.
- `app/src/androidTest/assets/fixtures/sample.png`: 800×1280, bloques rojo/azul/verde; generado por el mismo script.
- `app/src/main/assets/fonts/NotoSans-Regular.ttf` y `Bold.ttf`: Google Fonts/Noto, OFL 1.1; hash en `docs/measurements/fixtures.sha256`.
- `scripts/make_fixtures.ps1` descarga Noto Sans, genera el PDF/PNG y escribe el archivo de hashes.

### C.6 Commands and artifacts

```text
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew ktlintCheck
./gradlew koverXmlReport
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
./gradlew bundleRelease
aapt dump permissions app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

Si ABI splits cambia el nombre del APK, `scripts/phase0.ps1` busca el primer `app-*-debug.apk` y falla si hay más de uno. La Fase 0 guarda PSS, frame times, latencia de commit y resultados en `docs/measurements/phase0.md`.

## Appendix D: Component-to-File Map

| Componente / clase | Archivo | Paquete |
| --- | --- | --- |
| `Notebook`, `Page`, `Layer`, `Element`, `Transform`, `PageSize`, `PaperTemplate`, `CalibrationRecord`, `PageAnchor`, `Selection` | `domain/model/Models.kt` | `domain.model` |
| `NotebookDocument`, `SentinelPage` | `domain/model/NotebookDocument.kt` | `domain.model` |
| `Command`, comandos concretos, `CompositeCommand` | `domain/command/Commands.kt` | `domain.command` |
| `CommandStack` | `domain/command/CommandStack.kt` | `domain.command` |
| `TransactionCommandExecutor` | `data/db/TransactionCommandExecutor.kt` | `data.db` |
| `PalmPolicy`, `PageAppendPolicy`, `ShapeSnapPolicy`, `LayerScope` | `domain/policy/Policies.kt` | `domain.policy` |
| `TransactionPort`, `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort` | `domain/port/Ports.kt` | `domain.port` |
| `NotebookService`, `CalibrationService` | `domain/service/` | `domain.service` |
| `ExportService`, `BackupService`, `PdfImportService` | `app/service/` | `app.service` |
| `OpenBookDatabase`, `Schema`, `Migrations`, `TransactionRunner` | `data/db/` | `data.db` |
| `LibraryDaos`, `PageDaos`, `ElementDaos`, `AssetDaos`, `EntityMappers` | `data/db/` | `data.db` |
| `AssetStore`, `AssetHasher`, `ImageDecoder` | `data/asset/` | `data.asset` |
| `BackupManager`, `BackupManifest`, `BackupArchive`, `RestoreVerifier`, `Checksums` | `data/backup/` | `data.backup` |
| `SettingsRepository`, `CalibrationRepository` | `data/settings/` | `data.settings` |
| `MuPdfDocument`, `MuPdfPageRenderer`, `PdfBitmapCache`, `PdfPageKey`, `PdfCrop`, `PdfPageInfo`, `PdfError` | `pdf/` | `pdf` |
| `PageCanvasView`, `PageRibbonLayout`, `PageRenderer`, `PageRenderCache`, `UnderlayRenderer`, `InkRenderer`, `DirtyRegion`, `SelectionOverlay`, `TextLayoutRenderer`, `ImageRenderer`, `ShapeRenderer`, `PageThumbnailRenderer`, `BitmapBudget` | `render/` | `render` |
| `EditorController` | `render/EditorController.kt` | `render` |
| `PointerClassifier`, `PalmArbiter`, `GestureRouter`, `ContactSample`, `CalibrationProbeView`, `ToolController`, `SelectionController`, `RootInputGate` | `render/input/` | `render.input` |
| `PenTool`, `HighlighterTool`, `EraserTool` | `render/tools/DrawingTools.kt` | `render.tools` |
| `LassoTool` | `render/tools/TransformTools.kt` | `render.tools` |
| `ShapeTool`, `TextTool`, `ImageTool`, `HandTool` | `render/tools/InsertTools.kt` | `render.tools` |
| `LibraryScreen`, `LibraryViewModel`, `LibraryComponents` | `ui/library/` | `ui.library` |
| `EditorScreen`, `EditorViewModel`, `EditorChrome`, `PageManagerScreen`, `EditorControllerImpl`, `TextEditorOverlay`, `EditorDialogs`, `ShareLauncher` | `ui/editor/` | `ui.editor` |
| `SettingsScreen`, `SettingsViewModel`, `CalibrationScreen`, `DiagnosticsScreen`, `DiagnosticsViewModel`, `AboutScreen`, `RecoveryScreen` | `ui/settings/` | `ui.settings` |
| `Components` | `ui/components/Components.kt` | `ui.components` |
| `Theme`, `Color`, `Type`, `Handedness` | `ui/theme/` | `ui.theme` |
| `PngExporter`, `PdfExporter`, `ExportPageRenderer`, `ShareFileProvider` | `export/` | `export` |
| `CrashMarker`, `DiagnosticsLog`, `Counters`, `SupportBundle`, `PerformanceMonitor`, `DiagnosticsModels` | `diag/` | `diag` |
| `OpenBookApplication`, `MainActivity`, `AppContainer`, `OpenBookApp`, `AppRoute`, `AppNavigator` | `app/` y `navigation/` | `app`, `navigation` |
| `AppDispatchers`, `AtomicFile`, `FileUtils`, `Json`, `Time` | `util/` | `util` |

### Verification Plan

- **Build:** `./gradlew assembleDebug`, `./gradlew assembleRelease` y `./gradlew bundleRelease`; la Fase 1 verifica el skeleton vacío antes de agregar dominio.
- **Unit tests:** `./gradlew testDebugUnitTest`; `./gradlew koverXmlReport` (o `jacocoTestReport`) con 85% de líneas en `domain.command`, `domain.policy` y `data.db`.
- **Lint y formato:** `./gradlew lintDebug` y `./gradlew ktlintCheck` (o `spotlessCheck`); sin errores de Android Lint ni de formato.
- **Instrumented tests:** `./gradlew connectedDebugAndroidTest` en la tablet objetivo; cubre SQLite, MuPDF, canvas, `InputGate`, migración v1→v2, backup/restore hostil y exportación.
- **Permisos:** `aapt dump permissions app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` no debe mostrar `android.permission.INTERNET` ni permisos de almacenamiento compartido; si el split cambia el nombre, `scripts/phase0.ps1` resuelve el APK.
- **Licencias:** `LICENSE` AGPL-3.0 presente; `NOTICE` y `THIRD_PARTY_LICENSES.md` incluyen MuPDF, Noto Sans, AndroidX, Compose y Kotlin; About muestra la fuente tipográfica Noto Sans y el enlace/oferta de código fuente AGPL.
- **Fase 0:** protocolo de `docs/measurements/phase0.md`; contacto de punta/palma, 10.000 trazos, 5 capas, PDF, 100 páginas, 60 s de escritura, 1.000 trazos con kills aleatorios, trazos en cola y drafts parciales, backup/restore, kill durante backup/restore y corpus hostil de PDF/ZIP con native crash. Pasa si se cumplen los presupuestos del Technical Plan §13, el pico de 72 MB de bitmaps de contenido (no PSS) y no se pierde ningún trazo confirmado; los drafts recuperados pueden ser parciales.
- **Manual:** escribir con la palma apoyada, calibrar, apagar/encender rechazo, importar PDF, recortar, reabrir, reordenar, exportar PNG/PDF, backup y restore en instalación limpia.
- **Release:** APK/AAB firmado con `keystore.properties`; R8 y splits por ABI; tamaño medido; sin INTERNET; enlace de código fuente en About; crash marker y recuperación probados en el dispositivo.

--------------------------------------------------------------------------------

*Drafted with EGM*
