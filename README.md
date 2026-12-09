# OpenBook

Cuaderno de notas manuscritas para Android, local y sin nube, pensado para tablets modestas con lápiz capacitivo genérico.

**Estado:** Fase 0A. El spike de input/render ya compila y está listo para medirse en la tablet; las compuertas de palma, capas y memoria siguen pendientes de datos reales. Todavía no hay app de usuario.

## Fase 0A

El repositorio contiene un esqueleto Android nativo (Kotlin, Gradle 8.11.1, SDK 35, minSdk 26) y un harness debug que no forma parte de release:

- `PageCanvasView` con cachés `below`/`active`/`above` para la página activa y vecinos aplanados a 1x.
- `PageRibbonLayout` con scroll continuo y virtualización de 100 páginas.
- `BitmapBudget` de 72 MB de contenido + 20 MB transitorio, con prueba de estrés de 92 MB.
- `SpikeHarness` con 10.000 trazos, 5 capas, fondos sintéticos y escritura automática de 60 s.
- Registro CSV de contactos para calibrar palma (tamaño, `major`, `minor`, presión, herramienta y decisión).
- `scripts/phase0.ps1` compila, instala, lanza escenarios y escribe PSS, `gfxinfo` y métricas en [docs/measurements/phase0.md](docs/measurements/phase0.md).
- `scripts/make_fixtures.ps1` descarga Noto Sans, genera PDF/PNG de prueba y verifica hashes.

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
- [Phase 0A measurements](docs/measurements/phase0.md) — protocolo del spike de input/render y resultados pendientes.

## Hardware objetivo

- Tablet genérica de 10 pulgadas, 800x1280, 4 GB de RAM, Android 15.
- Lápiz capacitivo pasivo reportado como dedo.

## Decisiones abiertas

- Viabilidad del rechazo de palma: se mide con el lápiz real antes de fijar el algoritmo.
- Límite de capas: cinco con fallback a tres según el spike de rendimiento.
- Recortes de alcance si la Fase 0 o la Fase 2 no cumplen los presupuestos.

## Licencia

OpenBook se distribuye bajo GNU AGPL-3.0 por el uso de MuPDF. Ver [LICENSE](LICENSE).

## English summary

OpenBook is a local-first Android handwriting notebook for low-end tablets with a passive capacitive stylus. The technical design is complete and Phase 0A (input/render/memory spike) is implemented; tablet measurements are pending. See the concept brief for scope, risks and decisions, and `docs/measurements/phase0.md` for the spike protocol.
