# AGENTS.md — Eclipse (Screen Dimmer App)

> Documento de referencia para agentes y colaboradores. Describe la arquitectura real (fases 1–5 completadas) y las reglas que **nunca** deben romperse.

## 1. Identidad y arquitectura

- **Nombre de la app:** Eclipse
- **Paquete / applicationId:** `com.ryuhei.eclipse`
- **Propósito:** reducir el brillo de la pantalla por debajo del mínimo del hardware para uso nocturno sin fatiga visual.
- **Privacidad:** 100 % local y offline. Sin servidores, cuentas, analíticas ni permisos de red.
- **Sin copias de seguridad:** `android:allowBackup="false"` y `data_extraction_rules.xml` excluyendo todos los dominios (incluida la transferencia entre dispositivos). Los ajustes nunca salen del teléfono.
- **Licencia:** GNU GPL v3.0 (`LICENSE`). Cualquier obra derivada debe seguir siendo software libre y mantener disponible el código fuente.
- **Stack:**
  - Kotlin 100 %, Jetpack Compose + Material 3, Single-Activity.
  - MVVM con `StateFlow` e inyección manual (`ViewModelProvider.Factory`). No añadir Dagger/Hilt.
  - Persistencia: Jetpack DataStore (Preferences), fichero `eclipse_prefs`.
  - `minSdk = 26` (Android 8.0) · `compileSdk`/`targetSdk = 37` · Java 11 en `compileOptions`.
  - Compose BOM `2026.02.01`, Kotlin `2.2.10`, AGP `9.4.1`, DataStore `1.3.0`, Lifecycle `2.11.0`.
- **Fuente única de verdad:** `DimmerStateHolder` (`dimmer/DimmerStateHolder.kt`) expone `StateFlow<DimmerState>` inmutable. La UI, el servicio y el mosaico lo comparten; ningún componente guarda una copia propia del estado.
- **Rendimiento:** el overlay es una única `View` ya montada que se actualiza en caliente. Nunca se remueve ni se vuelve a añadir al mover un slider.

---

## 2. Mapa del código

```text
app/src/main/java/com/ryuhei/eclipse/
├── MainActivity.kt                    # Edge-to-edge, tema y composición raíz
├── data/
│   └── DimmerPreferencesRepository.kt # DataStore: valores saneados y escrituras seguras
├── dimmer/
│   ├── DimmerStateHolder.kt           # Estado compartido e invariantes
│   ├── DimmerForegroundService.kt     # FGS, overlay pasivo y notificación
│   ├── SystemBrightnessManager.kt     # Brillo físico seguro + ContentObserver
│   └── EclipseTileService.kt          # Mosaico de Ajustes Rápidos
├── permissions/
│   └── PermissionManager.kt           # PermissionStatus e intents del sistema
└── ui/
    ├── dimmer/
    │   ├── DimmerControlScreen.kt     # Estado, presets y sliders
    │   └── DimmerViewModel.kt         # Combinación de flujos y acciones
    ├── permissions/
    │   └── PermissionsScreen.kt       # Puerta de permisos + revalidación
    └── theme/                         # Tema oscuro de alto contraste
```

### Responsabilidades clave

- **`MainActivity`:** aplica `EclipseTheme` y compone `PermissionsScreen(grantedContent = { DimmerControlScreen() })`.
- **`PermissionManager`:** `PermissionStatus` (`writeSettingsGranted`, `overlayGranted`, `notificationsGranted`, `allGranted`) y helpers sin excepciones. Notificaciones solo son permiso runtime en API 33+.
- **`DimmerPreferencesRepository`:** claves `opacity` y `warmth` en `eclipse_prefs`. Valores por defecto `0.40f` y `0.15f`. Sanea al leer y al escribir (`coerceIn`). Tolera `IOException` con `emptyPreferences()`.
- **`DimmerStateHolder`:** constantes `MIN_OPACITY = 0.0f`, `MAX_OPACITY = 0.80f`, `INITIAL_OPACITY = 0.40f`, `INITIAL_WARMTH = 0.15f`. `setActive(false)` limpia también `isPaused`.
- **`DimmerForegroundService`:**
  - Carga las preferencias en `onCreate()` y **espera** (`preferencesLoadJob.join()`) antes de montar el overlay.
  - Comprueba `Settings.canDrawOverlays` en `onStartCommand`; si falta, se detiene sin lanzar.
  - Renderiza el estado sobre la misma `View`; pausado = `View.GONE`, activo = `View.VISIBLE`.
  - Acciones de notificación: `ACTION_TOGGLE_PAUSE` y `ACTION_STOP`.
  - `onDestroy()` cancela jobs/scopes, elimina la vista con `try-catch (IllegalArgumentException)`, limpia referencias y marca el estado inactivo.
