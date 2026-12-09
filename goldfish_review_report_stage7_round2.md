# Goldfish Annotated Review Report

**Target:** `docs/designs/openbook.md` (`FeatureRange 1..576`, Stage 7 Critic Review, second pass)
**Status:** resolved

## Prioritized Findings & AI Suggestions

### 1. La durabilidad absoluta no se sostiene con `NORMAL` y el writer compartido no tiene carriles - Severity: Blocker

* **Affected Scope:** Goal 7 (line 56); §4 (lines 230–232); §5 (lines 238–239); §13 (line 375); §14 (line 390); §15 (line 411); Appendix A.5/B.1; `TransactionCommandExecutor`.
* **Discrepancy Description:** "Confirmado" es el commit SQLite, pero `synchronous=NORMAL` puede perder la última transacción ante power loss. Además, draft input-blocking y promociones comparten un writer/cola y un solo SLO p95 50 ms.
* **Rationale:** La garantía y el modo de sincronización no pueden ser ambos absolutos; el carril único deja la latencia del lápiz dependiente del backlog de elementos.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se puede mantener la promesa para muerte de proceso y declarar power loss fuera de alcance, o pasar a `FULL`; en ambos casos hacen falta dos carriles y dos SLO.
* ***Proposed Edit:***
    * Location: §5, Goal 7, Non-Goals, §13, §15.
    * Change: definir "trazo confirmado" como commit durable ante **muerte de proceso**; declarar power loss fuera de alcance con `NORMAL` (o cambiar a `FULL` y medir p95). Agregar a Non-Goals "durabilidad ante corte de energía" si se mantiene `NORMAL`.
    * Location: §4/§13/Appendix B.1/A.5.
    * Change: dos carriles (`draft` input-blocking, `element` batch), `draftCommitDeadlineMs=50` p95, `elementDrainTarget=64 comandos ≤2 s`, tamaño máximo de transacción, `SaveState` = `Saved`/`PendingDraft`/`PendingElements(count)`/`Blocked`; test con 64 elementos y escritura continua.
    * Location: §15.
    * Change: agregar test de power loss/hard reset o declararlo fuera de alcance; agregar test de cola llena.

### 2. La métrica de palma no es evaluable y la calibración no puede decidir el solapamiento - Severity: Blocker

* **Affected Scope:** Goal 6 (line 55); §4 `calibration` (line 219); §7 (lines 301–305); §15 (lines 405–411); Appendix A.1/A.2; `CalibrationRecord`/`CalibrationService`.
* **Discrepancy Description:** "Marca de palma = trazo confirmado cuyo contacto fue clasificado como palma" es contradictorio: una palma clasificada es inerte y no produce trazo. La tasa de 10 minutos se mide en una sola sesión; el registro guarda una sola distribución mixta, no las clases punta/ dedo/palma/protector.
* **Rationale:** Sin ground truth y distribuciones por clase, la decisión de solapamiento no es auditable.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se corrige con etiquetas ground truth, muestreo y una tabla de muestras o estadísticas por clase.
* ***Proposed Edit:***
    * Location: §7 protocolo.
    * Change: "Marca de palma" = trazo confirmado cuyo contacto de origen tiene etiqueta ground-truth palma (falso aceptado), con denominador de minutos de escritura activa; medir en varias sesiones (≥60–120 min) o reportar cota superior; para 99% indicar confianza (cero fallos en 300).
    * Location: §4/Appendix A.
    * Change: agregar `calibration_samples(id, session_id, contact_class, size, major, minor, protector, timestamp)` y `calibration` summary por clase; o `stats_json` con conteos/percentiles por clase. Actualizar `CalibrationRecord` y `CalibrationService`.
    * Location: §15.
    * Change: test con distribuciones multimodales y solapamiento.

### 3. Drafts y centinela no tienen orden durable; §6 contradice §5 - Severity: Major

