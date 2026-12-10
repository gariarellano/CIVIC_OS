# Roadmap de Civic OS

## Fase 1 — MVP (actual)
- [x] Proyecto Android compilable (Gradle Kotlin DSL, catálogo de versiones)
- [x] Pantalla de bienvenida animada
- [x] Dashboard horizontal: barra superior, panel del vehículo (40 %), área dinámica (60 %), barra inferior
- [x] Navegación entre módulos
- [x] Simulador de datos vehiculares + pantalla de desarrollador
- [x] Velocidad, RPM, temperatura del motor, voltaje, combustible, autonomía estimada
- [x] Pantalla TPMS (simulada)
- [x] Pantalla de diagnóstico (DTC, datos en vivo, gráfica, historial, anomalías)
- [x] Monitoreo de batería (historial 24 h, mín./máx., carga variable Honda)
- [x] Configuración de unidades, tema y fuente de datos (DataStore)
- [x] Pantalla de conexión Bluetooth OBD2 (permisos, emparejados, búsqueda, registro)
- [x] Protocolo ELM327 inicial (cola, tiempos de espera, errores, PIDs soportados, reconexión)
- [x] Pruebas unitarias del procesamiento de respuestas OBD2
- [ ] Validación en el estéreo real (RAM, almacenamiento, resolución, densidad, Android)
- [ ] Validación con el Civic 2013 y un ELM327 real

## Fase 1.5 — Diseño y launcher (hecho)
- [x] Diseño negro/rojo con la foto real, dock de apps, launcher HOME, cajón de apps, "Ahora suena"
- [ ] Mapa integrado en la tarjeta de navegación (requiere proveedor de mapas)

## Fase 2 — Asistente y aplicaciones
- CIVIC AI con comandos locales y Text-to-Speech
- Motor de automatizaciones (eventos → condiciones → acciones)
- Historial de viajes (Room) con exportación CSV/JSON; kilometraje calculado ≠ odómetro

## Fase 3 — Navegación, multimedia y telemetría
- Navegación GPS y rutas de viajes (previa autorización)
- Multimedia y controles del volante
- MQTT (Mosquitto), Retrofit/WebSocket hacia servidor propio en Proxmox (PHP 8, MariaDB, Docker, HTTPS)

## Fase 4 — Hardware e investigación
- TPMS real (sensores Honda vía diagnóstico, receptor 315 MHz, BLE, USB)
- PIDs propietarios Honda (modo 22) — requiere investigación
- CAN Bus en modo escucha, puertas y luces
- Dashcam, cámaras 360°, modo centinela, sensores de estacionamiento
- Iluminación ambiental con ESP32
- Gemelo digital 3D (GLB/GLTF) mediante `VehicleVisualRenderer`
- App complementaria para teléfono, integración con Home Assistant
