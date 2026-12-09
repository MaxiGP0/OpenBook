# Fase 5 - Render e input

**Estado:** completada en la tablet IT-801B (2026-12-09). La compuerta de input
manual de palma sigue pendiente del protocolo de 300 intentos por condición.

## Resultados

| Suite | Resultado |
| --- | --- |
| Tests unitarios | 52/52 |
| `PageCanvasRenderTest` | 4/4 |
| `PageCanvasViewTest` | 1/1 |
| `InputGateTest` | 5/5 |
| `PalmArbiterTest` | 10/10 |
| `GoldenDiffTest` | 2/2 |
| `PageCanvasPerformanceTest` | 2/2 |
| Total instrumentado de Fase 5 | 25/25 |

Los unitarios nuevos son `PageRibbonLayoutTest`, `BitmapBudgetTest` y
`DirtyRegionTest`. Los instrumentados se ejecutan con
`scripts/phase5.ps1`; el log crudo está en
`docs/measurements/raw/20261209-145945-phase5/`.

## Render

- `below` contiene fondo y capas inferiores; `active` contiene la capa activa sin
  resaltadores; `above` contiene las capas superiores. El resaltador de la capa
  activa se dibuja en una pasada multiply sobre la página ya compuesta.
- Los tres cachés se construyen en un executor de fondo de un solo hilo. `onDraw`
  solo dibuja bitmaps, el trazo vivo y la selección; una generación invalida los
  builds pendientes al cambiar de página, zoom o documento.
- Al confirmar un trazo se dibuja directamente sobre el bitmap `active`; no se
  reconstruye la página. El resaltador se añade a la pasada transitoria.
- La invalidación del trazo vivo usa el rectángulo sucio de sus segmentos, no la
  vista completa.
- `StrokePathCache` reutiliza un `Path` por trazo y escala. `PageRenderer` agrupa
  los elementos por capa una sola vez por build; ya no filtra 10.000 elementos
  por capa.
- El resaltador usa `BlendMode.MULTIPLY` en API 29+ y `PorterDuffXfermode` como
  fallback. En Android 15 se comprobó que `PorterDuffXfermode(MULTIPLY)` con
  alpha parcial sobre un canvas software devolvía el color fuente premultiplicado
  (`0x80F7D154`) en vez de componer; `BlendMode.MULTIPLY` produce el resultado
  correcto (`0xFFFBE8A9` sobre blanco y negro sobre negro).
- El resaltador se dibuja directamente con multiply; no se usa `saveLayer` para
  lotes. Dos trazos de resaltador superpuestos oscurecen como un rotulador real.
  Esto simplifica el camino caliente y evita el fallo de composición observado.

## Rendimiento

Fixture de Fase 0A: 100 páginas, 100 trazos por página, 5 capas, página activa
con los cachés `below`/`active`/`above` al 75 %.

| Medición | Resultado |
| --- | --- |
| Rebuild de página completa (5 muestras) | 42, 21, 24, 21, 21 ms; p95/máximo 42 ms |
| Flat de vecino | 17 ms |
| Composición `below`+`active`+highlighter+`above` | p95 4 ms (3-6 ms) |
| Pico de contenido | 7 MB activo + 7 MB vecino |
| `onDraw` de la página activa (composición) | dentro del objetivo de 8 ms |

Los rebuilds corren en el executor de fondo; el hilo de UI solo compone bitmaps.
La composición de 3-6 ms queda por debajo de 8 ms y el rebuild de 21-24 ms en
caliente (42 ms el primero) queda por debajo de los 100 ms de trabajo de fondo.

Prueba de estrés adicional, 10.000 trazos en **una sola página**:

| Medición | Resultado |
| --- | --- |
| Primer build (paths fríos) | 1014 ms |
| Rebuild tibio (paths cacheados) | 546 ms |
| Flat | 502 ms |

Este caso no bloquea la UI porque se ejecuta en background y respeta el
presupuesto de bitmaps (7 MB), pero supera el objetivo de 100 ms para rebuild
completo. Se mantiene como riesgo conocido: si el uso real concentra miles de
trazos en una página, el siguiente paso es tilear o cachear `Picture` por capa.
El fixture de 0A (10.000 trazos repartidos en 100 páginas) sí queda dentro de
presupuesto.

## Decisión

- 5 capas, `renderScale=75%` y zoom máximo 2x se mantienen.
- Los builds de página son asíncronos y con generación; nunca bloquean `onDraw`.
- `StrokePathCache` se limita a 12.000 entradas y se limpia al cambiar documento
  o escala de render.
- El resaltador usa multiply directo; el punto negro permanece negro y el papel
  blanco se tiñe de amarillo, verificado por test y golden.
- Deuda/riesgo: página única con miles de trazos requiere rebuild de fondo de
  0,5-1,0 s; no afecta la interacción porque la UI compone a 3-6 ms. Si aparece
  en uso real, se aplica tile o `Picture` por capa antes de v1.

## Comando

```powershell
.\scripts\phase5.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```

Para regenerar los PNG de oro:

```powershell
.\scripts\phase5.ps1 -Serial MTK0002608101545230 -SkipBuild -UpdateGoldens
```
