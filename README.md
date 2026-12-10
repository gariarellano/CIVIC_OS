# Civic OS — Smart Vehicle System

Aplicación Android nativa de infoentretenimiento, diagnóstico y telemetría para un
**Honda Civic LX 2013** (1.8 L R18Z1, automático de 5 velocidades) con estéreo Android
aftermarket. Funciona **sin root** y **sin conexión a internet**.

> Estado: **Fase 1 (MVP)**. Las funciones pendientes están marcadas como
> «PENDIENTE» dentro de la app y listadas en [ROADMAP.md](ROADMAP.md).

## Requisitos

| Herramienta | Versión |
|---|---|
| Android Studio | Ladybug (2024.2) o posterior |
| JDK | 17 o 21 (el JBR incluido en Android Studio funciona) |
| Android SDK | Platform 35 (compileSdk), Build-Tools 35 |
| Gradle | 8.11.1 (se descarga con `gradlew`) |
| Dispositivo | Android 8.0+ (minSdk 26), horizontal, objetivo 1280×720 |

Versiones de librerías en [`gradle/libs.versions.toml`](gradle/libs.versions.toml):
AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28, Compose BOM 2024.12.01, Hilt 2.53.1,
Room 2.6.1, DataStore 1.1.1, Navigation 2.8.5, Coroutines 1.9.0.

## Compilar

```bash
# Windows
gradlew.bat assembleDebug
# Linux / macOS
./gradlew assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

Si Gradle no encuentra el SDK, cree `local.properties` en la raíz con:

```
sdk.dir=C\:\\Users\\<usuario>\\AppData\\Local\\Android\\Sdk
```

## Pruebas unitarias

```bash
./gradlew :vehicle:obd:test :vehicle:simulator:test :core:model:test
```

- `vehicle/obd`: procesamiento de respuestas ELM327 (PIDs, DTC, PIDs soportados,
  errores, multitrama CAN), política de sólo lectura y cola de comandos con tiempos de espera.
- `vehicle/simulator`: física del simulador y fuente de datos simulada.
- `core/model`: evaluación de batería (carga variable Honda), unidades y autonomía.

## Instalar en el estéreo

1. Habilite «Orígenes desconocidos» / instalación de APK en el estéreo.
2. Copie `app-debug.apk` por USB o instale con `adb install -r app-debug.apk`.
3. Abra **Civic OS**. Arranca con el **simulador** activo (etiqueta «DATOS SIMULADOS»).

## Usar como launcher

1. Ajustes → Launcher y aplicaciones → **Elegir** y seleccione Civic OS como app de inicio
   (o presione el botón Inicio del estéreo y elija «Civic OS · Siempre»).
2. Para ver la música en Inicio: **Permitir** acceso a notificaciones para Civic OS.
3. Dock: la primera vez que toque Android Auto, CarPlay o Cámara, elija la app del estéreo
   (ZLink, AutoKit, etc.). Mantenga presionado un acceso para cambiarla.

## Conectar un ELM327 Bluetooth

1. Empareje el adaptador desde los ajustes de Bluetooth de Android (PIN 1234 o 0000).
2. En Civic OS: **Configuración → Conexión OBD2 → Conceder permisos**.
3. Toque el adaptador en la lista. La fuente cambia a «OBD2 Bluetooth» y se inicia la
   secuencia `ATZ, ATE0, ATL0, ATS0, ATH0, ATAT1, ATSP0, 0100, ATDPN`.
4. Sólo se consultan los PIDs que el vehículo declara soportar (0100/0120/0140).

## Estructura

```
CivicOS/
├── app/                      # Android: UI Compose, Hilt, Room, DataStore, Bluetooth
│   └── src/main/kotlin/com/civicos/
│       ├── core/{common,designsystem,database,datastore}
│       ├── data/             # VehicleRepository, SystemStatusMonitor
│       ├── vehicle/bluetooth # Transporte SPP y escáner
│       └── feature/{splash,shell,dashboard,vehicle,diagnostics,battery,tires,obd,settings,developer,pending}
├── core/model/               # Módulo Kotlin puro: modelos y reglas de dominio
├── vehicle/obd/              # Módulo Kotlin puro: protocolo ELM327
├── vehicle/simulator/        # Módulo Kotlin puro: simulador
└── docs/                     # Arquitectura, decisiones y hardware
```

Ver [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) y [docs/HARDWARE.md](docs/HARDWARE.md).
