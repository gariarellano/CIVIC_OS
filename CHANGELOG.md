# Changelog

## [0.17.0] — 2027-01-02
### Cambiado
- Inicio: imagen nueva del Civic, con el aro de luz y los reflejos en el piso. Los faros se encienden al arrancar el motor.
- Fondo nuevo en toda la app: hexágonos encendidos, haces de luz y piso que refleja. Se adapta a Confort, Sport y de día.
- El camino de luz bajo el auto sólo aparece cuando el auto se mueve.

## [0.16.0] — 2026-12-30
### Cambiado
- Inicio: el mapa en vivo reemplaza a la tarjeta del viaje. Muestra la calle donde vas y al tocarlo se abre en grande. El viaje
  sigue completo en Viajes.
- Los avisos de Inicio (alertas, servicios, escáner sin conectar) salen arriba, en la placa del logotipo.

## [0.15.0] — 2026-12-30
### Cambiado
- Las RPM van primero: se piden un turno sí y uno no, y entre ellas va una sola cosa más. La gasolina, las temperaturas y los
  voltajes ya no se piden todos juntos cada 8 vueltas, que era lo que congelaba la aguja.
- Cada dato tiene su frecuencia (velocidad 0.5 s, temperatura del motor 10 s, voltaje 15 s, gasolina 60 s...). Con un escáner
  lento se estiran, menos las RPM. El descanso total del escáner es el mismo, repartido entre los turnos.
- Si se pierde un dato lento se repite a los 5 s, sin esperar su turno normal.
### Añadido
- Modo técnico: lecturas de RPM por segundo.
### Pendiente
- Medirlo en el auto. En simulación las RPM pasan de 0.8 a 2 lecturas por segundo; a cambio, acelerador y aire del motor llegan
  cada 3 a 5 s y la carga más espaciada (antes, cada 1.2 s). No se sabe si reduce los «DATOS OBSOLETOS».

## [0.14.0] — 2026-12-27
### Cambiado
- Interfaz nueva con fondo futurista: cabina negra con luz roja detrás del auto, malla de hexágonos y un piso en
  perspectiva, como las primeras versiones. Las tarjetas son de cristal, con volumen y orilla encendida.
- Inicio: la velocidad y el Civic van al centro del arco, con la palanca a la izquierda y las RPM a la derecha.
- La barra superior lleva el logotipo CIVIC OS en una placa iluminada.
- Los avisos de Inicio salen en la tarjeta del viaje, sin tapar el tablero.
### Añadido
- Inicio: tarjeta del viaje con los kilómetros recorridos y el rendimiento promedio.
### Eliminado
- El botón grande de Sport y el interruptor Confort / Sport de Inicio. El modo se enciende en la sección Sport.

## [0.13.3] — 2026-12-27
### Corregido
- Más «DATOS OBSOLETOS» con la 0.13.2, reportado en el auto. Los atajos de lectura de esa versión quedan apagados y la app vuelve
  a hablarle al escáner como en la 0.13.1: un dato por consulta, sin cortar respuestas y con descansos. PENDIENTE confirmarlo en
  el auto y saber cuál de los atajos lo causaba.
- Si el escáner no contesta un dato Honda, la app espera 5 s antes de pedir otro, para no atrasar RPM y velocidad.
### Añadido
- Modo técnico: cuántas veces salieron datos obsoletos, la pausa más larga y la causa.

## [0.13.2] — 2026-12-26
### Mejorado
- Lectura más rápida: la app ya no vacía la entrada antes de cada comando ni descansa entre vueltas que ya tardaron, y los
  datos comunes se piden juntos y sin esperar a más computadoras si el escáner lo aguanta. Se mide al conectar y, si empieza
  a fallar, regresa sola a pedir uno por uno.
- Datos Honda: se corta la espera en cuanto llega la parte que se usa, se repite de inmediato si se perdió y se pide primero lo
  más atrasado. Varias consultas comparten la preparación del escáner.
