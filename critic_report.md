# Goldfish Review Report

**Target:** `docs/designs/openbook.md` (`FeatureRange 1..576`, second review pass, Stage 7 Critic Review)
**Verdict:** 2 Blockers and 11 Majors remain. The Alternatives Rule is substantively met; settled items are not reopened.

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-design` | completed |
| `egm-structural` | completed |
| `egm-style` | completed |

## Blockers

### 1. La garantía de durabilidad no se sostiene con `synchronous=NORMAL` - Severity: Blocker

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** Goal 7 (line 56); §4 (lines 230–232); §5 (lines 238–239); §13 (line 375); §14 (line 390); §15 (line 411); `TransactionCommandExecutor`; `draft_strokes`.
* **Discrepancy Description:** §5 define "trazo confirmado" como la transacción SQLite que inserta el elemento y promete que ningún trazo confirmado se pierde. §4 elige `synchronous=NORMAL` y reconoce que un corte de energía puede perder la última transacción. Ambas cosas no pueden ser verdaderas: el commit que define "confirmado" no es durable ante power loss. El criterio de Fase 0 "cero trazos confirmados perdidos" se prueba con kill del proceso, no con corte de energía, y la decisión `NORMAL` vs `FULL` queda abierta sin condicionar la garantía. El mismo SLO p95 50 ms se aplica a un writer único que comparte drafts input-blocking y promociones.
* **Rationale & Recommendation:** Separar las garantías por modelo de fallo: (a) muerte de proceso: `NORMAL`, ningún confirmado perdido; (b) power loss: `FULL` con presupuesto medido, o declarar explícitamente que se puede perder la última transacción y retirar la garantía absoluta. Agregar un test de power loss/hard reset a Fase 0 o marcarlo fuera de alcance. Definir dos carriles —draft primero, promociones en lote acotado—, dos SLO (`draftCommitDeadlineMs`, `elementDrainTarget`), tamaño máximo de transacción y comportamiento con cola llena; test con 64 elementos y escritura continua.

### 2. La métrica de palma no es evaluable y el registro de calibración no puede decidir el solapamiento - Severity: Blocker

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** Goal 6 (line 55); §4 `calibration` (line 219); §7 (lines 301–305); §15 (lines 405–411); `CalibrationRecord`/`CalibrationService`.
* **Discrepancy Description:** "Marca de palma = trazo confirmado cuyo contacto de origen fue clasificado como palma" se contradice con las reglas del árbitro: un contacto clasificado como palma es inerte y no produce trazo. Los únicos trazos de palma reales son falsos aceptados, es decir, contactos clasificados como lápiz o ambiguos. El protocolo dice que registra falsos aceptados, pero la definición usa la etiqueta del árbitro, no el ground truth. Además, la tasa "<1 marca por 10 minutos" se mide en una sola sesión de 10 minutos; con 0 marcas no se establece la tasa, y los 300 intentos/condición son para el 99% de primer contacto, no para la tasa temporal. `calibration` guarda un solo `min/mediana/p95/max` de una muestra mixta (punta, dedo, palma, con/sin protector), así que no puede almacenar las dos distribuciones que la decisión de solapamiento necesita.
* **Rationale & Recommendation:** Definir "marca de palma" como trazo confirmado cuyo contacto de origen tiene etiqueta ground-truth palma (falso aceptado), con denominador de minutos de escritura activa; guardar la etiqueta por contacto o por sesión. Fijar muestra y agregación para la tasa temporal (varias sesiones o al menos 60–120 minutos, con intervalo o cota superior) y para el 99% indicar el límite de confianza (por ejemplo, cero fallos en 300 para un lower bound cercano a 99%). Cambiar `calibration`/`CalibrationRecord` a estadísticas por clase (punta, dedo, palma, protector on/off), con conteos y percentiles, o a una tabla de muestras; agregar tests con distribuciones multimodales.

## Majors

### 3. El draft-first no define identidad ni orden durable para drafts y centinela - Severity: Major

* **Reviewer Lens:** `egm-design` + `egm-style` (hallazgos fusionados)
* **Affected Scope:** §4 `draft_strokes` (line 218); §5 (lines 238–240); §6 (line 257); §9 (lines 333–336); CUJ 2 (line 97); `PageAppendPolicy`.
* **Discrepancy Description:** `draft_strokes` no tiene `created_at`, `sequence`, `position` ni `transform`; `updated_at` se reescribe en cada checkpoint de 500 ms/64 puntos, así que no sirve para ordenar; `meta.last_commit_seq` es global y no por draft. El aviso de recuperación promete "secuencia y timestamp" sin una fuente concreta. Con varios drafts, la recuperación no puede restaurar el orden de dibujo ni asignar `elements.position` sin chocar con `UNIQUE(page_id, layer_id, position)`; un draft anterior promovido al final queda por encima de elementos confirmados posteriores. La centinela no es una fila de `pages`: el primer trazo necesita crear page/layer antes de escribir el draft, y la promoción es un comando deshacible sin semántica definida para el undo con contenido. §6 línea 257 todavía dice que al levantar el lápiz el trazo "se confirma en la base", contra §5.
* **Rationale & Recommendation:** Agregar `created_at`/`sequence` monotónica y `position`/`transform` a `draft_strokes`, o una tabla de orden; promover en ese orden y asignar posiciones atómicamente. Promover la centinela de forma síncrona antes del primer draft/checkpoint; una vez con contenido, la promoción no se puede deshacer o su undo arrastra el contenido con confirmación. Corregir §6: al pen-up el trazo pasa a `active` como pendiente y se escribe el draft; se confirma cuando commitea `AddElement`. Tests: kill con múltiples drafts y elementos confirmados posteriores; primer trazo en centinela; undo de promoción.

### 4. `RootInputGate` no tiene política por superficie ni bypass de accesibilidad - Severity: Major

* **Reviewer Lens:** `egm-design` + `egm-style` (hallazgos fusionados; parcialmente abierto desde la Etapa 5)
* **Affected Scope:** §7 (lines 290–307); §11 (line 362); Goal 9 (line 58); `RootInputGate`/`PalmArbiter`; `InputGateTest`.
* **Discrepancy Description:** La colocación en la raíz es consistente, pero el mismo `PalmArbiter` para chrome y canvas no distingue un tap pequeño de dedo en un botón de un candidato a lápiz. TalkBack/switch access envían contactos pequeños que se mueven; el árbitro puede clasificarlos como lápiz o ambiguos y enviarlos al canvas o descartarlos, rompiendo la meta de accesibilidad. Tampoco se define el pass-through de scroll Compose, dos dedos, gestos del sistema ni la barra de herramientas. Con el rechazo apagado, "un contacto dibuja, dos navegan" es global si la compuerta es global: un tap de dedo en un botón dibujaría en lugar de activarlo.
* **Rationale & Recommendation:** Routing surface-first: hit-test de chrome vs canvas; en chrome, pass-through de taps pequeños/cortos y rechazo solo de contactos grandes/ambiguos o con trazo activo; en canvas, reglas de palma. Bypass explícito cuando `AccessibilityManager.isTouchExplorationEnabled` o switch access está activo, y pass-through de gestos del sistema. Limitar el modo sin rechazo al canvas o definir cómo se opera el chrome en guante. Tests: TalkBack, tap de dedo en toolbar, dos dedos en Library y toggle off.

### 5. `PdfCropElement`/`ImageElement` sigue ambiguo y `domain` filtra `PdfCrop` - Severity: Major

* **Reviewer Lens:** `egm-design` (hallazgo previo que no aterrizó)
* **Affected Scope:** §2 (line 181); §3 (lines 185, 197); §4 (line 227); §10 (line 347); CUJ 3 (line 103); Appendix A.2 (line 1030).
* **Discrepancy Description:** §2 declara `domain` puro, pero `domain.model` contiene `PdfCropElement`/`PageBackground.crop` y el tipo `PdfCrop` vive en `pdf/`, así que `domain.model` depende del paquete MuPDF. §10 y CUJ 3 dicen que el recorte se guarda como `ImageElement` con asset, pageIndex y rectángulo, pero `ImageElement` no tiene pageIndex y el tipo con pageIndex/crop es `PdfCropElement`; el esquema y los payloads JSON distinguen `image` y `pdf_crop`.
* **Rationale & Recommendation:** Mover `PdfCrop` —o un `CropRect` de dominio— a `domain.model` y hacer que `pdf` lo consuma; el dominio no debe importar MuPDF. Elegir `PdfCropElement` de forma consistente para recortes PDF, quitar `ImageElement` de §10/CUJ 3 y definir el payload `pdf_crop` y el re-render de exportación. Test: el crop sobrevive backup/restore y se re-renderiza a resolución de exportación.

### 6. El presupuesto de render no cubre export, thumbnails ni reconstrucción de cachés - Severity: Major

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** Goal 2 (line 51); §6 (lines 257, 265, 282); §13 (lines 375–376); §15 (lines 406–411); `PageRenderCache`/`BitmapBudget`/`PngExporter`/`PageThumbnailRenderer`.
* **Discrepancy Description:** Los 72 MB se definen como "bitmaps de contenido" y el criterio de Fase 0 es "pico de 72 MB de bitmaps de contenido (no PSS)", pero Goal 2 los llama "bitmaps residentes". No incluyen el bitmap de exportación a 200 DPI (A4 ≈15.5 MB ARGB), las miniaturas de biblioteca/gestor, el crop PDF a 2x ni la memoria transitoria de reconstrucción de cachés; el slack de 4 MB no alcanza. `BitmapBudget` no define cómo reserva/libera una exportación. Al cambiar de capa activa, visibilidad u orden se reconstruyen `below`/`above`; con 10.000 trazos/5 capas/PDF eso puede exceder 8 ms de `onDraw` y 16.6 ms de frame, y la Fase 0 no mide ese caso. Los criterios "export/restore dentro de presupuesto" de §15 no tienen números en §13.
* **Rationale & Recommendation:** Definir un presupuesto de pico de proceso —contenido más transitorios de export/thumbnail— y la política de `BitmapBudget` para export; agregar p95 de export y restore a §13 para que la compuerta sea evaluable. Fijar un SLO de reconstrucción de caché (p95) y una estrategia progresiva/tiled/async con placeholder; agregar al spike un test de cambio de capa/visibilidad/orden con 10.000 trazos/5 capas/PDF. Aclarar si "no PSS" es un criterio duro o una métrica separada.

### 7. El ciclo de vida de assets no cubre fondos PDF, undo ni borrado de páginas - Severity: Major

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** §3 `data.asset` (line 191); §4 `pages`/`assets`/`asset_refs` (lines 213, 216–217); §5 backup/restore (lines 241–242); §8 `CommandStack` (line 311); §9 borrado de páginas (line 338); Appendix A.1 (lines 905, 943).
* **Discrepancy Description:** El esquema tiene dos fuentes de referencia de assets y no define la invariante: `pages.background_asset_id` es una FK directa a `assets` con `ON DELETE SET NULL`, mientras que `asset_refs` es la tabla que `AssetStore` usa para GC. Si el fondo PDF no se registra en `asset_refs`, el GC puede borrar el asset y la FK pone el fondo en `NULL`; si se registra, al borrar la página queda una referencia huérfana porque `asset_refs` no tiene FK al owner ni regla de limpieza. El undo de 50 pasos puede contener un `DeletePage`/`DeleteLayer` con imágenes; el borrado en cascada elimina los `asset_refs` y el GC puede borrar el asset, dejando el undo roto o un elemento sin imagen. El presupuesto de undo de 8–16 MB no contempla el payload de una página completa.
* **Rationale & Recommendation:** Definir un único contrato de referencias: `asset_refs` para todos los assets —incluido el fondo de página— con actualización transaccional al crear/borrar el owner, o derivar las raíces del GC de todas las FKs/payloads y del undo. Pinnear los assets referenciados por el undo/redo y los drafts activos, o usar soft delete/tombstone y purgar después del horizonte de undo. Definir el payload de undo para páginas/capas y su presupuesto; tests: fondo PDF, borrar página, GC, undo; borrar imagen, GC, undo.

### 8. El resaltador `multiply` no se puede componer en `active` sin `saveLayer` - Severity: Major

* **Reviewer Lens:** `egm-design`
* **Affected Scope:** §6 (line 263); §8 (line 316); Appendix A.3 (line 1034); `InkRenderer`/`PageRenderCache`/`PngExporter`.
* **Discrepancy Description:** El estilo del resaltador es `blend:"multiply"` con alpha 128, pero `active` es un caché transparente de la capa activa y se dibuja sobre `below`. Dibujar un trazo multiply sobre un bitmap transparente no multiplica contra el PDF/fondo: el primer trazo se guarda como alpha normal y, al componer `active` sobre `below` con `src_over`, el resultado no es multiply. El documento dice "blend directo sobre el caché correspondiente" y evita `saveLayer`, pero no define qué caché contiene el backdrop ni cómo se preserva el blend en el trazo vivo y en la exportación; pantalla y PNG/PDF pueden divergir.
* **Rationale & Recommendation:** Definir el camino de composición del resaltador: dibujarlo después de `below`/`active` en una capa multiply separada —permitir `saveLayer` solo para lotes de resaltador con presupuesto—, pre-componerlo con `below` al reconstruir, o cambiar el estilo a alpha-only y documentar el cambio visual. Agregar un golden test de resaltador sobre texto PDF, en pantalla y export, y verificar que el blend sea el mismo.

### 9. La política de esquema nuevo se contradice y atribuye a la app vieja una acción imposible - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** §5 Restore (line 242); §5 Migraciones (line 244); §13 Rollout/rollback (line 379).
* **Discrepancy Description:** Restore dice que la app vieja "no abre un esquema nuevo en solo lectura sin capa de compatibilidad"; Migraciones dice que lo "rechaza ... en escritura", lo que deja abierta la lectura. Ambas le atribuyen a la app vieja "ofrecer exportar desde la versión nueva", pero si no puede abrir el esquema nuevo, no puede exportarlo; solo puede indicar al usuario que abra la versión nueva.
* **Rationale & Recommendation:** Consolidar en un solo párrafo canónico: la app vieja rechaza el esquema nuevo en cualquier modo, muestra un mensaje que dirige a la versión nueva o a un backup compatible, y no ejecuta la exportación. Referenciarlo desde Rollout y borrar las repeticiones.

### 10. El puntero de NFR enumera categorías que §13 no contiene - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** `## Non-Functional Requirements` (line 549); §13 (lines 373–381); §1 Licencia (line 132); §11 Accesibilidad (line 362).
* **Discrepancy Description:** El puntero declara canónicos los NFR "del Technical Plan §13: rendimiento, memoria, almacenamiento, privacidad, licencia, compatibilidad, accesibilidad y testing". §13 solo contiene Rendimiento, Memoria, Almacenamiento, Seguridad, Rollout/rollback, Compatibilidad y Testing; "licencia" está en §1, "accesibilidad" en §11, y privacidad es un subpunto de Seguridad. El lector que sigue la fuente única no encuentra esas categorías.
* **Rationale & Recommendation:** Agregar los NFR faltantes a §13 (Licencia, Accesibilidad, Privacidad como bullet) o listar solo las categorías que §13 realmente tiene y enlazar las demás. Preferir agregarlos a §13 porque se declara canónico.

