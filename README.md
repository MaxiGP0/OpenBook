# OpenBook

Cuaderno de notas manuscritas para Android, local y sin nube, pensado para tablets modestas con lápiz capacitivo genérico.

**Estado:** Fases 0A, 0B y 1–8 completadas. La app 1.0.0 está firmada, compila en `release` y `cutRelease`, genera AAB y no declara INTERNET. La biblioteca, editor, backup, export y recuperación están medidos en la tablet IT-801B; el presupuesto de 92 MB pasa y 5 capas al 75 % sostienen ~22 ms p95 en escritura/scroll. La compuerta de palma y el protocolo manual de 300 intentos por condición siguen pendientes.

## Fase 0A

El repositorio contiene un esqueleto Android nativo (Kotlin, Gradle 8.11.1, SDK 35, minSdk 26) y un harness debug que no forma parte de release:

- `PageCanvasView` con cachés `below`/`active`/`above` para la página activa, vecinos aplanados y builds asíncronos con precarga.
- `PageRibbonLayout` con scroll continuo y virtualización de 100 páginas.
- `BitmapBudget` de 72 MB de contenido + 20 MB transitorio; el stress de 92 MB pasa en la tablet.
- `SpikeHarness` con 10.000 trazos, 5 capas, fondos sintéticos y escritura automática de 60 s.
- Registro CSV de contactos para calibrar palma (tamaño, `major`, `minor`, presión, herramienta y decisión).
- `scripts/phase0.ps1` compila, instala, lanza escenarios y escribe PSS, `gfxinfo` y métricas en [docs/measurements/phase0.md](docs/measurements/phase0.md).
- `scripts/make_fixtures.ps1` descarga Noto Sans, genera PDF/PNG de prueba y verifica hashes.

Medición destacada (2026-12-09): 5 capas + 75 % de escala, frame p95 22 ms en escritura y scroll, `onDraw` p95 1.5–2.0 ms, commit 5.6 ms, primera tinta 2.0 ms, content peak 35 MB. El rebuild completo de página (55–95 ms) se ejecuta en background; el objetivo de 16.6 ms se revisa en Fase 5. La palma pasiva aún no está validada con el protocolo de 300 intentos por condición.

## Fases 1 a 8 y compuerta 0B

- Shell Compose con `MainActivity`, tema claro/oscuro y `FeatureFlags` (`maxZoom=2`, `renderScale=0.75`); release con R8.
- Dominio puro sin Android: modelos, `NotebookDocument`, `Selection`, `PdfCrop`, comandos con undo/redo, `CommandStack` de 50, policies de palma/centinela/snap, puertos y servicios de cuadernos/calibración.
- Capa de datos: SQLite WAL v1 con migración v1→v2, DAOs, mappers CRC, `AssetStore` SHA-256, backup `.openbook` con manifiesto/checksums/dry-run, `TransactionCommandExecutor` con barrera de escritura, settings, calibración y `CrashMarker`.
- PDF con MuPDF 1.28.5: apertura/cierre serializado, metadatos y límites de 500 páginas/5000 pt/3.6 MP, render 1x/2x, crop, caché de 12 MB y errores tipados; `PdfImportService` copia al AssetStore sin tocar el original.
- 0B: backup/restore con asset, rechazo de checksum y zip-slip, recuperación de drafts tras cierre sucio, rollback por `restore.marker` y kill real en tres fases de backup/restore, además del kill orquestado (`KillWriterTest` → `am force-stop` → `KillVerifierTest`). `synchronous=NORMAL`; power loss queda fuera de la garantía de v1.
- Fase 5: render real con `below`/`active`/`above`, builds asíncronos con generación, `StrokePathCache`, resaltador multiply, invalidación por rectángulo sucio y golden tests. `PalmArbiter`/`RootInputGate` cubren palma-primero-lápiz-después, palma durante trazo, dos contactos, chrome, modo guante, TalkBack y filtro apagado. El rebuild de 10.000 trazos en una sola página queda como trabajo de fondo de 0,5–1,0 s; no bloquea la UI.
- Fase 6: `OpenBookApplication`/`AppContainer`, navegación propia y pantallas de biblioteca, editor, páginas, ajustes, calibración, diagnóstico, acerca de y recuperación. Biblioteca y editor persisten contra SQLite; el editor crea la primera página y cinco capas, permite capas, undo/redo, borrador y texto, y guarda cada trazo con draft durable. La recuperación inicial se enruta desde `clean_exit`.
- Fase 7: export PNG 200 DPI y PDF con `FileProvider`; restore con selector de documentos, verificación dry-run, resumen de conteos y rollback; support bundle local con manifiesto, contadores, calibración, logs y estado de esquema. El editor exporta la página activa o el cuaderno completo.
- Fase 8: recursos EN/ES con `localeConfig`, selector de idioma por app en Android 13+, tema claro/oscuro, `NOTICE`/`THIRD_PARTY_LICENSES.md`, release 1.0.0 firmado, `cutRelease` con flags recortados y AAB. APK universal 41,0 MB; splits 12,3/9,2 MB; AAB 24,4 MB; cold start release 756 ms; sin permiso de INTERNET.
- Tests: 52 unitarios y 50 instrumentados de regresión (Fase 7), más `lintDebug`, `assembleRelease`, `assembleCutRelease`, `bundleRelease` y verificación `aapt`/`apksigner` en Fase 8.



