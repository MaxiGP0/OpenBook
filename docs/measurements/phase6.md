# Fase 6 - UI y wiring

**Estado:** completada en la tablet IT-801B (2026-12-09). La UI de biblioteca,
editor, páginas, ajustes, calibración, diagnóstico, acerca de y recuperación
está conectada al contenedor real y a SQLite.

## Resultados

| Suite | Resultado |
| --- | --- |
| Tests unitarios | 52/52 |
| Instrumentados regulares | 48/48 |
| `WiringTest` | 4/4 |
| `AppStartupTest` | 1/1 |
| Regresión 0B + Fase 5 | 43/43 |

El log crudo está en `docs/measurements/raw/20261209-155336-phase6/` y la
captura de arranque en `startup.png`.

## Wiring

- `OpenBookApplication` crea `AppContainer` una vez y arranca el crash marker y
  la inspección de recuperación en un dispatcher de IO.
- `AppContainer` comparte un único `WriteBarrier` entre `TransactionCommandExecutor`
  y `BackupManager`; expone DB, assets, PDF, servicios, settings, calibración,
  recuperación y dispatchers.
- `TransactionCommandExecutor.submitStroke` guarda el draft durable, ejecuta
  `AddElement` en una segunda transacción y borra el draft. Un kill entre fases
  deja un draft que `RecoveryService` promueve con el mismo ID (idempotente).
- `SqliteNotebookPort` conecta `FolderDao`/`NotebookDao` al `NotebookService`.
- `AppContainer.start()` marca `clean_exit=0` y publica `RecoveryInfo` antes de
  mostrar la biblioteca. Si la sesión anterior fue sucia, la ruta inicial es
  `Recovery`.
- Las consultas de biblioteca, editor, ajustes y diagnóstico corren en
  `Dispatchers.IO`; las mutaciones se publican en `StateFlow` y Compose las
  observa en el hilo principal.

## Pantallas

- **Library**: carpetas y cuadernos en grilla, crear/renombrar/eliminar,
  selección de carpeta, estado vacío y acceso a ajustes/recuperación.
- **Editor**: `AndroidView(PageCanvasView)` real; barra con deshacer/rehacer,
  páginas, selector de capa, guardado; herramientas bolígrafo, resaltador,
  borrador, texto y mano. El borrador borra elementos por intersección con el
  trazo de borrado; el texto inserta un `TextElement` en el centro de la página.
- **PageManager**: lista de páginas, abrir, añadir, mover arriba/abajo y
  eliminar. La primera página y sus cinco capas se crean al abrir un cuaderno
  vacío.
- **Settings**: lateralidad, tema claro/oscuro/sistema, idioma, calibración,
  backup manual, recuperación, diagnóstico y acerca de.
- **Calibration**: guía y `CalibrationProbeView` en vivo; muestra y borra el
  registro activo.
- **Diagnostics**: build, dispositivo, esquema, journal, `quick_check`, conteos,
  assets, cierre sucio y umbrales.
- **Recovery**: conteos, borradores, recuperar/descartar y cierre limpio.
- **About**: versión, AGPL, MuPDF, Noto Sans y enlace al código.

## Verificación en tablet

- La biblioteca abrió con una carpeta/cuaderno creado desde la UI.
- El editor abrió el cuaderno, mostró una página rayada A4 con cinco capas y
  cabecera de estado; un trazo inyectado en el editor se guardó en SQLite
  (`elements`), sobrevivió a la reapertura y apareció en el lienzo.
- Deshacer, páginas, ajustes, diagnóstico y recuperación se abrieron sin crash.
- `WiringTest` cubre biblioteca, creación de página/capas, trazo con draft,
  undo, borrado, texto y page manager sobre una DB temporal.

## Deuda y límites

- Importación de PDF/imágenes y fondos PDF en el editor: pendiente. La capa de
  datos y MuPDF existen, pero la ruta de UI no está conectada.
- Lazo/transformaciones y figuras: tipos y políticas listos; falta la sesión de
  herramienta en el canvas.
- Exportación PNG/PDF, restore desde UI y bundle de diagnóstico: Fase 7.
- Idioma de la UI e i18n completa: Fase 8; el tema guardado ya se aplica.
- Cold start debug medido en ~5 s tras instalar; el release con R8 se mide en
  Fase 8. El protocolo manual de palma sigue pendiente.

## Comando

```powershell
.\scripts\phase6.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```
