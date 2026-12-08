# OpenBook

Cuaderno de notas manuscritas para Android, local y sin nube, pensado para tablets modestas con lápiz capacitivo genérico.

**Estado:** fase de diseño. Todavía no hay código de implementación.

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

OpenBook is a local-first Android handwriting notebook for low-end tablets with a passive capacitive stylus. It is in the design phase; no implementation code exists yet. See the concept brief for scope, risks and decisions.
