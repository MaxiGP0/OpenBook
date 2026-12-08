# OpenBook

* **Author:** Máximo Gomez Pessoa
* **Status:** Proposed
* **Date:** 2026-12-08

--------------------------------------------------------------------------------

## Overview

OpenBook es una app Android nativa para tomar notas a mano en una tablet genérica de 10 pulgadas (800x1280, 4 GB de RAM, Android 15) con un lápiz capacitivo pasivo. Android reporta ese lápiz como un dedo: no hay presión, hover, botones ni borrador en el extremo. La app funciona sin nube, sin cuentas, sin permiso de internet y sin telemetría. No usa animaciones decorativas; el scroll y los cambios de estado de la interfaz son inmediatos.

El producto sigue la forma de Samsung Notes: carpetas y cuadernos con color, páginas fijas A4 o de tamaño elegido, plantillas rayada, cuadriculada y lisa, capas, bolígrafo, resaltador, borrador de trazo, lazo, cuadros de texto, imágenes y PDF anotables sin modificar el original. Las páginas se apilan verticalmente en una cinta continua: se prepara una página nueva del tipo elegido debajo de la última y las páginas se pueden reordenar. La exportación produce PNG por defecto; el PDF se arma desde las páginas renderizadas. El backup manual es un archivo aparte y verificable.

La revisión del concepto encontró que la idea es viable, pero no con sus supuestos actuales sin examinar. Las decisiones que dominan el diseño son: el rechazo de palma solo-software es una hipótesis sin medir; el documento debe ser vectorial con IDs estables y journal de operaciones; el scroll infinito necesita una página centinela y virtualización; y cinco capas, cuadros de texto y rotación multiplican el costo y necesitan una arquitectura de render específica o un recorte por etapas.

## The Problem

Las apps de notas que existen para Android no encajan con este hardware. Muchas dependen de una cuenta o de la nube, animan transiciones que en una tablet de 4 GB se sienten lentas, o asumen un lápiz activo con presión, hover y rechazo de palma. La tablet objetivo no tiene digitizador activo: el lápiz es capacitivo y el sistema lo trata como un dedo. Sin una capa de software, la palma apoyada dibuja trazos o bloquea la punta.

El problema central es de entrada, no de dibujo. La app solo puede usar tamaño de contacto, movimiento, orden de llegada y los ejes que reporte el panel. Un umbral único no alcanza: una palma que llega primero puede convertirse en el puntero activo y bloquear el lápiz; una palma que pasa el filtro puede dibujar un trazo largo. La propuesta es arbitrar contactos por rol y contexto, calibrar con el lápiz real y aceptar que la heurística puede fallar; por eso el deshacer inmediato y el interruptor de rechazo son parte del producto, no extras.

El segundo problema es el PDF. El usuario necesita importar hojas enteras, hojas seleccionadas o una parte de una hoja, y anotar encima sin que el archivo original cambie. Muchas apps reescriben el PDF o aplanan las anotaciones. OpenBook separa el PDF inmutable de la capa de anotaciones editable, y guarda los recortes como referencias a la página original más un rectángulo, no como bitmaps horneados.

El tercer problema es la organización y la expresión. El usuario quiere carpetas y cuadernos con color, páginas fijas con plantillas, capas, bolígrafo, resaltador, borrador de trazo, lazo con transformaciones, cuadros de texto, imágenes, figuras, exportación y backup. Todo debe funcionar sin conexión, en español e inglés, con modo claro/oscuro y diseño para zurdos. La solución propuesta es una app Kotlin nativa, con documento vectorial, journal de operaciones, render de PDF en el dispositivo, virtualización de páginas, calibración de palma, backup verificable y diagnóstico local. Esta etapa produce el diseño; no escribe código de producción.

## Goals

1. **App nativa y local.** Kotlin sobre Android, sin permiso de internet, sin cuentas, sin nube y sin telemetría. Todos los datos viven en almacenamiento privado de la app y se exportan por un backup manual.
2. **Rendimiento medible en la tablet objetivo.** 60 fps al escribir y hacer scroll; dibujo de página por debajo de 8 ms; arranque en frío por debajo de 1 s; biblioteca interactiva por debajo de 1.5 s; primera página del cuaderno por debajo de 500 ms; página agregada por debajo de 100 ms; primer PDF por debajo de 1 s; presupuesto de bitmaps residentes de 48 MB.
3. **Escribir y organizar.** Carpetas y cuadernos con color; páginas A4 o de tamaño elegido; plantillas rayada, cuadriculada y lisa; cinta vertical continua con página centinela; gestor de páginas para reordenar, insertar, borrar y duplicar.
4. **Herramientas de expresión.** Bolígrafo, resaltador, borrador de trazo completo, colores, grosores, deshacer y rehacer; hasta cinco capas con visibilidad, orden, opacidad y capa activa, con fallback a tres si el spike de rendimiento falla; figuras; corrección al mantener presionado con vista previa; lazo con mover, escalar, rotar, duplicar, borrar y recolorear; cuadros de texto mínimos; imágenes desde la galería.
5. **PDF sin modificar el original.** Importar un PDF entero o páginas seleccionadas como fondos; mantener el archivo original intacto; guardar las anotaciones aparte y seguir editándolas al reabrir; recortar una región de una página y colocarla como imagen en cualquier página; render asíncrono por página visible.
6. **Rechazo de palma calibrable.** Calibración guiada con feedback en vivo, registro persistido, interruptor de encendido/apagado y deshacer inmediato. Criterios: al menos 99% de los intentos de lápiz empiezan al primer contacto; menos de una marca de palma cada 10 minutos; sin latencia agregada. Si las distribuciones de tamaño se solapan, el diseño debe declarar el guante o el cambio de hardware como fallback.
7. **Durabilidad y recuperación.** Cada trazo terminado se confirma antes de aceptar el siguiente; el trazo en curso se checkpointa; hay marca de caída, aviso de recuperación y journal reproducible. Un crash no pierde trazos confirmados. El backup lleva manifiesto, checksums, conteos y restauración con dry-run.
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
- **Recorte por rendimiento:** si el spike o la Fase 2 no cumplen, el orden de recorte es rotación de lazo, rotación de cuadros de texto, y luego capas adicionales.

## Critical User Journeys (CUJs)

### CUJ 1: Escribir una página con la palma apoyada

* **Given**: La app está instalada, el cuaderno tiene una página A4 rayada y la herramienta activa es bolígrafo.
* **When**: El usuario apoya la palma y escribe una frase; levanta el lápiz y sigue escribiendo.
* **Then**: Los trazos aparecen a 60 fps; la palma no deja trazos; si aparece una marca de palma, un solo deshacer la quita; el journal confirma cada trazo; al cerrar y reabrir, todo sigue ahí.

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
* **Then**: El registro de calibración queda guardado; el interruptor muestra su efecto; al reabrir aparece el aviso de recuperación con los trazos confirmados; no se pierde ningún trazo confirmado; el bundle de diagnóstico incluye la calibración y los contadores.

## Technical Plan (Architecture)

### 1. Decisiones fijadas

