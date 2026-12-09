# Fase 0A — Mediciones de input, render y memoria

**Estado:** protocolo preparado; pendiente de ejecutar en la tablet objetivo.
**Alcance:** pruebas 1 y 2 de §15 del diseño (`docs/designs/openbook.md`). La prueba 3 (persistencia/PDF/backup) pertenece a la Fase 0B.

## Hardware objetivo

| Dato | Valor |
| --- | --- |
| Tablet | 10", 800×1280, 4 GB RAM, Android 15 |
| Lápiz | capacitivo pasivo, reportado como dedo |
| Protector | probar con y sin protector |
| Modelo / build | completar con `adb shell getprop ro.product.model` y `ro.build.display.id` |
| Pantalla | `adb shell wm size` y `wm density` |

El rechazo de palma solo-software se decide con los datos de la tablet real. Un emulador no sustituye esta medición.

## Toolchain local

El repositorio usa JDK 17, Gradle 8.11.1 (wrapper con checksum), AGP 8.7.3, Kotlin 2.1.0, compile/target SDK 35 y minSdk 26. En esta máquina el SDK quedó en
`%USERPROFILE%\.android-tools\sdk` y el JDK en `%USERPROFILE%\.android-tools\jdk`; `scripts/phase0.ps1` los resuelve automáticamente y acepta `JAVA_HOME`/`ANDROID_HOME` externos.

Build y verificación de permisos:

```powershell
.\scripts\phase0.ps1 -BuildOnly
```

## Prueba 1 — Entrada y rechazo de palma

Pantalla de prueba: el propio `SpikeActivity` dibuja trazos y muestra en el overlay el último contacto (`size`, `major`, `minor`, `pressure`, `toolType`, orden y decisión). El umbral de palma es ajustable con el SeekBar; el botón **Log input** escribe una línea CSV por contacto con tag `OpenBookSpikeInput`.

Protocolo:

1. Con el filtro de palma en ON y el log en ON, realizar **300 intentos por condición**: punta, dedo, palma, borde de palma y ambas manos.
2. Repetir con y sin protector. Registrar también la mano izquierda.
3. Contar falsos aceptados (palma que dibuja) y falsos rechazados (lápiz que no dibuja).
4. Medir primera tinta p50/p95 y la tasa de no bloqueo (un lápiz posterior no queda bloqueado por una palma previa).
5. Repetir con el filtro OFF para confirmar que un contacto dibuja y dos navegan.

Métricas de pase:

| Métrica | Umbral |
| --- | --- |
| Intentos de lápiz al primer contacto | ≥99%, cero fallos en 300 |
| Marcas de palma | <1 por 10 min de escritura activa, con ground truth y ≥60 min de muestra |
| Primera tinta p95 | ≤16.6 ms |
| Falsos aceptados / rechazados | se reportan por condición y protector |

Las líneas CSV se guardan en `docs/measurements/raw/<timestamp>-input/input.csv`. La decisión final se documenta como **palma viable**, **guante** o **cambio de hardware**.

## Prueba 2 — Render y memoria

El harness genera 100 páginas, 10.000 trazos y 5 capas; la capa activa es la del medio para ejercitar `below`/`active`/`above`. La página activa usa tres cachés (1x o 2x según zoom); los vecinos se aplanan a 1x.

Escenarios:

| Escenario | Comando | Qué mide |
| --- | --- | --- |
| Escritura 60 s | `.\scripts\phase0.ps1 -Task autowrite` | frame time, `onDraw`, commit, primera tinta, PSS |
| Scroll | `.\scripts\phase0.ps1 -Task scroll` | frame time, rebuild de páginas al virtualizar |
| 5 vs 3 capas | botón **5 capas / 3 capas** + rebuild | tiempo de reconstrucción y frame |
| Zoom 1x/2x | botón **Zoom** | re-render al cruzar 1.5x y memoria de tres cachés |
| Stress 92 MB | `.\scripts\phase0.ps1 -Task stress` | reserva real de 72 MB de contenido + 20 MB transitorio y rechazo del exceso |
| Highlighter | `.\scripts\phase0.ps1 -Task highlighter` | pasada multiply acotada con presupuesto transitorio |
| Append | botón **Append** | latencia de crear y mostrar una página |
| Manual | `.\scripts\phase0.ps1 -Task manual` | protocolo completo guiado |

