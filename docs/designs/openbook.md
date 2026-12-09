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
  - [Technical Plan §14: Riesgos y mitigaciones](#14-riesgos-y-mitigaciones)
- [Alternatives Considered](#alternatives-considered)
- [Non-Functional Requirements](#non-functional-requirements)
- [Additional Resources](#additional-resources)
- [Future Improvements](#future-improvements)
- [Detailed Implementation Plan](#detailed-implementation-plan)
  - [Phased Execution](#phased-execution)
  - [Release Contract](#release-contract)
- [Appendix A: Data and Coordinate Contracts](#appendix-a-data-and-coordinate-contracts)
- [Appendix B: Interface Contracts](#appendix-b-interface-contracts)
- [Appendix C: Build, Test and Verification Contract](#appendix-c-build-test-and-verification-contract)
- [Appendix D: Component-to-File Map](#appendix-d-component-to-file-map)
- [Verification Plan](#verification-plan)

Las referencias `§n` sin prefijo apuntan al Technical Plan; las alternativas se citan como `ALT-n`.

--------------------------------------------------------------------------------

## Overview

OpenBook es una app Android nativa para tomar notas a mano en una tablet genérica de 10 pulgadas (800x1280, 4 GB de RAM, Android 15) con un lápiz capacitivo pasivo. Android reporta ese lápiz como un dedo: no hay presión, hover, botones ni borrador en el extremo. La app funciona sin nube, sin cuentas, sin permiso de internet y sin telemetría. No usa animaciones decorativas; el scroll y los cambios de estado de la interfaz son inmediatos.

El producto sigue la forma de Samsung Notes: carpetas y cuadernos con color, páginas fijas A4 o de tamaño elegido, plantillas rayada, cuadriculada y lisa, capas, bolígrafo, resaltador, borrador de trazo, lazo, cuadros de texto, imágenes y PDF anotables sin modificar el original. Las páginas se apilan verticalmente en una cinta continua: se prepara una página nueva del tipo elegido debajo de la última y las páginas se pueden reordenar. La exportación produce PNG por defecto; el PDF se arma desde las páginas renderizadas. El backup manual es un archivo aparte y verificable.

La revisión del concepto encontró que la idea es viable, pero no con sus supuestos actuales sin examinar. Las decisiones que dominan el diseño son: el rechazo de palma solo-software es una hipótesis sin medir; el documento debe ser vectorial con IDs estables, transacciones SQLite por trazo y checkpoint de drafts; el scroll infinito necesita una página centinela y virtualización; y cinco capas, cuadros de texto y rotación multiplican el costo y necesitan una arquitectura de render específica o un recorte por etapas.

## The Problem

Las apps de notas para Android que dependen de una cuenta o de la nube no encajan con este caso de uso. La app parte del supuesto de que las transiciones animadas y las dependencias de cuenta agregan costo en una tablet de 4 GB; no se midió una app específica. La tablet objetivo no tiene digitizador activo: el lápiz es capacitivo y el sistema lo trata como un dedo. Sin una capa de software, la palma apoyada dibuja trazos o bloquea la punta.

El problema central es de entrada, no de dibujo. La app solo puede usar tamaño de contacto, movimiento, orden de llegada y los ejes que reporte el panel. Un umbral único no alcanza: una palma que llega primero puede convertirse en el puntero activo y bloquear el lápiz; una palma que pasa el filtro puede dibujar un trazo largo. La propuesta es arbitrar contactos por rol y contexto, calibrar con el lápiz real y aceptar que la heurística puede fallar; por eso el deshacer inmediato y el interruptor de rechazo son parte del producto, no extras.

El segundo problema es el PDF. El usuario necesita importar hojas enteras, hojas seleccionadas o una parte de una hoja, y anotar encima sin que el archivo original cambie. OpenBook separa el PDF inmutable de la capa de anotaciones editable, y guarda los recortes como referencias a la página original más un rectángulo, no como bitmaps horneados.

El tercer problema es la organización y la expresión. El usuario quiere carpetas y cuadernos con color, páginas fijas con plantillas, capas, bolígrafo, resaltador, borrador de trazo, lazo con transformaciones, cuadros de texto, imágenes, figuras, exportación y backup. Todo debe funcionar sin conexión, en español e inglés, con modo claro/oscuro y diseño para zurdos. La solución propuesta es una app Kotlin nativa, con documento vectorial, transacciones SQLite por trazo, checkpoint de drafts, render de PDF en el dispositivo, virtualización de páginas, calibración de palma, backup verificable y diagnóstico local. Esta etapa produce el diseño; no escribe código de producción.

## Goals

1. **App nativa y local.** Kotlin sobre Android, sin permiso de internet, sin cuentas, sin nube y sin telemetría. Todos los datos viven en almacenamiento privado de la app y se exportan por un backup manual.
2. **Rendimiento medible en la tablet objetivo.** 60 fps al escribir y hacer scroll; `onDraw` de página por debajo de 8 ms p95; arranque en frío por debajo de 1 s p95; biblioteca interactiva por debajo de 1.5 s p95; primera página del cuaderno por debajo de 500 ms p95; página agregada por debajo de 100 ms p95; primer PDF por debajo de 1 s p95; presupuesto de bitmaps de contenido de 72 MB (incluye PDF e imágenes) + 20 MB transitorio de export/thumbnails (pico 92 MB de bitmaps; PSS aparte), con undo de 8–16 MB aparte. Las definiciones operacionales están en §6.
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
- **Durabilidad ante corte de energía:** `synchronous=NORMAL` cubre la muerte del proceso; un power loss puede perder la última transacción. Si se exige, se cambia a `FULL` y se mide en Fase 0.

## Open Questions

- **Viabilidad del rechazo de palma:** se mide con el lápiz real el 2026-12-09. Si las distribuciones de tamaño de punta y palma se solapan, el plan B es guante o cambio de tablet. Hasta entonces, el algoritmo del plan es una hipótesis.
- **Límite de capas:** cinco con fallback a tres; la decisión final depende del spike de Fase 0.
- **Recorte por rendimiento:** si el spike de Fase 0 o la Fase 5 de render no cumplen, el orden de recorte es rotación de lazo, rotación de cuadros de texto, capas adicionales, bajar zoom máximo, bajar render scale y aplicar un tope de tamaño de página.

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
* **Then**: El PDF original queda byte a byte intacto; las anotaciones siguen editables; el recorte es un `PdfCropElement` con referencia a la página y al rectángulo de origen; no se reescribe el PDF.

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
| Capas | 5 en la UI, formato/backup hasta 8, fallback 3 | Requiere cachés below/active/above; el fallback se decide en el spike; build recortado renderiza capas extra read-only |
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

- **`domain.model`**: `Folder`, `Notebook`, `Page`, `Layer`, `Element` (`StrokeElement`, `TextElement`, `ImageElement`, `PdfCropElement`, `ShapeElement`), `PageSize`, `PaperTemplate`, `Transform`, `PdfCrop`, `Tool`, `CalibrationRecord`, `CalibrationSample`, `ClassStats`, `ClassProtector`, `PageAnchor`, `NotebookDocument`, `SentinelPage`, `DraftStroke`, `PendingStroke`, `Selection`.
- **`domain.command`**: `Command`, `CompositeCommand`, `CommandStack`, y los comandos de página, capa, elemento, estilo y transformación. Cada comando conoce su `execute` y su `undo`.
- **`domain.policy`**: `PalmPolicy` (umbrales y decisiones), `PageAppendPolicy` (centinela), `ShapeSnapPolicy`, `LayerScope`.
- **`domain.port`**: `TransactionPort`, `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort`, `NotebookPort`, `CalibrationPort`.
- **`domain.service`**: `NotebookService`, `CalibrationService`; orquestan dominio puro a través de puertos.
- **`data.db`**: `OpenBookDatabase`, `Schema`, `Migrations`, DAOs, `TransactionRunner`, `TransactionCommandExecutor`. Dos carriles de writer (drafts y elementos); lecturas en `Dispatchers.IO`.
- **`data.asset`**: `AssetStore` con SHA-256, rutas `files/assets/<hash[0..2]>/<hash>`, `asset_refs` para todos los assets (incluido el fondo de página), recolección de basura con raíces en pages/elements/undo/drafts y comprobación de espacio libre.
- **`data.backup`**: `BackupManager`, `BackupManifest`, `BackupArchive`, `RestoreVerifier`, `Checksums`; exportación atómica, dry-run y migraciones.
- **`data.settings`**: `SettingsRepository`, `CalibrationRepository`; preferencias de lateralidad, tema, idioma, última página y calibración activa.
- **`render`**: `PageCanvasView`, `PageRibbonLayout`, `PageRenderer`, `PageRenderCache`, `UnderlayRenderer`, `InkRenderer`, `DirtyRegion`, `SelectionOverlay`, `TextLayoutRenderer`, `ImageRenderer`, `ShapeRenderer`, `PageThumbnailRenderer`, `BitmapBudget`, `EditorController`.
- **`render.input`**: `PointerClassifier`, `PalmArbiter`, `GestureRouter`, `ToolController`, `SelectionController`, `ContactSample`, `CalibrationProbeView`, `RootInputGate`.
- **`render.tools`**: `PenTool`, `HighlighterTool`, `EraserTool`, `LassoTool`, `ShapeTool`, `TextTool`, `ImageTool`, `HandTool`.
- **`pdf`**: `MuPdfDocument`, `MuPdfPageRenderer`, `PdfBitmapCache`, `PdfPageKey`, `PdfPageInfo`, `PdfError`; consume `PdfCrop` de `domain.model`.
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
| `pages` | `id` TEXT PK, `notebook_id`, `position`, `template`, `paper_color`, `background_asset_id`, `background_page_index`, `background_crop`, `background_rotation`, `created_at`, `updated_at`, `deleted_at` | Orden, plantilla, fondo PDF y tombstone |
| `layers` | `id` TEXT PK, `page_id`, `position`, `name`, `visible`, `opacity`, `created_at`, `updated_at`, `deleted_at` | Capas, orden y tombstone |
| `elements` | `id` TEXT PK, `page_id`, `layer_id`, `position`, `type`, `style` TEXT, `transform` TEXT, `payload` BLOB, `payload_crc32`, `created_at`, `updated_at`, `deleted_at` | Trazos, texto, imágenes, recortes, figuras y tombstone |
| `assets` | `hash` TEXT PK, `mime`, `byte_size`, `created_at` | PDFs e imágenes inmutables |
| `asset_refs` | `asset_hash`, `owner_type`, `owner_id`, PK compuesta | Referencias para recolección de basura |
| `draft_strokes` | `id` TEXT PK, `page_id`, `layer_id`, `sequence`, `position`, `transform`, `points` BLOB, `style` TEXT, `created_at`, `updated_at` | Checkpoint/orden del trazo pendiente |
| `calibration` | `id` INTEGER PK, `session_id`, `created_at`, `device_model`, `pen_desc`, `sample_count`, `class_stats` TEXT, `accept_threshold`, `reject_threshold`, `gap`, `glove_mode`, `app_build` | Resumen de calibración por clase/protector |
| `calibration_samples` | `id` INTEGER PK, `session_id`, `contact_class`, `size`, `major`, `minor`, `protector`, `timestamp` | Muestras crudas por clase y condición |
| `settings` | `key` TEXT PK, `value` TEXT | Lateralidad, tema, idioma, última página |
| `meta` | `key` TEXT PK, `value` TEXT | `schema_version`, `clean_exit`, `session_id`, `last_commit_seq` |

Reglas:

- IDs de texto UUID; el orden nunca se deduce de una posición temporal.
- `pages.position`, `layers.position` y `elements.position` son enteros con índice; reordenar usa una transacción en dos fases para evitar colisiones de unicidad.
- `elements.type` es `stroke`, `text`, `image`, `pdf_crop` o `shape`. `style` es JSON; `transform` es una matriz de 6 números; `payload` es binario para trazos y JSON para el resto.
- Los trazos guardan puntos en coordenadas de página, no en píxeles de pantalla. La presión no se guarda porque no existe.
- `payload_crc32` detecta corrupción localizada por elemento.
- `asset_refs` es la única fuente de referencias: el fondo de página se registra con `owner_type='page_background'`; el GC deriva raíces de pages, elements, undo/redo, drafts y filas tombstoned; `DeletePage`/`DeleteLayer` usan `deleted_at` y se purgan al salir del horizonte de 50 comandos. La FK `pages.background_asset_id` es solo integridad; el GC usa `asset_refs`.
- `PRAGMA journal_mode=WAL`, `foreign_keys=ON`, `synchronous=NORMAL`, `busy_timeout=5000`. `synchronous=NORMAL` protege contra la muerte del proceso; un power loss puede perder la última transacción y queda fuera de la garantía de v1. Si se exige durabilidad ante power loss, se cambia a `FULL` y se mide en Fase 0 (ver §15).
- Dos carriles en el writer: drafts input-blocking y promociones de elementos en lote; las lecturas no bloquean al writer.
- `meta.clean_exit` se pone en `0` al arrancar y en `1` cuando no hay escrituras pendientes ni trazo activo al pasar a segundo plano. No se usa `onDestroy` como garantía.

El DDL completo, los campos Kotlin, los esquemas JSON, las coordenadas y las constantes normativas están en Appendix A. Esta sección es el resumen de intención, no la fuente de implementación.

### 5. Durabilidad, recuperación y backup

- **Commit por trazo:** al levantar el lápiz se escribe primero una fila durable en `draft_strokes` y luego se encola el `AddElement` que la promueve a elemento. La UI acepta el siguiente trazo cuando el draft está commiteado; la cola de elementos finales puede tener varios. El writer tiene dos carriles: drafts input-blocking primero y promociones de elementos en lote acotado después. **Definición de trazo confirmado:** un trazo está confirmado cuando la transacción SQLite que inserta el elemento commitea; un trazo con draft durable pero sin elemento es recuperable, no confirmado. Tras un crash se recuperan todos los drafts promovibles, no solo el último; los drafts pueden ser parciales. **Garantía:** ningún trazo confirmado se pierde ante muerte del proceso y todo trazo aceptado tiene draft durable o elemento confirmado; un power loss puede perder la última transacción y queda fuera de la garantía de v1.
- **Checkpoint del trazo en curso:** cada 500 ms o 64 puntos se actualiza `draft_strokes` con los puntos acumulados. Al confirmar el trazo se borra el draft y se inserta el elemento en la misma transacción.
- **Recuperación:** al abrir, SQLite reproduce el WAL. Si `clean_exit=0`, se ejecuta `PRAGMA quick_check` y se leen los drafts. El aviso muestra cuaderno, páginas, trazos confirmados, drafts, secuencia y timestamp. El usuario elige conservar los drafts (se promueven a elementos en orden de `sequence`, asignando `position` atómicamente) o descartarlos. El resultado se registra en diagnóstico. La recuperación no reproduce comandos: SQLite reproduce el WAL y la app promueve o descarta `draft_strokes` sobre elementos confirmados.
- **Backup:** `BackupManager` adquiere un `writeBarrier` que bloquea el writer de SQLite y las importaciones/GC de `AssetStore`; el editor muestra progreso y queda en solo lectura; si el usuario intenta escribir, la escritura se rechaza con "backup en curso" y no se encola; al terminar vuelve a editable; verifica que cada `asset_refs` tenga su archivo y checksum; ejecuta `wal_checkpoint(FULL)`; copia `library.db` (sin `-wal`/`-shm`) y `files/assets/` a un ZIP temporal con `manifest.json` (versión de esquema, build, conteos, checksums); hace `fsync` y renombra atómicamente. Un backup de versión mayor se rechaza; uno menor pasa por migraciones.
- **Restore:** adquiere un `writeBarrier` de restore que bloquea DB, `AssetStore`, imports/exports y render de fondo; verifica el ZIP en staging, canonicaliza rutas y aplica allowlist `library.db` + `assets/`; valida semánticamente la DB restaurada (topes de página/elementos/capas, crop y refs) antes de mover; verifica espacio libre para staging + copia pre-restore + margen; crea una copia pre-restore que es la única fuente de rollback; cierra DB, documentos MuPDF y cachés; escribe `restore.marker` con fase (`staging_verified`, `old_moved`, `new_moved`), rutas y timestamp, con fsync antes de cada move; mueve DB/assets actuales a su lugar; mueve staging a su lugar; reabre y verifica. Si falla, hace rollback desde la copia. Al arrancar, si `restore.marker` existe, completa o revierte. La app vieja rechaza el esquema nuevo en cualquier modo; muestra un mensaje que dirige a la versión nueva o a un backup compatible; no exporta el esquema nuevo; no se promete downgrade de APK.
- **Corrupción:** `quick_check` en recuperación; CRC por elemento; escalera de degradación: abrir en solo lectura, saltar la página fallida e informar, abrir drafts para salvataje, exportar lo que parseó. Nunca se reescribe en silencio un cuaderno que no parsea.
- **Migraciones:** `schema_version` en `meta` y `PRAGMA user_version`; lista de migraciones; copia previa a migrar; verificación de conteos; log de migración en diagnóstico. La app vieja rechaza el esquema nuevo en cualquier modo y dirige a la versión nueva o a un backup compatible. No se promete downgrade de APK.

### 6. Render, memoria y páginas

`PageCanvasView` es una `View` hardware-acelerada dentro de `AndroidView`. `PageRibbonLayout` calcula los rectángulos de las páginas visibles a partir del tamaño físico, el zoom y el offset. Solo se materializan la página visible y un vecino a cada lado; el resto son metadatos.

Cada página visible usa tres cachés y un trazo vivo:

- **`below`:** fondo (plantilla, PDF o imagen) más las capas visibles por debajo de la capa activa, ya compuestas.
- **`active`:** los elementos ya terminados de la capa activa, dibujados una vez.
- **`above`:** las capas visibles por encima de la capa activa, ya compuestas.
- **Trazo vivo:** solo el trazo en curso se redibuja por frame.

Se dibujan en orden `below` → `active` → `above`, con un `PendingStroke` por encima de `active` hasta su promoción. El resaltador se dibuja en el orden de su elemento: si queda debajo de tinta posterior, se precompone en `below`; si está en la capa activa, se dibuja en una pasada multiply transitoria con `saveLayer` acotado por el pool transitorio de 20 MB, sin caché permanente. Al levantar el lápiz, el trazo pasa a `active` como pendiente y se escribe el draft durable; se confirma cuando commitea `AddElement`, momento en que se pliega en `active` y se quita el overlay. Si el commit falla, se quita el overlay y se reporta error. Al cambiar de capa activa se reconstruyen los tres cachés; `active` solo se reutiliza si se reselecciona la misma capa. Al cambiar visibilidad, orden u opacidad se reconstruyen los cachés afectados; la opacidad se aplica a la capa compuesta, no por elemento. Al editar o borrar un elemento, se invalida la región afectada o se reconstruye la página si la operación es masiva.

Reglas de rendimiento:

- `onDraw` no asigna objetos; `Paint`, `Path`, `Rect` y buffers se reutilizan.
- El trazo en vivo invalida solo su `DirtyRegion`; se usa `postInvalidateOnAnimation` únicamente mientras el puntero está abajo.
- No se usa `saveLayer` en el camino del trazo de tinta; el resaltador se dibuja en una capa multiply separada después de `below`/`active`, con `saveLayer` permitido solo para lotes de resaltador y con presupuesto; el export usa el mismo pipeline.
- Sin fling, sin zoom animado y sin transiciones decorativas. El scroll sigue a los dedos; el zoom se aplica en el frame siguiente.
- El caché de páginas es un `LruCache<PageId, PageRenderCache>` bajo `BitmapBudget` (72 MB de contenido); no incluye PDF ni imágenes; `sizeOf` suma `byteCount` de los bitmaps. Se evicta por página completa.
- El caché de PDF comparte el tope de 72 MB, con cuota de 12 MB y clave `(assetHash, pageIndex, scale, crop)`.
- Las imágenes importadas se decodifican subsampleadas a un máximo de 2x su tamaño de despliegue; su bitmap decodificado también vive en un LRU.
- El zoom máximo de v1 es 2x (recorte aprobado tras la compuerta 0A). La página se renderiza a `renderScale=75%` a 1x (600×849) para lectura normal y se re-renderiza a 2x cuando el zoom supera 1.5x; a 2x solo la página activa retiene los tres cachés, y los vecinos se aplanan a 75%. Solo una página de alta resolución se retiene por vez.
- El estado idle no tiene draw calls ni loop de `Choreographer`.

Presupuesto de memoria:

| Elemento | Presupuesto |
| --- | --- |
| `below` + `active` + `above` de la página activa a 2x | hasta 42 MB |
| Páginas vecinas aplanadas a 1x (75%) | hasta 8 MB |
| Caché PDF | 12 MB |
| Imágenes decodificadas | 6 MB |
| **Total de bitmaps de contenido (incluye PDF e imágenes)** | **72 MB** |
| Undo en memoria (aparte, no es bitmap) | 8–16 MB |
| Transitorio export/thumbnails/highlighter (fuera del contenido) | 20 MB |
| Pico de proceso objetivo | 92 MB de bitmaps; PSS se mide aparte |

**Tope de página:** la fila de 42 MB se deriva de A4 a 2x (1600×2263 px, ARGB_8888, ~13.8 MiB por caché). El máximo de página a 2x es 3.6 MP (A4 a 2x); una página custom mayor baja el render scale o se tilea. Con `renderScale=75%` a 1x cada caché es 600×849 (~2.0 MB); la fila de 42 MB solo aplica al re-render 2x de la página activa. Las filas de contenido suman 68 MB; los 4 MB restantes son slack para picos transitorios. `BitmapBudget` tiene un pool de contenido de 72 MB y un pool transitorio de 20 MB (export A4 200 DPI ~15.5 MB, thumbnails 4 MB y highlighter multiply acotado); export/thumbnail/highlighter reservan el transitorio y lo liberan al terminar. Pico de proceso objetivo: 92 MB de bitmaps; el PSS se mide aparte.

**Definiciones de medición:** cold start = inicio del proceso a primer frame de Library, p95 de 20 arranques en frío, 100 cuadernos; library interactive = primer frame a respuesta al touch, p95; notebook first page = tap a primer frame de la página, p95; page draw = tiempo de `onDraw` p95 durante un trazo activo con 10.000 trazos, 5 capas y PDF, frame total <16.6 ms; first PDF = tap a primer fondo PDF visible, p95, una página (0B); 60 fps = frame time p95 durante 60 s de escritura/scroll con el fixture. El spike mide cold start, scroll y export/restore además de los valores ya listados. `UnderlayRenderer` es el único que construye y dibuja `below`/`above` y el fondo; `PageRenderer` compone y dibuja `active`/live; `PageRenderCache` posee los bitmaps y `BitmapBudget` impone el tope de 72 MB de contenido + 20 MB transitorio.

**Resultado 0A (2026-12-09, IT-801B, 800×1280, 4 GB):** con 5 capas y `renderScale=75%`, escritura y scroll dieron frame p95 22 ms (p90 16 ms), `onDraw` p95 1.5–2.0 ms, commit 5.6 ms y primera tinta 2.0 ms; el pico de contenido fue 35 MB y el stress de 72+20 MB pasó. Con 5 capas al 100% el scroll subió a 61 ms p95; con 3 capas al 100% quedó en 26 ms pero el pico de contenido subió a 62 MB. El rebuild completo de página midió 55–95 ms y se ejecuta en background; el objetivo de 16.6 ms solo aplica al trabajo del hilo de UI (`onDraw`). El cold start del harness fue 1.33–1.49 s e incluye ~250 ms de generación sintética y la barra de debug; se re-mide en el shell de Fase 1.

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
- El interruptor de rechazo apagado desactiva el filtro de tamaño: un contacto dibuja, dos navegan. Es el modo de diagnóstico y de guante; se limita al canvas, y los taps del chrome pasan normalmente sin dibujar.

Calibración: pantalla dedicada con un `View` de prueba que muestra en vivo tamaño, `major`, `minor`, cantidad de contactos y la decisión. Guía al usuario a dibujar con la punta, tocar con el dedo, apoyar la palma y repetir con y sin protector. Guarda una distribución por clase (`pen_tip`, `finger`, `palm`, `palm_edge`) y por condición de protector, con conteo, min/mediana/p95/max; sugiere umbrales con una brecha. El usuario puede ajustar los umbrales, resetear y recalibrar. El registro viaja en el bundle de diagnóstico.

Registro de decisiones: timestamp, tamaños reportados, decisión, umbral vigente y zona gruesa de la página. Nunca se guardan coordenadas de tinta, paths, bitmaps ni texto del PDF.

**Protocolo de medición:** se prueban cinco condiciones (solo lápiz, solo palma, mixto, borde de pantalla, con/sin protector). Para el 99% de primer contacto se usan al menos 300 intentos por condición; cero fallos en 300 da un lower bound de 99% (95% CI aproximado 98.8–100). "Intento de lápiz" = contacto con movimiento mayor al slop; "primer contacto" = primer pointer down; éxito = el trazo empieza sin reintento. "Marca de palma" = trazo confirmado cuyo contacto de origen tiene etiqueta ground-truth palma (falso aceptado), con denominador de minutos de escritura activa; un contacto clasificado como palma no produce trazo. La tasa temporal se mide en varias sesiones de 60–120 minutos, no en una sola de 10, y se reporta con cota superior o intervalo. Se registran falsos aceptados, falsos rechazados y latencia de primera tinta p50/p95 desde `ACTION_DOWN`. El trazo provisional se dibuja desde el down y se descarta antes del commit si el veredicto es palma; el backfill no puede agregar latencia visible.

**Compuerta raíz:** `RootInputGate` intercepta `dispatchTouchEvent` en la raíz de la actividad antes de Compose y del canvas. Hace hit-test de chrome vs canvas: en chrome deja pasar taps pequeños/cortos y rechaza solo contactos grandes/ambiguos o con trazo activo; en canvas aplica las reglas de palma. Hace bypass cuando `AccessibilityManager.isTouchExplorationEnabled` o switch access está activo, y deja pasar gestos del sistema. Mientras hay un trazo activo, un contacto de palma no puede activar toolbar, panel de capas ni diálogos. El modo sin rechazo se limita al canvas; en el chrome los taps de dedo/guante pasan normalmente y no dibujan. La compuerta se prueba con palma sobre la toolbar, tap de dedo en un botón, dos dedos en Library y TalkBack.

### 8. Comandos, herramientas y selección

`CommandStack` guarda hasta 50 comandos en memoria. Cada comando se ejecuta en una transacción y actualiza el modelo en memoria; `undo` aplica la operación inversa y `redo` la vuelve a ejecutar. Las acciones compuestas (mover un lazo con varios elementos, insertar páginas, snap de figura) son un solo comando. El undo pinnea los assets referenciados por los comandos en el stack; `DeletePage`/`DeleteLayer` no liberan assets hasta que el comando salga del stack o se purgue el tombstone.

Herramientas:

- **Bolígrafo:** acumula puntos con distancia mínima; ancho fijo; sin presión. El trazo se suaviza al dibujar con curvas cuadráticas, pero se guardan los puntos crudos.
- **Resaltador:** mismo trazado con alpha 128 y blend `multiply`; ancho mayor; se dibuja en el orden de su elemento. Si queda debajo de tinta posterior se precompone en `below`; si está en la capa activa, usa una pasada multiply transitoria con `saveLayer` acotado por el pool de 20 MB. El export usa el mismo pipeline.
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
- Se promueve cuando recibe el primer trazo u objeto, o cuando el usuario la revela con un scroll deliberado: el gesto termina, `velocity ≤ 0.5 * minFlingVelocity` (umbral inyectado por la UI), al menos 50% de la centinela está visible y se mantiene 300 ms. Como máximo se promueve una página por gesto; hay debounce de 500 ms.
- La promoción es síncrona antes de escribir el primer draft/checkpoint: la página y la capa existen antes de la fila de `draft_strokes`.
- Un arrastre rápido no promueve. El botón "Agregar página" promueve de inmediato.
- La promoción por scroll de una página vacía es deshacible; una vez con contenido, undo no la elimina automáticamente, o pide confirmación y mueve el contenido. Una página con contenido nunca se borra automáticamente; el borrado de páginas vacías es explícito.
- La centinela no cuenta en el total, no se exporta y no aparece en el gestor hasta materializarse.

El gestor de páginas es una pantalla/overlay Compose con `LazyVerticalGrid` de miniaturas, número de página, plantilla y fondo PDF visibles. Acciones: mover arriba/abajo, arrastrar opcional, insertar, duplicar, borrar con confirmación, selección múltiple y "mover a página". Todas las operaciones son deshacibles. Al reordenar se conserva el ancla por `PageAnchor(pageId, offset)`. El borrado de páginas/capas conserva los assets referenciados hasta que el undo expire.

### 10. Pipeline PDF con MuPDF

Dependencia: `com.artifex.mupdf:fitz:1.28.5` desde `https://maven.ghostscript.com`, licencia AGPL-3.0. La app incluye `LICENSE` AGPL-3.0, el aviso de MuPDF y una oferta de código fuente. No se agregan Play Services, Crashlytics, ads ni librerías propietarias.

- **Importación:** `OpenDocument` con MIME `application/pdf`; se copia el stream al `AssetStore` calculando SHA-256; el original no se toca. Se abre el documento con MuPDF, se leen cantidad y tamaños de página, y se insertan las páginas seleccionadas como fondos (`background_asset_id`, `background_page_index`, crop y rotación). `PdfImportService` rechaza >500 páginas o una página >3.6 MP/5000 pt antes de crear filas; si se importa un subconjunto, se pide confirmación explícita, nunca truncamiento silencioso.
- **Render:** `MuPdfPageRenderer` usa `Document`, `Page` y `Pixmap` de MuPDF. Serializa el acceso por documento porque MuPDF no es thread-safe. Renderiza en un ejecutor de fondo, una página a la vez por documento, con cancelación al reciclar la vista. Clampa el render scale al presupuesto de píxeles y devuelve un `PdfError` tipado si la página no es soportada.
- **Caché:** `PdfBitmapCache` con clave `(assetHash, pageIndex, scale, crop)`, cuota de 12 MB dentro del tope global de 72 MB. Se empieza a 1x; 2x solo para zoom o recorte acotado y se trata como transitorio: se usa para el frame y se libera; solo 1x se cachea en la cuota. Mientras no hay bitmap se dibuja la plantilla.
- **Recorte:** se renderiza la página a 2x del ancho de despliegue, se recorta el rectángulo y se guarda como `PdfCropElement` con `PdfCrop` de dominio (asset, página y rectángulo). Para exportar se vuelve a renderizar a la resolución de salida, así que la calidad no queda congelada.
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
- **Backup:** archivo `.openbook` (ZIP) con `manifest.json`, `library.db` checkpointed y `assets/`; manifiesto con versión, build, conteos, checksums y lista de assets; `writeBarrier` de DB/assets/imports/exports/render, verificación de `asset_refs`, escritura temporal, `fsync`, rename atómico; restauración en staging con `restore.marker`, allowlist de rutas y dry-run; migraciones; rechazo de versiones nuevas.
- **Diagnóstico:** logs rotativos de 1–2 MB en las últimas cinco ejecuciones; crash marker; contadores de contactos recibidos, trazos renderizados, trazos confirmados, latencia de commit, frames fuera de presupuesto, fallos de append y operaciones de página; registro de calibración; definición escrita de "trazo perdido". **Trazo perdido:** un trazo terminado que no puede recuperarse ni como elemento confirmado ni como draft promovible; un trazo en `draft_strokes` no es un trazo perdido, es un trazo no confirmado recuperable, posiblemente parcial. El bundle se exporta a un ZIP local, sin tinta ni texto del PDF.
- **Privacidad:** sin permiso de INTERNET; datos en almacenamiento privado; sin telemetría; el diagnóstico es iniciado por el usuario.
- **Corrupción:** `quick_check`, CRC por elemento y escalera de salvataje; log de página, registro y etapa.

### 13. Requisitos no funcionales

- **Rendimiento:** 60 fps al escribir y hacer scroll (objetivo; en IT-801B la compuerta 0A midió p95 22 ms y p90 16 ms con 5 capas y `renderScale=75%`, aceptado como límite de v1); `onDraw` p95 por debajo de 8 ms; arranque en frío p95 por debajo de 1 s; biblioteca p95 por debajo de 1.5 s; primera página p95 por debajo de 500 ms; append p95 por debajo de 100 ms; primer PDF p95 por debajo de 1 s; commit de draft p95 por debajo de 50 ms; drenaje de elementos 64 comandos en ≤2 s; export A4 200 DPI p95 ≤2 s; restore de backup 100 MB p95 ≤10 s; reconstrucción de below/above en el hilo de UI p95 ≤16.6 ms con 10.000 trazos y 5 capas; el rebuild completo de una página se hace en background y en IT-801B midió 55–95 ms (objetivo de fondo ≤100 ms hasta que Fase 5 evalúe tiles o paths cacheados). Se miden con `FrameMetrics`, `Choreographer`, PSS y tiempos de apertura; el spike mide cold start, scroll y export/restore. Las definiciones operacionales están en §6.
- **Memoria:** 72 MB de bitmaps de contenido (incluye PDF e imágenes) + 20 MB transitorio de export/thumbnails; pico objetivo 92 MB de bitmaps, PSS medido aparte; undo de 8–16 MB aparte; LRU y evicción por página; sin `largeHeap`.
- **Almacenamiento:** assets por hash y refcount; recolección de basura con raíces en pages/elements/undo/drafts; chequeo de espacio libre antes de importar y exportar; backup con espacio para payload más 10% y piso de 500 MB; restore exige espacio para staging + copia pre-restore + margen; `writeBarrier` de DB/assets/imports/exports/render y restauración en staging con rollback.
- **Seguridad:** sin red; sin secretos; sin permisos de almacenamiento compartido; archivos privados; el PDF original queda fuera del alcance de escritura. **Entradas no confiables:** PDFs, imágenes y backups se tratan como datos hostiles. Límites: máximo de páginas y dimensiones de página; máximo de píxeles de imagen; máximo de entradas y tamaño descomprimido del ZIP; decodificación con bounds primero; canonicalización de rutas y allowlist `library.db`/`assets/`; verificación de tamaño y checksums antes de extraer. Topes numéricos: 500 páginas por PDF; página ≤3.6 MP a 2x (A4 2x 1600×2263) o 5000×5000 pt de documento; 50.000 elementos por página; 8 capas por página; 100.000 puntos por trazo; 10.000 caracteres por texto; 10.000 entradas y 2 GB descomprimidos por ZIP; 500 MB por asset; 40 MP por imagen. El parseo de MuPDF se considera superficie de crash nativo; se evalúa aislarlo en un proceso separado. El backup no está cifrado: compartirlo expone todas las notas, riesgo aceptado y documentado.
- **Rollout/rollback:** esquema versionado; copia previa a migrar; la app vieja rechaza el esquema nuevo en cualquier modo y dirige a la versión nueva o a un backup compatible; no exporta el esquema nuevo; restauración en staging con `restore.marker`; backup/restore como rollback manual; no se promete downgrade de APK.
- **Compatibilidad:** minSdk 26, target 35; MuPDF 1.28.5; Compose; ABIs arm64-v8a y armeabi-v7a.
- **Licencia:** AGPL-3.0 por MuPDF; sin dependencias propietarias; `LICENSE`, `NOTICE`, `THIRD_PARTY_LICENSES.md` y oferta de código fuente en About.
- **Accesibilidad:** TalkBack, tamaños táctiles, navegación por teclado en diálogos y descripción de página en el canvas; `RootInputGate` hace bypass con touch exploration.
- **Privacidad:** sin permiso de INTERNET, sin telemetría, datos en almacenamiento privado y diagnóstico iniciado por el usuario.
- **Testing:** unitarios de comandos, undo, orden de páginas, PalmArbiter, protocolo de palma, calibración por clase, manifiesto y migraciones; instrumentados de SQLite, MuPDF, canvas, capas intermedias, RootInputGate, migración v1→v2, backup/restore hostil, corpus PDF hostil, crash nativo y exportación; fixture de cuaderno v1; kill en cada fase de escritura, con trazos en cola y drafts parciales; kill durante backup y restore; prueba de restore en instalación limpia; `cutRelease` compila y pasa backup/restore; spike manual en la tablet.

### 14. Riesgos y mitigaciones

| Riesgo | Mitigación |
| --- | --- |
| Las distribuciones de tamaño de punta y palma se solapan | Compuerta de medición; si se solapan, guante o cambio de hardware; el modo de umbral manual queda disponible |
| Cinco capas no sostienen 60 fps | 0A: 5 capas al 75% dan 22 ms p95 y 35 MB; 3 capas al 100% dan 26 ms p95 y 62 MB. Se mantiene 5 capas con `renderScale=75%`; el fallback a 3 sigue disponible |
| SQLite WAL no cumple la latencia de commit | Dos carriles, transacciones por trazo, checkpoint medido; si falla, se evalúa un hot log append-only compactado a SQLite antes de cambiar el modelo |
| La cola del writer se llena y bloquea el lápiz | Carriles draft/elemento, draft p95 50 ms, drenaje 64 comandos en ≤2 s, editor en solo lectura durante backup; medir en Fase 0 |
| MuPDF AGPL limita dependencias | La app es AGPL-3.0; se excluyen Play Services, ads y telemetría; se incluye LICENSE y oferta de fuente |
| El APK crece por las librerías nativas | Splits por ABI o App Bundle; medir en el spike |
| El `PageCanvasView` se vuelve un monolito | Interfaz angosta con `EditorController`; render, input y comandos separados; tests de cada boundary |
| La palma toca la toolbar o el panel de capas | `RootInputGate` clasifica antes de Compose; test de palma sobre toolbar y panel |
| El scroll infinito crea páginas en blanco | Centinela con velocidad, visibilidad y debounce; una por gesto; undo; botón explícito |
| PDFs raros fallan en MuPDF | Manejo de error por página, placeholder y diagnóstico; el archivo original no se toca; límites de entrada y proceso aislado a evaluar |
| Restore interrumpido deja una instalación mixta | Staging, `restore.marker`, copia pre-restore y rollback; kill test en cada fase |
| ZIP manipulado escribe fuera del directorio | Canonicalización, allowlist `library.db`/`assets/`, límites de tamaño y checksums antes de extraer |
| La scope es grande para un maintainer | Release Contract: rotación de lazo, rotación de cuadros de texto, capas adicionales, bajar zoom máximo, bajar render scale, tope de tamaño de página; `cutRelease` compila y testea |

### 15. Compuertas 0A y 0B

0A corre antes de Fase 1 y ejecuta las pruebas 1 y 2 (input, render y memoria). 0B corre después de Fases 3–4 y antes de la UI, y ejecuta la prueba 3 (persistencia/PDF/backup) más el corpus hostil. Las pruebas son:

1. **Entrada:** pantalla de prueba que registra tamaño, `major`, `minor`, presión, tipo de herramienta y orden de llegada para punta, dedo, palma, borde de palma y ambas manos, con y sin protector. Se calculan distribuciones y se decide si el rechazo solo-software es viable. Si no, se documenta el guante o el cambio de hardware. Se aplica el protocolo de §7: 300 intentos por condición, falsos aceptados/rechazados, latencia de primera tinta p50/p95 y tasa de no bloqueo.
2. **Render y memoria (0A):** prototipo de `PageCanvasView` con cinco capas, 10.000 trazos, fondo sintético de página, 100 páginas y 60 segundos de escritura continua. Se miden PSS, tiempos de frame, latencia de trazo, cold start, apertura de cuaderno, scroll y append. Se verifica el pico de 92 MB de bitmaps (72 MB de contenido + 20 MB transitorio; PSS aparte) y se corre el test de capa intermedia y highlighter multiply.
3. **Persistencia, PDF y backup (0B):** 1.000 trazos confirmados, kill del proceso en 100 puntos aleatorios, recuperación, backup y restore en instalación limpia; se incluyen kills con trazos en cola y drafts parciales, kills en cada fase de backup/restore y cola de 64 elementos llena con escritura continua. Se mide la latencia de commit, el crecimiento del WAL y el primer PDF. Se decide `NORMAL` vs `FULL` y se declara power loss fuera de alcance o se pasa a `FULL`.

También se corre un corpus hostil de PDFs/ZIPs (malformados, oversized, path traversal) y un test de crash nativo; se registra si MuPDF queda in-process o se aísla.

Criterios de pase: presupuestos del Technical Plan §13, cero trazos confirmados perdidos ante muerte de proceso (los drafts recuperados pueden ser parciales y se informan; power loss fuera de la garantía de v1), recuperación menor a 500 ms para una página típica, pico de 92 MB de bitmaps (72 MB de contenido + 20 MB transitorio; PSS medido aparte), commit de draft p95 ≤50 ms, export A4 200 DPI p95 ≤2 s, restore de 100 MB p95 ≤10 s, reconstrucción de below/above en el hilo de UI p95 ≤16.6 ms con 10.000 trazos/5 capas y rebuild completo de página en background ≤100 ms, cold start/scroll/export/restore dentro de presupuesto, 99% de intentos de lápiz al primer contacto (cero fallos en 300), menos de una marca de palma por 10 minutos de escritura activa con ground truth y ≥60 min de muestra, primera tinta p95 ≤16.6 ms, y una decisión explícita sobre palma y capas. Si un criterio falla, se aplica el recorte correspondiente antes de continuar. La Fase 5 repite el render/memoria con el código real; si falla, se aplica el Release Contract.

### Resultado de la compuerta 0A (2026-12-09)

Medición en la tablet objetivo IT-801B (800×1280, 4 GB, panel 60 Hz, Android 15 reportado con SDK 29):

- **Memoria:** el stress de 72 MB de contenido + 20 MB transitorio pasa. Con 5 capas y 75% el pico de contenido fue 35 MB; a 2x, 44.9 MB. El presupuesto no es el límite.
- **Render:** 5 capas al 75% dieron frame p95 22 ms (p90 16 ms) en escritura y scroll, `onDraw` p95 1.5–2.0 ms, commit 5.6 ms y primera tinta 2.0 ms. Con 5 capas al 100% el scroll subió a 61 ms p95; con 3 capas al 100% quedó en 26 ms pero el pico de contenido subió a 62 MB. A 2x el frame p95 fue 29 ms.
- **Rebuild:** una página completa tarda 55–95 ms (79–124 ms p95 con 5 muestras); se ejecuta en background y no bloquea `onDraw`. El objetivo de 16.6 ms se reserva para el hilo de UI; el rebuild completo queda en ≤100 ms hasta que Fase 5 evalúe tiles o paths cacheados.
- **Cold start:** 1.33–1.49 s en el harness, que incluye ~250 ms de generación sintética y la barra de debug. El shell de Fase 1 en release con R8 midió 360–377 ms en frío; el mismo shell en debug midió 3.9–4.1 s. La métrica de producto se toma del release y la Library real se re-mide en Fase 6.
- **Highlighter:** el test multiply usa 3.5 MB transitorios y no bloquea la escritura normal.
- **Palma:** la prueba manual de 300 intentos por condición sigue pendiente; la compuerta 0A no se cierra hasta completarla.

**Decisiones aprobadas por el autor:** mantener 5 capas, `renderScale=75%` a 1x y `maxZoom=2x`; conservar builds asíncronos con precarga de vecinos; tratar el rebuild completo como trabajo de fondo. El fallback a 3 capas queda disponible. Se puede avanzar al shell de Fase 1 en paralelo, sin cerrar la compuerta de palma.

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
* **Reason for Rejection**: Rechazada por el autor: Pdfium ofrece Apache-2.0, AAR listo y extracción de texto, pero agrega APK más grande, empaquetado nativo y mantenimiento. El autor elige MuPDF por su calidad de render esperada y acepta AGPL-3.0 para todo el proyecto; la diferencia se verifica en Fase 0.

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
- [SQLiteOpenHelper](https://developer.android.com/reference/android/database/sqlite/SQLiteOpenHelper), [WAL](https://www.sqlite.org/wal.html) y [FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider): documentación oficial.
- [Jetpack Compose](https://developer.android.com/jetpack/compose), [Material 3](https://m3.material.io/) y [AndroidX](https://developer.android.com/jetpack/androidx): documentación oficial.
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

Este es un proyecto greenfield: no hay archivos de producción que modificar. La implementación crea el esqueleto de build, el dominio, la capa de datos, el motor PDF, el render, la UI, la exportación, el diagnóstico y los tests. El plan se ejecuta en fases incrementales; cada fase deja el repositorio compilable y testeable. Las compuertas 0A y 0B son duras: 0A antes de Fase 1 decide palma, capas y memoria; 0B después de Fases 3–4 y antes de la UI decide durabilidad y backup. No se elimina ningún archivo existente; `LICENSE`, `docs/designs/openbook.md` y `docs/designs/SITEMAP.md` ya existen y se tratan como Modify/Replace.

### Phased Execution

| Fase | Alcance | Archivos | Comando / verificación | Criterio de salida |
| --- | --- | --- | --- | --- |
| 0A | Build skeleton + spike de entrada/render | `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `libs.versions.toml`, wrapper, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml` mínimo (sin FileProvider/locale), `app/src/debug/.../SpikeStubs.kt` (PageId/PageSize/StrokeStyle/EditorController locales), `PageCanvasView.kt`, `PageRibbonLayout.kt`, `PageRenderCache.kt`, `InkRenderer.kt`, `BitmapBudget.kt`, `SpikeHarness.kt`, `SpikeActivity.kt` exported, `PerformanceOverlay.kt`, `app/src/debug/AndroidManifest.xml`, `scripts/phase0.ps1`, `scripts/make_fixtures.ps1`, `docs/measurements/phase0.md` | `assembleDebug`, `adb shell am start -n <pkg>/<activity>`, `dumpsys meminfo`, `gfxinfo`, logcat | Palma viable o fallback; 5 vs 3 capas; 92 MB (72+20); go/no-go antes de Fase 1 |
| 1 | Build skeleton + shell vacío | `MainActivity` placeholder, tema/navegación mínima, `FeatureFlags` | `assembleDebug`, `testDebugUnitTest`, `lintDebug` | App vacía abre; sin INTERNET; tests corren; sin AppContainer/Application |
| 2 | Dominio, modelos, comandos, policies y servicios puros | `domain/model/*`, `domain/command/*`, `domain/policy/*`, `domain/port/*`, `domain/service/*`, `NotebookDocument.kt`, `PdfCrop.kt`, `Selection.kt` | `testDebugUnitTest` | `CommandStackTest`, `PageOrderTest`, `ShapeSnapPolicyTest`, `CalibrationTest`, `TransformTest` pasan; sin `PalmArbiterTest` |
| 3 | SQLite, assets, backup y executor | `data/db/*`, `data/asset/*`, `data/backup/*`, `data/settings/*`, `TransactionCommandExecutor.kt`, `CrashMarker` mínimo, `TestDatabase`, `TestAssetStore` | `testDebugUnitTest`, `connectedDebugAndroidTest` (DatabaseTest/BackupManifestTest) | WAL, migraciones, assets, manifiesto, restore dry-run y drafts pasan |
| 4 | PDF | `pdf/*`, `app/service/PdfImportService.kt` | `connectedDebugAndroidTest` (PdfRenderTest) | Abrir, renderizar, crop, caps y error por página pasan |
| 0B | Gate de persistencia/PDF/backup antes de UI | `data/db/*`, `data/asset/*`, `data/backup/*`, `pdf/*`, `BackupRestoreTest`, `CrashRecoveryTest`, `DatabaseTest`, `PdfRenderTest`, `TestDatabase`, `TestAssetStore`, `CrashMarker` mínimo, `scripts/phase0.ps1`, `docs/measurements/phase0.md` | `connectedDebugAndroidTest` filtrado por clase; kill orchestration `am force-stop`/relaunch | `NORMAL` vs `FULL`/power loss declarado; kill/recovery; backup/restore; corpus hostil; go/no-go antes de Fase 5 |
| 5 | Render e input | `render/*`, `render/input/*`, `render/tools/*`, `PalmArbiterTest` | `connectedDebugAndroidTest` (PageCanvasRenderTest/InputGateTest/PalmArbiterTest) | below/active/above, capa intermedia, RootInputGate, highlighter multiply y dirty region pasan |
| 6 | UI y wiring | `ui/*`, `navigation/*`, `AppContainer`, `OpenBookApplication`, `OpenBookApp`, `RecoveryScreen`, recursos | `connectedDebugAndroidTest` | Library/Editor/Settings/Calibration/Recovery funcionan; wiring completo |
| 7 | Export, backup UI y diagnóstico | `app/service/ExportService`, `BackupService`, `export/*`, `diag/*` | `ExportTest`, `BackupRestoreTest`, `CrashRecoveryTest` | PNG/PDF, restore, recovery y support bundle pasan |
| 8 | i18n, tema, pulido y release | recursos, docs, `README`, `LICENSE`, `FeatureFlags`/`cutRelease` | `lintDebug`, `assembleRelease`, `assembleCutRelease`, `bundleRelease`, `aapt` | Firmado, sin INTERNET, licencias, tamaño medido, `cutRelease` compila |

0A usa build skeleton + subset de input/render con stubs locales; no depende de DB/PDF/UI. 0B corre después de Fases 3–4 y antes de la UI; ya existen data/pdf/backup. `scripts/phase0.ps1` imprime los comandos `adb` exactos, corre los tests filtrados y guarda PSS, frame times y resultado en `docs/measurements/phase0.md`.

### Global Constraints

- Sin animaciones decorativas; el scroll lo mueve el dedo y los cambios de UI son instantáneos.
- Sin permiso de INTERNET, sin cuentas, sin telemetría y sin nube.
- AGPL-3.0 por MuPDF; se incluye `LICENSE`, aviso de terceros y oferta de código fuente.
- Almacenamiento privado de la app; sin permisos de almacenamiento compartido; backup manual verificado.
- Papel blanco o crema en claro/oscuro; el tema no invierte el contenido.
- Sin `largeHeap`; el presupuesto de bitmaps es de contenido, no de PSS del proceso.
- Los binarios (Noto Sans y fixtures) se generan o descargan con `scripts/make_fixtures.ps1` y se verifican por hash.
- **Alcance y staffing:** el alcance completo de v1 se mantiene por decisión del autor; el supuesto es un maintainer a tiempo parcial y sin plazo. El contrato de release está en `### Release Contract` y se implementa con `FeatureFlags`/variant `cutRelease`, no como reescritura.

### Release Contract

- **Fuente canónica del orden:** `Open Questions → Recorte por rendimiento` (rotación de lazo, rotación de cuadros de texto, capas adicionales, bajar zoom máximo, bajar render scale, tope de tamaño de página). Es un orden secuencial, no una elección "o".
- **FeatureFlags:** `lassoRotation`, `textRotation`, `extraLayers`, `maxZoom`, `renderScale`, `pageCap`, definidos en `FeatureFlags.kt` y `buildConfigField`.
- **Variant:** `cutRelease` como **build type**; `assembleCutRelease` y `BackupRestoreTest` corren en CI y en Fase 8.
- **Aprobado tras 0A:** `maxZoom=2` y `renderScale=75`; `extraLayers` sigue disponible para el fallback a 3 capas.
- **Capas 5/8/3:** el esquema y los backups aceptan hasta 8; un build recortado a 3 renderiza todas las capas guardadas read-only más allá de su límite de edición, nunca borra datos; si encuentra un tipo de capa desconocido o un esquema no soportado, sube el formato y rechaza con mensaje.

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
| `.github/workflows/android.yml` | Create | CI | Checkout, JDK 17, Gradle cache, `lintDebug`, `ktlintCheck`, `testDebugUnitTest`, `koverXmlReport`, verificación de hashes de fixtures y `assembleDebug`; job `cutRelease` con `assembleCutRelease` y `BackupRestoreTest`. |
| `scripts/phase0.ps1` | Create | Script de medición | Ejecuta el build debug, lanza el harness, recolecta `dumpsys meminfo`, `gfxinfo` y logcat, escribe resultados en `phase0.md` y falla si un umbral no se cumple. |
| `scripts/make_fixtures.ps1` | Create | Script de fixtures | Descarga Noto Sans, genera `sample.pdf`/`hostile.pdf`/`sample.png`/golden y escribe `docs/measurements/fixtures.sha256`. |
| `docs/measurements/fixtures.sha256` | Create | Hashes | SHA-256 de las fuentes y fixtures binarios; se verifica en CI y en Fase 0. |

#### Configuración de la app

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/build.gradle.kts` | Create | Android build | `namespace` y `applicationId` `io.github.maxigp0.openbook`; compile/target 35; minSdk 26; Compose; ABI splits arm64/armv7; signingConfigs; build type `cutRelease`; Kover 0.8.3; ktlint 1.5.0; R8; dependencias de MuPDF, Compose, coroutines, serialización y tests. |
| `app/proguard-rules.pro` | Create | R8 | Conserva clases y métodos nativos de `com.artifex.mupdf.fitz` y los serializers de Kotlin; evita romper el JNI. |
| `app/src/main/AndroidManifest.xml` | Create | Manifest | 0A: versión mínima sin `FileProvider`/locale/actividad principal. Fase 1: completa con INTERNET ausente, `FileProvider`, `allowBackup=false`, `supportsRtl=false`, locale config, tema y MainActivity. |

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
| `app/src/main/java/io/github/maxigp0/openbook/OpenBookApplication.kt` | Create | Application | Fase 6: crea el `AppContainer`; el crash marker mínimo y logging se inicializan en Fase 3. No usa `onDestroy` para durabilidad. |
| `app/src/main/java/io/github/maxigp0/openbook/MainActivity.kt` | Create | Activity | `ComponentActivity` con `setContent`; edge-to-edge; `dispatchTouchEvent` delegado en `RootInputGate`. |
| `app/src/main/java/io/github/maxigp0/openbook/AppContainer.kt` | Create | DI manual | Fase 6: construye DB, asset store, PDF renderer, backup, settings, diagnóstico y dispatchers; todas las dependencias existen; evita un framework de DI. |
| `app/src/main/java/io/github/maxigp0/openbook/FeatureFlags.kt` | Create | Release flags | Flags compile-time `lassoRotation`, `textRotation`, `extraLayers`, `maxZoom`, `renderScale`, `pageCap`; `cutRelease` los consume. |
| `app/src/main/java/io/github/maxigp0/openbook/OpenBookApp.kt` | Create | Root composable | Fase 6: aplica tema, navegación por estado y host de pantallas; usa navegación propia sin dependencia de Navigation Compose. |
| `app/src/main/java/io/github/maxigp0/openbook/navigation/AppRoute.kt` | Create | Navegación | Rutas selladas: Library, Editor, Settings, Diagnostics, Calibration, About, PageManager, Recovery. |
| `app/src/main/java/io/github/maxigp0/openbook/navigation/AppNavigator.kt` | Create | Navegación | Pila de rutas en estado; push/pop instantáneos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Theme.kt` | Create | Tema Compose | Material 3 con paleta fija; claro/oscuro solo en chrome; papel independiente. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Color.kt` | Create | Tema | Paleta de UI, papel, tinta y estados; sin colores dinámicos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Type.kt` | Create | Tema | Tipografía de UI; Noto Sans reservada para contenido. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Handedness.kt` | Create | Tema | Enum y `CompositionLocal` de lateralidad; no usa RTL. |

#### Dominio

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/Models.kt` | Create | Modelo | `Folder`, `Notebook`, `Page`, `Layer`, `Element` y subtipos, `PageSize`, `PaperTemplate`, `Transform`, `Tool`, `CalibrationRecord`, `CalibrationSample`, `ClassStats`, `ClassProtector`, `PageAnchor`, `DraftStroke`, `PendingStroke`; sin dependencias Android (rect de dominio, no `RectF`). |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/NotebookDocument.kt` | Create | Modelo | Agregado `NotebookDocument` con `pages`, `pageOrder` y `sentinel`; invariantes de orden e IDs. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/Selection.kt` | Create | Modelo | IDs seleccionados, bounds y transformación en curso; separa selección de documento. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/Commands.kt` | Create | Comandos | Interfaz `Command` y comandos de carpeta, cuaderno, página, capa, elemento, estilo y transformación; cada uno con `execute` y `undo`. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/CommandStack.kt` | Create | Undo/redo | Pila de 50 comandos en memoria; descarta el más viejo y no persiste entre reinicios. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/CommandExecutor.kt` | Create | Interfaz | `CommandExecutor` y `SaveState` (`Saved`, `PendingDraft`, `PendingElements`, `Blocked`); `TransactionCommandExecutor` la implementa. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/TransactionCommandExecutor.kt` | Create | Ejecución | Cola FIFO acotada a 64, un writer, deadline de commit p95 50 ms, backpressure y actualización del modelo; punto único de mutación. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/policy/Policies.kt` | Create | Políticas | `PalmPolicy`, `PageAppendPolicy` (recibe `minFlingVelocity`), `ShapeSnapPolicy` y `LayerScope`; reglas puras y testeables. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/port/Ports.kt` | Create | Puertos | `TransactionPort`, `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort`; mantienen el dominio sin Android. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/NotebookService.kt` | Create | Servicio | Crear/abrir/renombrar/borrar cuadernos y carpetas; orquesta comandos y consultas a través de puertos. |
| `app/src/main/java/io/github/maxigp0/openbook/app/service/ExportService.kt` | Create | Servicio de plataforma | Orquesta PNG/PDF y el `FileProvider`; procesa una página a la vez. |
| `app/src/main/java/io/github/maxigp0/openbook/app/service/BackupService.kt` | Create | Servicio de plataforma | Orquesta backup, dry-run de restore y migraciones; no mezcla exportación con backup. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/CalibrationService.kt` | Create | Servicio | Calcula estadísticas por clase/protector, sugiere umbrales y guarda resumen + muestras de calibración. |

#### Datos: SQLite, assets y backup

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/OpenBookDatabase.kt` | Create | SQLite | `SQLiteOpenHelper`, pragmas WAL/foreign keys, writer executor, apertura y cierre; punto único de acceso. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/Schema.kt` | Create | Esquema | DDL de tablas, columnas, índices y constantes; refleja Appendix A y `user_version=1`. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/Migrations.kt` | Create | Migraciones | Lista ordenada, baseline v1 y migración v1→v2 (`notebooks.archived_at`); rechaza esquemas nuevos en cualquier modo (lectura y escritura), muestra el mensaje y no exporta (ver §5). |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/LibraryDaos.kt` | Create | DAOs | Folders, notebooks, settings y meta; consultas de biblioteca y crash marker. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/PageDaos.kt` | Create | DAOs | Pages y layers; orden, plantilla, fondo PDF y capas. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/ElementDaos.kt` | Create | DAOs | Elements y draft_strokes; inserción, actualización, borrado, orden y CRC. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/AssetDaos.kt` | Create | DAOs | Assets, asset_refs, calibration y calibration_samples; referencias y recolección de basura. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/EntityMappers.kt` | Create | Mapeo | Cursor ↔ modelo; centraliza el formato de style/transform/payload. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/TransactionRunner.kt` | Create | Transacciones | Implementa `TransactionPort` sobre SQLite; ejecuta bloques en `beginTransaction`/`setTransactionSuccessful`; evita transacciones anidadas accidentales. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/AssetStore.kt` | Create | Assets | Importa streams, calcula SHA-256, escribe `files/assets/<prefijo>/<hash>`, resuelve rutas, GC y espacio libre. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/AssetHasher.kt` | Create | Hash | SHA-256 en streaming; no carga el PDF completo en memoria. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/ImageDecoder.kt` | Create | Imágenes | `inJustDecodeBounds`, decodificación subsampleada a 2x del despliegue y rechazo de imágenes >40 MP. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupManager.kt` | Create | Backup | Write barrier de DB/assets/imports/exports/render, checkpoint WAL, verifica `asset_refs` (incluye fondos y undo), empaqueta DB + assets, manifiesto y cierre atómico. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupManifest.kt` | Create | Manifiesto | Modelo serializable con versión, build, conteos, checksums y lista de assets. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupArchive.kt` | Create | ZIP | Lectura/escritura del `.openbook`, temp + fsync + rename; no escribe en el archivo final hasta validar. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/RestoreVerifier.kt` | Create | Verificación | Dry-run, checksums, conteos, versión nueva, canonicalización, allowlist `library.db`/`assets/`, límites de tamaño/entradas del ZIP y validación semántica de topes/refs; produce resumen o discrepancias. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/Checksums.kt` | Create | Integridad | CRC32 por elemento y SHA-256 por archivo; reutilizado por backup y diagnóstico. |
| `app/src/main/java/io/github/maxigp0/openbook/data/settings/SettingsRepository.kt` | Create | Ajustes | Lateralidad, tema, idioma y última página; respaldado por la tabla `settings`. |
| `app/src/main/java/io/github/maxigp0/openbook/data/settings/CalibrationRepository.kt` | Create | Calibración | Guarda/lee resumen y muestras por clase; reset y cambio de dispositivo. |

#### PDF con MuPDF

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/MuPdfDocument.kt` | Create | Wrapper PDF | Abre/cierra `com.artifex.mupdf.fitz.Document`, expone cantidad y tamaños de página; serializa el acceso. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/MuPdfPageRenderer.kt` | Create | Render PDF | Convierte `Page` a `Pixmap` y Bitmap a la escala pedida; maneja rotación/crop; clampa render scale y devuelve `PdfError` si no soporta. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfBitmapCache.kt` | Create | Caché | Cuota de 12 MB dentro del tope global de 72 MB, con clave documento/página/escala/crop; cancelación y placeholder. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfPageKey.kt` | Create | Clave | Value object de la clave de caché; evita strings ambiguos. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/PdfCrop.kt` | Create | Recorte | `PdfCrop` con rect + rotation; el `pageIndex` vive en `PdfCropElement`/`PageBackground`; `pdf` lo consume. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfPageInfo.kt` | Create | Metadatos | Tamaño en puntos, rotación, cantidad de páginas y `isSupported` con los topes de 500 páginas/3.6 MP/5000 pt. |
| `app/src/main/java/io/github/maxigp0/openbook/app/service/PdfImportService.kt` | Create | Importación | Copia el PDF al `AssetStore`, lee páginas y crea los comandos; rechaza >500 páginas o página fuera de tope antes de crear filas; nunca escribe el original. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfError.kt` | Create | Errores | Errores tipados de apertura/render; se muestran por página y se registran en diagnóstico. |

#### Render

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageCanvasView.kt` | Create | Custom View | Dibuja la cinta, recibe touch, maneja scroll/zoom sin fling y delega mutaciones al `EditorController`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRibbonLayout.kt` | Create | Layout | Calcula rectángulos, stride, páginas visibles ±1 y anclas; no materializa todas las páginas. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRenderer.kt` | Create | Render | Compone y dibuja active/live; delega below/above y fondo a `UnderlayRenderer`; reutilizable por exportación. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRenderCache.kt` | Create | Caché | Bitmaps below/active/above por página/versión bajo `BitmapBudget` (72 MB contenido); evicción por página; mide `byteCount`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/UnderlayRenderer.kt` | Create | Render | Construye y dibuja below/above y fondo (plantilla, PDF o imagen); único dueño de esos cachés; invalida por versión. |
| `app/src/main/java/io/github/maxigp0/openbook/render/InkRenderer.kt` | Create | Tinta | Paths, suavizado, resaltador y trazo vivo; sin allocations en `onDraw`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/BitmapBudget.kt` | Create | Memoria | Presupuesto único de 72 MB de contenido + 20 MB transitorio (export/thumbnails/highlighter multiply) con `tryReserve`, `release`, `trimTo` y `peakBytes`; lo consultan page cache, PDF, imágenes y highlighter. |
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
| `app/src/main/java/io/github/maxigp0/openbook/render/input/PalmTypes.kt` | Create | Tipos input | `PalmState`, `RoutingDecision` y `Surface` (Chrome/Canvas/Library); dueño de los tipos de B.4. |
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
| `app/src/debug/java/io/github/maxigp0/openbook/spike/SpikeStubs.kt` | Create | Stubs 0A | `PageId`/`PageSize`/`StrokeStyle`/`EditorController` locales para compilar 0A; se reemplazan en Fase 2/5. |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/SpikeHarness.kt` | Create | Harness debug | Genera 10.000 trazos, 100 páginas, capas y fondos sintéticos para medir render/memoria; sin PDFs en 0A. |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/SpikeActivity.kt` | Create | Activity debug | `exported=true` y lanzable por `adb am start`; muestra tiempos/PSS; no se incluye en release. |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/PerformanceOverlay.kt` | Create | Overlay debug | Frame time, PSS y contadores en pantalla durante el spike. |
| `app/src/debug/AndroidManifest.xml` | Create | Manifest debug | Declara `SpikeActivity` con `exported=true` solo en debug; no afecta release. |

#### Tests y fixtures

| Archivo | Acción | Tipo / alcance | Cambio/Contenido |
| --- | --- | --- | --- |
| `app/src/test/java/io/github/maxigp0/openbook/domain/CommandStackTest.kt` | Create | Unit test | Undo/redo, límite de 50, comandos compuestos y orden. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/PageOrderTest.kt` | Create | Unit test | Reordenar, insertar, borrar, duplicar y anclas por ID. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/PageAppendPolicyTest.kt` | Create | Unit test | Centinela: tinta, scroll deliberado, umbral de velocidad, fling, debounce y una por gesto. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/render/input/PalmArbiterTest.kt` | Create | Instrumented | Palma primero, lápiz primero, contactos simultáneos, ambiguos y toggle off. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/CalibrationTest.kt` | Create | Unit test | Estadísticas por clase, gap, solapamiento multimodal y reset por cambio de dispositivo. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/ShapeSnapPolicyTest.kt` | Create | Unit test | Ajuste de línea, rectángulo, elipse, triángulo y flecha; cancelación. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/TransformTest.kt` | Create | Unit test | Matrices de mover/escalar/rotar; hit-test y bounds. |
| `app/src/test/java/io/github/maxigp0/openbook/data/BackupManifestTest.kt` | Create | Unit test | Serialización, checksums, conteos y rechazo de versión nueva. |
| `app/src/test/java/io/github/maxigp0/openbook/data/SchemaMigrationTest.kt` | Create | Unit test | Migración v1→v2 simulada, unknown fields y forward refusal. |
| `app/src/test/java/io/github/maxigp0/openbook/TestFixtures.kt` | Create | Test infra | Builders de modelos, páginas, capas y comandos; compartido por unit tests. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/DatabaseTest.kt` | Create | Instrumented | Creación, WAL, transacciones, FK, reorder, CRC y recuperación de drafts. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/pdf/PdfRenderTest.kt` | Create | Instrumented | Abre el PDF fixture, renderiza páginas, crop y verifica dimensiones/píxeles. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/render/PageCanvasRenderTest.kt` | Create | Instrumented | Render de below/active/above/live, dirty region, capa intermedia y comparación de bitmap de exportación. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/render/InputGateTest.kt` | Create | Instrumented | Palma sobre toolbar/panel, tap de dedo en botón, tap de lápiz en canvas, dos dedos en Library, TalkBack, modo guante y toggle off. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/BackupRestoreTest.kt` | Create | Instrumented | Backup, verificación, restore en base limpia, ZIP hostil/path traversal, checksum mismatch, conservación de assets y kill durante backup/restore. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/CrashRecoveryTest.kt` | Create | Instrumented | Simula `clean_exit=0`, drafts, trazos en cola y aviso de recuperación; conserva/descarta. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/export/ExportTest.kt` | Create | Instrumented | PNG 200 DPI, PDF, capas ocultas excluidas y tamaño de archivo. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/TestDatabase.kt` | Create | Test infra | Base en memoria/archivo temporal y helpers de transacción. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/TestAssetStore.kt` | Create | Test infra | Assets temporales y hashes deterministas. |
| `app/src/test/java/io/github/maxigp0/openbook/TestDispatcherRule.kt` | Create | Test infra | Dispatcher de test para coroutines; se comparte con `androidTest` mediante copia mínima o módulo de test. |
| `app/src/androidTest/assets/fixtures/sample.pdf` | Create | Fixture (binario) | Página 1 A4 0°, página 2 A4 90°, página 3 Letter 0°, página 4 Letter 180°; generado por `scripts/make_fixtures.ps1`; hash en `fixtures.sha256`. |
| `app/src/androidTest/assets/fixtures/hostile.pdf` | Create | Fixture (binario) | 501 páginas / página 100k×100k pt para caps; generado por el script; hash verificado. |
| `app/src/androidTest/assets/fixtures/sample.png` | Create | Fixture (binario) | PNG 800×1280 con bloques rojo/azul/verde; generado por el script; hash en `fixtures.sha256`. |
| `app/src/androidTest/assets/golden/page_highlighter.png` | Create | Golden | Golden de resaltador sobre PDF; generado por el script y verificado por hash. |
| `app/src/androidTest/assets/golden/page_layer_order.png` | Create | Golden | Golden de orden de capas/capa intermedia; generado por el script y verificado por hash. |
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
  deleted_at INTEGER
);
CREATE UNIQUE INDEX idx_pages_position_live ON pages(notebook_id, position) WHERE deleted_at IS NULL;

CREATE TABLE layers (
  id TEXT PRIMARY KEY NOT NULL,
  page_id TEXT NOT NULL REFERENCES pages(id) ON DELETE CASCADE,
  position INTEGER NOT NULL,
  name TEXT NOT NULL,
  visible INTEGER NOT NULL DEFAULT 1,
  opacity REAL NOT NULL DEFAULT 1.0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER
);
CREATE UNIQUE INDEX idx_layers_position_live ON layers(page_id, position) WHERE deleted_at IS NULL;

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
  deleted_at INTEGER
);
CREATE UNIQUE INDEX idx_elements_position_live ON elements(page_id, layer_id, position) WHERE deleted_at IS NULL;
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
  sequence INTEGER NOT NULL,
  position INTEGER NOT NULL,
  transform TEXT NOT NULL,
  points BLOB NOT NULL,
  style TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX idx_draft_strokes_page_sequence ON draft_strokes(page_id, layer_id, sequence);

CREATE TABLE calibration (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  session_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  device_model TEXT NOT NULL,
  pen_desc TEXT NOT NULL,
  sample_count INTEGER NOT NULL,
  class_stats TEXT NOT NULL,
  accept_threshold REAL NOT NULL,
  reject_threshold REAL NOT NULL,
  gap REAL NOT NULL,
  glove_mode INTEGER NOT NULL DEFAULT 0,
  app_build TEXT NOT NULL
);

CREATE TABLE calibration_samples (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  session_id TEXT NOT NULL,
  contact_class TEXT NOT NULL,
  size REAL NOT NULL,
  major REAL,
  minor REAL,
  protector INTEGER NOT NULL,
  timestamp INTEGER NOT NULL
);
CREATE INDEX idx_calibration_samples_session ON calibration_samples(session_id);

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
data class Folder(
    val id: FolderId, val name: String, val color: Int, val position: Int,
    val createdAt: Long, val updatedAt: Long
)
data class Page(
    val id: PageId, val notebookId: NotebookId, val position: Int,
    val template: PaperTemplate, val paperColor: Int,
    val background: PageBackground?, val createdAt: Long, val updatedAt: Long
)
data class PageBackground(
    val assetHash: AssetHash, val pageIndex: Int,
    val crop: PdfCrop?
)
data class PdfCrop(
    val left: Float, val top: Float, val right: Float,
    val bottom: Float, val rotation: Int
)
data class Layer(
    val id: LayerId, val pageId: PageId, val position: Int,
    val name: String, val visible: Boolean, val opacity: Float,
    val createdAt: Long, val updatedAt: Long
)
data class Transform(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float)
data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float)
data class PageSize(val widthMm: Float, val heightMm: Float, val dpi: Int, val orientation: Orientation)
data class PageAnchor(val pageId: PageId, val offsetPx: Float)
data class ClassStats(val count: Int, val min: Float, val median: Float, val p95: Float, val max: Float)
enum class ContactClass { PEN_TIP, FINGER, PALM, PALM_EDGE }
data class ClassProtector(val contactClass: ContactClass, val protector: Boolean)
data class CalibrationRecord(
    val id: Long, val sessionId: String, val createdAt: Long, val deviceModel: String, val penDesc: String,
    val sampleCount: Int, val classStats: Map<ClassProtector, ClassStats>,
    val acceptThreshold: Float, val rejectThreshold: Float,
    val gap: Float, val gloveMode: Boolean, val appBuild: String
)
data class CalibrationSample(
    val id: Long, val sessionId: String, val contactClass: ContactClass,
    val size: Float, val major: Float?, val minor: Float?,
    val protector: Boolean, val timestamp: Long
)
data class DraftStroke(
    val id: String, val pageId: PageId, val layerId: LayerId,
    val sequence: Long, val position: Int, val transform: Transform,
    val points: FloatArray, val style: StrokeStyle,
    val createdAt: Long, val updatedAt: Long
)
enum class DraftState { DURABLE, PROMOTED, FAILED }
data class PendingStroke(
    val id: String, val pageId: PageId, val layerId: LayerId,
    val sequence: Long, val points: FloatArray, val style: StrokeStyle,
    val state: DraftState
)
data class NotebookDocument(
    val notebook: Notebook, val pages: Map<PageId, Page>,
    val pageOrder: List<PageId>, val sentinel: SentinelPage?
)
data class SentinelPage(val template: PaperTemplate, val paperColor: Int)
```

`Element` es sealed: `StrokeElement(id, pageId, layerId, position, style: StrokeStyle, transform, points: FloatArray, createdAt, updatedAt)`, `TextElement(..., text: String, style: TextStyle)`, `ImageElement(..., assetHash, crop: Rect?, style: ImageStyle)`, `PdfCropElement(..., assetHash, pageIndex, crop: PdfCrop, style: ImageStyle)`, `ShapeElement(..., shape: ShapeType, rect: Rect, style: ShapeStyle)`.

### A.3 JSON, payload and CRC

- `style` de trazo: `{"color":-16777216,"width":2.5,"alpha":255,"blend":"src_over"}`; resaltador: `blend:"multiply"`, `alpha:128`. El resaltador se dibuja en el orden de su elemento: precompuesto en `below` si queda debajo de tinta, o en una pasada multiply transitoria (pool 20 MB) si está en la capa activa; no se cachea permanentemente.
- `style` de texto: `{"font":"NotoSans-Regular","sizePt":11,"color":-16777216,"align":"left"}`.
- `style` de imagen/pdf_crop: `{"alpha":255}`; `shape`: `{"color":...,"width":2.0,"fill":null}`.
- `transform`: `[a,b,c,d,tx,ty]`; la matriz se compone como `M = T(tx,ty) * R(θ) * S(sx,sy)`; la rotación usa el centro del bounds del elemento; las coordenadas son de página.
- `payload` de stroke: `version:u8`, `pointCount:u32`, luego `x:float32,y:float32` little-endian; no hay presión.
- `payload` de text: JSON UTF-8 `{"text":"..."}`; image: `{"assetHash":"...","crop":[l,t,r,b]?}`; pdf_crop: `{"assetHash":"...","pageIndex":0,"crop":[l,t,r,b],"rotation":0}`; shape: `{"shape":"rect","rect":[l,t,r,b]}`.
- `payload_crc32` se calcula sobre los bytes UTF-8 de `type + style + transform` concatenados con `payload` en ese orden, usando CRC32 estándar.
- Manifiesto `.openbook`: `formatVersion`, `schemaVersion`, `appBuild`, `createdAt`, `notebooks[]`, `assets[{hash,mime,byteSize,sha256}]`, `counts{pages,elements,assets}`. `Json.kt` usa `ignoreUnknownKeys=true`, `encodeDefaults=true`.

### A.4 Coordinate systems

- **Página:** puntos de 1/72 de pulgada, origen arriba-izquierda, `x` a la derecha e `y` hacia abajo. A4 = 595.28×841.89 pt. `page_width_mm`/`page_height_mm` se convierten con `pt = mm * 72 / 25.4`; `page_dpi` queda en 72 como base de v1.
- **Pantalla:** `screen = (pagePoint - scrollOffset) * zoom * renderScale`; `renderScale = targetPx / pagePoints`; el zoom máximo es 2x y el re-render a 2x se activa por encima de 1.5x. La escala de render a 1x es 75% (600×849 px).
- **Exportación:** 200 DPI = `pagePoints * 200 / 72`; el render de exportación no usa la caché de pantalla.
- **PdfCrop:** rectángulo en puntos de página con origen arriba-izquierda, rotación normalizada a 0/90/180/270 y página de origen. Al importar desde MuPDF se convierte desde su origen bottom-left y se normaliza la rotación.
- **Hit-testing y bounds:** siempre en puntos de página; las transformaciones se invierten para probar el punto contra el elemento.

### A.5 Constants

| Constante | Valor |
| --- | --- |
| Hold-to-snap dwell | 450 ms |
| Centinela: visibilidad / dwell / debounce | 50% / 300 ms / 500 ms |
| Centinela: velocidad máxima | `0.5 * minFlingVelocity` (inyectado por la UI) |
| Gap mínimo de calibración | 0.15 en tamaño normalizado |
| Fallback 5→3 capas | pico de página activa >42 MB o frame p95 >16.6 ms en 3 corridas |
| Carril de drafts / carril de elementos | 4 / 64 comandos |
| Deadline de draft / drenaje de elementos | p95 50 ms / 64 comandos en ≤2 s |
| Render scale a 1x | 75% (600×849 px) |
| Zoom máximo | 2x |
| Umbral de re-render 2x | 1.5x |
| Asset path | `files/assets/<hash[0..2]>/<hash>` |

## Appendix B: Interface Contracts

### B.1 Command and executor

```kotlin
interface TransactionPort {
    suspend fun insertFolder(folder: Folder)
    suspend fun updateFolder(folder: Folder)
    suspend fun deleteFolder(id: FolderId)
    suspend fun insertNotebook(notebook: Notebook)
    suspend fun updateNotebook(notebook: Notebook)
    suspend fun deleteNotebook(id: NotebookId)
    suspend fun setNotebookOrder(folderId: FolderId?, order: List<NotebookId>)
    suspend fun insertPage(page: Page)
    suspend fun updatePage(page: Page)
    suspend fun deletePage(id: PageId)
    suspend fun insertLayer(layer: Layer)
    suspend fun updateLayer(layer: Layer)
    suspend fun deleteLayer(id: LayerId)
    suspend fun insertElement(element: Element)
    suspend fun updateElement(element: Element)
    suspend fun deleteElement(id: ElementId)
    suspend fun insertDraft(draft: DraftStroke)
    suspend fun updateDraft(draft: DraftStroke)
    suspend fun deleteDraft(id: String)
    suspend fun setPageOrder(notebookId: NotebookId, order: List<PageId>)
    suspend fun saveCalibration(record: CalibrationRecord, samples: List<CalibrationSample>)
    suspend fun addAssetRef(hash: AssetHash, ownerType: String, ownerId: String)
    suspend fun clearAssetRefs(ownerType: String, ownerId: String)
    suspend fun setMeta(key: String, value: String)
}
interface Command {
    val id: String
    suspend fun execute(tx: TransactionPort): Result<Unit>
    suspend fun undo(tx: TransactionPort): Result<Unit>
}
sealed interface SaveState {
    data object Saved : SaveState
    data object PendingDraft : SaveState
    data class PendingElements(val count: Int) : SaveState
    data object Blocked : SaveState
}
interface CommandExecutor {
    val state: StateFlow<SaveState>
    suspend fun submit(command: Command): Result<Unit>
    suspend fun undo(): Result<Unit>
    suspend fun redo(): Result<Unit>
}
class TransactionCommandExecutor(
    private val runner: TransactionRunner,
    private val draftCapacity: Int = 4,
    private val elementCapacity: Int = 64,
    private val draftCommitDeadlineMs: Long = 50,
    private val elementDrainTargetMs: Long = 2000
) : CommandExecutor {
    override val state: StateFlow<SaveState>
    override suspend fun submit(command: Command): Result<Unit>
    override suspend fun undo(): Result<Unit>
    override suspend fun redo(): Result<Unit>
}
```

Semántica: dos carriles. El carril de drafts es input-blocking: `submit(AddElement)` persiste el draft durable y devuelve; la UI no acepta el siguiente trazo hasta que el draft anterior esté commiteado, con p95 `draftCommitDeadlineMs=50`. El carril de elementos es un lote acotado (64) con `elementDrainTargetMs=2000`; nunca bloquea al draft. Si el carril de elementos se llena, `PendingElements(64)` y backpressure visible sin descartar tinta. `undo`/`redo` solo sobre comandos ya ejecutados; un comando pendiente no se puede deshacer; si la transacción falla, rollback y `Result.failure`; los comandos son idempotentes por `id`; el orden de commits es el orden de `submit` dentro de cada carril. Test con 64 elementos en cola y escritura continua.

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
enum class Surface { CHROME, CANVAS, LIBRARY }
class PalmArbiter(private val policy: PalmPolicy, private val surface: Surface) {
    fun onTouch(event: MotionEvent): RoutingDecision
    fun sample(): ContactSample?
}
```
`RoutingDecision` es `Ui`, `Canvas`, `Discard` o `Navigate`. `RootInputGate` intercepta `dispatchTouchEvent` en la raíz y hace hit-test de superficie: en chrome deja pasar taps pequeños/cortos y rechaza solo contactos grandes/ambiguos o con trazo activo; en canvas delega en `PalmArbiter`. Hace bypass cuando `AccessibilityManager.isTouchExplorationEnabled` o switch access está activo. `PalmArbiter` mantiene contexto por superficie. `PageAppendPolicy.shouldPromote(visibleFraction, velocity, dwellMs, minFlingVelocity): Boolean` devuelve true solo si `visibleFraction >= 0.5`, `velocity <= 0.5 * minFlingVelocity` y `dwellMs >= 300`.

### B.5 Routes

```kotlin
sealed interface AppRoute {
    data object Library; data class Editor(val notebookId: NotebookId)
    data object Settings; data object Diagnostics; data object Calibration
    data object About; data class PageManager(val notebookId: NotebookId)
    data object Recovery
}
```

### B.6 Ports and platform interfaces

```kotlin
interface NotebookPort {
    suspend fun folders(): List<Folder>
    suspend fun notebooks(folderId: FolderId?): List<Notebook>
    suspend fun saveFolder(folder: Folder)
    suspend fun saveNotebook(notebook: Notebook)
    suspend fun deleteFolder(id: FolderId)
    suspend fun deleteNotebook(id: NotebookId)
}
interface CalibrationPort {
    suspend fun save(record: CalibrationRecord, samples: List<CalibrationSample>)
    suspend fun active(): CalibrationRecord?
}
interface AssetPort {
    suspend fun import(stream: InputStream, mime: String): AssetHash
    fun resolve(hash: AssetHash): File
    suspend fun gc()
    fun freeSpaceBytes(): Long
}
interface ExportPort { suspend fun png(pageId: PageId): Uri; suspend fun pdf(pageIds: List<PageId>): Uri }
interface BackupPort { suspend fun backup(): BackupResult; suspend fun restore(uri: Uri): RestoreResult }
interface ClockPort { fun now(): Long }
interface BitmapBudget {
    fun tryReserve(bytes: Int, priority: Priority): Boolean
    fun release(bytes: Int)
    fun trimTo(bytes: Int)
    fun peakBytes(): Int
}
interface RootInputGate {
    fun attach(activity: Activity, chromeBounds: () -> Rect, canvasBounds: () -> Rect)
    fun setAccessibilityBypass(enabled: Boolean)
}
```
`Priority` es `Draft`, `Active`, `Neighbor`, `Pdf`, `Image`, `Transient`; la eviction se ejecuta en orden inverso. `RootInputGate` se instala en `MainActivity.dispatchTouchEvent` y obtiene bounds del chrome/canvas.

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
- Cobertura: Kover 0.8.3; tarea `koverXmlReport`; 85% de líneas en `domain.command`, `domain.policy` y `data.db`; la cobertura instrumentada se mergea con la unitaria.
- Formato: ktlint 1.5.0; tarea `ktlintCheck`; se ejecuta en CI y en Fase 1.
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
| `PageAppendPolicyTest` | visibleFraction/velocity/dwell | combinar umbrales | promueve solo si 50%, 300 ms y velocity ≤0.5*minFling |
| `PalmArbiterTest` | contactos sintéticos | palma primero, lápiz primero, ambiguo, toggle off | rol, no bloqueo, decisión esperada |
| `CalibrationTest` | muestras multimodales por clase | calcular, guardar, reset | stats por clase, gap, solapamiento detectado |
| `ShapeSnapPolicyTest` | puntos de línea/rect/elipse | hold 450 ms, mover, levantar | figura ajustada o cancelada |
| `DatabaseTest` | DB temporal | insert/reorder/delete, CRC, draft | WAL, FK, CRC, draft recuperable |
| `PdfRenderTest` | `sample.pdf` y PDF hostil | abrir, renderizar 0/90/180/270, crop, oversized/501 páginas | dimensiones, error tipado, sin crash |
| `PageCanvasRenderTest` | 10k trazos, 5 capas, resaltador sobre PDF | render below/active/above, capa intermedia, highlighter multiply | orden visual, blend de resaltador, golden diff <= 1% |
| `InputGateTest` | editor con toolbar | palma sobre toolbar, tap de dedo, tap de lápiz, dos dedos, TalkBack, modo guante, toggle off | palma descartada, taps/gestos normales pasan, chrome en guante no dibuja |
| `BackupRestoreTest` | notebook con assets y backup manipulado | backup con intento de escritura, restore limpio, checksum mismatch, zip-slip, página oversized/DB inválida, kill | resumen, rechazo de escritura, rollback, sin pérdida |
| `CrashRecoveryTest` | `clean_exit=0`, drafts y trazos en cola | abrir, keep/discard | aviso, drafts parciales, sin pérdida confirmada |
| `ExportTest` | página con capas ocultas | PNG 200 DPI y PDF | dimensiones, capas visibles, tamaño |
| `SchemaMigrationTest` | DB v1 | migrar a v2 | `archived_at` existe, filas viejas NULL, `user_version=2` |

### C.5 Fixtures

- `app/src/androidTest/assets/fixtures/sample.pdf`: página 1 A4 0°, página 2 A4 90°, página 3 Letter 0°, página 4 Letter 180°; generado por `scripts/make_fixtures.ps1`; hash en `docs/measurements/fixtures.sha256`.
- `app/src/androidTest/assets/fixtures/hostile.pdf`: 501 páginas / página 100k×100k pt para caps; generado por el mismo script.
- `app/src/androidTest/assets/fixtures/sample.png`: 800×1280, bloques rojo/azul/verde; generado por el mismo script.
- `app/src/androidTest/assets/golden/page_highlighter.png` y `page_layer_order.png`: golden de resaltador/capa; generados por el script y verificados por hash.
- `app/src/main/assets/fonts/NotoSans-Regular.ttf` y `Bold.ttf`: Google Fonts/Noto, OFL 1.1; hash en `docs/measurements/fixtures.sha256`.
- `scripts/make_fixtures.ps1` descarga Noto Sans, genera PDF/PNG/hostile/golden y escribe el archivo de hashes.

### C.6 Commands and artifacts

```text
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew ktlintCheck
./gradlew koverXmlReport
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
./gradlew assembleCutRelease
./gradlew bundleRelease
aapt dump permissions app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

Comandos filtrados por gate:

```text
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.maxigp0.openbook.data.DatabaseTest
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.maxigp0.openbook.pdf.PdfRenderTest
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.maxigp0.openbook.render.PageCanvasRenderTest
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.maxigp0.openbook.render.InputGateTest
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.maxigp0.openbook.data.BackupRestoreTest
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.maxigp0.openbook.data.CrashRecoveryTest
```

Si ABI splits produce varios APKs, `scripts/phase0.ps1` selecciona explícitamente `app-arm64-v8a-debug.apk`; no falla por múltiples APKs. La Fase 0 guarda PSS, frame times, latencia de commit y resultados en `docs/measurements/phase0.md`.

## Appendix D: Component-to-File Map

| Componente / clase | Archivo | Paquete |
| --- | --- | --- |
| `Folder`, `Notebook`, `Page`, `Layer`, `Element`, `Transform`, `PageSize`, `PaperTemplate`, `CalibrationRecord`, `CalibrationSample`, `ClassStats`, `ClassProtector`, `PageAnchor`, `Rect`, `DraftStroke`, `PendingStroke` | `domain/model/Models.kt` | `domain.model` |
| `Selection` | `domain/model/Selection.kt` | `domain.model` |
| `PdfCrop` | `domain/model/PdfCrop.kt` | `domain.model` |
| `NotebookDocument`, `SentinelPage` | `domain/model/NotebookDocument.kt` | `domain.model` |
| `Command`, comandos concretos, `CompositeCommand` | `domain/command/Commands.kt` | `domain.command` |
| `CommandStack` | `domain/command/CommandStack.kt` | `domain.command` |
| `CommandExecutor`, `SaveState` | `domain/command/CommandExecutor.kt` | `domain.command` |
| `TransactionCommandExecutor` | `data/db/TransactionCommandExecutor.kt` | `data.db` |
| `PalmPolicy`, `PageAppendPolicy`, `ShapeSnapPolicy`, `LayerScope` | `domain/policy/Policies.kt` | `domain.policy` |
| `TransactionPort`, `AssetPort`, `ExportPort`, `BackupPort`, `ClockPort`, `NotebookPort`, `CalibrationPort` | `domain/port/Ports.kt` | `domain.port` |
| `NotebookService`, `CalibrationService` | `domain/service/` | `domain.service` |
| `ExportService`, `BackupService`, `PdfImportService` | `app/service/` | `app.service` |
| `OpenBookDatabase`, `Schema`, `Migrations`, `TransactionRunner` | `data/db/` | `data.db` |
| `LibraryDaos`, `PageDaos`, `ElementDaos`, `AssetDaos`, `EntityMappers` | `data/db/` | `data.db` |
| `AssetStore`, `AssetHasher`, `ImageDecoder` | `data/asset/` | `data.asset` |
| `BackupManager`, `BackupManifest`, `BackupArchive`, `RestoreVerifier`, `Checksums` | `data/backup/` | `data.backup` |
| `SettingsRepository`, `CalibrationRepository` | `data/settings/` | `data.settings` |
| `MuPdfDocument`, `MuPdfPageRenderer`, `PdfBitmapCache`, `PdfPageKey`, `PdfPageInfo`, `PdfError` | `pdf/` | `pdf` |
| `PageCanvasView`, `PageRibbonLayout`, `PageRenderer`, `PageRenderCache`, `UnderlayRenderer`, `InkRenderer`, `DirtyRegion`, `SelectionOverlay`, `TextLayoutRenderer`, `ImageRenderer`, `ShapeRenderer`, `PageThumbnailRenderer`, `BitmapBudget` | `render/` | `render` |
| `EditorController` | `render/EditorController.kt` | `render` |
| `PointerClassifier`, `PalmArbiter`, `PalmTypes`, `GestureRouter`, `ContactSample`, `CalibrationProbeView`, `ToolController`, `SelectionController`, `RootInputGate` | `render/input/` | `render.input` |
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
| `OpenBookApplication`, `MainActivity`, `AppContainer`, `OpenBookApp`, `FeatureFlags`, `AppRoute`, `AppNavigator` | `app/` y `navigation/` | `app`, `navigation` |
| `AppDispatchers`, `AtomicFile`, `FileUtils`, `Json`, `Time` | `util/` | `util` |

## Verification Plan

- **Build:** `./gradlew assembleDebug`, `./gradlew assembleRelease` y `./gradlew bundleRelease`; 0A verifica el skeleton de build y Fase 1 el shell vacío.
- **Unit tests:** `./gradlew testDebugUnitTest`; `./gradlew koverXmlReport` con 85% de líneas en `domain.command`, `domain.policy` y `data.db`; la cobertura instrumentada se mergea con la unitaria.
- **Lint y formato:** `./gradlew lintDebug` y `./gradlew ktlintCheck`; sin errores de Android Lint ni de formato.
- **Instrumented tests:** `./gradlew connectedDebugAndroidTest` en la tablet objetivo; cubre SQLite, MuPDF, canvas, `InputGate`, migración v1→v2, backup/restore hostil y exportación.
- **Permisos:** `aapt dump permissions app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` no debe mostrar `android.permission.INTERNET` ni permisos de almacenamiento compartido; si el split cambia el nombre, `scripts/phase0.ps1` resuelve el APK.
- **Licencias:** `LICENSE` AGPL-3.0 presente; `NOTICE` y `THIRD_PARTY_LICENSES.md` incluyen MuPDF, Noto Sans, AndroidX, Compose y Kotlin; About muestra la fuente tipográfica Noto Sans y el enlace/oferta de código fuente AGPL.
- **0A:** protocolo de `docs/measurements/phase0.md`; contacto de punta/palma, 10.000 trazos, 5 capas, fondos sintéticos, 100 páginas, 60 s de escritura. Comandos `assembleDebug` + `adb am start` del `SpikeActivity`; mide PSS/frame/latencia y verifica el pico de 92 MB (72+20; PSS aparte). Go/no-go de palma y 5 vs 3 capas antes de Fase 1.
- **0B:** persistencia/PDF/backup después de Fases 3–4, antes de la UI. `connectedDebugAndroidTest` filtrado para `DatabaseTest`, `PdfRenderTest`, `BackupRestoreTest` y `CrashRecoveryTest`; 1.000 trazos con kills, cola de 64 elementos, backup/restore, kill durante backup/restore y corpus hostil PDF/ZIP con native crash. Decide `NORMAL` vs `FULL`/power loss declarado y el go/no-go antes de Fase 5.
- **Manual:** escribir con la palma apoyada, calibrar, apagar/encender rechazo, importar PDF, recortar, reabrir, reordenar, exportar PNG/PDF, backup y restore en instalación limpia.
- **Release:** APK/AAB firmado con `keystore.properties`; R8 y splits por ABI; `assembleCutRelease` compila; tamaño medido; sin INTERNET; enlace de código fuente en About; crash marker y recuperación probados en el dispositivo.

--------------------------------------------------------------------------------

*Drafted with EGM*