### 11. La promoción de la centinela depende de "velocidad es baja" sin umbral - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** §9 (lines 333–334); §15 (line 411); Appendix A.5 (line 1056).
* **Discrepancy Description:** La regla tiene tres condiciones numéricas (50% visible, 300 ms de dwell, 500 ms de debounce) y una cualitativa: "la velocidad es baja". No hay umbral de velocidad ni en §9 ni en la tabla de constantes; `PageAppendPolicyTest` y la compuerta de Fase 0 no pueden distinguir un scroll deliberado de un fling. La misma vaguedad aparece en "un arrastre rápido no promueve".
* **Rationale & Recommendation:** Fijar un umbral numérico (por ejemplo, una fracción de `ViewConfiguration.getScaledMinimumFlingVelocity()`) o eliminar la condición de velocidad si el fin de gesto + 50% + 300 ms ya definen "deliberado". Agregar el valor a Appendix A.5 y al test.

### 12. "Se reprograma si el usuario intenta escribir" no tiene sujeto claro - Severity: Major

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** §5 Backup (line 241).
* **Discrepancy Description:** Durante el backup el editor "queda en solo lectura ... y se reprograma si el usuario intenta escribir". No está claro qué se reprograma: el backup (que se postergaría indefinidamente), la escritura (que no tiene cola definida) o el editor. Cada opción produce una UX y un test distintos.
* **Rationale & Recommendation:** Elegir un comportamiento explícito, por ejemplo "el editor rechaza la escritura y muestra 'backup en curso'; al terminar vuelve a editable", o definir una cola de entrada con su límite y agregar el test correspondiente.

