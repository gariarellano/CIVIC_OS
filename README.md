<div align="center">

# CIVIC OS

**Smart Vehicle System para Honda Civic 2013** · infoentretenimiento, diagnóstico y Modo Sport

![versión](https://img.shields.io/badge/versión-0.13.3-E3202E)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![OBD2](https://img.shields.io/badge/OBD2-sólo%20lectura-39E58C)

<img src="docs/capturas/inicio-sport.jpg" alt="Inicio de Civic OS en modo SPORT" width="880">

</div>

Aplicación Android nativa para el estéreo Android aftermarket de un **Honda Civic LX 2013**
(1.8 L R18Z1, automático de 5 velocidades). Funciona como launcher, lee el auto por OBD2
(Bluetooth o WiFi) y trae un **Modo Sport** con turbo simulado. Funciona **sin root** y
**sin conexión a internet** (el mapa sólo la necesita fuera de Michoacán).

## Lo nuevo en la 0.14

- **Interfaz nueva** con fondo futurista: cabina negra con luz roja, tarjetas de cristal y la velocidad y tu Civic al centro.
- **Inicio más limpio:** Sport se enciende en su propia sección y hay una tarjeta con el viaje en curso.

## Lo nuevo en la 0.13

- **Diseño nuevo:** un arco de RPM cruza el tablero, la gasolina es un tanque completo y al pasar a **Sport**
  toda la cabina se enciende en rojo.
- **Datos reales del Civic:** palanca, freno, aire acondicionado, aceite de la transmisión y códigos de las
  bolsas de aire. Qué está confirmado y qué no: [`docs/HALLAZGOS_HONDA.md`](docs/HALLAZGOS_HONDA.md).
- **Actualizaciones y respaldo.** La app avisa cuando hay versión nueva y la instala con el auto parado. Tus datos se
  guardan y se restauran desde Ajustes. Cómo publicar: [`docs/PUBLICAR.md`](docs/PUBLICAR.md).
- **Mapa** con el nombre de la calle en grande.
- **Kilometraje que avanza solo** con el contador del auto.
- **Nada de depuración a la vista:** lo técnico aparece sólo con Ajustes → Modo técnico.

| Inicio en Confort | Sport |
|---|---|
| <img src="docs/capturas/inicio-confort.jpg" alt="Inicio en modo Confort" width="420"> | <img src="docs/capturas/sport.jpg" alt="Sección Sport con el manómetro del turbo" width="420"> |
| **Mapa** | **Inicio en Sport** |
| <img src="docs/capturas/mapa.png" alt="Mapa con el nombre de la calle" width="420"> | <img src="docs/capturas/inicio-sport.jpg" alt="Inicio en Sport" width="420"> |
| **Salud del auto** | **Ajustes → Modo técnico** |
| <img src="docs/capturas/salud.jpg" alt="Salud del auto con puntaje" width="420"> | <img src="docs/capturas/ajustes.jpg" alt="Ajustes con la tarjeta Modo técnico" width="420"> |

## Secciones

| Sección | Qué hay |
|---|---|
| **Inicio** | Arco de RPM, velocidad, palanca y foto del Civic; motor, transmisión, batería y A/C; tanque de gasolina con autonomía; música, viaje en curso y favoritos. |
| **Sport** | Turbo simulado con las RPM y el acelerador reales: manómetro, silbido y blow-off encima de tu música, pico y presión máxima. Cronómetro de 0 a 100 km/h. |
| **Salud** | Puntaje de salud, códigos de falla y datos en vivo, batería (con la carga variable de Honda) y mantenimiento con avisos. |
| **Viajes** | Consumo instantáneo y promedio, historial de viajes y autonomía con tu consumo real. |
| **Mapa** | Dónde estás y en qué calle, en letra grande. El mapa gira contigo y Michoacán funciona sin internet. |
| **Media y Apps** | Lo que está sonando y todas las apps del estéreo (Android Auto, CarPlay, Maps, Waze…). |
| **Ajustes** | Conexión OBD2 (Bluetooth o WiFi), launcher, unidades, tema, tanque y kilometraje, y **Modo técnico**. |

## Seguridad

- El OBD2 es **sólo lectura**: toda consulta pasa por `ReadOnlyCommandPolicy`. Borrar códigos (modo 04)
  sólo se hace a mano, con confirmación, el auto detenido y el motor apagado.
- Los datos simulados siempre dicen **DATOS SIMULADOS** y un dato que no existe se muestra como **N/D**.
- Reglas completas en [AGENTS.md](AGENTS.md).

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

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Es sólo para pruebas: el que se instala en el estéreo lleva la
firma fija y se baja de Releases (ver [`docs/PUBLICAR.md`](docs/PUBLICAR.md)).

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
- `core/model`: evaluación de batería (carga variable Honda), unidades, autonomía y puntaje de salud.

## Instalar en el estéreo

1. Habilite «Orígenes desconocidos» / instalación de APK en el estéreo.
2. Copie por USB el `CivicOS-vX.Y.Z.apk` de Releases y ábralo. Si había una versión anterior a la 0.13 hay que
   desinstalarla primero, porque tenía otra firma.
3. Abra **Civic OS** y conecte el escáner. Las siguientes versiones se instalan desde Ajustes → Actualizaciones.

## Usar como launcher

1. Ajustes → Launcher y aplicaciones → **Elegir** y seleccione Civic OS como app de inicio
   (o presione el botón Inicio del estéreo y elija «Civic OS · Siempre»).
2. Para ver la música en Inicio: **Permitir** acceso a notificaciones para Civic OS.
3. Favoritos (en Inicio): la primera vez que toque Android Auto o Cámara, elija la app del estéreo
   (ZLink, AutoKit, etc.). Mantenga presionado un favorito para cambiarla.

## Conectar un ELM327 Bluetooth

1. Empareje el adaptador desde los ajustes de Bluetooth de Android (PIN 1234 o 0000).
2. En Civic OS: **Ajustes → Conexión OBD2 → Conceder permisos**.
3. Toque el adaptador en la lista. La fuente cambia a «OBD2 Bluetooth» y se inicia la
   secuencia `ATZ, ATE0, ATL0, ATS0, ATH0, ATAT1, ATSP0, 0100, ATDPN`.
4. Sólo se consultan los PIDs que el vehículo declara soportar (0100/0120/0140).

## Probar sin el auto: emulador en la PC

`tools/emulador-civic` se hace pasar por el ELM327 del Civic (CAN de 29 bits, 38 PIDs) y escucha en el
puerto **35000**. Arránquelo con `iniciar-emulador.bat` (o `py -3 civic_emulador.py`) y en Civic OS vaya a
**Ajustes → Conexión OBD2 → Escáner WiFi o emulador en la PC**:

| Dónde corre Civic OS | Dirección |
|---|---|
| Emulador de Android Studio en la misma PC | `10.0.2.2 : 35000` |
| Estéreo o celular en la misma red WiFi | IP de la PC `: 35000` |

Detalles en [tools/emulador-civic/README.md](tools/emulador-civic/README.md).

## Estructura

```
CivicOS/
├── app/                      # Android: UI Compose, Hilt, Room, DataStore, Bluetooth
│   └── src/main/kotlin/com/civicos/
│       ├── core/{common,designsystem,database,datastore}
│       ├── data/             # VehicleRepository, SystemStatusMonitor
│       ├── vehicle/bluetooth # Transporte SPP y escáner
│       └── feature/{splash,shell,dashboard,health,vehicle,sport,performance,diagnostics,
│                    battery,maintenance,trips,honda,obd,settings,developer,pending}
├── core/model/               # Módulo Kotlin puro: modelos y reglas de dominio
├── vehicle/obd/              # Módulo Kotlin puro: protocolo ELM327
├── vehicle/simulator/        # Módulo Kotlin puro: simulador
├── tools/emulador-civic/      # Emulador del Civic para la PC (ELM327 por WiFi/TCP)
└── docs/                     # Arquitectura, decisiones, hardware y capturas
```

Ver [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) y [docs/HARDWARE.md](docs/HARDWARE.md).