| Decisión | Elección | Consecuencia |
| --- | --- | --- |
| UI y render | Compose para pantallas y barras; `PageCanvasView` personalizada para el lienzo, el input y la virtualización | Control directo de invalidación, dirty rects y presupuesto de frame; dos paradigmas que hay que aislar con una interfaz angosta |
| Almacenamiento | SQLite WAL con assets direccionados por contenido (SHA-256) | Transacciones, migraciones y consultas; escritura de blobs y checkpoint que hay que medir |
| PDF | MuPDF `fitz` 1.28.5 desde `https://maven.ghostscript.com` | Mejor compatibilidad y calidad; librerías nativas y obligaciones AGPL |
| Licencia | AGPL-3.0 | Todo el código distribuido queda bajo AGPL-3.0; sin Play Services, Crashlytics, ads ni componentes propietarios; se incluye `LICENSE` y oferta de código fuente |
| minSdk / target | 26 / 35 | Cobertura amplia sin depender de APIs de scoped storage; Android 15 como objetivo |
| Paquete | `io.github.maxigp0.openbook` | Identidad estable para el repo y el APK |
| Undo | 50 pasos en memoria, sin persistencia entre reinicios | Bajo consumo; un crash recupera el documento confirmado, no el historial |
| Capas | 5 en la UI, formato abierto a más, fallback a 3 | Requiere underlay más capa activa; el fallback se decide en el spike |
| Export | PNG a 200 DPI por defecto; PDF desde páginas renderizadas | Una sola vía; no reemplaza al backup |
| Fuente de texto | Noto Sans incluida (OFL) | Métricas estables entre dispositivos y en la exportación |
| Módulos | Un módulo Gradle `app` con paquetes y interfaces estrictas | Menos piezas de build para un maintainer solo; los límites se sostienen con interfaces y tests, y se pueden separar en módulos después |

No existen archivos de producción todavía. Todos los componentes de esta sección son nuevos. La estructura de carpetas y la lista completa de archivos se detallan en el Plan de Implementación.

### 2. Diagrama de arquitectura