Build y verificación de permisos:

```powershell
.\scripts\phase0.ps1 -BuildOnly
```

Con la tablet conectada y depuración USB autorizada:

```powershell
.\scripts\phase0.ps1 -Task autowrite
.\scripts\phase0.ps1 -Task stress
.\scripts\phase0.ps1 -Task manual
```

Compuerta de render e input de Fase 5:

```powershell
.\scripts\phase5.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```

Compuerta de UI y wiring de Fase 6:

```powershell
.\scripts\phase6.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```

Compuerta de export, restore y diagnóstico de Fase 7:

```powershell
.\scripts\phase7.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```

Compuerta de release de Fase 8 (un worker para equipos modestos):

```powershell
.\scripts\phase8.ps1 -MaxWorkers 1
```


## Problema

La tablet objetivo es una de 10 pulgadas, 800x1280, 4 GB de RAM y Android 15. El lápiz es capacitivo pasivo: Android lo reporta como un dedo, sin presión, sin hover, sin botones y sin borrador en el extremo. La app debe funcionar sin nube, sin cuentas y sin permiso de internet, con rechazo de palma por software, calibrable y desactivable.

## Alcance previsto

- Carpetas y cuadernos con color.
- Páginas fijas A4 o de tamaño elegido; plantillas rayada, cuadriculada y lisa.
- Scroll vertical continuo que prepara páginas nuevas y permite reordenarlas.
- Capas, bolígrafo, resaltador, borrador de trazo, lazo, cuadros de texto e imágenes.
- PDF anotable sin modificar el original; recortes de PDF como imagen.
- Exportación PNG por defecto y PDF opcional; backup manual verificable.
- Español e inglés, modo claro/oscuro y diseño para zurdos.
- Sin animaciones decorativas, sin cuentas, sin telemetría.

## Documentos

- [Concept brief](concepts_brief.md) — alcance, riesgos y decisiones revisadas por 7 lentes.
- [Concept anchor](concept_anchor.md) — resumen inicial del concepto y sus restricciones.
- [Design document](docs/designs/openbook.md) — diseño técnico propuesto, con arquitectura, alternativas y plan de implementación.
- [Design sitemap](docs/designs/SITEMAP.md) — índice de documentos de diseño.
- [Phase 0A measurements](docs/measurements/phase0.md) — protocolo del spike de input/render y resultados.
- [Phase 0B measurements](docs/measurements/phase0b.md) — persistencia, PDF, backup, recovery y kill de proceso.
- [Phase 5 measurements](docs/measurements/phase5.md) — render, input, goldens y rendimiento real.
- [Phase 6 measurements](docs/measurements/phase6.md) — UI, wiring, recuperación y pruebas de pantalla.
- [Phase 7 measurements](docs/measurements/phase7.md) — export PNG/PDF, restore y support bundle.
- [Phase 8 measurements](docs/measurements/phase8.md) — i18n, tema, release firmado, cutRelease y tamaños.

## Hardware objetivo

- Tablet genérica de 10 pulgadas, 800x1280, 4 GB de RAM, Android 15.
- Lápiz capacitivo pasivo reportado como dedo.

## Decisiones abiertas

- Rechazo de palma: pendiente el protocolo manual de 300 intentos por condición en la tablet; el algoritmo no se fija hasta medirlo.
- Capas y escala: aprobados 5 capas, `renderScale=75%` y zoom máximo 2x tras la compuerta 0A; el fallback a 3 capas sigue disponible.
- Página con miles de trazos: el rebuild completo se mantiene en background (0,5–1,0 s para 10.000 trazos en una página); si el uso real lo exige, se aplicará tile o `Picture` por capa antes de v1.

## Licencia

OpenBook se distribuye bajo GNU AGPL-3.0 por el uso de MuPDF. Ver [LICENSE](LICENSE).

## English summary

OpenBook is a local-first Android handwriting notebook for low-end tablets with a passive capacitive stylus. Version 1.0.0 is feature-complete for the measured scope: SQLite/assets/backup, MuPDF, render/input, library/editor/settings/recovery UI, PNG/PDF export, verified restore, diagnostics, EN/ES resources and signed `release`/`cutRelease` builds. The manual palm protocol remains pending. See `docs/measurements/phase8.md` for release sizes and verification.