* **Affected Scope:** §4 `draft_strokes` (line 218); §5 (lines 238–240); §6 (line 257); §9 (lines 333–336); CUJ 2 (line 97); Appendix A.1.
* **Discrepancy Description:** `draft_strokes` no tiene `created_at`/`sequence`/`position`/`transform`; `updated_at` se reescribe y no ordena. Varios drafts no pueden restaurar el orden ni asignar `elements.position` sin colisión. La centinela no es una fila de `pages`; el primer trazo necesita page/layer antes del draft. §6 dice "se confirma en la base" al pen-up.
* **Rationale:** Sin orden durable, la recuperación puede invertir el orden de dibujo; sin promoción de centinela, el primer trazo no tiene owner.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Se agrega secuencia/posición y se sincroniza la promoción de centinela.
* ***Proposed Edit:***
    * Change `draft_strokes` a: `id`, `page_id`, `layer_id`, `sequence` (monotónica por página/layer), `position`, `transform`, `points`, `style`, `created_at`, `updated_at`. Promover en orden de `sequence` y asignar posiciones atómicamente.
    * Promover la centinela de forma síncrona antes del primer draft/checkpoint; una vez con contenido, el undo de promoción arrastra el contenido con confirmación.
    * §6: "al pen-up el trazo pasa a `active` como pendiente y se escribe el draft; se confirma cuando commitea `AddElement`."
    * Tests: kill con múltiples drafts y elementos confirmados posteriores; primer trazo en centinela; undo de promoción.

### 4. `RootInputGate` no tiene política por superficie ni bypass de accesibilidad - Severity: Major

* **Affected Scope:** §7 (lines 290–307); §11 (line 362); Goal 9 (line 58); Appendix B.4; `InputGateTest`.
* **Discrepancy Description:** El mismo árbitro para chrome y canvas no distingue un tap pequeño de dedo en un botón de un candidato a lápiz; TalkBack/switch access puede clasificarse como lápiz; no se define pass-through de Compose, dos dedos, gestos del sistema ni el modo sin rechazo fuera del canvas.
* **Rationale:** Una compuerta global ink-centric puede romper la UI y la accesibilidad.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Routing surface-first y bypass de accesibilidad resuelven el caso sin duplicar el árbitro.
* ***Proposed Edit:***
    * §7/B.4: hit-test chrome vs canvas; en chrome pass-through de taps pequeños/cortos y rechazo solo de grandes/ambiguos o con trazo activo; en canvas reglas de palma. Bypass si `AccessibilityManager.isTouchExplorationEnabled` o switch access; pass-through de gestos del sistema. Modo sin rechazo limitado al canvas o con regla de chrome.
    * `InputGateTest`: tap de dedo en toolbar, tap de lápiz en canvas, dos dedos en Library, TalkBack, toggle off.

### 5. `PdfCropElement`/`ImageElement` sigue ambiguo y `domain` filtra `PdfCrop` - Severity: Major

* **Affected Scope:** §2 (line 181); §3 (lines 185, 197); §4 (line 227); §10 (line 347); CUJ 3 (line 103); Appendix A.2/A.3.
* **Discrepancy Description:** `domain.model` referencia `PdfCrop`, que vive en `pdf/`; §10/CUJ 3 dicen `ImageElement` con pageIndex, pero `ImageElement` no lo tiene y `PdfCropElement` sí.
* **Rationale:** El dominio queda acoplado a MuPDF y el implementador no sabe qué tipo crear.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Mover `PdfCrop` a dominio y usar un solo tipo de crop.
* ***Proposed Edit:***
    * Mover `PdfCrop` (o `CropRect`) a `domain.model`; `pdf` lo consume.
    * Usar `PdfCropElement` consistentemente; actualizar §10/CUJ 3; definir payload `pdf_crop` con asset, pageIndex y rect; test restore/re-render de export.

### 6. El presupuesto de render no cubre export/thumbnails/reconstrucción ni cierra la página custom - Severity: Major