```text
+------------------------------------------------------------------+
| Compose UI                                                       |
|  Library | Editor shell | Settings | Diagnostics | Page manager  |
|  toolbar, layer panel, text overlay, dialogs, calibration screen |
+-------------------------------|----------------------------------+
                                | AndroidView
+-------------------------------v----------------------------------+
| PageCanvasView (custom View)                                     |
|  PageRibbonLayout -> PageRenderer -> underlay + active caches    |
|  PointerClassifier -> PalmArbiter -> GestureRouter -> Tool       |
+----------------|-------------------------------|-----------------+
                 |                               |
+----------------v----------------+   +----------v-----------------+
| Domain                          |   | PDF                        |
|  model, commands, undo stack    |   |  MuPDF Document/Page/Pixmap|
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

La dirección de dependencias es `ui -> domain/data/render/pdf`; `render -> domain/pdf`; `data -> domain`; `pdf` recibe un descriptor de archivo y no conoce la UI. `domain` no depende de Android salvo anotaciones. `PageCanvasView` no muta el documento: emite comandos a `EditorController`.

### 3. Límites de componentes

- **`domain.model`**: `Notebook`, `Page`, `Layer`, `Element` (`StrokeElement`, `TextElement`, `ImageElement`, `PdfCropElement`, `ShapeElement`), `PageSize`, `PaperTemplate`, `Transform`, `Tool`, `CalibrationRecord`, `PageAnchor`.
- **`domain.command`**: `Command`, `CompositeCommand`, `CommandStack`, y los comandos de página, capa, elemento, estilo y transformación. Cada comando conoce su `execute` y su `undo`.
- **`domain.policy`**: `PalmPolicy` (umbrales y decisiones), `PageAppendPolicy` (centinela), `ShapeSnapPolicy`, `LayerScope`.
- **`data.db`**: `OpenBookDatabase`, migraciones, DAOs de carpetas, cuadernos, páginas, capas, elementos, assets, drafts, calibración y settings. Un solo writer; lecturas en `Dispatchers.IO`.
- **`data.asset`**: `AssetStore` con SHA-256, rutas `files/assets/<prefijo>/<hash>`, referencia por `asset_refs`, recolección de basura y comprobación de espacio libre.
- **`data.backup`**: `BackupManager`, manifiesto, checksums, exportación atómica, dry-run de restauración y migraciones.
- **`data.settings`**: preferencias de lateralidad, tema, idioma, última página y calibración activa.
- **`render`**: `PageCanvasView`, `PageRibbonLayout`, `PageRenderer`, `PageRenderCache`, `UnderlayRenderer`, `InkRenderer`, `DirtyRegion`, `SelectionOverlay`.
- **`render.input`**: `PointerClassifier`, `PalmArbiter`, `GestureRouter`, `ToolController`, `ContactSample`.
- **`render.tools`**: `PenTool`, `HighlighterTool`, `EraserTool`, `LassoTool`, `ShapeTool`, `TextTool`, `ImageTool`, `HandTool`.
- **`pdf`**: `MuPdfDocument`, `MuPdfPageRenderer`, `PdfBitmapCache`, `PdfPageKey`, `PdfCrop`.
- **`ui.library`**, **`ui.editor`**, **`ui.settings`**, **`ui.diagnostics`**, **`ui.text`**: pantallas y overlays Compose.
- **`export`**: `PngExporter`, `PdfExporter`, `ShareFileProvider`.
- **`diag`**: `CrashMarker`, `DiagnosticsLog`, `Counters`, `SupportBundle`.
- **`app`**: `Application`, `MainActivity`, navegación, inyección de dependencias manual y wiring.

### 4. Modelo de datos y esquema SQLite

Base de datos única por instalación: `databases/library.db`. Un cuaderno no es un archivo separado; sus páginas y elementos son filas. Los assets son archivos inmutables fuera de la base.

Tablas principales:

| Tabla | Columnas clave | Propósito |
| --- | --- | --- |
| `folders` | `id` TEXT PK, `name`, `color`, `position`, `created_at`, `updated_at` | Carpetas con color y orden |
| `notebooks` | `id` TEXT PK, `folder_id`, `title`, `color`, `cover`, `default_template`, `page_width_mm`, `page_height_mm`, `page_dpi`, `orientation`, `created_at`, `updated_at`, `deleted_at` | Cuadernos y tamaño de página |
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
- `PRAGMA journal_mode=WAL`, `foreign_keys=ON`, `synchronous=NORMAL`, `busy_timeout=5000`. `synchronous=NORMAL` protege contra la muerte del proceso; una pérdida de energía puede perder la última transacción. Si se exige durabilidad ante corte de energía, el spike evalúa `FULL`.
- Un solo `Writer` con cola acotada. Las lecturas no bloquean al writer.
- `meta.clean_exit` se pone en `0` al arrancar y en `1` cuando no hay escrituras pendientes ni trazo activo al pasar a segundo plano. No se usa `onDestroy` como garantía.

### 5. Durabilidad, recuperación y backup

- **Commit por trazo:** al levantar el lápiz se ejecuta un comando `AddElement` en una transacción. La UI puede aceptar el siguiente trazo solo cuando el writer confirmó el anterior o cuando la cola tiene espacio; si la cola se llena, se aplica backpressure visible, no se descarta el trazo.
- **Checkpoint del trazo en curso:** cada 500 ms o 64 puntos se actualiza `draft_strokes` con los puntos acumulados. Al confirmar el trazo se borra el draft y se inserta el elemento en la misma transacción.
- **Recuperación:** al abrir, SQLite reproduce el WAL. Si `clean_exit=0`, se ejecuta `PRAGMA quick_check` y se leen los drafts. El aviso muestra cuaderno, páginas, trazos confirmados, drafts, secuencia y timestamp. El usuario elige conservar los drafts (se promueven a elementos) o descartarlos. El resultado se registra en diagnóstico.
- **Backup:** `BackupManager` pausa al writer, ejecuta `wal_checkpoint(FULL)`, copia `library.db` y `files/assets/` a un ZIP temporal con `manifest.json` (versión de esquema, build, conteos, checksums), hace `fsync` y renombra atómicamente. La restauración verifica el manifiesto y los checksums en un directorio temporal, muestra un resumen y recién entonces cierra la base, reemplaza los archivos y reabre. Un backup de versión mayor se rechaza; uno menor pasa por migraciones.
- **Corrupción:** `quick_check` en recuperación; CRC por elemento; escalera de degradación: abrir en solo lectura, saltar la página fallida e informar, abrir drafts para salvataje, exportar lo que parseó. Nunca se reescribe en silencio un cuaderno que no parsea.
- **Migraciones:** `schema_version` en `meta` y `PRAGMA user_version`; lista de migraciones; copia previa a migrar; verificación de conteos; log de migración en diagnóstico. Una app vieja rechaza un esquema nuevo en modo escritura y ofrece solo lectura más exportación.

### 6. Render, memoria y páginas

`PageCanvasView` es una `View` hardware-acelerada dentro de `AndroidView`. `PageRibbonLayout` calcula los rectángulos de las páginas visibles a partir del tamaño físico, el zoom y el offset. Solo se materializan la página visible y un vecino a cada lado; el resto son metadatos.

Cada página visible usa dos bitmaps:

- **Underlay:** fondo (plantilla, PDF o imagen) más todas las capas inactivas visibles, ya compuestas.
- **Active cache:** los elementos ya terminados de la capa activa, dibujados una vez.
- **Live stroke:** solo el trazo en curso se redibuja por frame.

Al levantar el lápiz, el trazo se dibuja en el active cache y se confirma en la base. Al cambiar de capa activa, visibilidad, orden u opacidad, se reconstruyen underlay y active cache. Al editar o borrar un elemento, se invalida la región afectada o se reconstruye la página si la operación es masiva.

Reglas de rendimiento:

- `onDraw` no asigna objetos; `Paint`, `Path`, `Rect` y buffers se reutilizan.
- El trazo en vivo invalida solo su `DirtyRegion`; se usa `postInvalidateOnAnimation` únicamente mientras el puntero está abajo.
- No se usa `saveLayer` en el camino del trazo activo; el resaltador se dibuja con alpha y blend directo sobre el bitmap correspondiente.
- Sin fling, sin zoom animado y sin transiciones decorativas. El scroll sigue a los dedos; el zoom se aplica en el frame siguiente.
- El caché de páginas es un `LruCache<PageId, PageRenderCache>` con presupuesto de 48 MB; `sizeOf` suma `byteCount` de los bitmaps. Se evicta por página completa.
- El caché de PDF es independiente, con tope de 24 MB y clave `(assetHash, pageIndex, scale, crop)`.
- Las imágenes importadas se decodifican subsampleadas a un máximo de 2x su tamaño de despliegue; su bitmap decodificado también vive en un LRU.
- El zoom máximo de v1 es 4x. La página se renderiza a 1x para lectura normal y se re-renderiza a 2x cuando el zoom supera 1.5x; solo una página de alta resolución se retiene por vez.
- El estado idle no tiene draw calls ni loop de `Choreographer`.

Presupuesto de memoria:

| Elemento | Presupuesto |
| --- | --- |
| Underlay + active cache de la página activa | hasta 16 MB |
| Páginas vecinas aplanadas | hasta 12 MB |
| Caché PDF | 24 MB |
| Imágenes decodificadas | hasta 8 MB |
| Total de bitmaps de contenido | 48 MB |
| Undo en memoria | 8–16 MB |

### 7. Input y rechazo de palma

`PointerClassifier` lee de cada `MotionEvent` el tamaño, `major`, `minor`, tipo de herramienta, presión si existe, movimiento, orden de llegada y zona de la página. El lápiz se reporta como `TOOL_TYPE_FINGER`; el clasificador no depende de ese campo.

`PalmArbiter` es una máquina de estados con estas reglas:

- Al bajar un contacto no se compromete de inmediato; se clasifica con una ventana corta de movimiento y tamaño.
- Contacto pequeño que se mueve: candidato a lápiz. Contacto grande: palma, inerte. Contacto ambiguo: se acepta como lápiz, se marca y alimenta la calibración; un solo undo lo quita.
- Una palma que llega primero nunca bloquea un lápiz que llega después.
- Una palma que llega durante un trazo se ignora; el puntero activo conserva el trazo hasta que se levanta.
- Dos contactos similares que se mueven juntos son navegación (pan/zoom). Un contacto pequeño que se mueve junto a uno grande y estacionario es lápiz, no navegación.
- Los contactos rechazados no pueden tocar la barra de herramientas ni activar botones.
- La herramienta "mano" es un modo explícito para navegar con un dedo; no dibuja.
- El interruptor de rechazo apagado desactiva el filtro de tamaño: un contacto dibuja, dos navegan. Es el modo de diagnóstico y de guante.

Calibración: pantalla dedicada con un `View` de prueba que muestra en vivo tamaño, `major`, `minor`, cantidad de contactos y la decisión. Guía al usuario a dibujar con la punta, tocar con el dedo, apoyar la palma y repetir con y sin protector. Calcula min/mediana/p95/max, sugiere umbrales con una brecha y guarda el registro. El usuario puede ajustar los umbrales, resetear y recalibrar. El registro viaja en el bundle de diagnóstico.

Registro de decisiones: timestamp, tamaños reportados, decisión, umbral vigente y zona gruesa de la página. Nunca se guardan coordenadas de tinta, paths, bitmaps ni texto del PDF.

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
- **Caché:** `PdfBitmapCache` con clave `(assetHash, pageIndex, scale, crop)`, tope de 24 MB. Se empieza a 1x; 2x solo para zoom o recorte acotado. Mientras no hay bitmap se dibuja la plantilla.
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
- **Backup:** archivo `.openbook` (ZIP) con `manifest.json`, `library.db` checkpointed y `assets/`; manifiesto con versión, build, conteos, checksums y lista de assets; escritura temporal, `fsync`, rename atómico; restauración con dry-run y resumen; migraciones; rechazo de versiones nuevas.
- **Diagnóstico:** logs rotativos de 1–2 MB en las últimas cinco ejecuciones; crash marker; contadores de contactos recibidos, trazos renderizados, trazos confirmados, latencia de commit, frames fuera de presupuesto, fallos de append y operaciones de página; registro de calibración; definición escrita de "trazo perdido". El bundle se exporta a un ZIP local, sin tinta ni texto del PDF.
- **Privacidad:** sin permiso de INTERNET; datos en almacenamiento privado; sin telemetría; el diagnóstico es iniciado por el usuario.
- **Corrupción:** `quick_check`, CRC por elemento y escalera de salvataje; log de página, registro y etapa.

### 13. Requisitos no funcionales

- **Rendimiento:** 60 fps al escribir y hacer scroll; página por debajo de 8 ms; arranque en frío por debajo de 1 s; biblioteca por debajo de 1.5 s; primera página por debajo de 500 ms; página agregada por debajo de 100 ms; primer PDF por debajo de 1 s. Se miden con `FrameMetrics`, `Choreographer`, PSS y tiempos de apertura.
- **Memoria:** 48 MB de bitmaps de contenido; 24 MB de PDF; LRU y evicción por página; sin `largeHeap`.
- **Almacenamiento:** assets por hash y refcount; recolección de basura; chequeo de espacio libre antes de importar y exportar; backup con espacio para payload más 10% y piso de 500 MB.
- **Seguridad:** sin red; sin secretos; sin permisos de almacenamiento compartido; archivos privados; el PDF original queda fuera del alcance de escritura.
- **Rollout/rollback:** esquema versionado; copia previa a migrar; rechazo de esquema nuevo en escritura; backup/restore como rollback manual; no se promete downgrade de APK.
- **Compatibilidad:** minSdk 26, target 35; MuPDF 1.28.5; Compose; ABIs arm64-v8a y armeabi-v7a.
- **Testing:** unitarios de comandos, undo, orden de páginas, PalmArbiter, manifiesto y migraciones; instrumentados de SQLite, MuPDF, canvas y backup; fixture de cuaderno v1; prueba de kill en cada fase de escritura; prueba de backup y restore en instalación limpia; spike manual en la tablet.

### 14. Riesgos y mitigaciones

| Riesgo | Mitigación |
| --- | --- |
| Las distribuciones de tamaño de punta y palma se solapan | Compuerta de medición; si se solapan, guante o cambio de hardware; el modo de umbral manual queda disponible |
| Cinco capas no sostienen 60 fps | Underlay más capa activa; fallback a tres capas; el spike decide antes de la UI completa |
| SQLite WAL no cumple la latencia de commit | Un writer, transacciones por trazo, checkpoint medido; si falla, se evalúa journal append-only antes de cambiar el modelo |
| MuPDF AGPL limita dependencias | La app es AGPL-3.0; se excluyen Play Services, ads y telemetría; se incluye LICENSE y oferta de fuente |
| El APK crece por las librerías nativas | Splits por ABI o App Bundle; medir en el spike |
| El `PageCanvasView` se vuelve un monolito | Interfaz angosta con `EditorController`; render, input y comandos separados; tests de cada boundary |
| El scroll infinito crea páginas en blanco | Centinela con velocidad, visibilidad y debounce; una por gesto; undo; botón explícito |
| PDFs raros fallan en MuPDF | Manejo de error por página, placeholder y diagnóstico; el archivo original no se toca |
| La scope es grande para un maintainer | Orden de recorte: rotación de lazo, rotación de texto, capas adicionales; se actualiza el brief en cada recorte |

### 15. Spike de Fase 0

Antes de construir la UI completa se ejecutan tres pruebas en la tablet:

1. **Entrada:** pantalla de prueba que registra tamaño, `major`, `minor`, presión, tipo de herramienta y orden de llegada para punta, dedo, palma, borde de palma y ambas manos, con y sin protector. Se calculan distribuciones y se decide si el rechazo solo-software es viable. Si no, se documenta el guante o el cambio de hardware.
2. **Render y memoria:** prototipo de `PageCanvasView` con cinco capas, 10.000 trazos, fondo PDF, 100 páginas y 60 segundos de escritura continua. Se miden PSS, tiempos de frame, latencia de trazo, apertura de cuaderno, append y primer PDF. Se verifica el presupuesto de 48 MB.
3. **Persistencia:** 1.000 trazos confirmados, kill del proceso en 100 puntos aleatorios, recuperación, backup y restore en instalación limpia. Se mide la latencia de commit y el crecimiento del WAL.

Criterios de pase: presupuestos de la sección 13, cero trazos confirmados perdidos, recuperación menor a 500 ms para una página típica, y una decisión explícita sobre palma y capas. Si un criterio falla, se aplica el recorte correspondiente antes de continuar.

## Alternatives Considered

### 1. Compose puro para UI y lienzo

* **Pros**: una sola pila, menos código, iteración de UI más rápida y menos interop.
* **Cons**: menos control de invalidación y dirty rects; el dibujo de trazos largos y la virtualización de la cinta dependen del pipeline de Compose; el riesgo de frame en la tablet es mayor.
* **Reason for Rejection**: Rechazada por el autor: prefiere el control directo de una View para el lienzo y acepta el costo de mantener dos paradigmas.

### 2. Vistas Android puras para toda la UI

* **Pros**: rendimiento predecible, sin runtime de Compose, control directo del lienzo y de `RecyclerView`.
* **Cons**: más boilerplate, theming y componentes más lentos de escribir; menos flexibilidad para la UI de biblioteca, ajustes y overlays.
* **Reason for Rejection**: Rechazada por el autor: Compose para las pantallas y una View aislada para el lienzo reduce el costo de UI sin sacrificar el control del canvas.

### 3. Journal append-only + snapshots

* **Pros**: escritura secuencial rápida, recuperación determinista, formato simple de copiar y sin motor de base de datos.
* **Cons**: formato propio, compactación, control de corrupción, índice de biblioteca propio y más código de mantenimiento.
* **Reason for Rejection**: Rechazada por el autor: SQLite WAL da transacciones, migraciones y consultas con menos código propio; la latencia se mide en el spike y, si falla, se reconsidera este modelo.

### 4. Híbrido SQLite + journal

* **Pros**: escritura rápida de trazos y consultas de metadatos; lo mejor de ambos modelos.
* **Cons**: dos sistemas, orden de recuperación, consistencia entre base y journal y el mayor costo de mantenimiento de las tres opciones.
* **Reason for Rejection**: Rechazada por el autor: para un solo usuario y una sola app, la consistencia de dos almacenes no justifica la complejidad.

### 5. `PdfRenderer` del sistema

* **Pros**: sin dependencias extra, APK chico, sin licencia adicional y API estable.
* **Cons**: compatibilidad limitada con PDFs complejos o mal formados; solo rasteriza y no extrae texto; los PDFs que fallan no se pueden mostrar.
* **Reason for Rejection**: Rechazada por el autor: prefiere compatibilidad y calidad de render sobre el ahorro de dependencia.

### 6. Pdfium

* **Pros**: mejor compatibilidad que `PdfRenderer`, licencia Apache-2.0, extracción de texto posible y AAR listo para Android.
* **Cons**: APK más grande, librerías nativas por ABI, empaquetado y mantenimiento adicionales; el usuario tendría que aceptar una licencia permisiva en lugar de AGPL.
* **Reason for Rejection**: Rechazada por el autor: eligió MuPDF por calidad de render y aceptó AGPL-3.0 para todo el proyecto.

### 7. Cinco capas bitmap independientes

* **Pros**: composición simple por capa, opacidad directa y edición de una capa sin tocar las demás.
* **Cons**: cada capa ARGB de 800x1280 ocupa unos 4.1 MB; cinco capas por página más PDF, caché y undo superan el presupuesto; el borrado de trazo completo y el recoloreo siguen necesitando vectores.
* **Reason for Rejection**: Descartada en la revisión del concepto: los trazos vectoriales son la fuente de verdad y solo se cachean el underlay y la capa activa.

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
* **Reason for Rejection**: Rechazada por el autor: se mantienen cinco con fallback a tres si el spike de render falla.

### 21. Undo persistido entre reinicios

* **Pros**: el usuario puede deshacer después de cerrar o de un crash.
* **Cons**: el historial se vuelve parte del formato, crece el almacenamiento y la recuperación debe reconciliar comandos con el documento confirmado.
* **Reason for Rejection**: Rechazada en la revisión del concepto: 50 pasos en memoria; el crash recupera el documento, no el historial.

### 22. Recorte PDF como bitmap horneado

* **Pros**: el recorte se dibuja como una imagen común, sin volver a abrir el PDF.
* **Cons**: congela la calidad, duplica almacenamiento y pierde la posibilidad de re-renderizar a otra resolución.
* **Reason for Rejection**: Descartada en la revisión del concepto: el recorte guarda asset, índice de página y rectángulo, y se re-renderiza a demanda.

## Non-Functional Requirements

Los requisitos no funcionales críticos están definidos en detalle en el Technical Plan, sección 13. Este documento los trata como criterios normativos:

- **Rendimiento:** 60 fps al escribir y hacer scroll; página por debajo de 8 ms; arranque en frío por debajo de 1 s; biblioteca por debajo de 1.5 s; primera página por debajo de 500 ms; append por debajo de 100 ms; primer PDF por debajo de 1 s.
- **Memoria:** 48 MB de bitmaps de contenido, 24 MB de PDF, LRU y evicción por página; sin `largeHeap`.
- **Almacenamiento e integridad:** SQLite WAL, assets SHA-256, backup con manifiesto y checksums, restore con dry-run, migraciones con copia previa y rechazo de esquema nuevo en escritura.
- **Privacidad y seguridad:** sin permiso de INTERNET, sin telemetría, datos en almacenamiento privado y sin permisos de almacenamiento compartido.
- **Licencia:** AGPL-3.0 por MuPDF; sin dependencias propietarias; `LICENSE`, `NOTICE` y oferta de código fuente.
- **Compatibilidad y rollout:** minSdk 26, target 35, ABIs arm64-v8a y armeabi-v7a; rollback por backup/restore, no por downgrade de APK.
- **Accesibilidad:** content descriptions, tamaños táctiles, navegación por teclado en diálogos y descripción de página en el canvas.
- **Testing:** unitarios, instrumentados, fixtures, kill tests, backup/restore y spike en la tablet.

No hay requisitos de red, autenticación, multiusuario ni compliance externo.

### Additional Resources

- `concepts_brief.md` — brief revisado por siete lentes, con decisiones y alternativas.
- `concept_anchor.md` — ancla inicial; su supuesto de `PdfRenderer` quedó marcado como superseded por MuPDF.
- MuPDF `fitz` 1.28.5 y AGPL-3.0: https://mupdf.com/ y https://maven.ghostscript.com
- Android `SQLiteOpenHelper`, WAL y `FileProvider`: documentación oficial de Android.
- Jetpack Compose, Material 3 y AndroidX: documentación oficial.
- Noto Sans, licencia OFL: https://fonts.google.com/noto
- GNU AGPL-3.0: https://www.gnu.org/licenses/agpl-3.0.html

### Future Improvements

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

Este es un proyecto greenfield: no hay archivos de producción que modificar. La implementación crea el esqueleto de build, el dominio, la capa de datos, el motor PDF, el render, la UI, la exportación, el diagnóstico y los tests. El orden de construcción es: build y licencias; dominio y comandos; SQLite y assets; PDF; render e input; UI; exportación y backup; tests y spike. No se elimina ningún archivo existente salvo `design_draft.md` después de escribir el documento final.

### Target Files to Create/Modify

#### Build, licencias y documentación

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `settings.gradle.kts` | Create | Gradle settings | Declara `:app`, el repositorio de Google, Maven Central y `https://maven.ghostscript.com` para MuPDF. |
| `build.gradle.kts` | Create | Gradle raíz | Declara los plugins de Android, Kotlin, Compose y serialización con `apply false`; mantiene el build raíz sin lógica. |
| `gradle.properties` | Create | Gradle config | AndroidX, JVM args, `nonTransitiveRClass` y estilo de Kotlin. |
| `gradle/libs.versions.toml` | Create | Version catalog | Fija versiones exactas de AGP, Kotlin, Compose BOM, coroutines, serialización, test y MuPDF `1.28.5`; evita versiones dinámicas. |
| `gradlew` | Create | Gradle wrapper | Wrapper reproducible generado por Gradle; se commitea. |
| `gradlew.bat` | Create | Gradle wrapper | Wrapper para Windows; se commitea. |
| `gradle/wrapper/gradle-wrapper.properties` | Create | Gradle wrapper | Distribución y checksum del wrapper. |
| `gradle/wrapper/gradle-wrapper.jar` | Create | Gradle wrapper (binario) | Jar del wrapper; necesario para builds reproducibles. |
| `.gitignore` | Modify | Git config | Agrega `.kotlin/`, `.idea/`, `local.properties`, `build/`, APK/AAB, capturas y archivos de firma. |
| `.gitattributes` | Create | Git config | Normaliza LF y marca binarios (TTF, PDF, PNG, JAR) para evitar diffs corruptos. |
| `.editorconfig` | Create | Editor config | Indentación, charset UTF-8 y fin de línea para Kotlin, XML, Gradle y Markdown. |
| `LICENSE` | Create | Legal | Texto completo de GNU AGPL-3.0, obligatorio por MuPDF y por la licencia elegida. |
| `NOTICE` | Create | Legal | Copyright de MuPDF/Artifex, Noto Sans, AndroidX, Compose y Kotlin; enlaces a sus licencias. |
| `THIRD_PARTY_LICENSES.md` | Create | Legal | Detalle de dependencias, versiones, licencias y obligaciones de distribución. |
| `README.md` | Modify | Documentación | Estado del proyecto, hardware objetivo, build, tests, licencia AGPL y enlaces al brief y al diseño. |
| `CONTRIBUTING.md` | Create | Documentación | Cómo compilar, correr tests, estilo, límites de arquitectura y regla de licencia AGPL. |
| `docs/designs/openbook.md` | Create | Documento de diseño | Copia final de este documento; fuente canónica para revisión e implementación. |
| `docs/designs/SITEMAP.md` | Create | Índice de diseños | Registra `openbook.md` con fecha, autor, componentes y descripción. |
| `docs/measurements/phase0.md` | Create | Documentación de spike | Protocolo, comandos de medición y tabla de resultados de la Fase 0. |
| `.github/workflows/android.yml` | Create | CI | Checkout, JDK 17, Gradle cache, `lintDebug`, `testDebugUnitTest` y `assembleDebug`; sube reportes. |
| `scripts/phase0.ps1` | Create | Script de medición | Ejecuta el build debug, lanza el harness, recolecta `dumpsys meminfo`, `gfxinfo` y logcat en la tablet. |