Umbrales de pase (0A):

| Métrica | Umbral |
| --- | --- |
| Bitmaps de contenido | ≤72 MB |
| Bitmaps transitorios | ≤20 MB |
| Pico de bitmaps | 92 MB (72+20); PSS aparte |
| Frame p95 durante escritura/scroll | ≤16.6 ms |
| `onDraw` p95 | ≤8 ms |
| Commit de trazo (promoción a caché) | p95 ≤50 ms |
| Primera tinta | p95 ≤16.6 ms |
| Reconstrucción de below/active/above | p95 ≤16.6 ms con 10.000 trazos y 5 capas |
| Cold start | p95 ≤1000 ms |
| Primera página | p95 ≤500 ms |
| Append | p95 ≤100 ms |

`scripts/phase0.ps1` imprime los comandos `adb`, guarda `dumpsys meminfo`, `dumpsys gfxinfo`, logcat y el CSV de input en `docs/measurements/raw/<timestamp>-<task>/`, y agrega una sección con los resultados a este documento. Sale con código 1 si un umbral medido falla.

## Criterio go/no-go antes de Fase 1

- [ ] Palma: viable o fallback documentado (guante / cambio de hardware).
- [ ] Capas: 5 capas sostienen los presupuestos; si no, fallback a 3 y registro del recorte.
- [ ] Memoria: pico de 72+20 MB verificado sin `largeHeap`.
- [ ] Input: 300 intentos por condición, cero fallos de lápiz, tasa de palma aceptable.
- [ ] Render: frame/onDraw/commit/primera tinta dentro de presupuesto en la tablet real.
- [ ] Firma del autor y fecha.

## Resultados

Las corridas se agregan automáticamente debajo de esta línea.

### Resumen de la campaña 2026-12-09

Dispositivo: IT-801B, 800×1280, 4 GB, Android 15 reportado (SDK 29), densidad 178. Panel de 60 Hz confirmado por `dumpsys display`.

| Configuración | Frame p95 (escritura) | Frame p95 (scroll) | onDraw p95 | Commit p95 | Primera tinta p95 | Rebuild p95 (5 muestras) | Content peak |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 5 capas, 100 % | 23 ms | 61 ms | 1.6 ms | 5.5 ms | 2.0 ms | 114.7 ms | 62.2 MB (scroll) |
| 3 capas, 100 % | 22 ms | 26 ms | 1.4 ms | 6.4 ms | 2.0 ms | 79.0 ms | 62.2 MB |
| 5 capas, 75 % | 22 ms | 22 ms | 1.5 ms | 5.6 ms | 2.0 ms | 94.0 ms | 35.0 MB |
| 2x, 5 capas | 29 ms | — | 2.2 ms | 6.4 ms | 2.0 ms | 123.7 ms | 44.9 MB |

- **Memoria:** el stress de 72 MB de contenido + 20 MB transitorio pasa (`stressOk=true`). El presupuesto no es el problema; el pico real con 5 capas al 75 % es 35 MB y a 2x es 44.9 MB.
- **Escritura:** `onDraw` 1.5–2.2 ms, commit 5.5–6.4 ms y primera tinta 2.0 ms. El frame p95 de 22–23 ms (p90 16 ms en `gfxinfo`) no llega a 16.6 ms; el límite está en GPU/compositor, no en el canvas.
- **Scroll:** la construcción síncrona de cachés causaba 150 ms p95. Con builds asíncronos y precarga de vecinos bajó a 22–61 ms según capas/escala. 5 capas al 100 % sigue siendo inviable; 5 capas al 75 % o 3 capas al 100 % son las opciones.
- **Rebuild:** una página completa tarda 55–95 ms en dibujarse (79–124 ms p95 con 5 muestras). El objetivo de 16.6 ms no se cumple en esta tablet; el hilo de UI ya no se bloquea (`onDraw` 1.5–2.2 ms) gracias a los builds asíncronos. Hay que relajar el objetivo a "rebuild de fondo ≤60 ms" o seguir optimizando (paths cacheados, tiles, menos capas).
- **Cold start:** 1.33-1.49 s en el harness, que incluye ~250 ms de generación sintética y la barra de debug con ~25 botones. El shell de Fase 1 en release con R8 midió 360-377 ms en frío; el mismo shell en debug midió 3.9-4.1 s. La métrica de producto se toma del release; la Library real se re-mide en Fase 6.
- **Highlighter:** la pasada multiply usa 3.5 MB transitorios y tarda ~458 ms por 1.000 trazos de resaltador; no bloquea la escritura normal.
- **Palma:** pendiente el protocolo manual de 300 intentos por condición. Es la única compuerta que no se puede cerrar con datos automáticos.