### 13. El ToC no refleja el árbol real de headings - Severity: Major

* **Reviewer Lens:** `egm-structural`
* **Affected Scope:** `## Contents` (lines 7–26); §13 (line 373); §14 (line 383); `## Non-Functional Requirements` (lines 547–549); Appendix D (line 1228); `### Verification Plan` (line 1263).
* **Discrepancy Description:** El Contents anida `Technical Plan §14: Risks and Mitigations` como H3, pero promueve `Verification Plan` a H2 sin indentar aunque el heading es `### Verification Plan` dentro de Appendix D. El outline H2 no tiene Risks de primer nivel, y el label del §14 está en inglés mientras el heading es español. `## Non-Functional Requirements` es un puntero-only H2 a `### 13`, así que el outline tiene dos NFR a distinto nivel. El lector no puede confiar en el Contents como mapa.
* **Rationale & Recommendation:** Hacer que el Contents refleje niveles y títulos reales: indentar Verification Plan bajo Appendix D, mantener Risks como subentrada de Technical Plan o promoverlo a H2 con renumeración, y convertir el stub NFR en un summary real o fusionarlo con §13. Actualizar los anchors.

### 14. El trigger de recorte apunta a una "Fase 2" sin medición - Severity: Major

* **Reviewer Lens:** `egm-structural` + `egm-comprehension` (hallazgo repetido)
* **Affected Scope:** Open Questions (line 83); §15 (lines 401–411); Phased Execution Phase 2 (line 587).
* **Discrepancy Description:** "Si el spike o la Fase 2 no cumplen" no se puede resolver en el FeatureRange: la Fase 2 del plan detallado es dominio/model/commands/policies y no mide performance. Performance se mide en Fase 0 y Fase 5 (render). El lector no sabe qué gate dispara el recorte.
* **Rationale & Recommendation:** Reemplazar "Fase 2" por el gate real (Fase 0 o Fase 5) y agregarlo a §15/§13, o definir el gate explícitamente en Open Questions.

