# AGENTS.md — Eclipse (Screen Dimmer App)

## 1. Identidad y Arquitectura del Proyecto
- **Nombre de la app:** Eclipse
- **Propósito:** Reducir el brillo de la pantalla por debajo del mínimo del hardware para uso nocturno sin fatiga visual.
- **Privacidad:** 100% local y offline. No utiliza servidores, analíticas ni cuentas de usuario.
- **Stack Tecnológico:**
    - **Lenguaje:** Kotlin (100%)
    - **UI:** Jetpack Compose + Material 3 (arquitectura Single-Activity)
    - **Arquitectura:** MVVM con `StateFlow` (inyección manual o `ViewModelProvider.Factory`; evitar librerías pesadas innecesarias como Dagger/Hilt)
    - **Persistencia local:** Jetpack DataStore (`Preferences DataStore`) para guardar el último nivel de opacidad, tinte cálido y presets.
    - **SDK:** `minSdk = 26` (Android 8.0) | `targetSdk = 35`+

---

## 2. Funcionalidades Principales
1. **Control de brillo del sistema:** Lectura y escritura de `Settings.System.SCREEN_BRIGHTNESS` (rango `0..255`) mediante el permiso `WRITE_SETTINGS`.
2. **Filtro oscuro por encima de todo (`Overlay`):** Una `View` negra semitransparente añadida al `WindowManager` con `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` para atenuar la pantalla más allá del mínimo físico del panel.
3. **Servicio en primer plano (`DimmerForegroundService`):** Mantiene activo el overlay sin que el sistema lo cierre en segundo plano.
4. **Tinte cálido opcional y Presets:** Posibilidad de mezclar un ligero tono ámbar/cálido sobre el negro y botones de acceso rápido (ej. *Lectura 30%*, *Noche 60%*, *Eclipse Total 80%*).
5. **Ajustes Rápidos (`TileService`):** Un mosaico en la barra de notificaciones del sistema para encender o apagar Eclipse sin abrir la aplicación.

---

## 3. Reglas Estrictas de Seguridad
- **Cero acceso a Internet:** NUNCA declares `android.permission.INTERNET` ni `ACCESS_NETWORK_STATE` en `AndroidManifest.xml`. La app debe estar aislada de la red a nivel de sistema operativo.
- **Componentes privados:** Declara `android:exported="false"` en `DimmerForegroundService` y en cualquier `BroadcastReceiver` interno para que ninguna otra app pueda manipular el servicio.
- **Protección del TileService:** El `QuickSettingsTileService` debe llevar `android:exported="true"` protegido explícitamente con `android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"`.
- **Overlay 100% pasivo (Anti-Tapjacking):** La ventana del `WindowManager` DEBE incluir siempre:
    - `WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE`
    - `WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE`
    - `WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN`
    - `WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS` (para cubrir también la barra de estado y la barra de navegación sin dejar franjas brillantes).

---

## 4. Accesibilidad y Mecanismos Anti-Bloqueo (Failsafes)
- **Tope estricto de opacidad (`alpha <= 0.80f`):**
    - **Regla crítica:** Nunca permitas que la opacidad del filtro supere el **80% (`0.80f`)**. En Android 12+, las ventanas superpuestas con opacidad superior al umbral del sistema provocan que Android bloquee los toques por seguridad, dejando el teléfono inutilizable.
    - Si un slider o preset intenta pasar de `0.80f`, aplica `coerceIn(0.0f, 0.80f)`.
- **Botón de Pausa Rápida en la Notificación:**
    - Android bloquea botones sensibles del sistema (como instalar APKs o conceder permisos a otras apps) cuando detecta un overlay activo (*"Se ha detectado una superposición de pantalla"*).
    - La notificación persistente de `DimmerForegroundService` DEBE incluir una acción directa de **"Pausar / Reanudar"** y otra de **"Apagar"** para desactivar la capa visual en un toque sin entrar a la app.
- **Accesibilidad Visual y Táctil (UI):**
    - Usa un tema oscuro de alto contraste en Compose para que los controles sigan siendo legibles incluso cuando el filtro esté activo.
    - Todo elemento interactivo (botones, switches, sliders) debe tener un área táctil mínima de `48.dp`.
    - Incluye `contentDescription` descriptivos en todos los iconos y estados para compatibilidad con TalkBack.

---

## 5. Buenas Prácticas de Implementación en Android
- **Actualización fluida sin parpadeos:** Cuando el usuario mueva el slider de intensidad, actualiza el color/alpha directamente sobre la instancia `View` ya montada en `WindowManager` (`overlayView.setBackgroundColor(...)`). NUNCA remuevas y vuelvas a añadir la vista en cada cambio del slider.
- **Compatibilidad Android 14+ (Foreground Service):**
    - Declara `android:foregroundServiceType="specialUse"` en el `<service>` dentro de `AndroidManifest.xml`.
    - Añade dentro del `<service>` la etiqueta `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="screen_dimmer_overlay" />`.
- **Limpieza garantizada del ciclo de vida:**
    - En `DimmerForegroundService.onDestroy()`, remueve la vista del `WindowManager` dentro de un bloque `try-catch (e: IllegalArgumentException)` para evitar cierres forzosos si la vista ya no estaba adjunta, y limpia las referencias a `View` para evitar fugas de memoria (*memory leaks*).
- **Seguridad de tipos:** Prohibido usar el operador `!!` en Kotlin. Usa llamadas seguras (`?.`), `requireNotNull` con mensajes claros o valores por defecto.

---

## 6. Reglas de Trabajo para los Agentes
1. **Desarrollo incremental:** Implementa una fase a la vez (1: Permisos → 2: Servicio y Overlay → 3: UI y DataStore → 4: TileService). No reescribas archivos no relacionados con la fase actual.
2. **Validación previa de permisos:** Antes de modificar `Settings.System` o llamar a `windowManager.addView()`, verifica siempre `Settings.System.canWrite(context)` y `Settings.canDrawOverlays(context)`. Si falta alguno, redirige al usuario a la pantalla de permisos en lugar de lanzar una excepción.
3. **Verificación de compilación:** Tras cada cambio estructural, ejecuta `./gradlew assembleDebug` para confirmar que no hay errores de compilación ni referencias rotas antes de dar la tarea por terminada.