#### Configuración de la app

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/build.gradle.kts` | Create | Android build | `namespace` y `applicationId` `io.github.maxigp0.openbook`; compile/target 35; minSdk 26; Compose; ABI splits arm64/armv7; R8; dependencias de MuPDF, Compose, coroutines, serialización y tests. |
| `app/proguard-rules.pro` | Create | R8 | Conserva clases y métodos nativos de `com.artifex.mupdf.fitz` y los serializers de Kotlin; evita romper el JNI. |
| `app/src/main/AndroidManifest.xml` | Create | Manifest | Sin permiso de INTERNET ni almacenamiento; `FileProvider`; `allowBackup=false`; `supportsRtl=false`; locale config; tema sin action bar; actividad principal. |

#### Recursos y assets

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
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
| `app/src/main/assets/fonts/NotoSans-Regular.ttf` | Create | Fuente (binario) | Fuente OFL para cuadros de texto y exportación con métricas estables. |
| `app/src/main/assets/fonts/NotoSans-Bold.ttf` | Create | Fuente (binario) | Variante bold para texto y UI de exportación. |
| `app/src/main/assets/licenses/OFL-NotoSans.txt` | Create | Licencia | Texto OFL 1.1 de Noto Sans. |
| `app/src/main/assets/licenses/AGPL-3.0.txt` | Create | Licencia | Copia de AGPL-3.0 para la pantalla About, disponible sin red. |

#### Shell de la app y navegación

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/OpenBookApplication.kt` | Create | Application | Crea el `AppContainer`, inicializa el crash marker, el logging y el observer de ciclo de vida; no usa `onDestroy` para durabilidad. |
| `app/src/main/java/io/github/maxigp0/openbook/MainActivity.kt` | Create | Activity | `ComponentActivity` con `setContent`; edge-to-edge; sin transiciones animadas. |
| `app/src/main/java/io/github/maxigp0/openbook/AppContainer.kt` | Create | DI manual | Construye DB, asset store, PDF renderer, backup, settings, diagnóstico y dispatchers; evita un framework de DI. |
| `app/src/main/java/io/github/maxigp0/openbook/OpenBookApp.kt` | Create | Root composable | Aplica tema, navegación por estado y host de pantallas; no usa Navigation Compose para evitar dependencia y animaciones. |
| `app/src/main/java/io/github/maxigp0/openbook/navigation/AppRoute.kt` | Create | Navegación | Rutas selladas: Library, Editor, Settings, Diagnostics, Calibration, About, PageManager. |
| `app/src/main/java/io/github/maxigp0/openbook/navigation/AppNavigator.kt` | Create | Navegación | Pila de rutas en estado; push/pop instantáneos, sin animación. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Theme.kt` | Create | Tema Compose | Material 3 con paleta fija; claro/oscuro solo en chrome; papel independiente. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Color.kt` | Create | Tema | Paleta de UI, papel, tinta y estados; sin colores dinámicos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Type.kt` | Create | Tema | Tipografía de UI; Noto Sans reservada para contenido. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/theme/Handedness.kt` | Create | Tema | Enum y `CompositionLocal` de lateralidad; no usa RTL. |

