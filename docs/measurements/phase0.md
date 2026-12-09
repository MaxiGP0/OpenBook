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

---