- Laboratorio: en lugar de «incompleta» dice si llegó el dato que se buscaba, muestra las señales que sí llegaron y repite solo.
### Añadido
- Laboratorio → Adaptador → «Medir mi escáner»: compara formas de leer en el auto. PENDIENTE correrlo en el Civic.
- Modo técnico: datos por segundo, tiempo promedio y en cuántas respuestas llegó el dato buscado.

## [0.13.1] — 2026-12-26
### Corregido
- Palanca, transmisión y aire acondicionado siempre en N/D. La app cortaba cada consulta Honda a 1 s y el escáner puede
  tardar más; además abandonaba el dato hasta la siguiente conexión y descartaba tramas buenas si el escáner terminaba
  con un aviso. Confirmado en el auto.
- «DATOS OBSOLETOS» a ratos: los datos Honda se piden de uno en uno y con descansos, el protocolo encontrado queda fijo y,
  si el escáner se atora, se libera antes de mandarle otra cosa.
- Inicio: el 1 del arco ya no queda pegado a la velocidad ni el 7 encima del auto.
### Añadido
- Modo técnico → Escáner OBD2: cuántas consultas Honda contestó el auto, cuánto tardaron y la respuesta tal como llegó.

## [0.13.0] — 2026-12-26
### Añadido
- Datos reales de tu Civic: posición de la palanca (P, R, N, D, D3, 2 y 1), freno, aire acondicionado y
  temperatura del aceite de la transmisión.
- Códigos de las bolsas de aire. Dicen si la falla está presente o sólo guardada, bajan el puntaje de salud y
  no se confunden con el Check Engine. Si el módulo no contesta se avisa, nunca dice «sin códigos».
- Kilometraje que avanza solo: capturas una vez el del tablero y se le suma el contador del auto, aunque la app
  esté apagada. Si el contador se reinicia te lo pide otra vez.
- Mapa: tu ubicación y el nombre de la calle en letra grande. El auto siempre ve al frente y el mapa gira debajo, en
  perspectiva y con tu calle iluminada. Michoacán viene completo dentro de la app y funciona sin internet; fuera del
  estado las calles se bajan de OpenStreetMap y se guardan. Sin servicios de Google ni cuenta. No da rutas.
- Inicio: al abrir, un barrido de luz dibuja el auto, el arco se enciende y el tanque se llena. Las líneas bajo el auto
  corren a la velocidad real y se detienen contigo.
- Ajustes → Modo técnico: un interruptor que muestra u oculta el simulador, el Laboratorio Honda, el registro de
  comunicación y los datos de investigación.
- Actualizaciones: Civic OS avisa cuando hay una versión nueva, la descarga y la instala desde Ajustes con el auto parado.
  Antes comprueba que el archivo sea el publicado y que tenga la misma firma.
- Respaldo: guarda viajes, mantenimiento, kilometraje, historial y ajustes en un archivo, y los restaura.
### Cambiado
- Todos los APK llevan la misma firma. Para pasar de una versión anterior hay que desinstalar una última vez, y eso borra
  los datos de la app.
- Diseño nuevo. Un arco de RPM cruza la pantalla, la gasolina es un tanque completo y Sport cambia la luz de toda
  la cabina a rojo. Criterios en `docs/DISENO.md`.
- La app nueva empieza esperando el escáner, ya no con el simulador. Al apagar el Modo técnico se deja el simulador.
- Códigos, batería, viajes y conexión hablan en palabras normales, sin números de PID ni siglas.
### Corregido
- La temperatura de la transmisión se leía del byte equivocado y de un módulo que no contesta.
- El escáner pierde partes de las respuestas largas: ahora se aprovecha lo que sí llegó.

## [0.12.1] — 2026-12-21
### Cambiado
- Inicio: la tarjeta del mapa se cambió por la gasolina en grande, con el tanque que se llena y se mueve,
  el % gigante, los litros que hay y los que faltan, y la autonomía. Se pone en rojo y late en reserva.
  Maps y Waze siguen en Favoritos.
- Estado del auto muestra la temperatura de admisión en lugar de la autonomía (ya sale en la gasolina).