#### Dominio

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/Models.kt` | Create | Modelo | `Notebook`, `Page`, `Layer`, `Element` y subtipos, `PageSize`, `PaperTemplate`, `Transform`, `Tool`, `CalibrationRecord`, `PageAnchor`; sin dependencias Android. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/model/Selection.kt` | Create | Modelo | IDs seleccionados, bounds y transformación en curso; separa selección de documento. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/Commands.kt` | Create | Comandos | Interfaz `Command` y comandos de carpeta, cuaderno, página, capa, elemento, estilo y transformación; cada uno con `execute` y `undo`. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/CommandStack.kt` | Create | Undo/redo | Pila de 50 comandos en memoria; descarta el más viejo y no persiste entre reinicios. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/command/CommandExecutor.kt` | Create | Ejecución | Cola de un solo writer, transacción, backpressure y actualización del modelo; punto único de mutación. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/policy/Policies.kt` | Create | Políticas | `PalmPolicy`, `PageAppendPolicy` y `ShapeSnapPolicy`; reglas puras y testeables. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/NotebookService.kt` | Create | Servicio | Crear/abrir/renombrar/borrar cuadernos y carpetas; orquesta comandos y consultas. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/ExportService.kt` | Create | Servicio | Orquesta PNG/PDF y el `FileProvider`; procesa una página a la vez. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/BackupService.kt` | Create | Servicio | Orquesta backup, dry-run de restore y migraciones; no mezcla exportación con backup. |
| `app/src/main/java/io/github/maxigp0/openbook/domain/service/CalibrationService.kt` | Create | Servicio | Calcula estadísticas, sugiere umbrales y guarda el registro de calibración. |

#### Datos: SQLite, assets y backup

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/OpenBookDatabase.kt` | Create | SQLite | `SQLiteOpenHelper`, pragmas WAL/foreign keys, writer executor, apertura y cierre; punto único de acceso. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/Schema.kt` | Create | Esquema | DDL de tablas, columnas, índices y constantes; refleja la sección 4 del plan técnico. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/Migrations.kt` | Create | Migraciones | Lista ordenada de migraciones y verificación de versión; rechaza esquemas nuevos en escritura. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/LibraryDaos.kt` | Create | DAOs | Folders, notebooks, settings y meta; consultas de biblioteca y crash marker. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/PageDaos.kt` | Create | DAOs | Pages y layers; orden, plantilla, fondo PDF y capas. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/ElementDaos.kt` | Create | DAOs | Elements y draft_strokes; inserción, actualización, borrado, orden y CRC. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/AssetDaos.kt` | Create | DAOs | Assets, asset_refs y calibration; referencias y recolección de basura. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/EntityMappers.kt` | Create | Mapeo | Cursor ↔ modelo; centraliza el formato de style/transform/payload. |
| `app/src/main/java/io/github/maxigp0/openbook/data/db/TransactionRunner.kt` | Create | Transacciones | Ejecuta bloques en `beginTransaction`/`setTransactionSuccessful`; evita transacciones anidadas accidentales. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/AssetStore.kt` | Create | Assets | Importa streams, calcula SHA-256, escribe `files/assets/<prefijo>/<hash>`, resuelve rutas, GC y espacio libre. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/AssetHasher.kt` | Create | Hash | SHA-256 en streaming; no carga el PDF completo en memoria. |
| `app/src/main/java/io/github/maxigp0/openbook/data/asset/ImageDecoder.kt` | Create | Imágenes | `inJustDecodeBounds` y decodificación subsampleada a 2x del tamaño de despliegue. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupManager.kt` | Create | Backup | Pausa writer, checkpoint WAL, empaqueta DB + assets, escribe manifiesto y finaliza atómicamente. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupManifest.kt` | Create | Manifiesto | Modelo serializable con versión, build, conteos, checksums y lista de assets. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/BackupArchive.kt` | Create | ZIP | Lectura/escritura del `.openbook`, temp + fsync + rename; no escribe en el archivo final hasta validar. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/RestoreVerifier.kt` | Create | Verificación | Dry-run, checksums, conteos y detección de versión nueva; produce resumen o lista de discrepancias. |
| `app/src/main/java/io/github/maxigp0/openbook/data/backup/Checksums.kt` | Create | Integridad | CRC32 por elemento y SHA-256 por archivo; reutilizado por backup y diagnóstico. |
| `app/src/main/java/io/github/maxigp0/openbook/data/settings/SettingsRepository.kt` | Create | Ajustes | Lateralidad, tema, idioma y última página; respaldado por la tabla `settings`. |
| `app/src/main/java/io/github/maxigp0/openbook/data/settings/CalibrationRepository.kt` | Create | Calibración | Guarda/lee el registro activo y el historial; reset y cambio de dispositivo. |

#### PDF con MuPDF

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/MuPdfDocument.kt` | Create | Wrapper PDF | Abre/cierra `com.artifex.mupdf.fitz.Document`, expone cantidad y tamaños de página; serializa el acceso. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/MuPdfPageRenderer.kt` | Create | Render PDF | Convierte `Page` a `Pixmap` y Bitmap a la escala pedida; maneja rotación y crop. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfBitmapCache.kt` | Create | Caché | LRU de 24 MB con clave documento/página/escala/crop; cancelación y placeholder. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfPageKey.kt` | Create | Clave | Value object de la clave de caché; evita strings ambiguos. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfCrop.kt` | Create | Recorte | Rectángulo, rotación y página de origen; se guarda como referencia, no como bitmap. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfPageInfo.kt` | Create | Metadatos | Tamaño en puntos, rotación y cantidad de páginas; usado al importar. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfImportService.kt` | Create | Importación | Copia el PDF al `AssetStore`, lee páginas y crea los comandos de inserción; nunca escribe el original. |
| `app/src/main/java/io/github/maxigp0/openbook/pdf/PdfError.kt` | Create | Errores | Errores tipados de apertura/render; se muestran por página y se registran en diagnóstico. |

