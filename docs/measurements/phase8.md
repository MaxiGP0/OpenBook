# Fase 8 - i18n, tema, pulido y release

**Estado:** completada en la tablet IT-801B (2026-12-09). La app compila en
release firmado y en `cutRelease`, genera AAB, no declara INTERNET y la UI tiene
recursos en inglés/español con selector de idioma por app en Android 13+.

## Resultados

| Gate | Resultado |
| --- | --- |
| Tests unitarios | 52/52 |
| `lintDebug` | PASS |
| `assembleRelease` | PASS, firmado v2 |
| `assembleCutRelease` | PASS, firmado v2 |
| `bundleRelease` | PASS |
| `aapt dump badging` | versión 1.0.0; sin INTERNET |
| APK release universal | 41,02 MB |
| APK arm64-v8a | 12,32 MB |
| APK armeabi-v7a | 9,21 MB |
| APK cutRelease universal | 41,35 MB |
| AAB release | 24,44 MB |
| Arranque en frío release | 756 ms |

Log y artefactos de verificación:
`docs/measurements/raw/20261209-164400-phase8/`.

## Release Contract

`cutRelease` hereda release (R8, shrink, firma) y recorta:

- `FEATURE_LASSO_ROTATION=false`
- `FEATURE_TEXT_ROTATION=false`
- `FEATURE_EXTRA_LAYERS=false`
- `FEATURE_MAX_ZOOM=1.5`
- `FEATURE_RENDER_SCALE=0.75`
- `FEATURE_PAGE_CAP=0`

El APK universal se queda alrededor de 41 MB por incluir MuPDF para arm64 y
armv7; los splits por ABI bajan a 12,3 MB y 9,2 MB. El AAB queda en 24,4 MB.

## Firma y R8

- Se generó una clave local de release (`openbook-release.jks` +
  `keystore.properties`, ambos ignorados por git) y la build la verifica con
  `apksigner` (APK Signature Scheme v2).
- Sin `keystore.properties`, el build firmará con la clave debug para permitir
  verificación local; para publicar hay que usar la clave de producción.
- R8 conserva MuPDF JNI y las clases/serializers de `kotlinx.serialization`.
- `aapt dump badging` confirma `versionName=1.0.0`, `versionCode=1`, minSdk 26,
  targetSdk 35 y ausencia de `android.permission.INTERNET`. El único permiso
  declarado es el permiso interno de receivers dinámicos de AndroidX.

## i18n y tema

- `values/strings.xml` en inglés y `values-es/strings.xml` en español cubren las
  pantallas de biblioteca, editor, páginas, ajustes, calibración, diagnóstico,
  recuperación y acerca de, además de mensajes de export/backup.
- `res/xml/locales_config.xml` declara `en` y `es`; el manifest usa
  `android:localeConfig`. En Android 13+ el selector de idioma aplica el locale
  de la app con `LocaleManager`; en versiones anteriores se usa el idioma del
  sistema.
- Tema claro/oscuro/sistema aplicado por Compose; `values-night` evita el flash
  de ventana blanca en frío.
- Textos técnicos como `quick_check` se mantienen como etiquetas de diagnóstico.

## Licencias y About

- `NOTICE` y `THIRD_PARTY_LICENSES.md` cubren MuPDF/Artifex (AGPL-3.0), Noto Sans
  (OFL-1.1), AndroidX/Compose/Kotlin (Apache-2.0) y dependencias de test.
- About muestra versión, AGPL, MuPDF, Noto Sans y enlace al código fuente.
- No hay SDK propietario, analítica, cuentas ni permiso de red.

## Deuda y límites

- La clave de release de producción no se commitea; este repo solo incluye una
  clave local de verificación mientras no se configure `keystore.properties`.
- El protocolo manual de palma (300 intentos por condición) sigue pendiente.
- La importación de PDF/imágenes en el editor y las herramientas de lazo/figuras
  siguen fuera de esta entrega; se documentan en fases anteriores.
- El cold start release se midió con la base vacía tras instalar; la biblioteca
  con 100 cuadernos se re-mide cuando exista ese corpus.

## Comando

```powershell
.\scripts\phase8.ps1 -MaxWorkers 1
```

Verificación rápida sin recompilar:

```powershell
.\scripts\phase8.ps1 -SkipBuild
```