## [0.12.0] — 2026-12-21
### Cambiado (nueva interfaz)
- Menú lateral compacto con seis secciones: Inicio, Sport, Salud, Viajes, Media y Apps, y Ajustes al fondo.
  Desaparece "Vehículo" con sus siete pestañas.
- Barra superior más delgada con el interruptor CONFORT / SPORT siempre visible. SPORT enciende el sonido del
  turbo simulado y pinta el acento de rojo; CONFORT lo apaga y lo deja en azul.
- Una sola etiqueta de fuente de datos: con el simulador ya no salen "SIM" y "DATOS SIMULADOS" al mismo tiempo.
- Se quitó el dock inferior (más pantalla útil). Sus accesos pasan a la tarjeta Favoritos de Inicio; mantén
  presionado uno para cambiar su app.
- Inicio: luces de cambio bajo el tablero, tarjeta Modo Sport, estado del auto (autonomía, motor, batería),
  música y mapa.
- Sport: turbo y sonido, y el cronómetro de 0 a 100 en la misma sección.
- Salud del auto: resumen con puntaje de 0 a 100 (alertas, códigos que reporta la ECU, sistema de carga y
  mantenimiento) y pestañas de códigos y datos, batería y mantenimiento. Sin fuente de datos sale N/D.
- Viajes tiene su propia sección.
- El Laboratorio Honda y el simulador pasan a Ajustes → Modo técnico.

## [0.11.0] — 2026-12-20
### Añadido
- Emulador de la computadora del Civic para la PC (`tools/emulador-civic`): se hace pasar por tu ELM327 v2.1
  con CAN de 29 bits y los mismos 38 PIDs, con valores que se mueven solos (calentamiento, ciclo de manejo,
  cambios de marcha). Sólo necesita Python. Instrucciones para Windows en su README.
- Conexión por WiFi (TCP) en OBD2 → «Escáner WiFi o emulador en la PC». Sirve para los ELM327 WiFi
  (192.168.0.10:35000) y para el emulador.
- El emulador ya trae lo de la v0.10.3: acepta el control de flujo (ATFCSH/ATFCSD/ATFCSM) y contesta los bloques
  Honda largos (2660, 2662, 2613, 266D y 2240, 57 bytes en varias tramas) con los escaneos reales de un Civic 2013
  de OBDb. El odómetro de ejemplo sale en 260,802 km.
- Prueba automática que conecta la app al emulador: confirma que con 7DF en 29 bits todo da NO DATA (la falla
  de la v0.10.0) y que con la v0.10.1 la prueba de velocidad después de una consulta Honda da lecturas válidas.

## [0.10.3] — 2026-12-19
### Corregido
- Laboratorio Honda: las respuestas de tu Civic llegaban cortadas a 24 bytes (los escaneos reales de un
  Civic 2013 en OBDb traen 54). Comparando byte por byte, al escáner se le perdía la primera trama
  consecutiva y las cuatro últimas.
  - Las consultas por DA0E/DA1D ahora piden las tramas con encabezado (ATH1) y Civic OS arma el mensaje
    ISO-TP él mismo: ve el largo real y qué tramas faltan. Si falta alguna, sale "incompleta" en vez de
    un valor corto.
  - Se configura el control de flujo con 20 ms entre tramas y más tiempo de espera, para que un escáner
    lento no pierda tramas. Si el clon no conoce esos comandos, se sigue igual.
  - El reporte ahora incluye las líneas crudas que mandó el escáner en cada consulta.
- Catálogo con las definiciones 2012–2015 de OBDb, probado contra escaneos reales de un Civic 2013 (el
  odómetro de ejemplo da 260,802 km). Nuevos: presión del A/C (2613), mezcla en % (266D), distancia desde
  cambio de batería (2240), clutch del A/C y trabajo del VTC. Se quitaron 2666 y 2203, que no existen en el 2013.

