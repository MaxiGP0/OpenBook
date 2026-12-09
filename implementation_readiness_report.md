# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (`DetailedRange 560..821`, Stage 9 Implementation Readiness Test)
**Verdict:** NOT implementation-ready. The target is a file inventory with good intent, but it does not meet the zero-decision bar.

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-implementation-readiness` | completed |
| `egm-codebase-details` | completed |
| `egm-style` | completed |

## Blockers

### 1. El plan no tiene fases ejecutables ni criterios de salida por fase - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness`
* **Affected Scope:** Detailed Implementation Plan (lines 562–805); Verification Plan (lines 807–817).
* **Finding:** El plan tiene una sola frase de secuencia ("build y licencias; dominio y comandos; SQLite y assets; PDF; render e input; UI; exportación y backup; tests y spike") y después una lista plana agrupada por paquete. No hay límites de fase, subconjunto de archivos por fase, comando de build/test después de cada fase ni criterios de aceptación. La verificación es global y solo corre cuando ya existen todos los archivos. Eso falla el requisito de que cada fase deje el código estable, compilable y testeable, y hace imposible derivar una allowlist de escritura por fase.
* **Recommendation:** Agregar fases explícitas 1..N con lista exacta de archivos, orden de creación, comandos `gradlew` y criterios de salida. Ejemplo: Fase 1 build skeleton + `assembleDebug`; Fase 2 dominio + `CommandStackTest`; Fase 3 SQLite + `DatabaseTest`; Fase 4 PDF; Fase 5 render/input; Fase 6 UI; Fase 7 export/backup; Fase 8 diagnóstico/spike.

### 2. La compuerta de Fase 0 sigue al final y el harness no compila standalone - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` (hallazgos fusionados; confirma el Blocker 1 de la Etapa 8)
* **Affected Scope:** lines 562, 588–590, 770–777, 815; Technical Plan §15 (lines 386–394); Goals line 49; Open Questions line 78.
* **Finding:** La Fase 0 debe correr antes de la UI completa y decidir viabilidad de palma y 5 vs 3 capas, pero el orden de build pone "tests y spike" al final. El harness debug está en `app/src/debug` y referencia clases de main (`PageRenderer`, `PageRenderCache`, DB, PDF, input) que no existen hasta fases posteriores, así que el source set debug no compila como primer milestone. `scripts/phase0.ps1` no da invocación exacta, comandos `adb`, rutas de salida ni parsing; `docs/measurements/phase0.md` no tiene template; no hay umbral numérico para el fallback de capas ni procedimiento go/no-go de palma. Un implementador debe elegir entre construir la app completa de cinco capas y recortar después, o inventar un prototipo.
* **Recommendation:** Hacer de Fase 0 el primer milestone con un subconjunto mínimo de main/debug que compile standalone, comandos de medición exactos, artefactos de salida, umbrales por criterio y decisiones de compuerta explícitas (palma, 5 vs 3 capas, `NORMAL` vs `FULL`) antes de la Fase 1.

### 3. Los contratos de datos están incompletos: no hay DDL, campos ni migración v1→v2 - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` (hallazgos fusionados)
* **Affected Scope:** `Models.kt` line 645; `Schema.kt`/`Migrations.kt` lines 661–668; Technical Plan §4 lines 193–222; `SchemaMigrationTest` line 790.
* **Finding:** `Schema.kt` debe contener DDL "que refleja la sección 4", pero §4 solo da una tabla de "columnas clave": no hay tipos SQLite, nullability, acciones de PK/FK, defaults, UNIQUE, nombres/columnas de índices ni `CREATE TABLE`. `Models.kt` lista nombres de tipos pero no campos de `Notebook`, `Page`, `Layer`, subtipos de `Element`, `Transform`, `Tool`, `PageSize`, `PaperTemplate`, `CalibrationRecord` ni `PageAnchor`. No se especifican el JSON de `style`, el `payload` JSON/binario por tipo de elemento, el layout de seis números de `transform`, ni qué cubre `payload_crc32`. `Migrations.kt` no tiene baseline v1, pero `SchemaMigrationTest` exige una migración v1→v2.
* **Recommendation:** Agregar DDL v1 completo, campos y tipos Kotlin exactos, esquemas JSON con ejemplos, definición del input del CRC, valores de `schema_version`/`user_version`, y una migración v1→v2 concreta con resultados esperados.