- **`SystemBrightnessManager`:** lectura con valor por defecto `128`; `setBrightness()` devuelve `false` sin permiso, pasa automático a manual y escribe `coerceIn(0, 255)`. `observeBrightness()` y `observeAutoBrightness()` usan `callbackFlow` + `ContentObserver` con `awaitClose`.
- **`DimmerViewModel`:** combina estado del filtro, brillo, modo automático y aviso de sobrescritura en `StateFlow<DimmerUiState>`. Carga las preferencias al iniciar. Guarda con *debounce* de 200 ms; presets y encendido guardan de inmediato. `toggleService`, `togglePause`, `onSystemBrightnessChange`, `onOpacityChange`, `onWarmthChange`, `applyPreset`.
- **`DimmerControlScreen`:** tarjeta de estado, botón principal de 56.dp, pausa de 48.dp, tres presets de 48.dp y tres sliders con porcentaje y `contentDescription`.
- **`EclipseTileService`:** `CoroutineScope` propio creado en `onStartListening()` y cancelado en `onStopListening()`/`onDestroy()`. Estados: activo → `STATE_ACTIVE` + `Filtro N%`; pausado → `STATE_INACTIVE` + `Pausado`; apagado → `STATE_INACTIVE` + `Apagado`. `subtitle` solo en API 29+. Al pulsar sin overlay abre `MainActivity`; apagado inicia el servicio; pausado lo reanuda; activo lo detiene.

---

## 3. Funcionalidades implementadas

1. **Control de brillo del sistema:** lectura/escritura de `Settings.System.SCREEN_BRIGHTNESS` (`0..255`) con `WRITE_SETTINGS`.
2. **Filtro por encima de todo:** `View` semitransparente en `WindowManager` con `TYPE_APPLICATION_OVERLAY`.
3. **Servicio en primer plano:** mantiene el overlay fuera del ciclo de vida de la activity.
4. **Tinte cálido y presets:** *Lectura* (0.30 / 0.25), *Noche* (0.55 / 0.45) y *Eclipse Total* (0.80 / 0.30).
5. **Ajustes Rápidos:** mosaico para encender, reanudar o apagar sin abrir la app.
6. **Persistencia local:** filtro y tinte sobreviven a reinicios; el servicio los aplica antes del primer frame.
7. **Icono propio:** adaptativo (`mipmap-anydpi`), capa foreground rasterizada, respaldo legacy y monocromo para iconos temáticos.

---

## 4. Reglas estrictas de seguridad (no negociables)

- **Cero acceso a Internet:** NUNCA declares `android.permission.INTERNET` ni `android.permission.ACCESS_NETWORK_STATE`. No añadas librerías que exijan red.
- **Componentes privados:** `DimmerForegroundService` debe ser `android:exported="false"`. Cualquier `BroadcastReceiver` interno también. No hay receivers exportados.
- **Mosaico protegido:** `EclipseTileService` debe llevar:
  - `android:exported="true"`
  - `android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"`
  - `<intent-filter>` con `android.service.quicksettings.action.QS_TILE`
- **Activity:** `MainActivity` es la única activity exportada (launcher). No añadir activities exportadas sin justificación.
- **Overlay 100 % pasivo (anti-tapjacking):** la ventana DEBE incluir siempre:
  - `FLAG_NOT_FOCUSABLE`
  - `FLAG_NOT_TOUCHABLE`
  - `FLAG_LAYOUT_IN_SCREEN`
  - `FLAG_LAYOUT_NO_LIMITS`