## [0.10.2] — 2026-12-19
### Corregido
- Laboratorio Honda, con lo que se vio en tu video: tu Civic contesta por DA0E (29 bits), pero sus bloques
  llegan de 24 bytes y las definiciones de OBDb esperan más (el odómetro espera 48). Ahora la tarjeta lo avisa
  y no muestra números que vienen de otra generación.
- Todos los valores Honda salen en ámbar con "sin confirmar" hasta compararlos con el tablero.
- En un auto de 29 bits ya no se intenta la ruta 7E0 (salía "necesita CAN de 11 bits" como error).
- La etiqueta "Documentado 2012–2013" cambió a "Documentado (comunidad)".

## [0.10.1] — 2026-12-19
### Corregido
- Tu Civic habla CAN de 29 bits. Después de una consulta del Laboratorio Honda, el escáner se regresaba al
  encabezado 7DF, que sólo sirve en 11 bits, y desde ahí todo contestaba NO DATA (la prueba de velocidad dio
  143 pedidas y 0 válidas). Ahora regresa al encabezado normal del bus: DB33F1 en 29 bits y 7DF en 11 bits.
- La prueba de velocidad pone el encabezado normal antes de empezar.
- Si en tres vueltas seguidas ningún PID contesta, el sondeo normal regresa solo al encabezado correcto.
- En un bus de 29 bits ya no se manda un encabezado de 11 bits.

## [0.10.0] — 2026-12-17
### Añadido
- Modo Deportivo (Vehículo → Deportivo): turbo simulado con las RPM y el acelerador reales del OBD2.
  - Manómetro de 270° con vacío en azul y presión en rojo, RPM, acelerador, pico y blow-offs.
  - Silbido que sube con la carga del turbo y blow-off ("pssh") al soltar el acelerador con presión.
  - Suena encima de la música sin pausarla, con interruptor y volumen propios, y presión máxima de 6, 9 o 14 psi.
  - Puedes cargar tus propios sonidos (mp3, wav, ogg) para el silbido y el blow-off.
- Todo es sólo sonido y está marcado como SIMULADO: el motor no cambia y no se escribe nada al auto.

## [0.9.0] — 2026-12-17
### Cambiado
- Se regresó a la interfaz de la v0.7 (barra lateral, gasolina con ola, velocímetro y RPM redondos con la
  foto de tu Civic), que es la que más te gustó. El estilo HUD de la v0.8 se quitó.
### Añadido
- Laboratorio Honda (Vehículo → Datos Honda), en dos paneles: a la izquierda el estado del escáner, el
  resumen (probadas, responden, señales), las secciones y los botones Probar y Reporte; a la derecha el
  contenido de cada sección.
- Señales Honda: 15 consultas del motor y la transmisión (odómetro interno, tiempo desde el arranque,
  alternador, mezcla aire/gasolina, golpeteo, fallas de encendido por cilindro, marcha y más), cada una con
  su nivel de evidencia: "Responde en tu Civic", "Documentado 2012–2013", "Sin descifrar" o "Experimental".
  Ningún valor se da por bueno hasta que coincida con el tablero.
- Rutas Honda de 11 bits (7E0) y de 29 bits (DA0E motor, DA1D transmisión experimental). Después de cada
  consulta de 29 bits el escáner se regresa a su configuración normal.
- PIDs de tu auto: inventario de los PIDs estándar que reporta tu Civic, con su nombre.
- Adaptador: versión y protocolo que reporta el escáner y prueba de velocidad de 20 s (lecturas por
  segundo, respuesta típica y lenta, fallas).
- Reporte copiable con todos los resultados para compartirlo.
- Definiciones adaptadas de OBDb Honda-Civic (licencia CC BY-SA 4.0), con crédito en la pantalla.
### Seguridad
- Todo sigue siendo sólo lectura: la lista de comandos permitidos sólo agrega los de cambio de ruta
  (ATCP18, ATSHDA0EF1/DA1DF1, ATCRA). Las consultas se detienen solas si el auto se mueve.

## [0.8.0] — 2026-12-15
### Cambiado
- Lavado de cara completo con estilo HUD negro y rojo neón: fondo con halo rojo y rejilla, tarjetas con
  borde rojo brillante (sin desenfoque, para no cargar la GPU del estéreo).
