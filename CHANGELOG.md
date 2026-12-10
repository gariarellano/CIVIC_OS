# Changelog

## [0.2.0] — 2026-12-10
### Añadido
- Nuevo diseño negro/rojo inspirado en la referencia del usuario: barra superior con marca CIVIC OS,
  menú lateral con botones grandes, foto real del Civic recortada (sin fondo ni letreros) con reflejo,
  indicadores de velocidad y RPM, tarjetas de autonomía, combustible, temperatura y voltaje,
  tarjeta TPMS (N/D con datos reales) y acceso a navegación.
- Lienzo de diseño fijo 1280×720 escalado a la pantalla real (misma proporción en cualquier densidad);
  tipografía y áreas táctiles más grandes para usarse manejando.
- Civic OS como launcher (HOME/DEFAULT) y cajón con todas las apps instaladas.
- Dock: Android Auto y CarPlay abren la app de proyección del estéreo (detección automática y selector
  que se recuerda; mantener presionado para cambiar), Maps, Waze, YouTube, Netflix, OBD2 y Cámara.
- "Ahora suena" con controles (MediaSession vía acceso a notificaciones).
### Cambiado
- Navegación principal: menú lateral (Inicio, Vehículo, Navegación, Música, Apps, Ajustes) en lugar de la barra inferior.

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
