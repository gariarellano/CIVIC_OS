# Arquitectura y decisiones técnicas

## Capas
```
UI (Compose, feature/*)  →  ViewModels (StateFlow)  →  VehicleRepository
                                                        ├─ VehicleDataSource (interfaz común)
                                                        │   ├─ SimulatedVehicleDataSource  (vehicle:simulator)
                                                        │   └─ ObdVehicleDataSource        (vehicle:obd)
                                                        │        └─ Elm327Connection → ObdTransport
                                                        │                               └─ BluetoothClassicTransport (app)
                                                        ├─ Room (historial DTC, voltaje, anomalías)
                                                        └─ DataStore (preferencias)
```

## Decisiones
1. **Modularización mínima.** Sólo tres módulos Kotlin puros además de `:app`. La lógica crítica
   (protocolo, simulador, reglas) se prueba en la JVM sin emulador. El resto de carpetas de la
   especificación (`core/designsystem`, `feature/*`, etc.) existen como paquetes dentro de `:app`
   y pueden extraerse a módulos cuando crezcan.
2. **Una sola interfaz de datos** (`VehicleDataSource`) para simulador y OBD2 real. La UI no sabe
   de dónde vienen los datos, pero cada `VehicleSnapshot` lleva su `DataSourceType`.
3. **`null` = N/D.** Ningún campo tiene valor por defecto que parezca real.
4. **Cola de comandos** con `Mutex` justo (FIFO): un solo comando en vuelo, orden de llegada.
   Las lecturas Bluetooth consultan `available()` para que `withTimeout` pueda cancelar.
5. **Política de sólo lectura** (`ReadOnlyCommandPolicy`) aplicada dentro de `Elm327Connection`:
   un comando prohibido lanza excepción antes de tocar el transporte.
6. **Consulta por turnos**: cada turno pide las RPM y después una sola cosa: un dato Honda o el dato común más atrasado
   según `StandardSchedule` (la velocidad pasa antes que el resto). Nunca se juntan varios datos lentos.
7. **Datos obsoletos**: si la última actualización tiene más de 5 s se muestra «DATOS OBSOLETOS».
   Al perder la conexión se conservan los últimos valores pero ya no se refresca la marca de tiempo.
8. **Restricción en movimiento**: con datos reales y > 8 km/h se deshabilitan acciones complejas
   (búsqueda Bluetooth). Con el simulador se permite la pantalla de desarrollador.
9. **Carga variable Honda**: `BatteryHealthEvaluator` clasifica 12.3–13.2 V con motor encendido
   como «carga variable», no como falla.
10. **Sin dependencias de gráficas**: gráficas y medidores dibujados con `Canvas`.
11. **Ilustración 2D** del vehículo con `Canvas`; `VehicleVisualRenderer` reserva el punto de
    extensión para un modelo GLB/GLTF.
12. **Pantalla inmersiva y horizontal** (`sensorLandscape`). El filtro HOME para usarse como
    launcher se añadirá en la fase 2.
13. Room con `exportSchema = false` en la v1; se habilitará la exportación de esquemas antes de la
    primera migración.
14. **Emulador del Civic fuera de la app** (`tools/emulador-civic`, Python sin dependencias). Habla
    ELM327 por TCP como un escáner WiFi y respeta la regla real de encabezados de 29 bits (ATSH de 3
    dígitos = 18 00 0x yz, nadie contesta). La app lo alcanza con `WifiTcpTransport`
    (dirección guardada como `tcp:host:puerto`). `CivicEmulatorIntegrationTest` lo arranca y se salta
    si no hay Python.
- v0.12: la navegación se agrupa por lo que busca el conductor (Inicio, Sport, Salud, Viajes, Media, Apps) en
  vez de por módulo técnico. Las rutas viejas `Routes.vehicle(VehicleTab)` se conservan y llevan a la nueva
  sección. El modo CONFORT / SPORT reutiliza la preferencia `sportSoundEnabled` y cambia `primary` del tema
  sólo dentro del shell. El puntaje de salud vive en `core:model` (`HealthScore`) con pruebas JVM.
- v0.13: Confort y Sport son dos paletas completas (`DarkCivicColors` / `SportDarkColors`) que el shell cambia; ya no
  se cambia sólo el acento. `SweepArch` es el único instrumento y lo comparten Inicio, Sport, Salud y la bienvenida.
- v0.13: `technicalMode` (apagado de fábrica) decide qué se ve, no qué se consulta. La fuente de fábrica es el OBD2.
- v0.13: los datos Honda se leen con `HondaLivePoller`, menos seguido en movimiento para no frenar las RPM. Cada dato
  caduca por separado y vuelve a N/D.
- v0.13: el kilometraje se ancla al PID 0131 (`CounterOdometer`). Un cambio del contador sólo se acepta si dos lecturas
  seguidas coinciden.
- v0.13: el mapa se dibuja en el estéreo a partir de líneas (`NavMap`, `MapCamera`), sin mosaicos: así puede girar con los
  nombres derechos, pesa poco y no depende de un servidor. Se quitó osmdroid. Las calles de Michoacán van en
  `assets/michoacan.civmap` (cuadros de 0.03°, `StreetPack`), generado con `tools/mapa/recortar_estado.py`. Fuera del
  estado `StreetRepository` pide a Overpass un cuadro a la vez y lo guarda. No se usa Nominatim porque su política
  desaconseja consultas periódicas desde apps. Los datos son © OpenStreetMap contributors con licencia ODbL: hay que
  mostrar el crédito y compartir los cambios que se hagan a esos datos. Para una versión comercial Overpass necesita un
  servidor propio o contratado: el público es donado y no tiene garantía.
- v0.13: las actualizaciones salen de los Releases públicos de GitHub (`UpdateManager`), sin credenciales en la app. Nunca se
  instala nada solo. Antes de entregar el APK a Android se comprueban SHA-256, paquete, versión y firma. Sin velocidad
  conocida (escáner desconectado) se permite instalar: la app no puede saber si el auto se mueve y Android pide confirmar.
- v0.13: el APK publicado es el de release, firmado con una llave fija fuera del repositorio (`docs/PUBLICAR.md`).
- v0.13: el respaldo (`BackupManager`) es un zip con la base de datos y los ajustes. Al restaurar se revisa y se aparta; se
  aplica en `attachBaseContext`, antes de abrir la base de datos. Room migra los respaldos de versiones anteriores.
- v0.13.1: cada consulta Honda espera hasta 2.2 s y después descansa en proporción a lo que tardó, para no dejar sin turno a
  los datos estándar. Si vence, `Elm327Connection.resync` libera el escáner con un espacio antes del siguiente comando:
  un ELM327 abandona lo que hace si recibe algo antes del `>`. `SlowCloneTransport` reproduce ese comportamiento.
- v0.13.1: detectado CAN 29/500 en automático, se fija con `ATSP7`. El encabezado se prueba en sus dos formas (8 y 6 dígitos).
- v0.13.2: `ReadMode` elige al conectar cómo pedir los datos comunes. Los grupos caben siempre en una sola trama (7 bytes) para no
  depender de las que el escáner pierde, y una respuesta que no coincide exacto se descarta completa.
- v0.13.2: `Elm327Connection.direct` acepta una condición de «ya llegó»: manda un espacio y el ELM327 suelta la espera. Un clon que
  lo ignore termina normal; si le estorba al comando siguiente varias veces, se deja de usar.