- Barra superior nueva: botones de Inicio y Apps, letrero CIVIC OS al centro, iconos de Bluetooth,
  Wi-Fi y GPS, voltaje de la batería y reloj grande. Se quitó la barra lateral.
- Inicio nuevo: reloj, fecha y temperatura exterior (sólo si el auto la reporta; si no, N/D) arriba del
  mapa en tiempo real; velocímetro de 0 a 220 con la velocidad en grande y la foto de tu Civic;
  barra de temperatura del motor (C–H) y de gasolina (E–F) por segmentos con %, autonomía y litros que
  faltan; fila con ODO (el kilometraje que capturaste), cambio y TRIP A (viaje en curso); tarjeta de música
  y tarjeta de datos OBD2 (RPM, temperatura del motor, consumo promedio), marcada si es simulada o vieja.
- Dock de 7 botones grandes: Navegación, Música, Teléfono, Android Auto, CarPlay, Datos del Auto y
  Ajustes. YouTube, Netflix, Waze, Cámara y OBD2 siguen en Apps.
- Franja inferior con el estado del escáner OBD2 (punto verde/ámbar/rojo) y avisos.
- La tarjeta de gasolina con ola se reemplazó por la barra por segmentos del diseño nuevo.
- No se usan logotipos de Honda: los letreros son texto.

## [0.7.0] — 2026-12-11
### Añadido
- Mapa en tiempo real en la tarjeta de Navegación: te sigue con una flecha azul que gira según tu rumbo,
  se acerca en calles lentas y se aleja en carretera (zoom según la velocidad del GPS), y las letras de
  las calles se ven más grandes. Si el GPS no manda rumbo o velocidad se calculan entre posiciones reales.
  Sin internet sigue funcionando en las zonas que ya se vieron o con mapas .mbtiles.
- Tarjeta de gasolina: muestra los litros que hay y los que faltan para llenar (estimado con el tanque
  elegido en Ajustes).
- Datos Honda: prueba de la palanca. Lee cada segundo los identificadores que respondió tu Civic (22 2241 y
  22 2242) y, al capturar P, R, N y D con el auto detenido, muestra qué byte cambia con la palanca.
  Todavía no se muestra la marcha en el tablero hasta confirmarla.
- Datos Honda: si la respuesta de la ECU llega cortada (mensajes largos como 22 2201), se muestra lo que
  llegó y se sugiere consultar al motor y transmisión (7E0), en lugar de "Respuesta no reconocida".
- Escáner OBD2 por USB (ELM327 con chip FTDI, CH340, PL2303 o CP210x). Al conectarlo, Android ofrece
  abrir Civic OS y queda elegido solo; también se puede elegir en Ajustes > Conexión OBD2. La velocidad
  del puerto se detecta sola. Sigue siendo sólo lectura.
- Abrir Civic OS al encender el estéreo: al terminar de arrancar y al prender la pantalla con la llave.
  En Ajustes se puede elegir Civic OS como pantalla de inicio y dar el permiso «Mostrar sobre otras apps»
  que Android pide para abrirse solo.

## [0.6.0] — 2026-12-11
### Añadido
- Mantenimiento sencillo (Vehículo > Mantenimiento): cambio de aceite (5,000 km o 6 meses), afinación con
  filtros y bujías (20,000 km), frenos y llantas (10,000 km) y anticongelante (40,000 km o 2 años),
  cada uno con barra de verde a rojo.
- Kilometraje: se captura el del tablero y se le suman los km de los viajes reales con el OBD2.
  Se corrige en Ajustes o en Mantenimiento. Los viajes del simulador no suman km.
- Botón "Hecho" que guarda fecha y km; historial de servicios.
- Aviso al arrancar el motor sólo cuando un servicio ya toca, y tarjeta del próximo servicio en Inicio.
- El aviso del aceite se adelanta (75 % del intervalo) con muchos viajes cortos o minutos con el motor
  arriba de 105 °C, medidos sólo con datos reales.