#### Render

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageCanvasView.kt` | Create | Custom View | Dibuja la cinta, recibe touch, maneja scroll/zoom sin fling y delega mutaciones al `CanvasController`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRibbonLayout.kt` | Create | Layout | Calcula rectángulos, stride, páginas visibles ±1 y anclas; no materializa todas las páginas. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRenderer.kt` | Create | Render | Compone underlay, capa activa y trazo vivo; reutilizable por exportación. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageRenderCache.kt` | Create | Caché | Bitmaps por página/versión, LRU de 48 MB y evicción; mide `byteCount`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/UnderlayRenderer.kt` | Create | Render | Dibuja plantilla, fondo PDF/imagen y capas inactivas visibles; invalida por versión. |
| `app/src/main/java/io/github/maxigp0/openbook/render/InkRenderer.kt` | Create | Tinta | Paths, suavizado, resaltador y trazo vivo; sin allocations en `onDraw`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/DirtyRegion.kt` | Create | Invalidación | Región mínima a repintar; evita redibujar la página completa. |
| `app/src/main/java/io/github/maxigp0/openbook/render/SelectionOverlay.kt` | Create | Overlay | Lazo, bounds y manijas de mover/escalar/rotar; no se guarda en el documento. |
| `app/src/main/java/io/github/maxigp0/openbook/render/CanvasController.kt` | Create | Interfaz | API angosta entre la View y el editor: herramienta, capa, comandos, página y selección. |
| `app/src/main/java/io/github/maxigp0/openbook/render/TextLayoutRenderer.kt` | Create | Texto | `StaticLayout` para cuadros de texto; fuente y métricas estables. |
| `app/src/main/java/io/github/maxigp0/openbook/render/ImageRenderer.kt` | Create | Imágenes | Dibuja imágenes con transformación y bitmap cacheado. |
| `app/src/main/java/io/github/maxigp0/openbook/render/ShapeRenderer.kt` | Create | Figuras | Dibuja línea, rectángulo, elipse, triángulo y flecha; comparte estilo con el trazo. |
| `app/src/main/java/io/github/maxigp0/openbook/render/PageThumbnailRenderer.kt` | Create | Miniaturas | Render pequeño para el gestor de páginas; caché y cancelación. |

