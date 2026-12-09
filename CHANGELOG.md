# Changelog

## [0.1.0-mvp] — 2026-12-09
### Añadido
- Estructura del proyecto: `app`, `core:model`, `vehicle:obd`, `vehicle:simulator`.
- Protocolo ELM327: parser de respuestas, PIDs 0104/0105/0106/0107/010B/010C/010D/010F/0110/0111/012F/0142/015C,
  PIDs soportados, estado MIL (0101), voltaje ATRV, DTC almacenados/pendientes/permanentes (03/07/0A)
  incluyendo multitrama CAN, detección de errores, cola FIFO con tiempos de espera, registro de comunicación,
  reconexión con espera creciente y política de sólo lectura.
- Transporte Bluetooth Classic (SPP) y escáner con permisos por versión de Android.
- Simulador con motor, aceleración, frenado, transmisión, temperaturas, voltaje, combustible,
  neumáticos, puertas, sobrecalentamiento, batería baja y DTC.
- UI Compose: bienvenida animada, dashboard, diagnóstico, batería, TPMS, conexión OBD2,
  configuración, desarrollador y pantallas de módulos pendientes.
- Persistencia: DataStore (preferencias) y Room (historial DTC, voltaje, anomalías).
- 48 pruebas unitarias JVM.
