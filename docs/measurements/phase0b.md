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
| Kill real backup/restore (`BACKUP_TEMP`, `RESTORE_STAGING_VERIFIED`, `RESTORE_NEW_MOVED`) | PASS |

`BackupRestoreTest` cubre round-trip con asset, rechazo de checksum, rechazo de zip-slip y rollback desde `restore.marker`/`restore-pre`. `CrashRecoveryTest` cubre cierre sucio, promoción y descarte de drafts sin perder elementos confirmados. El kill orquestado confirma que un trazo confirmado sobrevive al cierre forzado del proceso y que el draft se promueve al reabrir.

## Decisión

- `synchronous=NORMAL`.
- El kill de proceso está verificado; **power loss queda fuera de la garantía de v1**.
- Kill real **durante** backup/restore verificado en tres fases: `BACKUP_TEMP`, `RESTORE_STAGING_VERIFIED` y `RESTORE_NEW_MOVED`, con rollback desde `restore-pre` y sin archivo final parcial.

## Comando

```powershell
.\scripts\phase0b.ps1 -Serial MTK0002608101545230 -MaxWorkers 2
```

Sin `-SkipBuild` compila la app y el APK de tests, instala ambos, ejecuta el writer, fuerza el cierre y ejecuta el verifier. Los builds del proyecto se hicieron con `--max-workers=2 --no-parallel` para limitar el calor de la máquina.
## Run 20261209-142138 — 0B true backup/restore kill

- `BACKUP_TEMP`: PASS (sin archivo final parcial; nuevo backup OK).
- `RESTORE_STAGING_VERIFIED`: PASS (rollback desde pre-restore).
- `RESTORE_NEW_MOVED`: PASS (rollback tras mover DB/assets).
- Verifier: DB quick_check, título y SHA-256 de assets correctos.
