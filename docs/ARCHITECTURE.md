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
6. **Consulta en dos velocidades**: RPM/velocidad/acelerador/carga cada ciclo (250 ms por defecto);
   temperaturas, combustible, voltaje, MAF, ajustes, 0101 y ATRV cada 8 ciclos.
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
- v0.13: la calle actual se calcula en el estéreo (`StreetMatcher`) con las calles de un cuadro de 1.3 km bajado una vez
  de Overpass y guardado. No se usa Nominatim porque su política desaconseja consultas periódicas desde apps, y así
  tampoco sale la posición exacta del auto. Para una versión comercial hacen falta servidores propios o contratados:
  los de OpenStreetMap son donados y no tienen garantía.