* **Affected Scope:** Goal 2 (line 51); §6 (lines 257, 265, 282); §13 (lines 375–376); §15 (lines 406–411); `PageRenderCache`/`BitmapBudget`/`PngExporter`/`PageThumbnailRenderer`.
* **Discrepancy Description:** 72 MB no incluye export (A4 200 DPI ≈15.5 MB), thumbnails, crop 2x ni reconstrucción; el cap custom 2000×2800 a 2x excede el presupuesto; `PageRenderCache` dice "incluye PDF/imágenes" mientras PDF/imágenes tienen cuotas separadas.
* **Rationale:** El tope no es ejecutable y el pico de export/reconstrucción no está medido.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Derivar el cap de píxeles del presupuesto y agregar presupuesto de pico/export.
* ***Proposed Edit:***
    * §6: máximo de página = `42 MB / 3 / 4` (~3.6 MP, A4 a 2x) o bajar render scale/tilear; `BitmapBudget` único dueño; `PageRenderCache` sin "incluye PDF/imágenes"; cuotas 12/6 como sub-cuotas.
    * §13/§15: agregar p95 de export y restore; SLO de reconstrucción de caché; test con cambio de capa/visibilidad/orden y export/thumbnails.
    * §6 tabla: aclarar "no PSS" como métrica separada.

### 7. El ciclo de vida de assets no cubre fondos PDF, undo ni borrado de páginas - Severity: Major

* **Affected Scope:** §3 `data.asset` (line 191); §4 `pages`/`assets`/`asset_refs` (lines 213, 216–217); §5 (lines 241–242); §8 (line 311); §9 (line 338); Appendix A.1.
* **Discrepancy Description:** `pages.background_asset_id` no está registrado en `asset_refs`; el GC puede borrar el fondo o dejar refs huérfanas; el undo de borrado de página/layer no pinnea assets; el presupuesto de undo no cubre una página completa.
* **Rationale:** El GC y el undo pueden corromper el cuaderno.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Un contrato único de refs y pinning de undo/soft delete cierran el ciclo.
* ***Proposed Edit:***
    * `asset_refs` para todos los assets (incluido fondo de página), actualización transaccional al crear/borrar owner; GC deriva raíces de pages/elements/assets/undo/drafts.
    * Pinnear assets referenciados por undo/redo y drafts, o soft delete/tombstone con purga post-undo.
    * Definir payload de undo de página/capa y presupuesto; tests fondo PDF, borrar página, GC, undo; imagen, GC, undo.

### 8. El resaltador `multiply` no se compone en `active` sin `saveLayer` - Severity: Major

* **Affected Scope:** §6 (line 263); §8 (line 316); Appendix A.3; `InkRenderer`/`PageRenderCache`/`PngExporter`.
* **Discrepancy Description:** `active` es transparente; un multiply dibujado allí no multiplica contra `below`, y al componer con `src_over` el resultado no es multiply. Pantalla y export pueden divergir.
* **Rationale:** El blend del resaltador no está definido en el pipeline de cachés.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Definir una capa multiply separada o alpha-only.
* ***Proposed Edit:***
    * §6/§8: dibujar el resaltador en una capa multiply separada después de `below`/`active`, permitiendo `saveLayer` solo para lotes de resaltador con presupuesto; o precomponer con `below`; o cambiar a alpha-only documentado.
    * Golden test de resaltador sobre texto PDF en pantalla y export.

### 9. La política de esquema nuevo se contradice - Severity: Major

* **Affected Scope:** §5 Restore (line 242); §5 Migraciones (line 244); §13 Rollout (line 379).
* **Discrepancy Description:** Restore dice "no abre en solo lectura", Migraciones dice "rechaza en escritura" (deja lectura abierta), y ambas le piden a la app vieja exportar un esquema que no puede abrir.
* **Rationale:** Tres redacciones de la misma política derivan y atribuyen una acción imposible.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Un párrafo canónico elimina la contradicción.
* ***Proposed Edit:***
    * §5: "La app vieja rechaza el esquema nuevo en cualquier modo; muestra un mensaje que dirige a la versión nueva o a un backup compatible; no exporta el esquema nuevo." Referenciarlo desde Rollout y borrar repeticiones.

### 10. El puntero de NFR enumera categorías que §13 no contiene - Severity: Major