### 4. Faltan las firmas y la semántica de concurrencia entre archivos - Severity: Blocker

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** lines 632, 647–649, 663–668, 705, 732–746; §2 line 173; §8 line 297.
* **Finding:** `Command` no tiene firmas de `execute`/`undo`, parámetro de transacción/contexto ni contrato de error. `CommandExecutor` menciona cola de un solo writer, backpressure y actualización de modelo, pero no tiene API, capacidad de cola, tipo suspend/`Flow`, garantía de orden ni comportamiento cuando undo/redo compite con una escritura pendiente o una transacción falla. `CanvasController` no tiene métodos, `EditorControllerImpl` no está definido, y §2/§14 se refieren a un `EditorController` que ningún archivo declara. DAOs, `AppContainer`, ViewModels y composables tampoco tienen firmas de métodos o estado. El implementador debe diseñar las interfaces y la concurrencia.
* **Recommendation:** Agregar un apéndice de interfaces con firmas exactas, dispatchers/threading, tipos de retorno/error, capacidad de cola, orden confirmado-vs-pendiente, semántica de undo/redo para comandos no commiteados, rollback ante fallo, clases de estado de ViewModel y entry points de composables; reconciliar el nombre del controller.

### 5. La capa de dominio/aplicación contradice la dirección de dependencias y no tiene puertos - Severity: Blocker

* **Reviewer Lens:** `egm-codebase-details`
* **Affected Scope:** §2 line 173; §3 lines 177–191; `domain/command/CommandExecutor.kt` line 649; `domain/service/*` lines 651–654; `pdf/PdfImportService.kt` line 690; `data/db/TransactionRunner.kt` line 668.
* **Finding:** Las aristas documentadas son `ui -> domain/data/render/pdf`, `render -> domain/pdf` y `data -> domain`; `domain` no puede depender de Android salvo anotaciones. Sin embargo, `domain.service` contiene cuatro servicios que orquestan `FileProvider`, `data.backup`, consultas de datos y persistencia; `CommandExecutor` en `domain.command` corre transacciones SQLite y un writer único; y `PdfImportService` en `pdf` usa `AssetStore` de `data`. No se listan interfaces de puerto para transacción, asset store, exporter ni backup, y `domain.service` falta en §3. El implementador debe romper la arquitectura o inventar interfaces y mover archivos.
* **Recommendation:** Definir la capa de aplicación y sus puertos, o mover esos servicios a `app`/`data`. Documentar las interfaces `TransactionPort`, `AssetPort`, `ExportPort` y `BackupPort` con sus implementaciones.

### 6. `NotebookDocument` se usa como agregado pero no existe en componentes ni en la tabla de archivos - Severity: Blocker

* **Reviewer Lens:** `egm-codebase-details`
* **Affected Scope:** §9 line 314; `PageOrderTest` line 784; §3 lines 177–191; target file table lines 645–654.
* **Finding:** §9 hace de `NotebookDocument` el agregado que posee `pageOrder: List<PageId>`, metadatos por página y la centinela. No está en la lista de componentes de dominio ni hay una fila `NotebookDocument.kt` en la tabla. `PageOrderTest` dice probar reorder/insert/delete/duplicate/anchors, pero no se especifica la clase ni el archivo sujeto. El implementador debe elegir si vive en `Models.kt`, en un archivo nuevo o en un servicio, y cómo lo mutan los comandos.
* **Recommendation:** Agregar la clase a §3 y a la tabla de archivos, y declarar su relación con `Notebook`, `Page`, `PageAnchor` y `PageAppendPolicy`.

### 7. El Verification Plan y el plan de tests no son ejecutables como están escritos - Severity: Blocker