**Recomendación:** mantener 5 capas, usar `renderScale=75 %` a 1x, limitar el zoom máximo de v1 a 2x, conservar los builds asíncronos con precarga de vecinos y tratar el rebuild de página completa como trabajo de fondo. Pasar a Fase 1 (shell de build) en paralelo, sin cerrar la compuerta de palma hasta completar el protocolo manual.

---


## Run 20261209-125640 — autowrite

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 56,8 MB
- gfxinfo: janky 409 (12.89%); p50 11,0 ms; p90 19,0 ms; p95 23,0 ms; p99 133,0 ms
- Metrics: coldStartMs=1361 firstPageMs=1155 pssKb=58152 frameP50=17.0 frameP95=20.0 drawP50=0.4 drawP95=1.6 commitP50=2.3 commitP95=5.5 firstInkP50=1.0 firstInkP95=2.0 rebuildP50=65.6 rebuildP95=65.6 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 committedStrokes=65 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10065
- Raw: docs/measurements/raw/20261209-125640-autowrite

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1361,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 23,0 ms | FAIL |
| onDraw p95 <= 8 ms | 1,6 ms | PASS |
| Commit p95 <= 50 ms | 5,5 ms | PASS |
| First ink p95 <= 16.6 ms | 2,0 ms | PASS |
| Rebuild p95 <= 16.6 ms | 65,6 ms | FAIL |


## Run 20261209-125729 — scroll

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 77,1 MB
- gfxinfo: janky 226 (42.72%); p50 8,0 ms; p90 125,0 ms; p95 150,0 ms; p99 300,0 ms
- Metrics: coldStartMs=1366 firstPageMs=1160 pssKb=78965 frameP50=17.0 frameP95=22.0 drawP50=0.4 drawP95=100.4 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=45.5 rebuildP95=58.8 appendP95=0.0 contentUsedMb=41.5 contentPeakMb=44.9 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=6 stressOk=none highlighterMs=-1 committedStrokes=0 cacheMisses=0 cachePages=6 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=100 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-125729-scroll

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 44,9 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1366,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 150,0 ms | FAIL |
| onDraw p95 <= 8 ms | 100,4 ms | FAIL |
| Commit p95 <= 50 ms | 0,0 ms | PASS |
| First ink p95 <= 16.6 ms | 0,0 ms | PASS |
| Rebuild p95 <= 16.6 ms | 58,8 ms | FAIL |


## Run 20261209-125741 — stress

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 49,1 MB
- gfxinfo: janky 5 (50.00%); p50 20,0 ms; p90 500,0 ms; p95 500,0 ms; p99 500,0 ms
- Metrics: coldStartMs=1368 firstPageMs=1159 pssKb=50262 frameP50=0.0 frameP95=0.0 drawP50=0.9 drawP95=141.2 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=66.9 rebuildP95=66.9 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=72.0 transientUsedMb=0.0 transientPeakMb=20.0 cachePages=2 stressOk=true highlighterMs=-1 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-125741-stress

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 72,0 MB | PASS |
| Transient peak <= 20 MB | 20,0 MB | PASS |
| Cold start <= 1000 ms | 1368,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 500,0 ms | FAIL |
| onDraw p95 <= 8 ms | 141,2 ms | FAIL |
| Commit p95 <= 50 ms | 0,0 ms | PASS |
| First ink p95 <= 16.6 ms | 0,0 ms | PASS |
| Rebuild p95 <= 16.6 ms | 66,9 ms | FAIL |
| Stress 92 MB | true | PASS |


