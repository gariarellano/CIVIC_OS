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
- [x] Mapa integrado (pasó a su propia sección en v0.13)

## Fase 1.6 — Consumo, viajes y datos Honda (hecho)
- [x] Consumo instantáneo y promedio (km/L o mpg) calculado con el MAF
- [x] Registro automático de viajes en Room y autonomía con tu consumo
- [x] Explorador de datos Honda de sólo lectura (servicio 22) y escáner de identificadores
- [x] Cronómetro de 0 a 100 km/h
- [x] Se quitó la sección de neumáticos: el Civic 2013 usa TPMS indirecto (sin sensores de presión)
- [x] Temperatura del ATF (22 2201), palanca, freno y A/C leídos en el auto (ver `docs/HALLAZGOS_HONDA.md`)
- [ ] Buscar la marcha real (1 a 5) y la vida del aceite

## Fase 1.7 — Interfaz comercial (hecho, v0.12)
- [x] Menú de 6 secciones (Inicio, Sport, Salud, Viajes, Media, Apps) y Ajustes
- [x] Interruptor CONFORT / SPORT y Modo Sport como sección propia
- [x] Salud del auto con puntaje de 0 a 100
- [x] Laboratorio Honda y simulador en Ajustes → Modo técnico
- [ ] PIN para el Modo técnico
- [ ] Nombre comercial propio (Civic y Honda son marcas de Honda) y perfiles de vehículo

## Fase 1.8 — Producto final (v0.13)
- [x] Datos Honda en vivo y códigos de las bolsas de aire
- [x] Rediseño completo (`docs/DISENO.md`) y herramientas técnicas detrás de un interruptor
- [x] Kilometraje con el contador del auto
- [x] Mapa con la calle actual (`StreetMatcher`, OpenStreetMap)
- [x] Mapa completo de Michoacán guardado en el estéreo
- [x] Actualizaciones desde la app y respaldo de los datos (probado en el estéreo virtual)
- [ ] Probar la actualización en el estéreo real
- [ ] Confirmar la unidad de la presión del A/C y comparar la temperatura de la transmisión con otro medidor
- [ ] Probar la v0.13 en el estéreo y en el auto

## Fase 2 — Asistente y aplicaciones
- CIVIC AI con comandos locales y Text-to-Speech
- Motor de automatizaciones (eventos → condiciones → acciones)
- Exportación CSV/JSON del historial de viajes; kilometraje calculado ≠ odómetro

## Fase 3 — Navegación, multimedia y telemetría
- Navegación GPS y rutas de viajes (previa autorización)
- Multimedia y controles del volante
- MQTT (Mosquitto), Retrofit/WebSocket hacia servidor propio en Proxmox (PHP 8, MariaDB, Docker, HTTPS)

## Fase 4 — Hardware e investigación
- CAN Bus en modo escucha, puertas y luces
- Dashcam, cámaras 360°, modo centinela, sensores de estacionamiento
- Iluminación ambiental con ESP32
- Gemelo digital 3D (GLB/GLTF) mediante `VehicleVisualRenderer`
- App complementaria para teléfono, integración con Home Assistant