- **PendingIntents:** siempre inmutables (`FLAG_IMMUTABLE`) y con paquete explícito (`setPackage`).
- **Permisos:** solo los ya declarados (`WRITE_SETTINGS`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`). Cualquier permiso nuevo requiere justificación y revisión.
- **Sin backups:** `android:allowBackup` debe seguir en `false` y `data_extraction_rules.xml` debe excluir `root`, `file`, `database`, `sharedpref` y `external` tanto en `cloud-backup` como en `device-transfer`. No reintroduzcas `backup_rules.xml`.
- **Sin `!!`:** prohibido en Kotlin. Usa `?.`, valores por defecto o `requireNotNull` con mensaje.

---

## 5. Failsafes y accesibilidad

- **Tope estricto de opacidad `0.80f`:**
  - Es una regla crítica: por encima del 80 % Android 12+ puede bloquear los toques y dejar el teléfono inutilizable.
  - Todo slider, preset, estado persistido o valor externo pasa por `coerceIn(0.0f, 0.80f)`.
- **Pausa inmediata:**
  - La notificación del servicio DEBE incluir **Pausar / Reanudar** y **Apagar**.
  - El mosaico también debe permitir apagar o reanudar sin abrir la app.
- **UI y TalkBack:**
  - Tema oscuro de alto contraste, legible incluso con el filtro activo.
  - Área táctil mínima de `48.dp` en botones, switches y sliders.
  - `contentDescription` descriptivo en iconos, sliders y estados; porcentajes visibles.
  - Usar `WindowInsets.safeDrawing` y `verticalScroll` para no quedar bajo barras ni recortes.
- **Textos:** siempre en `strings.xml`; nada de texto de UI incrustado en Kotlin.

---

## 6. Buenas prácticas de implementación

- **Actualización fluida:** modifica color/alpha sobre la `View` ya montada. Nunca recrees el overlay al cambiar opacidad, tinte o pausa.
- **Orden de arranque:** preferencias → overlay → `setActive(true)`. Si el servicio arranca desde el mosaico o la notificación, el primer frame debe usar los valores guardados.
- **Comprobación previa de permisos:** antes de `Settings.System` o `addView()` verifica `Settings.System.canWrite()` y `Settings.canDrawOverlays()`. Si falta, redirige a Ajustes en lugar de lanzar excepciones.
- **Guardas de API obligatorias:**
  - API 29 (`Q`): `Tile.subtitle`.
  - API 33 (`TIRAMISU`): `POST_NOTIFICATIONS` en runtime e iconos temáticos.
  - API 34 (`UPSIDE_DOWN_CAKE`): `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, `startActivityAndCollapse(PendingIntent)` y tipo `specialUse` en el manifiesto.
- **Android 14+ (FGS):** mantén `android:foregroundServiceType="specialUse"` y la propiedad `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE = "screen_dimmer_overlay"`.
- **Ciclo de vida:** cancela jobs y scopes en `onDestroy()`; cierra `ContentObserver` con `awaitClose`; limpia referencias a `View` y `WindowManager` para evitar fugas.
- **Servicio seguro:** usa `ServiceCompat.startForeground` y captura `IllegalStateException`/`SecurityException`; detén el servicio con `stopSelfSafely()`.
- **Persistencia tolerante a fallos:** todas las escrituras de DataStore pasan por `writeSafely`. Un `IOException`, una corrupción o una restricción del fabricante descarta el guardado en lugar de cerrar la app. Propaga siempre `CancellationException`; nunca llames a `dataStore.edit` directamente desde la UI o el servicio.
- **Sin dependencias innecesarias:** antes de añadir una librería, justifica el peso y el impacto en privacidad/APK. Nunca dependencias con red.
- **Release ligero:** `ui-tooling` y `ui-tooling-preview` van en `debugImplementation`; el APK de release no debe incluir herramientas de previsualización.
- **Iconografía:** el icono adaptativo vive en `mipmap-anydpi` con foreground en `mipmap-*` y color `ic_launcher_background`. No reintroduzcas el icono de plantilla de Android.

---

## 7. Validación obligatoria

Tras cada cambio estructural (y antes de dar una tarea por terminada):

```powershell
.\gradlew.bat assembleDebug --console=plain
.\gradlew.bat lintDebug --console=plain
.\gradlew.bat verifyReleaseNoNetworkPermissions --console=plain
```

En macOS/Linux:

```bash
./gradlew assembleDebug
./gradlew lintDebug
./gradlew verifyReleaseNoNetworkPermissions
```

Checklist mínima:

- [ ] `assembleDebug` termina con `BUILD SUCCESSFUL`.
- [ ] `lintDebug` termina sin errores (las advertencias nuevas deben justificarse o corregirse).
- [ ] No hay `!!` en `app/src/main/java`.
- [ ] `verifyDebugNoNetworkPermissions` y `verifyReleaseNoNetworkPermissions` pasan (se ejecutan solos con `assemble*` y `check`).
- [ ] El manifiesto fusionado no contiene `INTERNET` ni `ACCESS_NETWORK_STATE`.
- [ ] `android:allowBackup` sigue en `false` y no hay `fullBackupContent`/`backup_rules.xml`.
- [ ] `DimmerForegroundService` sigue `exported="false"` y el mosaico conserva `BIND_QUICK_SETTINGS_TILE`.
- [ ] La opacidad efectiva nunca supera `0.80f`.
- [ ] La UI sigue siendo usable con TalkBack y áreas táctiles de `48.dp`.
- [ ] `assembleRelease` genera un APK firmado (v2 + v3) cuando existe `keystore.properties`.
- [ ] **Smoke test del APK de release** en un dispositivo o emulador: abre, enciende el filtro, pausa y apaga sin `FATAL EXCEPTION`. R8 solo corre en release; el debug puede funcionar aunque el release esté roto.
- [ ] Ni el keystore (`*.jks`/`*.keystore`) ni `keystore.properties` están versionados en Git.

---

## 8. Convenciones de commits y documentación

- **Un commit por cambio lógico.** No mezcles refactors, features y documentación no relacionada.
- **Mensajes descriptivos** con formato `tipo(alcance): resumen en imperativo` y cuerpo en viñetas cuando aporte contexto:

```text
feat(brightness): sincronizar el slider con el brillo del sistema

- Observa SCREEN_BRIGHTNESS con ContentObserver
- Pasa el brillo automático a manual al escribir
- Devuelve false sin lanzar si falta WRITE_SETTINGS
```

Tipos: `feat`, `fix`, `docs`, `refactor`, `style`, `test`, `chore`. Prohibidos mensajes genéricos como `cambios`, `update`, `fix` o `mejoras`.
- **No subir ruido local:** `.idea/` (incluido `vcs.xml`), `build/`, `local.properties`, `.gradle/`, APKs y **cualquier keystore o `keystore.properties`** quedan fuera de Git.
- **Documentación sincronizada:** si cambian arquitectura, permisos, comportamiento del servicio, UI, modelo de amenaza o flujo de trabajo, actualiza `README.md` y este `AGENTS.md` en el mismo cambio. El fingerprint del certificado del README debe coincidir con `apksigner verify --print-certs`.
- **Ramas:** `feature/...`, `fix/...`, `docs/...`; `main` siempre compilable.
- **Licencia:** todo el código se publica bajo GPL-3.0. No se aceptan contribuciones con licencias incompatibles ni dependencias propietarias.

### Firma y releases

- **Nunca** versionar keystores, contraseñas ni `keystore.properties`. `.gitignore` ya excluye `*.jks`, `*.keystore` y `keystore.properties`.
- La firma de release se configura en `app/build.gradle.kts` leyendo `keystore.properties`; si no existe, el build genera un APK sin firmar (apto solo para diagnóstico).
- El keystore oficial vive **fuera del repositorio** (`C:\Users\darkr\keystores\eclipse-release.jks`), con alias `eclipse`, RSA 4096 y validez de 10 000 días.
- Antes de etiquetar una release: incrementar `versionCode`, comprobar `assembleRelease` + `lintDebug`, verificar la firma con `apksigner verify --print-certs` y anotar el SHA-256 del APK.
- Etiquetas en formato `vX.Y.Z` sobre `main`; la release de GitHub adjunta el APK firmado y su checksum.

---

## 9. Reglas de trabajo para agentes

1. **Lee este documento antes de tocar código** y respeta las reglas de las secciones 4–7.
2. **Desarrollo incremental:** una tarea a la vez. No reescribas archivos no relacionados con la tarea actual.
3. **No inventes requisitos:** si algo es ambiguo, pregunta antes de cambiar comportamiento crítico (permisos, overlay, opacidad, manifiesto).
4. **Verifica antes de afirmar:** compila y ejecuta lint tras cambios estructurales; no des una tarea por terminada sin evidencia.
5. **Mantén el estilo:** nombres, estructura por paquetes, comentarios en español y patrones existentes (`StateFlow`, Factory manual, `runCatching`, llamadas seguras).
6. **Privacidad primero:** cualquier propuesta que requiera red, cuentas o telemetría debe rechazarse.