## Run 20261209-125934 — autowrite

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 3
- Zoom: auto
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 56,8 MB
- gfxinfo: janky 284 (8.95%); p50 11,0 ms; p90 15,0 ms; p95 22,0 ms; p99 133,0 ms
- Metrics: coldStartMs=1327 firstPageMs=1118 pssKb=58114 frameP50=17.0 frameP95=19.0 drawP50=0.4 drawP95=1.9 commitP50=2.2 commitP95=6.4 firstInkP50=1.0 firstInkP95=2.0 rebuildP50=46.4 rebuildP95=46.4 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 committedStrokes=65 cacheMisses=0 cachePages=2 zoom=1.00 layers=3 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10065
- Raw: docs/measurements/raw/20261209-125934-autowrite-L3

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1327,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 22,0 ms | FAIL |
| onDraw p95 <= 8 ms | 1,9 ms | PASS |
| Commit p95 <= 50 ms | 6,4 ms | PASS |
| First ink p95 <= 16.6 ms | 2,0 ms | PASS |
| Rebuild p95 <= 16.6 ms | 46,4 ms | FAIL |


## Run 20261209-125952 — highlighter

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 56,4 MB
- gfxinfo: janky 7 (70.00%); p50 26,0 ms; p90 500,0 ms; p95 500,0 ms; p99 500,0 ms
- Metrics: coldStartMs=1364 firstPageMs=1162 pssKb=57778 frameP50=0.0 frameP95=0.0 drawP50=0.8 drawP95=141.0 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=66.9 rebuildP95=66.9 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=3.5 cachePages=2 stressOk=none highlighterMs=458 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-125952-highlighter-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 3,5 MB | PASS |
| Cold start <= 1000 ms | 1364,0 ms | FAIL |


## Run 20261209-130005 — stress

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 48,6 MB
- gfxinfo: janky 5 (45.45%); p50 15,0 ms; p90 400,0 ms; p95 500,0 ms; p99 500,0 ms
- Metrics: coldStartMs=1364 firstPageMs=1157 pssKb=49771 frameP50=0.0 frameP95=0.0 drawP50=1.3 drawP95=140.6 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=66.5 rebuildP95=66.5 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=72.0 transientUsedMb=0.0 transientPeakMb=20.0 cachePages=2 stressOk=true highlighterMs=-1 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130005-stress-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 72,0 MB | PASS |
| Transient peak <= 20 MB | 20,0 MB | PASS |
| Cold start <= 1000 ms | 1364,0 ms | FAIL |
| Stress 92 MB | true | PASS |


## Run 20261209-130124 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 48,7 MB
- gfxinfo: janky 6 (60.00%); p50 21,0 ms; p90 500,0 ms; p95 500,0 ms; p99 500,0 ms
- Metrics: coldStartMs=1396 firstPageMs=1188 pssKb=49861 frameP50=0.0 frameP95=0.0 drawP50=70.0 drawP95=142.4 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=68.9 rebuildP95=107.0 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130124-rebuild-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1396,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 107,0 ms | FAIL |


## Run 20261209-130137 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 75 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 43,2 MB
- gfxinfo: janky 6 (60.00%); p50 21,0 ms; p90 450,0 ms; p95 450,0 ms; p99 450,0 ms
- Metrics: coldStartMs=1359 firstPageMs=1152 pssKb=44202 frameP50=0.0 frameP95=0.0 drawP50=58.6 drawP95=118.9 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=57.5 rebuildP95=87.9 appendP95=0.0 contentUsedMb=7.8 contentPeakMb=7.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130137-rebuild-L5-R75

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 7,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1359,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 87,9 ms | FAIL |


## Run 20261209-130234 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 48,8 MB
- gfxinfo: janky 7 (70.00%); p50 21,0 ms; p90 500,0 ms; p95 500,0 ms; p99 500,0 ms
- Metrics: coldStartMs=1402 firstPageMs=1194 pssKb=49961 frameP50=0.0 frameP95=0.0 drawP50=50.5 drawP95=141.8 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=67.5 rebuildP95=72.9 rebuildAllocMs=0.6 rebuildDrawMs=72.2 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=248 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130234-rebuild-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1402,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 72,9 ms | FAIL |


