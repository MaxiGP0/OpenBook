# Fase 7 - Export, restore y diagnóstico

**Estado:** completada en la tablet IT-801B (2026-12-09). La exportación PNG/PDF,
la restauración verificada desde la UI, el support bundle y los contadores
locales están conectados. El backup y el diagnóstico siguen siendo locales y
separados de la exportación.

## Resultados

| Suite | Resultado |
| --- | --- |
| Tests unitarios | 52/52 |
| Instrumentados regulares | 50/50 |
| `ExportTest` | 1/1 |
| `BackupServiceTest` | 1/1 |
| Regresión Fases 0B, 5 y 6 | 48/48 |

Log crudo: `docs/measurements/raw/20261209-161610-phase7/`.

## Export

- `ExportPageRenderer` renderiza a 200 DPI usando el pool transitorio; A4 mide
  1654 × 2339 px y no toca la caché de pantalla.
- `PngExporter` escribe temp + `fsync` + rename y comprime PNG al 100 %.
- `PdfExporter` usa `PdfDocument`, una página y un bitmap a la vez.
- `ExportService` consulta página/capas/elementos en SQLite; `PageRenderer`
  excluye capas ocultas y rasteriza texto, trazos, figuras e imágenes.
- `ShareFileProvider` publica solo `exports/`, `backups/` y `diagnostics/` con
  URIs `content://` y permiso temporal.
- El editor ofrece “Página a PNG” y “Cuaderno a PDF”; al terminar muestra el
  diálogo de compartir.

## Restore y backup

- `BackupService.prepareRestore` copia el documento elegido a un archivo privado,
  ejecuta `RestoreVerifier` (allowlist, canonicalización, checksums, versión y
  conteos) y muestra el resumen antes de escribir.
- `confirmRestore` ejecuta el restore real de `BackupManager` (staging,
  `restore.marker`, pre-restore y rollback). El archivo temporal se elimina al
  terminar.
- `BackupServiceTest` crea un backup, cambia el título del cuaderno, verifica y
  restaura, y comprueba que vuelve el título anterior.
- Settings incorpora “Restaurar” con selector de documentos y confirmación con
  conteos del manifiesto. El backup generado queda en `files/backups`.

## Diagnóstico

- `Counters` registra contactos, trazos confirmados, latencia media de commit,
  frames fuera de presupuesto, fallos de append, operaciones de página, exports,
  backups y restores.
- `DiagnosticsLog` es un log local rotativo de ~1,5 MB con cinco generaciones;
  nunca recibe coordenadas de tinta ni texto del PDF.
- `SupportBundle` genera un ZIP con `manifest.json`, `counters.json`,
  `calibration.txt`, `logs.txt`, `crash.txt`, `schema.txt` y la definición escrita
  de “trazo perdido”. El bundle se comparte por FileProvider desde Diagnóstico.
- `PerformanceMonitor` queda disponible para frame timing y p95; la pantalla de
  diagnóstico muestra build, dispositivo, esquema, journal, `quick_check`,
  conteos, assets, cierre sucio y umbrales.

## Deuda y límites

- El editor todavía no importa PDFs/imágenes, así que la exportación de fondos
  PDF se ejercita en la capa de datos pero no desde la UI.
- La exportación de páginas seleccionadas existe en `ExportService`; la UI
  exporta la página activa o el cuaderno completo.
- La restauración no reinicia la Activity automáticamente: al volver a Library
  se refresca la consulta y los cuadernos restaurados aparecen; el editor se
  reconstruye al abrir un cuaderno.
- El protocolo manual de palma sigue pendiente.

## Comando

```powershell
.\scripts\phase7.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```