### Cambiado
- Tarjeta de gasolina tipo tanque: la tarjeta se llena de líquido de abajo hacia arriba hasta el nivel real,
  al instante, con olas en la superficie, burbujas, color según el nivel y marco que late en reserva.
  Respeta el interruptor de animaciones.
- Legibilidad en 1280×720: gráfica de voltaje promediada y en azul, textos pequeños más grandes, textos
  que se partían en Consumo y viajes, aviso de seguridad del OBD2 actualizado, "atrás" en Conexión OBD2 y
  Simulador regresa a Ajustes, y el diálogo "Hecho" se desplaza con el teclado abierto.
- Tamaño del tanque en Ajustes > Auto (47 L por defecto) para los litros aproximados y la autonomía.
- Base de datos versión 3 (migración sin pérdida de viajes ni historial).

## [0.5.0] — 2026-12-11
### Añadido
- Lector de fallas en español: 95 códigos con "qué significa", causas, prioridad y recomendación,
  incluidos códigos propios de Honda (VTEC, VTC, ELD, EVAP). Los códigos sin descripción exacta muestran
  su grupo según SAE J2012.
- Foto del momento de la falla (freeze frame, modo 02).
- Borrado de códigos (modo 04) a petición del usuario: diálogo con advertencias (monitores de emisiones,
  foto de la falla, permanentes), sólo con el auto detenido y el motor apagado; queda en el registro.
- Mapa de OpenStreetMap (osmdroid) en la tarjeta de navegación con posición GPS. Guarda los mosaicos que
  ves para usarlos sin internet y acepta archivos `.mbtiles` en `Android/data/com.civicos.app/files/maps`.
- Temperatura exterior en la barra superior desde el PID 0146, sólo si la ECU lo reporta como soportado.
  Si no lo soporta no se muestra (no se usa la temperatura de admisión en su lugar).
### Cambiado
- Los faros se encienden al detectar el arranque (también al reconectar el OBD2) y la presentación se
  repite cuando el estéreo despierta de la pantalla apagada.

## [0.4.0] — 2026-12-11
### Añadido
- Animaciones ligeras (se apagan en Ajustes > Apariencia > Animaciones):
  faros y calaveras que se encienden con destello al arrancar el motor; resplandor bajo el auto que
  "respira" más rápido con las RPM; brillo que cruza la carrocería cada ~7 s; el auto entra deslizándose
  al abrir la app; barrido de agujas al máximo y regreso; agujas con interpolación suave y punta brillante;
  zona roja que pulsa arriba de 6000 rpm; transiciones entre pestañas y pantallas; alertas que parpadean en
  rojo (sobrecalentamiento y batería); números que cuentan hacia arriba al aparecer.
- Diseñadas para el GPU del RK3326: sólo redibujan Canvas o capas (~30 fps para la respiración).

## [0.3.0] — 2026-12-10
### Añadido
- Consumo instantáneo y promedio del viaje (km/L, o mpg con millas) calculado con el sensor MAF; tarjeta
  de consumo en el inicio. El MAF pasa al ciclo rápido de sondeo.
- Viajes: detección automática de inicio y fin, distancia, combustible, ralentí y velocidad máxima, historial
  en Room (migración 1→2 sin perder datos) y autonomía con tu consumo real después de 20 km.
- Datos Honda (experimental, sólo lectura): servicio 0x22 con encabezado 7E0 opcional que se restaura a 7DF,
  temperatura del ATF candidata (22 2201, sin confirmar en el Civic 2013) y escáner de 256 identificadores.
  Sólo con el adaptador real; con el simulador no se inventan datos.
- Cronómetro de 0 a 100 km/h (o 0 a 60 mph) con interpolación y precisión estimada.
- Política de sólo lectura: permite `22xxxx` (un identificador) y `ATSH` sólo para 7DF y 7E0–7E7.
### Quitado
- Tarjeta y pestaña de neumáticos: el Civic 2013 usa TPMS indirecto basado en el ABS y no reporta presiones.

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