#### Input y herramientas

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/PointerClassifier.kt` | Create | Clasificación | Lee size/major/minor/pressure/orden/movimiento; no depende de `TOOL_TYPE_STYLUS`. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/PalmArbiter.kt` | Create | Máquina de estados | Arbitra palma vs lápiz, evita el bloqueo por palma primero y decide aceptar/rechazar. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/GestureRouter.kt` | Create | Gestos | Prioriza trazo activo, navegación de dos contactos, herramienta y contactos inertes. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/ContactSample.kt` | Create | Datos | Muestra inmutable de contacto para calibración y logging; sin coordenadas de tinta. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/CalibrationProbeView.kt` | Create | View de prueba | Superficie efímera que muestra tamaños y decisiones en vivo; no escribe en cuadernos. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/ToolController.kt` | Create | Coordinación | Traduce eventos normalizados a acciones de la herramienta activa; no muta el documento. |
| `app/src/main/java/io/github/maxigp0/openbook/render/input/SelectionController.kt` | Create | Selección | Lazo, hit-test, transformaciones y handles; emite comandos compuestos. |
| `app/src/main/java/io/github/maxigp0/openbook/render/tools/DrawingTools.kt` | Create | Herramientas | Bolígrafo, resaltador y borrador; comparten captura de puntos y estilo. |
| `app/src/main/java/io/github/maxigp0/openbook/render/tools/TransformTools.kt` | Create | Herramientas | Lazo y transformación; mover, escalar, rotar, duplicar, borrar y recolorear. |
| `app/src/main/java/io/github/maxigp0/openbook/render/tools/InsertTools.kt` | Create | Herramientas | Figuras, texto, imagen y mano; creación y preview. |