* **Reviewer Lens:** `egm-style` + `egm-implementation-readiness` + `egm-codebase-details` (hallazgos fusionados)
* **Affected Scope:** Verification Plan lines 807–817; test table lines 779–805; build rows 573, 589, 596; `SchemaMigrationTest` line 790; `BackupRestoreTest` line 797; `RestoreVerifier.kt` line 675.
* **Finding:** El objetivo de cobertura del 85% no tiene plugin ni tarea de reporte; `testDebugUnitTest` no emite cobertura. "Formato Kotlin consistente con `.editorconfig`" no tiene formatter (ktlint, Spotless, detekt) y `lintDebug` no lo impone. `bundleRelease` no verifica splits por ABI, y con ABI splits `assembleDebug` puede no producir `app-debug.apk`, así que el comando `aapt` puede fallar. No hay signing config ni keystore para "APK/AAB firmado". Los tests son nombres de archivo con una intención de una línea, no casos ejecutables: `PageCanvasRenderTest` pide comparación de bitmaps sin golden images ni tolerancia; `sample.pdf` no tiene tamaños/rotaciones exactos; `sample.png` no tiene dimensiones/colores; `BackupManifestTest` depende de un manifiesto JSON no definido; `SchemaMigrationTest` no tiene esquema v2. No hay dependencias de test (`kotlinx-coroutines-test`, `androidx.test`, Compose UI test, Robolectric o abstracción de migración), ni split `testImplementation`/`androidTestImplementation`, ni `testInstrumentationRunner`. `RestoreVerifier` no tiene tests de ZIP hostil, path traversal, límites, versión nueva ni checksum mismatch.
* **Recommendation:** Agregar herramientas y tareas de cobertura, formato, signing y splits; comandos y artefactos exactos; casos de test con setup/acciones/asserts/valores esperados; fixtures con dimensiones/hashes o scripts de generación; política de golden images y tolerancia; dependencias y runner de test; y tests de restore hostil.

### 8. Las acciones de archivo están desactualizadas o son inconsistentes, y los binarios no tienen fuente - Severity: Blocker

* **Reviewer Lens:** `egm-codebase-details` + `egm-implementation-readiness` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** line 562; table rows 581, 586, 587, 621–623, 803–804.
* **Finding:** `LICENSE`, `docs/designs/openbook.md` y `docs/designs/SITEMAP.md` ya existen pero están marcados `Create`. `design_draft.md` se nombra como la única eliminación (line 562), pero no está en la tabla y ya no existe. Los TTF de Noto Sans y los fixtures binarios `sample.pdf`/`sample.png` están como `Create` sin URL, versión, hash ni procedimiento de generación. Una allowlist create-only no distingue crear de sobrescribir, y los binarios no se pueden producir desde el plan.
* **Recommendation:** Reauditar la columna Action contra el workspace, usar `Modify`/`Replace` para lo existente, eliminar la frase obsoleta de `design_draft.md` o agregar una fila `Delete` solo si se restaura, y dar fuente/hash o script de generación para fuentes y fixtures.

## Majors

### 9. La lista de componentes y la tabla de archivos no coinciden; hay paquetes y nombres en conflicto - Severity: Major

* **Reviewer Lens:** `egm-codebase-details` + `egm-style`
* **Affected Scope:** §3 lines 184–190; file table lines 645–725, 729–748, 786.
* **Finding:** §3 nombra ocho clases de `render.tools`, pero la tabla solo tiene `DrawingTools.kt`, `TransformTools.kt` e `InsertTools.kt` sin mapeo clase→archivo. §3 `pdf` omite `PdfPageInfo`, `PdfImportService` y `PdfError`; `export` omite `ExportPageRenderer`; `diag` omite `PerformanceMonitor` y `DiagnosticsModels`; `data.backup` no nombra `RestoreVerifier` ni `BackupArchive`; `render` omite `CanvasController`, `TextLayoutRenderer`, `ImageRenderer`, `ShapeRenderer` y `PageThumbnailRenderer`. §3 declara `ui.diagnostics` y `ui.text`, pero la tabla pone DiagnosticsScreen/ViewModel en `ui.settings` y TextEditorOverlay en `ui.editor`; `ui.components` y `ui.theme` aparecen en la tabla pero no en §3. `PalmArbiterTest.kt` está en `.../domain/`, mientras `PalmArbiter` está en `render/input/`. `EditorController` y `CanvasController` nombran el mismo boundary de forma distinta.
* **Recommendation:** Reconciliar ambas listas, publicar un mapa clase→archivo→paquete, y elegir un solo nombre canónico para el controller (`EditorController` + `EditorControllerImpl`, o `CanvasController` + `CanvasControllerImpl`) y usarlo en §2, §3, §14 y la tabla.

### 10. La propiedad del render y del presupuesto de 72 MB no está definida - Severity: Major