## Run 20261209-130312 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 48,2 MB
- gfxinfo: janky 6 (54.55%); p50 21,0 ms; p90 400,0 ms; p95 450,0 ms; p99 450,0 ms
- Metrics: coldStartMs=1377 firstPageMs=1173 pssKb=49382 frameP50=0.0 frameP95=0.0 drawP50=63.4 drawP95=124.7 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=62.3 rebuildP95=92.8 rebuildAllocMs=1.0 rebuildDrawMs=91.8 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=253 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130312-rebuild-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1377,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 92,8 ms | FAIL |


## Run 20261209-130402 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 60,2 MB
- gfxinfo: janky 8 (72.73%); p50 23,0 ms; p90 400,0 ms; p95 500,0 ms; p99 500,0 ms
- Metrics: coldStartMs=1396 firstPageMs=1188 pssKb=61683 frameP50=0.0 frameP95=0.0 drawP50=47.9 drawP95=141.0 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=71.7 rebuildP95=114.7 rebuildAllocMs=0.5 rebuildDrawMs=66.1 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=251 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130402-rebuild-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1396,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 114,7 ms | FAIL |


## Run 20261209-130415 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 75 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 43,9 MB
- gfxinfo: janky 6 (60.00%); p50 22,0 ms; p90 450,0 ms; p95 450,0 ms; p99 450,0 ms
- Metrics: coldStartMs=1380 firstPageMs=1170 pssKb=44943 frameP50=0.0 frameP95=0.0 drawP50=50.1 drawP95=119.2 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=55.4 rebuildP95=94.0 rebuildAllocMs=0.6 rebuildDrawMs=53.8 appendP95=0.0 contentUsedMb=7.8 contentPeakMb=7.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=262 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130415-rebuild-L5-R75

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 7,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1380,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 94,0 ms | FAIL |


## Run 20261209-130427 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 3
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 49,1 MB
- gfxinfo: janky 9 (90.00%); p50 21,0 ms; p90 450,0 ms; p95 450,0 ms; p99 450,0 ms
- Metrics: coldStartMs=1362 firstPageMs=1154 pssKb=50306 frameP50=0.0 frameP95=0.0 drawP50=40.4 drawP95=102.9 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=48.1 rebuildP95=79.0 rebuildAllocMs=0.6 rebuildDrawMs=47.4 appendP95=0.0 contentUsedMb=13.8 contentPeakMb=13.8 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=249 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=1.00 layers=3 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130427-rebuild-L3

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,8 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1362,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 79,0 ms | FAIL |


## Run 20261209-130441 — rebuild

> Corrida inválida: el zoom 2x se interpretó como escala de 2 % por un bug de unidades corregido después. Usar la corrida `20261209-130522-rebuild-L5-Z2` o la medición posterior de 2x.

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: 2
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 39,9 MB
- gfxinfo: janky 7 (70.00%); p50 34,0 ms; p90 450,0 ms; p95 450,0 ms; p99 450,0 ms
- Metrics: coldStartMs=1338 firstPageMs=1130 pssKb=40832 frameP50=0.0 frameP95=0.0 drawP50=46.9 drawP95=98.6 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=23.9 rebuildP95=51.2 rebuildAllocMs=0.3 rebuildDrawMs=8.3 appendP95=0.0 contentUsedMb=3.5 contentPeakMb=3.5 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=252 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=2.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130441-rebuild-L5-Z2

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 3,5 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1338,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 51,2 ms | FAIL |


## Run 20261209-130522 — rebuild

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: 2
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 80,6 MB
- gfxinfo: janky 7 (70.00%); p50 28,0 ms; p90 600,0 ms; p95 600,0 ms; p99 600,0 ms
- Metrics: coldStartMs=1487 firstPageMs=1289 pssKb=82559 frameP50=0.0 frameP95=0.0 drawP50=44.7 drawP95=198.1 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=123.7 rebuildP95=188.6 rebuildAllocMs=0.4 rebuildDrawMs=106.5 appendP95=0.0 contentUsedMb=44.9 contentPeakMb=44.9 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=251 committedStrokes=0 cacheMisses=0 cachePages=2 zoom=2.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-130522-rebuild-L5-Z2

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 44,9 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1487,0 ms | FAIL |
| Rebuild p95 <= 16.6 ms | 188,6 ms | FAIL |