## Nits

### 15. Claim de PDF sin evidencia - Severity: Nit

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** The Problem (line 44).
* **Rationale & Recommendation:** "Muchas apps reescriben el PDF o aplanan las anotaciones" no tiene denominador ni app nombrada. DROP la comparación o CALIBRATE con apps y comportamiento observado.

### 16. La garantía de no bloqueo se repite tres veces - Severity: Nit

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** Goal 6 (line 55); §7 (lines 294, 305).
* **Rationale & Recommendation:** La frase aparece en el goal, en la viñeta y en el protocolo; la tercera agrega una nota de revisión ("La garantía ... se reformula"). DROP la frase del protocolo y dejar el método de medición.

### 17. "Corrección:" es residuo de revisión - Severity: Nit

* **Reviewer Lens:** `egm-style`
* **Affected Scope:** Alternatives #6 (line 449).
* **Rationale & Recommendation:** "Corrección: Apache-2.0 es compatible con AGPL..." responde a una versión anterior. El hecho ya está en Pros/Cons y en la razón. DROP el prefijo y la oración redundante.

### 18. Referencias `§` ambiguas y sin links - Severity: Nit

* **Reviewer Lens:** `egm-structural`
* **Affected Scope:** Goals (51, 55); §4 (230); §13 (375); §15 (405); NFR (549); Alternatives headings (415–545).
* **Rationale & Recommendation:** Hay dos secuencias H3 (Technical Plan 1–15 y Alternatives 1–22) y las referencias bare `§` no distinguen. Adoptar prefijos `TP-6`/`ALT-6` o links Markdown, definido una vez en Contents.