* **Affected Scope:** `## Non-Functional Requirements` (line 549); §13 (lines 373–381); §1 Licencia (line 132); §11 Accesibilidad (line 362).
* **Discrepancy Description:** El puntero incluye licencia, accesibilidad y privacidad, pero §13 no tiene bullets de licencia/accesibilidad y privacidad está dentro de Seguridad.
* **Rationale:** La fuente única no contiene lo que el puntero promete.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Agregar los bullets faltantes a §13.
* ***Proposed Edit:***
    * §13: agregar `Licencia` (AGPL, obligaciones), `Accesibilidad` (TalkBack, tamaños táctiles, navegación por teclado) y `Privacidad` (sin INTERNET, almacenamiento privado, diagnóstico local).
    * Reemplazar el stub NFR por un summary real o una referencia que enumere solo las categorías existentes.

### 11. La centinela usa "velocidad baja" sin umbral - Severity: Major

* **Affected Scope:** §9 (lines 333–334); §15 (line 411); Appendix A.5 (line 1056).
* **Discrepancy Description:** 50%, 300 ms y 500 ms son numéricos; "velocidad es baja" no tiene valor. `PageAppendPolicyTest` no puede distinguir scroll deliberado de fling.
* **Rationale:** El criterio no es testeable.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Fijar un umbral o eliminar la condición.
* ***Proposed Edit:***
    * §9/Appendix A.5: `velocity ≤ 0.5 * ViewConfiguration.getScaledMinimumFlingVelocity()` (o eliminar velocidad y usar fin de gesto + 50% + 300 ms). Agregar al test y a §15.

### 12. "Se reprograma si el usuario intenta escribir" no tiene sujeto - Severity: Major

* **Affected Scope:** §5 Backup (line 241).
* **Discrepancy Description:** No se sabe si se reprograma el backup, la escritura o el editor; cada opción tiene UX/test distinto.
* **Rationale:** La política de concurrencia backup/edición es ambigua.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Elegir un comportamiento explícito.
* ***Proposed Edit:***
    * §5: "El editor rechaza la escritura y muestra 'backup en curso'; al terminar vuelve a editable." Sin cola de escritura. Agregar test.

### 13. El ToC no refleja el árbol real de headings - Severity: Major

* **Affected Scope:** `## Contents` (lines 7–26); §13/§14; `## Non-Functional Requirements`; Appendix D; `### Verification Plan`.
* **Discrepancy Description:** Verification Plan está en el ToC como H2 pero es H3; Risks sigue enterrado; NFR aparece a dos niveles.
* **Rationale:** El mapa del documento no es confiable.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Mover NFR/Verification a H2 y actualizar el ToC.
* ***Proposed Edit:***
    * Mover los bullets de §13 a `## Non-Functional Requirements` (H2) y dejar §13 como referencia; promover `## Risks & Mitigations` y `## Verification Plan` a H2; actualizar Contents con niveles y títulos exactos.

### 14. El trigger de recorte apunta a una "Fase 2" sin medición - Severity: Major

* **Affected Scope:** Open Questions (line 83); §15 (lines 401–411); Phased Execution Phase 2 (line 587).
* **Discrepancy Description:** Fase 2 es dominio/commands/policies, no performance; el gate real es Fase 0 o Fase 5 (render).
* **Rationale:** El criterio de recorte no es verificable.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Referenciar el gate real.
* ***Proposed Edit:***
    * Open Questions: "si el spike de Fase 0 o la Fase 5 de render no cumplen". Agregar la Fase 5 a §15 si se usa como gate.

### 15. El contrato de release no define FeatureFlags ni una única fuente del orden - Severity: Major

* **Affected Scope:** Global Constraints (line 606); Open Questions (lines 81–83); Risks (line 399); §8 (line 309); schema `layers`; §13 cap; backup; Goal 4.
* **Discrepancy Description:** El contrato apunta a §8, que no contiene el orden; no hay `FeatureFlags`/`cutRelease` variant; la compatibilidad 5/8/3 capas no está definida.
* **Rationale:** El alcance completo se mantiene, pero el mecanismo de recorte no existe.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Un flag/variant y una sección canónica hacen el contrato ejecutable.
* ***Proposed Edit:***
    * Agregar `FeatureFlags`/`buildConfigField`/flavor con flags por recorte y `cutRelease`; CI compila y testea el variant.
    * Poner el orden de recorte en una sección canónica y referenciarlo desde §8/§14/Global.
    * Definir 5/8/3: un build recortado renderiza todas las capas guardadas read-only más allá del límite de edición, nunca borra datos; backups schema-compatible; si no puede renderizar, sube formato y rechaza con mensaje.