## Run 20261209-131924 — scroll

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: n/d
- gfxinfo: janky n/d; p50 n/d; p90 n/d; p95 n/d; p99 n/d
- Metrics: 
- Raw: docs/measurements/raw/20261209-131924-scroll-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |


## Run 20261209-132025 — scroll

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 99,7 MB
- gfxinfo: janky 257 (24.90%); p50 7,0 ms; p90 22,0 ms; p95 65,0 ms; p99 109,0 ms
- Metrics: coldStartMs=1356 firstPageMs=1161 pssKb=102063 frameP50=17.0 frameP95=19.0 drawP50=0.3 drawP95=1.7 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=50.3 rebuildP95=59.0 rebuildAllocMs=0.4 rebuildDrawMs=46.4 appendP95=0.0 contentUsedMb=55.3 contentPeakMb=65.6 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=6 stressOk=none highlighterMs=-1 harnessGenMs=249 committedStrokes=0 cacheMisses=0 cachePages=6 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=98 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-132025-scroll-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 65,6 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1356,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 65,0 ms | FAIL |
| onDraw p95 <= 8 ms | 1,7 ms | PASS |
| Rebuild p95 <= 16.6 ms | 59,0 ms | FAIL |


## Run 20261209-132107 — scroll

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 75 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 64,5 MB
- gfxinfo: janky 131 (12.05%); p50 6,0 ms; p90 18,0 ms; p95 22,0 ms; p99 101,0 ms
- Metrics: coldStartMs=1335 firstPageMs=1137 pssKb=66040 frameP50=17.0 frameP95=19.0 drawP50=0.3 drawP95=1.5 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=39.1 rebuildP95=55.4 rebuildAllocMs=0.4 rebuildDrawMs=37.0 appendP95=0.0 contentUsedMb=29.1 contentPeakMb=35.0 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=5 stressOk=none highlighterMs=-1 harnessGenMs=251 committedStrokes=0 cacheMisses=0 cachePages=5 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=97 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-132107-scroll-L5-R75

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 35,0 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1335,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 22,0 ms | FAIL |
| onDraw p95 <= 8 ms | 1,5 ms | PASS |
| Rebuild p95 <= 16.6 ms | 55,4 ms | FAIL |


## Run 20261209-132137 — scroll

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 3
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 85,6 MB
- gfxinfo: janky 188 (17.25%); p50 7,0 ms; p90 21,0 ms; p95 26,0 ms; p99 105,0 ms
- Metrics: coldStartMs=1354 firstPageMs=1138 pssKb=87700 frameP50=17.0 frameP95=20.0 drawP50=0.3 drawP95=1.4 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=39.1 rebuildP95=47.2 rebuildAllocMs=0.3 rebuildDrawMs=33.2 appendP95=0.0 contentUsedMb=48.4 contentPeakMb=62.2 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=5 stressOk=none highlighterMs=-1 harnessGenMs=251 committedStrokes=0 cacheMisses=0 cachePages=5 zoom=1.00 layers=3 tool=PEN threshold=0.12 inputLog=0 page=97 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-132137-scroll-L3

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 62,2 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1354,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 26,0 ms | FAIL |
| onDraw p95 <= 8 ms | 1,4 ms | PASS |
| Rebuild p95 <= 16.6 ms | 47,2 ms | FAIL |