* **Reviewer Lens:** `egm-codebase-details` + `egm-style` + `egm-implementation-readiness`
* **Affected Scope:** §3 line 184; §6 lines 238–245; file table lines 686, 699, 700, 701, 756; §15 line 391.
* **Finding:** `PageRenderer` compone below/active/above y el trazo vivo, mientras `UnderlayRenderer` dibuja below/above y el fondo. Ambos reclaman la propiedad de los bitmaps below/above; §6 no dice qué clase los construye, cuál los dibuja, si `PageRenderer` depende de `UnderlayRenderer` o si `UnderlayRenderer` es solo pantalla. `ExportPageRenderer` reutiliza `PageRenderer` "sin caché de pantalla", pero el camino de fondo de exportación no se especifica. Para memoria, `PageRenderCache` reclama el LRU de 72 MB incluyendo PDF e imágenes, `PdfBitmapCache` una cuota de 12 MB dentro del tope global y las imágenes otro LRU, pero no hay coordinador ni interfaz de evicción. "72 MB" se lee como PSS de proceso en la verificación y como presupuesto de bitmaps de contenido en §6/§13.
* **Recommendation:** Definir el grafo de dependencias del render y un único dueño del presupuesto (`BitmapBudget` o `PageCache`). Declarar 72 MB como suma de bitmaps de contenido (`byteCount`), la cuota PDF de 12 MB como sub-cuota, y escribir "72 MB de bitmaps de contenido, no PSS del proceso" en la verificación.

### 11. Falta reproducibilidad de build y dependencias de test - Severity: Major

* **Reviewer Lens:** `egm-implementation-readiness` + `egm-codebase-details`
* **Affected Scope:** lines 570–577, 596–597, 809–810, 817; `gradle/libs.versions.toml` line 573; `TestDispatcherRule.kt` line 802.
* **Finding:** Solo MuPDF 1.28.5 está fijado; AGP, Kotlin, Compose BOM, coroutines, serialization, JUnit/AndroidX test, Gradle wrapper version/checksum, JDK toolchain y build-tools no están especificados. `assembleRelease` y "APK/AAB firmado" no tienen signing config ni manejo de keystore. El 85% de cobertura no tiene plugin/report. El plan de tests no enumera `kotlinx-coroutines-test`, `androidx.test`, Compose UI test, `ActivityScenario` ni Robolectric o una abstracción de migración; `TestDispatcherRule` está solo en `androidTest`, así que los tests JVM no pueden reutilizarlo.
* **Recommendation:** Fijar todas las versiones y el checksum del wrapper, coordenadas de artefactos, niveles de SDK/toolchain, signing, reglas R8 y tooling de cobertura; agregar un test de Fase 1 que compile el skeleton y corra unit tests.

### 12. Faltan convenciones de coordenadas, JSON, assets y constantes - Severity: Major

* **Reviewer Lens:** `egm-implementation-readiness`
* **Affected Scope:** lines 217–219, 305, 669, 688, 754, 767; Open Questions line 78; §7 line 287; §6 lines 253–254.
* **Finding:** `transform` es "una matriz de 6 números" sin orden, origen de rotación ni regla de composición. `PdfCrop` guarda rectángulo y rotación sin espacio de coordenadas (puntos PDF vs píxeles renderizados vs milímetros de página) ni origen. Las coordenadas de página no tienen unidades y no hay mapeo entre página, píxeles de pantalla y exportación a 200 DPI. `AssetStore` deja `<prefijo>` indefinido; la configuración de `Json.kt` y el manifiesto `.openbook` no tienen esquema. Las constantes de política quedan abiertas: hold-to-snap "400–500 ms", calibración "una brecha", fallback 5→3 sin umbral. `PageRenderCache` y `PdfBitmapCache` son LRUs separados bajo un tope global de 72 MB sin API de contabilidad compartida.
* **Recommendation:** Definir sistema de coordenadas y unidades, algoritmo de ruta de assets, esquemas JSON/manifiesto, constantes exactas y el mecanismo compartido de bitmap budget antes de implementar.

### 13. La superficie de recuperación no tiene ruta ni archivo - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** lines 634, 758, 798; §5 line 228.
* **Finding:** La UI de recuperación se llama "la pantalla de recuperación" y "el aviso de recuperación", pero `AppRoute` no tiene una entrada Recovery y las tablas no tienen `RecoveryScreen.kt` ni un diálogo de recuperación. CUJ 6 depende de esa superficie, así que el implementador no sabe dónde colocarla.
* **Recommendation:** Definir una sola forma y agregarla al inventario: `AppRoute.Recovery` + `RecoveryScreen.kt`, o un diálogo hospedado por Library/Editor listado en `EditorDialogs.kt`/`Components.kt`. Usar un solo término.

