# 🌒 Eclipse

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="Icono de Eclipse" />
</p>

**Eclipse** es una app Android 100 % local y offline que reduce el brillo de la pantalla **por debajo del mínimo del hardware** para usar el móvil de noche sin fatiga visual.

> Un filtro oscuro pasivo, tinte cálido opcional, presets y control total desde la notificación y los Ajustes Rápidos. Sin cuentas, sin analíticas y sin permisos de red.

![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![DataStore](https://img.shields.io/badge/DataStore-Preferences-3DDC84?logo=android&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)
![Licencia](https://img.shields.io/badge/Licencia-GPL--3.0-blue)

---

## ¿Por qué Eclipse?

A partir de cierto punto, el brillo mínimo del panel sigue siendo demasiado alto para leer o mirar el móvil en la oscuridad. Eclipse va un paso más allá: añade una capa negra semitransparente por encima de todas las aplicaciones, menús y barras del sistema, permitiendo atenuar la pantalla más de lo que el hardware permite por sí solo.

### Características

- **Más oscuro que el mínimo del sistema** — atenúa la pantalla incluso en habitaciones completamente a oscuras.
- **Tope de seguridad del 80 %** — el filtro nunca supera `0.80f`, evitando que Android 12+ bloquee los toques por seguridad.
- **Brillo del hardware integrado** — controla `SCREEN_BRIGHTNESS` (`0..255`) con lectura y escritura seguras mediante `WRITE_SETTINGS`. Si el brillo automático estaba activo, Eclipse lo pasa a manual y lo avisa en la UI.
- **Tinte cálido opcional** — mezcla un tono ámbar sobre el negro para reducir la luz azul, con intensidad de 0 a 100 %.
- **Presets de un toque** — *Lectura* (30 % filtro / 25 % tinte), *Noche* (55 % / 45 %) y *Eclipse Total* (80 % / 30 %).
- **Notificación persistente con acciones** — **Pausar / Reanudar** y **Apagar** sin abrir la app.
- **Mosaico de Ajustes Rápidos** — enciende, reanuda o apaga Eclipse desde la barra de notificaciones. Muestra el estado y, en Android 10+, el porcentaje del filtro.
- **Persistencia local** — el último nivel de filtro y tinte se guarda con Jetpack DataStore.
- **Privacidad absoluta** — la app no declara `INTERNET` ni `ACCESS_NETWORK_STATE`. No hay servidores, cuentas ni telemetría.
- **Diseñada para la noche** — tema oscuro de alto contraste y controles con área táctil mínima de `48.dp`, compatibles con TalkBack.

---

## Cómo funciona

```text
DimmerControlScreen (Compose)
        │  acciones
        ▼
DimmerViewModel ──────────────▶ DimmerPreferencesRepository (DataStore)
        │                                  ▲
        ▼                                  │ carga antes del overlay
DimmerStateHolder ◀──────────── DimmerForegroundService
   (StateFlow)                     │
        ▲                          ├──▶ WindowManager (View pasiva)
        │                          └──▶ Notificación persistente
        │
EclipseTileService (Ajustes Rápidos)
```

1. **Permisos primero.** `PermissionsScreen` actúa como puerta: solo compone la pantalla principal cuando `WRITE_SETTINGS`, superposición y notificaciones están concedidos. Al volver de Ajustes (`ON_RESUME`) revalida y, si falta alguno, regresa a la pantalla de permisos.
2. **Estado único.** `DimmerStateHolder` expone un `StateFlow<DimmerState>` inmutable compartido por UI, servicio y mosaico. La opacidad se sanea siempre a `0.0f..0.80f` y el tinte a `0.0f..1.0f`.
3. **Servicio y overlay.** `DimmerForegroundService` carga las preferencias guardadas **antes** de montar la vista, de modo que un arranque desde el mosaico o la notificación usa los últimos valores. La `View` es 100 % pasiva y se actualiza en caliente sin recrearla.
4. **Brillo del sistema.** `SystemBrightnessManager` lee y escribe con comprobación previa de `Settings.System.canWrite`; observa los cambios con `ContentObserver` y expone el valor como `Flow`.
5. **Mosaico.** `EclipseTileService` se suscribe al estado solo mientras el panel de Ajustes Rápidos está visible y cancela su `CoroutineScope` al ocultarse.

---

## Estado del proyecto

Las cinco fases están completadas:

- [x] **Fase 1 — Permisos y base segura**
  - Manifiesto sin permisos de red y con el servicio interno como `exported="false"`.
  - Gestor centralizado de permisos (`WRITE_SETTINGS`, overlay y notificaciones).
  - Pantalla Compose que revalida los permisos al volver de los Ajustes de Android.
  - Tema oscuro de alto contraste y barras del sistema con iconos claros.
- [x] **Fase 2 — Servicio en primer plano y overlay**
  - `DimmerForegroundService` con `foregroundServiceType="specialUse"`.
  - Overlay pasivo (`NOT_FOCUSABLE`, `NOT_TOUCHABLE`, `LAYOUT_IN_SCREEN`, `LAYOUT_NO_LIMITS`).
  - Notificación de baja importancia con **Pausar / Reanudar** y **Apagar**.
  - Limpieza garantizada en `onDestroy()` y sin fugas de la `View`.
- [x] **Fase 3 — Brillo, UI y persistencia**
  - `SystemBrightnessManager` con lectura/escritura segura y `ContentObserver`.
  - `DimmerViewModel` con `StateFlow` combinado y `Factory` manual.
  - Presets, sliders de brillo/filtro/tinte y aviso al desactivar el brillo automático.
  - Persistencia con DataStore (`eclipse_prefs`), incluida la carga previa del servicio.
- [x] **Fase 4 — Mosaico de Ajustes Rápidos**
  - `EclipseTileService` con estados Activo / Pausado / Apagado y subtítulo con porcentaje.
  - Al pulsar sin permiso de superposición, abre la app para concederlo (`PendingIntent` en Android 14+).
  - Icono vectorial propio y soporte de iconos temáticos monocromos.
- [x] **Fase 5 — Endurecimiento y distribución**
  - Firma de release (RSA 4096, esquemas v2 + v3) y licencia GPL-3.0.
  - Sin copias de seguridad ni transferencia de datos entre dispositivos.
  - Chequeo automático de permisos de red sobre el manifiesto fusionado.
  - Modelo de amenaza y verificación de firma documentados.

---

## Descarga e instalación

La versión firmada se publica en [GitHub Releases](https://github.com/RyuheiRG/Eclipse/releases):

1. Descarga el `app-release.apk` de la última release.
2. Permite la instalación desde orígenes desconocidos para el navegador o el gestor de archivos.
3. Instala el APK y concede los permisos que pide Eclipse al abrirse.

> Verifica el checksum y la firma si quieres asegurarte de que el binario es el publicado:
>
> ```powershell
> Get-FileHash .\app-release.apk -Algorithm SHA256
> apksigner verify --print-certs .\app-release.apk
> ```
>
> La huella SHA-256 del certificado de firma debe coincidir con la publicada en el README
> (sección **Modelo de amenaza**).

---

## Permisos

| Permiso | Uso | Cuándo se solicita |
| --- | --- | --- |
| `WRITE_SETTINGS` | Ajustar el brillo del sistema con precisión. | Ajustes de Android (`ACTION_MANAGE_WRITE_SETTINGS`). |
| `SYSTEM_ALERT_WINDOW` | Dibujar el filtro oscuro por encima del resto de apps. | Ajustes de Android (`ACTION_MANAGE_OVERLAY_PERMISSION`). |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Mantener el overlay activo sin que el sistema lo cierre. | Permiso normal: se concede al instalar la app. |
| `POST_NOTIFICATIONS` | Notificación persistente con controles de pausa y apagado. | Diálogo en runtime solo en Android 13+ (API 33). |

Eclipse **nunca** declara `android.permission.INTERNET` ni `android.permission.ACCESS_NETWORK_STATE`: el aislamiento de red se aplica a nivel de sistema operativo.

---

## Seguridad y failsafes

- **Cero red:** sin permisos de red, sin servidores, sin cuentas y sin analíticas.
- **Sin copias de seguridad:** `android:allowBackup="false"` y reglas de extracción que excluyen todos los dominios, incluida la transferencia directa entre dispositivos.
- **Componentes privados:** `DimmerForegroundService` es `exported="false"`. No hay `BroadcastReceiver` internos.
- **Mosaico protegido:** `EclipseTileService` es `exported="true"` pero exige `android.permission.BIND_QUICK_SETTINGS_TILE`, por lo que solo el sistema puede enlazarlo.
- **Overlay pasivo (anti-tapjacking):** la ventana es no enfocable y no táctil, y cubre también la barra de estado y la de navegación.
- **Límite duro del 80 %:** cualquier slider o preset se fuerza con `coerceIn(0.0f, 0.80f)` antes de llegar al servicio.
- **Pausa inmediata:** notificación con acciones y mosaico permiten desactivar el filtro en un toque, incluso cuando Android muestra el aviso de superposición.
- **Intentos seguros:** `PendingIntent` inmutables con paquete explícito.
- **Sin `!!`:** todo el código Kotlin usa llamadas seguras, valores por defecto o `requireNotNull` con mensaje.

---

## Modelo de amenaza

Eclipse está pensado para un dispositivo **no rooteado**, con la depuración USB desactivada y el APK instalado desde la release oficial.

### Qué queda protegido

- **Red:** no declara `INTERNET` ni `ACCESS_NETWORK_STATE`; el kernel impide abrir sockets TCP a su UID.
- **Invocación externa:** solo `MainActivity` y el mosaico son accesibles; el mosaico exige `BIND_QUICK_SETTINGS_TILE` y el servicio es `exported="false"`.
- **Datos:** viven en el almacenamiento privado de la app y no entran en copias de seguridad ni en transferencias entre dispositivos.
- **Entrada:** el overlay no es táctil ni enfocable; no hay servicios de accesibilidad, `MediaProjection`, `WebView` ni carga dinámica de código.
- **Actualizaciones:** Android solo acepta APKs firmados con el mismo certificado.

### Qué queda fuera de su alcance

- Un dispositivo **rooteado** o con depuración USB autorizada a un PC no confiable.
- Apps con **servicios de accesibilidad** o **superposición** maliciosos (pueden simular toques o dibujar encima).
- Un **APK modificado** instalado desde fuera de la release oficial.
- El robo de la **keystore** de firma: permitiría publicar una actualización que Android aceptaría como legítima.
- Compromisos del sistema operativo, del firmware de HyperOS o de Google Play Services.

### Verificación de integridad

Certificado de firma (SHA-256):

```text
AB:F8:F4:4E:7F:BC:0D:0E:61:A2:E2:90:B8:D7:D9:14:3D:12:13:A4:9E:83:C1:9A:6A:F0:92:81:CE:25:7A:26
```

```powershell
apksigner verify --print-certs app-release.apk
```

La huella debe coincidir con la de arriba. Cada release publica además el SHA-256 del APK en sus notas.

### Reportar una vulnerabilidad

Usa **Security → Report a vulnerability** en GitHub para enviar un aviso privado. Evita abrir un issue público con detalles explotables.

---

## Stack técnico

| Componente | Versión / decisión |
| --- | --- |
| Lenguaje | Kotlin 100 % |
| UI | Jetpack Compose + Material 3 (Single-Activity) |
| Arquitectura | MVVM con `StateFlow` e inyección manual (`ViewModelProvider.Factory`) |
| Persistencia | Jetpack DataStore 1.3.0 (Preferences) |
| Compose BOM | 2026.02.01 |
| Kotlin | 2.2.10 |
| AGP | 9.4.1 |
| Lifecycle | 2.11.0 |
| SDK | `minSdk 26` (Android 8.0) · `compileSdk`/`targetSdk 37` |
| Java | `sourceCompatibility`/`targetCompatibility` 11 |

Sin Dagger/Hilt: las dependencias se construyen a mano para mantener el APK pequeño y el flujo explícito.

---

## Estructura del proyecto

```text
.
├── LICENSE                            # GNU General Public License v3.0
├── README.md · AGENTS.md              # Documentación y reglas del proyecto
├── keystore.properties                # Credenciales de firma locales (ignorado por Git)
└── app/                               # Módulo Android
```

```text
app/src/main/java/com/ryuhei/eclipse/
├── MainActivity.kt                    # Entrada Single-Activity + edge-to-edge
├── data/
│   └── DimmerPreferencesRepository.kt # DataStore: opacity y warmth saneados
├── dimmer/
│   ├── DimmerStateHolder.kt           # Fuente única de verdad (StateFlow)
│   ├── DimmerForegroundService.kt     # FGS + overlay + notificación
│   ├── SystemBrightnessManager.kt     # Brillo físico seguro + observers
│   └── EclipseTileService.kt          # Mosaico de Ajustes Rápidos
├── permissions/
│   └── PermissionManager.kt           # Comprobación e intents de permisos
└── ui/
    ├── dimmer/
    │   ├── DimmerControlScreen.kt     # Pantalla principal (estado, presets, sliders)
    │   └── DimmerViewModel.kt         # Estado combinado + acciones
    ├── permissions/
    │   └── PermissionsScreen.kt       # Puerta de permisos + revalidación
    └── theme/                         # Tema oscuro de alto contraste

app/src/main/res/
├── drawable/                          # Iconos vectoriales (notificación, tile, monocromo)
├── mipmap-anydpi/                     # Icono adaptativo (API 26+)
├── mipmap-{m,h,x,xx,xxx}hdpi/         # Iconos de respaldo y capa foreground
├── values/                            # strings, colors y themes
└── xml/                               # Reglas de extracción de datos (sin backup)
```

---

## Requisitos

- Android Studio reciente (AGP 9.4.x)
- JDK 17 o superior
- Un dispositivo o emulador con **Android 8.0 (API 26)** o superior

> El filtro y el mosaico requieren un dispositivo o emulador reales con Android 8.0+. El brillo automático y el comportamiento del overlay pueden variar según el fabricante.

---

## Compilación y verificación

```bash
git clone https://github.com/RyuheiRG/Eclipse.git
cd Eclipse
./gradlew assembleDebug
./gradlew lintDebug
```

En Windows:

```powershell
.\gradlew.bat assembleDebug --console=plain
.\gradlew.bat lintDebug --console=plain
.\gradlew.bat verifyReleaseNoNetworkPermissions --console=plain
```

`assembleDebug`, `assembleRelease` y `check` ejecutan automáticamente la verificación de red
(`verifyDebugNoNetworkPermissions` / `verifyReleaseNoNetworkPermissions`).

El APK de depuración se genera en:

```text
app/build/outputs/apk/debug/app-debug.apk
```

El informe de lint queda en `app/build/reports/lint-results-debug.html`.

> **Prueba siempre el APK de release**, no solo el de depuración: R8 solo actúa en
> release y puede romper el arranque aunque `assembleDebug` funcione. Instala
> `app/build/outputs/apk/release/app-release.apk` en un dispositivo o emulador y
> comprueba que abre, que se enciende el filtro y que se apaga sin cerrarse.

---

## Firma y release

La firma de release se lee de `keystore.properties` en la raíz del proyecto, que **está ignorado por Git**. Si el fichero no existe (clon limpio, CI), `assembleRelease` sigue funcionando pero genera un APK sin firmar, no instalable.

### Crear el keystore (solo la primera vez)

```powershell
keytool -genkeypair -v `
  -keystore C:\Users\<usuario>\keystores\eclipse-release.jks `
  -alias eclipse -keyalg RSA -keysize 4096 -validity 10000
```

Guarda el `.jks` y su contraseña en un gestor de contraseñas o copia cifrada: **sin esa clave no podrás publicar actualizaciones** con el mismo `applicationId`.

### `keystore.properties`

```properties
storeFile=C:/Users/<usuario>/keystores/eclipse-release.jks
storePassword=...
keyAlias=eclipse
keyPassword=...
```

### Compilar y verificar

```powershell
.\gradlew.bat assembleRelease --console=plain
apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk
```

- APK firmado: `app/build/outputs/apk/release/app-release.apk`
- Firma: RSA 4096 con esquemas **v2 + v3** y validez de 10 000 días.
- Para Play Store se usaría `bundleRelease` (AAB), también firmado con esta configuración.

### Publicar

```powershell
git tag -a v1.0.0 -m "Eclipse 1.0.0"
git push origin v1.0.0
```

Después se adjunta el APK firmado a la release de GitHub junto con su SHA-256.

---

## Uso rápido

1. Abre Eclipse y concede los tres permisos (ajustes del sistema, superposición y notificaciones en Android 13+).
2. Pulsa **Encender Eclipse** o aplica un preset.
3. Ajusta el **brillo del hardware**, el **filtro** (0–80 %) y el **tinte cálido** (0–100 %).
4. Añade el mosaico **Eclipse** al panel de Ajustes Rápidos para controlarlo sin abrir la app.
5. Usa **Pausar / Reanudar** o **Apagar** desde la notificación cuando Android avise de una superposición de pantalla.

### Ajustes persistentes

- `opacity`: último nivel del filtro, por defecto `0.40`, saneado a `0.0..0.80`.
- `warmth`: último tinte cálido, por defecto `0.15`, saneado a `0.0..1.0`.
- Los cambios de slider se guardan con un *debounce* de 200 ms; los presets y el encendido guardan de inmediato para que el servicio cargue siempre el estado correcto.
- Si el dispositivo no puede escribir (disco lleno, fichero corrupto o restricción del fabricante), el cambio se descarta sin cerrar la app y se reintenta en el siguiente ajuste.
- Esos ajustes **no se incluyen en copias de seguridad** ni en la transferencia entre dispositivos.

---

## Solución de problemas

| Síntoma | Causa probable | Solución |
| --- | --- | --- |
| Android avisa de "superposición de pantalla" | Overlay activo al conceder permisos o instalar APKs. | Pausa o apaga Eclipse desde la notificación o el mosaico. |
| El filtro no aparece | Falta el permiso de superposición o el servicio está apagado. | Revisa los permisos y enciende Eclipse desde la pantalla principal. |
| El brillo no cambia | Falta `WRITE_SETTINGS` o el fabricante restringe la escritura. | Concede el permiso y mueve el slider de nuevo. |
| El mosaico no está disponible | No se ha añadido al panel. | Edita los Ajustes Rápidos y arrastra **Eclipse** al panel activo. |
| El brillo automático deja de funcionar | Eclipse lo pasa a manual al mover el slider. | Vuelve a activarlo en los ajustes de pantalla del sistema. |

---

## Flujo de trabajo con Git

- `main` contiene siempre una versión estable y compilable.
- Cada cambio se desarrolla en una rama corta: `feature/...`, `fix/...` o `docs/...`.
- Antes de integrar, se verifica la compilación con `./gradlew assembleDebug` y `./gradlew lintDebug`.
- Los cambios llegan a `main` mediante Pull Request.

### Mensajes de commit descriptivos

Se usa un formato tipo *Conventional Commits* con cuerpo en viñetas cuando el cambio lo merece:

```text
feat(tile): añadir mosaico de Ajustes Rápidos

- Suscribe el mosaico a DimmerStateHolder solo mientras es visible
- Muestra Activo, Pausado y Apagado con subtítulo de porcentaje
- Abre la app con PendingIntent si falta el permiso de superposición
```

Tipos habituales: `feat`, `fix`, `docs`, `refactor`, `style`, `test` y `chore`. Se evitan mensajes genéricos como `cambios`, `update` o `fix`.

### Releases

- Cada versión se etiqueta como `vX.Y.Z` sobre `main` (por ejemplo `v1.0.0`).
- Antes de etiquetar: `assembleRelease` + `lintDebug` correctos y `versionCode` incrementado.
- La release de GitHub incluye el APK firmado y su SHA-256.

---

## Licencia

Eclipse se distribuye bajo la **GNU General Public License v3.0**. Puedes usar, estudiar, modificar y redistribuir el código siempre que las obras derivadas mantengan la misma licencia y sigan siendo software libre.

```text
Copyright (C) 2026 RyuheiRG

Este programa es software libre: puedes redistribuirlo y/o modificarlo
bajo los términos de la GNU General Public License publicada por la Free
Software Foundation, en su versión 3 o cualquier versión posterior.

Se distribuye con la esperanza de que sea útil, pero SIN NINGUNA GARANTÍA,
ni siquiera la garantía implícita de COMERCIALIZACIÓN o IDONEIDAD PARA UN
FIN PARTICULAR. Consulta la GNU General Public License para más detalles.
```

Texto completo en [`LICENSE`](LICENSE) · <https://www.gnu.org/licenses/gpl-3.0.html>

---

## Autor

**RyuheiRG** · [github.com/RyuheiRG](https://github.com/RyuheiRG)