#### UI: biblioteca, editor, ajustes y diagnóstico

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/ui/library/LibraryScreen.kt` | Create | Pantalla | Grilla de carpetas y cuadernos, estados vacíos, crear/renombrar/borrar; sin búsqueda en v1. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/library/LibraryViewModel.kt` | Create | ViewModel | Carga la biblioteca, expone estado y ejecuta comandos de carpeta/cuaderno. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/library/LibraryComponents.kt` | Create | Componentes | Cards, selector de color, diálogos de creación y edición; reutilizables y sin animación. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorScreen.kt` | Create | Pantalla | Layout del editor: chrome, `AndroidView(PageCanvasView)`, overlays y diálogos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorViewModel.kt` | Create | ViewModel | Documento abierto, página actual, herramienta, capa, selección, undo/redo y estado de guardado. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorChrome.kt` | Create | Componentes | Barra superior, tool dock, panel de capas, indicador de herramienta/capa y contador de páginas. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/PageManagerScreen.kt` | Create | Pantalla | Grilla de miniaturas, mover arriba/abajo, insertar, duplicar, borrar y mover a página. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorControllerImpl.kt` | Create | Controller | Implementa `CanvasController`; conecta render/input con comandos y ViewModel. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/TextEditorOverlay.kt` | Create | Overlay | `BasicTextField` para editar texto; muestra/oculta teclado; confirma o cancela. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/EditorDialogs.kt` | Create | Diálogos | Importar PDF, tamaño de página, plantilla y exportar; overlays instantáneos. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/editor/ShareLauncher.kt` | Create | Share | Construye el Intent de compartir con `FileProvider`; no usa red. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/SettingsScreen.kt` | Create | Pantalla | Lateralidad, tema, idioma, calibración, diagnóstico y backup/restore. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/SettingsViewModel.kt` | Create | ViewModel | Lee/escribe ajustes y dispara backup/restore/calibración. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/CalibrationScreen.kt` | Create | Pantalla | Guía de calibración con `CalibrationProbeView`, histograma, umbrales y guardado. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/DiagnosticsScreen.kt` | Create | Pantalla | Build, dispositivo, RAM, esquema, estadísticas, umbrales, crash marker y exportar bundle. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/DiagnosticsViewModel.kt` | Create | ViewModel | Recolecta contadores, logs y calibración; genera el ZIP de diagnóstico. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/settings/AboutScreen.kt` | Create | Pantalla | Versión, licencia AGPL, aviso de MuPDF, fuente y licencias de terceros. |
| `app/src/main/java/io/github/maxigp0/openbook/ui/components/Components.kt` | Create | Componentes | ConfirmDialog, ColorSwatch, EmptyState, InstantOverlay y SectionHeader; sin animaciones. |

#### Exportación, diagnóstico y utilidades

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/main/java/io/github/maxigp0/openbook/export/PngExporter.kt` | Create | Export PNG | Render a 200 DPI, capas visibles, texto rasterizado, PNG y archivo temporal. |
| `app/src/main/java/io/github/maxigp0/openbook/export/PdfExporter.kt` | Create | Export PDF | `PdfDocument` con páginas renderizadas; todas o seleccionadas; una sola vía. |
| `app/src/main/java/io/github/maxigp0/openbook/export/ExportPageRenderer.kt` | Create | Render export | Reutiliza `PageRenderer` a escala de exportación; no usa la caché de pantalla. |
| `app/src/main/java/io/github/maxigp0/openbook/export/ShareFileProvider.kt` | Create | Share | Resuelve URIs de `FileProvider` y permisos temporales. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/CrashMarker.kt` | Create | Recuperación | Marca `clean_exit`, detecta cierre sucio y expone el estado a la pantalla de recuperación. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/DiagnosticsLog.kt` | Create | Logs | Logs rotativos de 1–2 MB por cinco ejecuciones; sin tinta ni texto del PDF. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/Counters.kt` | Create | Métricas | Contactos, trazos renderizados/confirmados, latencia de commit, frames y fallos de append. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/SupportBundle.kt` | Create | Bundle | ZIP con manifiesto, logs, calibración, contadores y estado de esquema; exportación local. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/PerformanceMonitor.kt` | Create | Medición | Frame timing, PSS y tiempos de apertura; solo debug/diagnóstico, sin telemetría. |
| `app/src/main/java/io/github/maxigp0/openbook/diag/DiagnosticsModels.kt` | Create | Modelos | DTOs serializables del bundle y definición escrita de "trazo perdido". |
| `app/src/main/java/io/github/maxigp0/openbook/util/AppDispatchers.kt` | Create | Coroutines | Dispatchers inyectables (main/io/default) para tests. |
| `app/src/main/java/io/github/maxigp0/openbook/util/AtomicFile.kt` | Create | Archivos | Escritura temp + fsync + rename para backup/export. |
| `app/src/main/java/io/github/maxigp0/openbook/util/FileUtils.kt` | Create | Archivos | Rutas relativas, tamaños, borrado seguro y espacio libre. |
| `app/src/main/java/io/github/maxigp0/openbook/util/Json.kt` | Create | JSON | Configuración única de `kotlinx.serialization`; ignora campos desconocidos para forward compatibility. |
| `app/src/main/java/io/github/maxigp0/openbook/util/Time.kt` | Create | Tiempo | Timestamps y formato; inyectable para tests. |

#### Debug y spike de Fase 0

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/SpikeHarness.kt` | Create | Harness debug | Genera 10.000 trazos, 100 páginas, capas y PDFs sintéticos para medir render, memoria y persistencia. |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/SpikeActivity.kt` | Create | Activity debug | Lanza el harness y muestra tiempos/PSS; no se incluye en release. |
| `app/src/debug/java/io/github/maxigp0/openbook/spike/PerformanceOverlay.kt` | Create | Overlay debug | Frame time, PSS y contadores en pantalla durante el spike. |
| `app/src/debug/AndroidManifest.xml` | Create | Manifest debug | Declara `SpikeActivity` solo en debug; no afecta release. |

#### Tests y fixtures

| Archivo | Acción | Tipo / alcance | Cambio y motivo |
| --- | --- | --- | --- |
| `app/src/test/java/io/github/maxigp0/openbook/domain/CommandStackTest.kt` | Create | Unit test | Undo/redo, límite de 50, comandos compuestos y orden. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/PageOrderTest.kt` | Create | Unit test | Reordenar, insertar, borrar, duplicar y anclas por ID. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/PageAppendPolicyTest.kt` | Create | Unit test | Centinela: tinta, scroll deliberado, fling, debounce y una por gesto. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/PalmArbiterTest.kt` | Create | Unit test | Palma primero, lápiz primero, contactos simultáneos, ambiguos y toggle off. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/ShapeSnapPolicyTest.kt` | Create | Unit test | Ajuste de línea, rectángulo, elipse, triángulo y flecha; cancelación. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/TransformTest.kt` | Create | Unit test | Matrices de mover/escalar/rotar; hit-test y bounds. |
| `app/src/test/java/io/github/maxigp0/openbook/data/BackupManifestTest.kt` | Create | Unit test | Serialización, checksums, conteos y rechazo de versión nueva. |
| `app/src/test/java/io/github/maxigp0/openbook/data/SchemaMigrationTest.kt` | Create | Unit test | Migración v1→v2 simulada, unknown fields y forward refusal. |
| `app/src/test/java/io/github/maxigp0/openbook/domain/CalibrationTest.kt` | Create | Unit test | Estadísticas, umbrales, gap y reset por cambio de dispositivo. |
| `app/src/test/java/io/github/maxigp0/openbook/TestFixtures.kt` | Create | Test infra | Builders de modelos, páginas, capas y comandos; compartido por unit tests. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/DatabaseTest.kt` | Create | Instrumented | Creación, WAL, transacciones, FK, reorder, CRC y recuperación de drafts. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/pdf/PdfRenderTest.kt` | Create | Instrumented | Abre el PDF fixture, renderiza páginas, crop y verifica dimensiones/píxeles. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/render/PageCanvasRenderTest.kt` | Create | Instrumented | Render de underlay/active/live, dirty region y comparación de bitmap de exportación. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/BackupRestoreTest.kt` | Create | Instrumented | Backup, verificación, restore en base limpia y conservación de assets. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/data/CrashRecoveryTest.kt` | Create | Instrumented | Simula `clean_exit=0`, drafts y aviso de recuperación; conserva/descarta. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/export/ExportTest.kt` | Create | Instrumented | PNG 200 DPI, PDF, capas ocultas excluidas y tamaño de archivo. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/TestDatabase.kt` | Create | Test infra | Base en memoria/archivo temporal y helpers de transacción. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/TestAssetStore.kt` | Create | Test infra | Assets temporales y hashes deterministas. |
| `app/src/androidTest/java/io/github/maxigp0/openbook/TestDispatcherRule.kt` | Create | Test infra | Dispatcher de test para coroutines. |
| `app/src/androidTest/assets/fixtures/sample.pdf` | Create | Fixture (binario) | PDF de varias páginas con tamaños y rotaciones conocidas; origen de pruebas de render/crop. |
| `app/src/androidTest/assets/fixtures/sample.png` | Create | Fixture (binario) | Imagen de prueba para decode subsampleado y exportación. |
| `app/src/test/resources/fixtures/backup_manifest.json` | Create | Fixture | Manifiesto de backup con checksums y conteos para tests de compatibilidad. |

### Verification Plan

- **Build:** `./gradlew assembleDebug` y `./gradlew assembleRelease`; `./gradlew bundleRelease` para verificar splits por ABI.
- **Unit tests:** `./gradlew testDebugUnitTest`; cobertura objetivo de 85% en comandos, políticas y migraciones.
- **Lint y formato:** `./gradlew lintDebug`; sin errores de Android Lint; formato Kotlin consistente con `.editorconfig`.
- **Instrumented tests:** `./gradlew connectedDebugAndroidTest` en la tablet objetivo; cubre SQLite, MuPDF, canvas, backup/restore y exportación.
- **Permisos:** `aapt dump permissions app/build/outputs/apk/debug/app-debug.apk` no debe mostrar `android.permission.INTERNET` ni permisos de almacenamiento compartido.
- **Licencias:** `LICENSE` AGPL-3.0 presente; `NOTICE` y `THIRD_PARTY_LICENSES.md` incluyen MuPDF, Noto Sans, AndroidX, Compose y Kotlin; About muestra la oferta de fuente.
- **Fase 0:** protocolo de `docs/measurements/phase0.md`; contacto de punta/palma, 10.000 trazos, 5 capas, PDF, 100 páginas, 60 s de escritura, 1.000 trazos con kills aleatorios, backup/restore. Pasa si se cumplen los presupuestos de la sección 13 y no se pierde ningún trazo confirmado.
- **Manual:** escribir con la palma apoyada, calibrar, apagar/encender rechazo, importar PDF, recortar, reabrir, reordenar, exportar PNG/PDF, backup y restore en instalación limpia.
- **Release:** APK/AAB firmado; tamaño medido; sin INTERNET; source link en About; crash marker y recuperación probados en el dispositivo.

--------------------------------------------------------------------------------

*Drafted with EGM*
