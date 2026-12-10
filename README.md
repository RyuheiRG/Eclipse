# 🌒 Eclipse

**Eclipse** es una app Android 100 % local y offline que reduce el brillo de la pantalla **por debajo del mínimo del hardware** para usar el móvil de noche sin fatiga visual.

> Un filtro oscuro pasivo, tinte cálido opcional y control total desde la notificación. Sin cuentas, sin analíticas y sin permisos de red.

![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)

---

## ¿Por qué Eclipse?

A partir de cierto punto, el brillo mínimo del panel sigue siendo demasiado alto para leer o mirar el móvil en la oscuridad. Eclipse va un paso más allá: añade una capa negra semitransparente por encima de todas las aplicaciones, menús y barras del sistema, permitiendo atenuar la pantalla más de lo que el hardware permite por sí solo.

### Ventajas

- **Más oscuro que el mínimo del sistema** — atenúa la pantalla incluso en habitaciones completamente a oscuras.
- **Privacidad absoluta** — la app no declara `INTERNET` ni `ACCESS_NETWORK_STATE`. No hay servidores, cuentas ni telemetría de ningún tipo.
- **Tinte cálido opcional** — reduce la luz azul mezclando un tono ámbar sobre el filtro oscuro.
- **Presets de un toque** — perfiles rápidos como *Lectura 30 %*, *Noche 60 %* o *Eclipse Total 80 %*.
- **Control sin abrir la app** — ajuste rápido en la barra de notificaciones y notificación persistente con acciones de **Pausar / Reanudar** y **Apagar**.
- **Failsafes anti-bloqueo** — la opacidad nunca supera el **80 %**, la ventana es 100 % pasiva (sin toques ni foco) y siempre hay una forma inmediata de desactivar el filtro.
- **Diseñada para la noche** — tema oscuro de alto contraste y controles con área táctil mínima de `48.dp`, compatibles con TalkBack.

---

## Estado del proyecto

Eclipse está en desarrollo activo, construido en fases incrementales:

- [x] **Fase 1 — Permisos y base segura**
  - Manifiesto sin permisos de red y con componentes internos privados.
  - Gestor centralizado de permisos (`WRITE_SETTINGS`, overlay y notificaciones).
  - Pantalla Compose que revalida los permisos al volver de los Ajustes de Android.
- [ ] **Fase 2 — Servicio en primer plano y overlay**
- [ ] **Fase 3 — Control de brillo, sliders, tinte cálido y presets con DataStore**
- [ ] **Fase 4 — Tile de Ajustes Rápidos**

> La app todavía no atenúa la pantalla: la Fase 1 implementa únicamente la base de permisos y la interfaz inicial.

---

## Permisos

| Permiso | Uso |
| --- | --- |
| `WRITE_SETTINGS` | Ajustar el brillo del sistema con precisión. |
| `SYSTEM_ALERT_WINDOW` | Dibujar el filtro oscuro por encima del resto de apps. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Mantener el overlay activo sin que el sistema lo cierre. |
| `POST_NOTIFICATIONS` | Notificación persistente con controles de pausa y apagado (Android 13+). |

Eclipse **nunca** declara `android.permission.INTERNET` ni `android.permission.ACCESS_NETWORK_STATE`: el aislamiento de red se aplica a nivel de sistema operativo.

---

## Stack técnico

- **Lenguaje:** Kotlin 100 %
- **UI:** Jetpack Compose + Material 3 (Single-Activity)
- **Arquitectura:** MVVM con `StateFlow`, inyección manual
- **Persistencia:** Jetpack DataStore (Preferences)
- **SDK:** `minSdk 26` (Android 8.0) · `targetSdk 37`
- **Build:** Gradle + Android Gradle Plugin

---

## Estructura del proyecto

```text
app/src/main/java/com/ryuhei/eclipse/
├── MainActivity.kt              # Punto de entrada (Single-Activity)
├── permissions/
│   └── PermissionManager.kt     # Comprobación e intents de permisos
└── ui/
    ├── permissions/
    │   └── PermissionsScreen.kt # Pantalla de bienvenida y permisos
    └── theme/                   # Tema oscuro de alto contraste
```

---

## Requisitos

- Android Studio reciente
- JDK 17 o superior
- Un dispositivo o emulador con **Android 8.0 (API 26)** o superior

---

## Compilación

```bash
git clone https://github.com/RyuheiRG/Eclipse.git
cd Eclipse
./gradlew assembleDebug
```

El APK de depuración se genera en:

```text
app/build/outputs/apk/debug/app-debug.apk
```

En Windows puedes usar `gradlew.bat assembleDebug`.

---

## Flujo de trabajo (GitHub Flow)

- `main` contiene siempre una versión estable y compilable.
- Cada cambio se desarrolla en una rama corta: `feature/...`, `fix/...` o `docs/...`.
- Antes de integrar, se verifica la compilación con `./gradlew assembleDebug`.
- Los cambios llegan a `main` mediante Pull Request.

---

## Autor

**RyuheiRG** · [github.com/RyuheiRG](https://github.com/RyuheiRG)