### 14. "Fuente" en About es ambiguo entre tipografía y código fuente - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** lines 747, 814, 817; related 581–582, 624.
* **Finding:** `AboutScreen.kt` lista "fuente" entre la licencia AGPL y las licencias de terceros. En español "fuente" significa tanto tipografía como código fuente; la verificación exige "la oferta de fuente" y un "source link en About" por AGPL. La fila de About nunca dice "código fuente" ni "enlace", así que un implementador podría incluir la atribución de Noto Sans y omitir la oferta AGPL.
* **Recommendation:** Separar "fuente tipográfica Noto Sans" y "enlace/oferta de código fuente AGPL", y usar "código fuente" de forma consistente en la verificación.

### 15. Las filas de "Cambio y motivo" no siempre explican el cambio ni el motivo - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** Target Files tables, "Cambio y motivo" column (headers 568, 594, 602, etc.); examples 606–608, 611–620, 631, 633, 635, 733, 740–741, 748, 762; shorthand 572, 649, 755.
* **Finding:** Muchas filas solo nombran el artefacto ("Icono de resaltador", "Colores de splash", "Barra superior, tool dock"), así que no se distingue una elección deliberada de contenido incidental. Al revés, restricciones globales se repiten en muchas filas ("sin animación", "no usa red", "sin telemetría"). Algunas filas usan shorthand indefinido ("backpressure", "una sola vía", "estilo de Kotlin").
* **Recommendation:** Agregar un bloque "Restricciones globales" para no animaciones, sin red/telemetría, AGPL y almacenamiento privado; eliminar esas repeticiones de las filas; renombrar la columna a "Cambio/Contenido" o exigir rationale solo donde hay una elección no obvia; reemplazar o referenciar los términos vagos.

### 16. `PalmArbiter` se presenta como garantía, no como hipótesis medida - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** line 716; §7 line 280; Goal 6 line 51; §15 line 391.
* **Finding:** La fila dice "evita el bloqueo por palma primero" como propiedad del `PalmArbiter`. §7 lo baja a intención de diseño: "está diseñado para que una palma que llega primero no bloquee un lápiz posterior; la tasa de no bloqueo se mide en Fase 0". "Palma primero" además es difícil de parsear.
* **Recommendation:** Reescribir como "Arbitra palma vs lápiz y decide aceptar/rechazar; está diseñado para no bloquear un lápiz posterior, tasa medida en Fase 0 (§7)". No presentar la hipótesis central de palma como garantía en el plan de implementación.

### 17. El alcance completo de v1 sigue sin vertical slice - Severity: Major

* **Reviewer Lens:** Cross-stage note (Stage 8 Major 8; no new Stage 9 reviewer)
* **Affected Scope:** Goals lines 46–55; Risks line 384; Open Questions line 79; Detailed Implementation Plan line 562; Alternatives 20 line 512.
* **Finding:** v1 sigue siendo el producto completo y el orden de recorte es reactivo. La Fase 0 al final agrava el riesgo. No hay supuesto de tiempo/personal que haga viable el alcance completo.
* **Recommendation:** Definir un vertical slice de v1 (bolígrafo, resaltador, borrador, undo, cinta, una capa, fondos PDF, PNG/PDF, backup, calibración) y mover capas/texto/figuras/imágenes/rotación de lazo a v1.1, o aceptar explícitamente el alcance completo con un supuesto de staffing/tiempo y un contrato de recorte con feature flags.

## Synthesis Notes

- El veredicto es **not implementation-ready**. El documento describe qué archivos crear, pero no cómo construir el sistema en fases ejecutables sin decisiones pendientes.
- Los Blockers 1 y 2 son de secuencia: el plan no tiene fases y la Fase 0 sigue al final. Los Blockers 3–6 son de contratos: DDL, modelos, APIs, concurrencia, capas y agregados. Los Blockers 7 y 8 son de verificación y allowlist: comandos/tooling/tests no ejecutables y acciones de archivo desactualizadas.
- Los Majors 9–12 son consistencia de componentes, render/memoria, reproducibilidad de build y convenciones de datos. Los Majors 13–17 son superficies faltantes, ambigüedad legal/editorial y alcance.
- No se encontraron `TODO`, `TBD` ni `etc.` literales en el rango; los problemas son de precisión y ejecutabilidad.