### 19. Recursos sin URL - Severity: Nit

* **Reviewer Lens:** `egm-structural`
* **Affected Scope:** Additional Resources (lines 556–557).
* **Rationale & Recommendation:** Android `SQLiteOpenHelper`/WAL/`FileProvider` y Compose/Material/AndroidX no tienen URL, mientras el resto sí. Agregar developer.android.com o eliminar los bullets.

### 20. Mezcla de viñetas `*` y `-` - Severity: Nit

* **Reviewer Lens:** `egm-structural`
* **Affected Scope:** Metadata (3–5); CUJs (89–121); Alternatives (417–545) vs Non-Goals (63–77), §3 (185–201), §13 (375–381), Resources (553–559).
* **Rationale & Recommendation:** Estandarizar un marcador por nivel o documentar la distinción semántica.

## Open from Stage 5 (not re-litigated)

- **Phase 0 executability:** split 0A (standalone input/render) and 0B (persistence/PDF/backup after Phases 3–4, before UI), or add the minimal build/data/pdf/backup files to Phase 0 and drop the "no DB/PDF" claim. (Stage 5 Blocker 1; comprehension Blocker 1.)
- **72 MB arithmetic:** the custom page cap 2000×2800 at 2x exceeds the budget; derive the page cap from 42 MB / 3 / 4, lower the cap, or tile; make `BitmapBudget` the only owner. (Stage 5 Major 2; comprehension Major 5; design Major 6.)
- **Restore asset quiescence:** extend the restore barrier to `AssetStore`, imports/exports and background render; choose one rollback source. (Stage 5 Major 6.)
- **Release contract:** define `FeatureFlags`/`cutRelease` variant, one canonical cut order, and the 5/8/3 layer compatibility semantics. (Stage 5 Major 9; comprehension Major 4.)

## Convergence Notes

- The Alternatives Rule is substantively met; the 22 entries have pros/cons and technical trade-offs. Do not reopen settled journal/confirmed/NFR/Recovery items.
- New/remaining architecture Blockers: durability vs `NORMAL`, and palm metrics/calibration.
- New/remaining Majors: draft identity/order, input routing, `PdfCropElement`/domain leak, render budget export/thumbnails, asset lifecycle, highlighter multiply, schema-new policy, NFR pointer, sentinel velocity, backup reprogram, ToC, stale Fase 2.
- Cross-stage open: Phase 0 executability, 72 MB arithmetic, restore quiescence, release flags/5-8-3 layers.
