# Fase 0B — Persistencia, PDF y backup

**Estado:** núcleo validado en la tablet IT-801B (2026-12-09).

## Resultados

| Suite | Resultado |
| --- | --- |
| Tests unitarios | 42/42 |
| `DatabaseTest` | 7/7 |
| `PdfRenderTest` | 5/5 |
| `BackupRestoreTest` | 4/4 |
| `CrashRecoveryTest` | 2/2 |
| Kill orquestado (`KillWriterTest` → `am force-stop` → `KillVerifierTest`) | PASS |

`BackupRestoreTest` cubre round-trip con asset, rechazo de checksum, rechazo de zip-slip y rollback desde `restore.marker`/`restore-pre`. `CrashRecoveryTest` cubre cierre sucio, promoción y descarte de drafts sin perder elementos confirmados. El kill orquestado confirma que un trazo confirmado sobrevive al cierre forzado del proceso y que el draft se promueve al reabrir.

## Decisión

- `synchronous=NORMAL`.
- El kill de proceso está verificado; **power loss queda fuera de la garantía de v1**.
- Deuda explícita: el kill real **durante** backup/restore no se ejecutó; la recuperación se validó simulando `restore.marker` y `restore-pre`. El kill real de drafts/elementos sí se ejecutó.

## Comando

```powershell
.\scripts\phase0b.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```

Sin `-SkipBuild` compila la app y el APK de tests, instala ambos, ejecuta el writer, fuerza el cierre y ejecuta el verifier. Los builds del proyecto se hicieron con `--max-workers=2 --no-parallel` para limitar el calor de la máquina.