### 16. El restore no quiesce assets/imports/render - Severity: Major

* **Affected Scope:** §5 Restore (line 242); §12 (line 368); §13 Storage (line 377); `BackupManager`/`RestoreVerifier`.
* **Discrepancy Description:** El restore es atómico para DB/MuPDF/cachés, pero no para `AssetStore`, imports/exports ni render de fondo; hay dos fuentes de rollback.
* **Rationale:** Un import concurrente puede escribir un asset después de la verificación y dejar la copia inconsistente.
* ***AI Suggestion:*** PROPOSE FIX
* **Justification:** Extender el `writeBarrier` y elegir una fuente de rollback.
* ***Proposed Edit:***
    * §5/§13: `writeBarrier` de restore para DB, assets, imports/exports y render; o modo restore-only sin editor. Elegir una copia de rollback. Tests kill/disk-full con import concurrente.

### 17. Nits de estilo y navegación - Severity: Nit

* **Affected Scope:** The Problem (line 44); Goal 6/§7 (lines 55, 294, 305); Alternatives #6 (line 449); referencias §; Additional Resources (556–557); viñetas.
* **Discrepancy Description:** Claim de PDF sin evidencia; garantía de no bloqueo repetida; "Corrección:" residual; referencias § ambiguas; recursos sin URL; mezcla de viñetas.
* ***AI Suggestion:*** PROPOSE FIX (excepto viñetas, DECLINE por cosmético)
* ***Justification:*** Correcciones editoriales de bajo riesgo.
* ***Proposed Edit:***
    * DROP "Muchas apps reescriben..." o CALIBRATE.
    * DROP la tercera frase de no bloqueo en el protocolo; conservar método.
    * DROP "Corrección:" y la oración redundante.
    * Adoptar prefijos `TP-§n`/`ALT-n` o links; definir la convención en Contents.
    * Agregar URLs de developer.android.com a los dos recursos; viñetas se declinan.

### 18. La Fase 0 no puede ser standalone y cubrir persistencia/PDF/backup - Severity: Blocker (cross-stage; Detailed Plan)

* **Affected Scope:** Detailed Plan Phases 0/1; §15; Verification Plan; Phase 0 file list.
* **Discrepancy Description:** Fase 0 usa `assembleDebug` pero el build skeleton es Fase 1; su lista omite build files y, a la vez, §15 le pide DB/PDF/backup. No compila ni cubre el alcance declarado.
* **Rationale:** Es el Blocker de la Etapa 5; se mantiene fuera de FeatureRange.
* ***AI Suggestion:*** PROPOSE FIX (Detailed Plan)
* ***Justification:*** Split 0A/0B resuelve la circularidad.
* ***Proposed Edit:***
    * Phase 0A: build skeleton mínimo + harness input/render standalone (palm, frame, memory, 5 vs 3).
    * Phase 0B: después de Fases 3–4, antes de UI: persistencia, `NORMAL` vs `FULL`, kill/recovery, backup/restore, corpus hostil.
    * Actualizar phase table, §15 y Verification Plan; si 0B va antes de Fase 1, agregar data/pdf/backup/BitmapBudget mínimos y quitar "no depende de DB/PDF".

## Resolution Summary

- **PROPOSE FIX:** 18 findings (incluye 2 Blockers de FeatureRange, 12 Majors, 3 Nits y el Blocker cross-stage de Fase 0).
- **DECLINE:** solo el cambio global de viñetas, por cosmético.
- **CONTEST:** 0.
- **ESCALATE:** 0.
- **Aplicado:** 18 ediciones con `auto accept`; el cambio global de viñetas se DECLINÓ. 0 escaladas, 0 contestadas.