## Run 20261209-132255 — autowrite

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 75 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 57,4 MB
- gfxinfo: janky 307 (9.61%); p50 11,0 ms; p90 16,0 ms; p95 22,0 ms; p99 129,0 ms
- Metrics: coldStartMs=1346 firstPageMs=1136 pssKb=58807 frameP50=17.0 frameP95=19.0 drawP50=0.4 drawP95=2.0 commitP50=2.0 commitP95=5.6 firstInkP50=1.0 firstInkP95=2.0 rebuildP50=56.0 rebuildP95=56.0 rebuildAllocMs=1.3 rebuildDrawMs=54.7 appendP95=0.0 contentUsedMb=13.6 contentPeakMb=13.6 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=3 stressOk=none highlighterMs=-1 harnessGenMs=250 committedStrokes=64 cacheMisses=0 cachePages=3 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10064
- Raw: docs/measurements/raw/20261209-132255-autowrite-L5-R75

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 13,6 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1346,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 22,0 ms | FAIL |
| onDraw p95 <= 8 ms | 2,0 ms | PASS |
| Commit p95 <= 50 ms | 5,6 ms | PASS |
| First ink p95 <= 16.6 ms | 2,0 ms | PASS |
| Rebuild p95 <= 16.6 ms | 56,0 ms | FAIL |


## Run 20261209-132344 — scroll

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: auto
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 74,9 MB
- gfxinfo: janky 166 (16.13%); p50 6,0 ms; p90 21,0 ms; p95 61,0 ms; p99 113,0 ms
- Metrics: coldStartMs=1365 firstPageMs=1156 pssKb=76746 frameP50=17.0 frameP95=19.0 drawP50=0.3 drawP95=1.8 commitP50=0.0 commitP95=0.0 firstInkP50=0.0 firstInkP95=0.0 rebuildP50=51.5 rebuildP95=66.9 rebuildAllocMs=0.9 rebuildDrawMs=46.6 appendP95=0.0 contentUsedMb=44.9 contentPeakMb=62.2 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=5 stressOk=none highlighterMs=-1 harnessGenMs=250 committedStrokes=0 cacheMisses=0 cachePages=5 zoom=1.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=98 totalStrokes=10000
- Raw: docs/measurements/raw/20261209-132344-scroll-L5

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 62,2 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1365,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 61,0 ms | FAIL |
| onDraw p95 <= 8 ms | 1,8 ms | PASS |
| Rebuild p95 <= 16.6 ms | 66,9 ms | FAIL |


## Run 20261209-132446 — autowrite

- Dispositivo: IT-801B (Android 15, SDK 29)
- Pantalla: Physical size: 800x1280
- Capas: 5
- Zoom: 2
- Escala de render: 100 %
- APK: app-universal-debug.apk
- Lanzamiento: `am start -W -n io.github.maxigp0.openbook/.spike.SpikeActivity`
- PSS: 87,3 MB
- gfxinfo: janky 523 (33.06%); p50 12,0 ms; p90 23,0 ms; p95 29,0 ms; p99 150,0 ms
- Metrics: coldStartMs=1450 firstPageMs=1241 pssKb=89362 frameP50=17.0 frameP95=20.0 drawP50=0.4 drawP95=2.2 commitP50=3.9 commitP95=6.4 firstInkP50=1.0 firstInkP95=2.0 rebuildP50=123.7 rebuildP95=123.7 rebuildAllocMs=1.4 rebuildDrawMs=122.3 appendP95=0.0 contentUsedMb=44.9 contentPeakMb=44.9 transientUsedMb=0.0 transientPeakMb=0.0 cachePages=2 stressOk=none highlighterMs=-1 harnessGenMs=251 committedStrokes=33 cacheMisses=0 cachePages=2 zoom=2.00 layers=5 tool=PEN threshold=0.12 inputLog=0 page=1 totalStrokes=10033
- Raw: docs/measurements/raw/20261209-132446-autowrite-L5-Z2

| Check | Valor | Resultado |
| --- | --- | --- |
| Sin INTERNET | ausente | PASS |
| Content peak <= 72 MB | 44,9 MB | PASS |
| Transient peak <= 20 MB | 0,0 MB | PASS |
| Cold start <= 1000 ms | 1450,0 ms | FAIL |
| Frame p95 <= 16.6 ms | 29,0 ms | FAIL |
| onDraw p95 <= 8 ms | 2,2 ms | PASS |
| Commit p95 <= 50 ms | 6,4 ms | PASS |
| First ink p95 <= 16.6 ms | 2,0 ms | PASS |
| Rebuild p95 <= 16.6 ms | 123,7 ms | FAIL |

