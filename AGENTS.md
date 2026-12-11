# AGENTS.md — Reglas del proyecto Civic OS

## Seguridad (no negociable)
- OBD2 es **sólo lectura**. Todo comando pasa por `ReadOnlyCommandPolicy`. Nunca enviar
  modo 08 ni servicios UDS de escritura/rutinas (2E, 2F, 31, 3B, 27, 10...).
- Única excepción (pedida por el usuario en v0.5): el modo 04 (borrar DTC) sólo por
  `Elm327Connection.clearTroubleCodes`, nunca automático, con diálogo de confirmación, auto
  detenido y motor apagado. La política sigue bloqueando `04` para cualquier otro camino.
- CAN Bus sólo en modo escucha durante la investigación. No controlar dirección, frenos,
  aceleración ni transmisión. No desactivar sistemas de seguridad.
- No interferir con la cámara de reversa original ni reemplazar los testigos del tablero.
- Nunca guardar claves privadas de APIs dentro del APK.

## Datos
- **Nunca inventar valores.** Un dato no disponible es `null` y se muestra como `N/D`.
- No asumir que un PID es compatible: consultar 0100/0120/0140 primero.
- Todo dato conserva su `DataSourceType`; los simulados se etiquetan siempre como
  «DATOS SIMULADOS» y se guardan con `simulated = true`.
- Datos sin actualizar por más de 5 s se marcan como «DATOS OBSOLETOS».
- Un DTC no es un diagnóstico definitivo: mostrar siempre el aviso de `DtcCatalog.DISCLAIMER`.
- 12.4–13.2 V con motor encendido es carga variable normal en Honda, no una falla.

## Código
- Kotlin, Jetpack Compose, Material 3 personalizado, MVVM + Clean Architecture, Hilt,
  Coroutines/StateFlow, Room, DataStore.
- Identificadores en inglés; textos de interfaz en **español de México**.
- La lógica de protocolo, simulador y dominio vive en módulos Kotlin puros
  (`core:model`, `vehicle:obd`, `vehicle:simulator`) con pruebas JVM.
- La UI sólo conoce `VehicleRepository` / `VehicleDataSource`, nunca el hardware.
- Evitar dependencias innecesarias. Versiones en `gradle/libs.versions.toml`.

## Flujo de trabajo
- Compilar después de cada cambio importante y ejecutar las pruebas.
- No reportar resultados de compilación o pruebas que no se ejecutaron.
- Funciones que requieren hardware o investigación se marcan como PENDIENTE, nunca como operativas.
- Registrar cambios en `CHANGELOG.md` y decisiones en `docs/ARCHITECTURE.md`.
- No implementar todas las fases a la vez; seguir `ROADMAP.md`.
