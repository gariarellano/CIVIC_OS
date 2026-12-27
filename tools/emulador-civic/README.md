# Emulador de la computadora del Civic

Un programa para tu PC que se hace pasar por **tu Civic LX 2013 con su escáner ELM327**.
Sirve para probar Civic OS en casa, sin ir al auto.

- Contesta como tu escáner: **ELM327 v2.1** con **ISO 15765-4 CAN 29 bits** (500 kbps).
- Anuncia los **mismos 38 PIDs** de modo 01 que anuncia tu auto (0100, 0120, 0140).
- La computadora del motor sólo contesta si el encabezado es el correcto (18 DB 33 F1 o
  18 DA 0E F1), igual que el auto real. Si la app manda `ATSH 7DF` en 29 bits, contesta
  `NO DATA`, que es justo la falla que tenía la v0.10.0 en la prueba de velocidad.
- Los valores se mueven solos: el motor se calienta, el auto arranca, acelera a 60 y 90 km/h,
  cambia de marcha, frena y se detiene (ciclo de 70 segundos).
- Laboratorio Honda: 2241 y 2242 con lo que ya contestó tu auto, y 2660 (odómetro 260,802 km),
  2662, 2613, 266D y 2240 completos (57 bytes) con los escaneos reales de un Civic 2013 de OBDb.
  Los demás contestan "identificador no soportado".

**Todo lo que sale del emulador es simulado.** La app lo muestra como si fuera OBD2 real porque
eso es lo que se quiere probar; no uses esos números para nada del auto.

## 1. Instalar Python (una sola vez)

1. Baja Python 3 desde <https://www.python.org/downloads/windows/> (cualquier 3.8 o más nuevo).
2. En el instalador marca **"Add python.exe to PATH"** y dale *Install Now*.

No hace falta instalar nada más: el emulador sólo usa lo que trae Python.

## 2. Arrancar el emulador

Doble clic en **`iniciar-emulador.bat`** (en esta misma carpeta). O desde una terminal:

```
cd tools\emulador-civic
python civic_emulador.py
```

La ventana muestra algo así:

```
 Escuchando en el puerto 35000. En Civic OS usa WiFi con:
   192.168.1.73 : 35000   (estéreo o celular en la misma red WiFi)
   10.0.2.2 : 35000   (emulador de Android Studio en esta PC)
```

La primera vez Windows puede preguntar si permites el acceso a la red: marca **Redes privadas** y
acepta. Si no aparece el aviso y el estéreo no conecta, revisa el paso 5.

## 3. Conectar Civic OS

En la app: **OBD2 → Escáner WiFi o emulador en la PC**, escribe la IP y el puerto, y toca
**Conectar**.

- **Estéreo o celular:** tienen que estar en la **misma red WiFi** que la PC. Usa la IP que
  muestra la ventana (por ejemplo `192.168.1.73`) y puerto `35000`.
- **Emulador de Android Studio en la misma PC:** usa `10.0.2.2` y puerto `35000`.

Para regresar al escáner real del auto, elige otra vez tu adaptador Bluetooth o USB en la misma
pantalla.

## 4. Qué probar

1. **Prueba de velocidad (lo que falló en el auto):** Ajustes → Modo técnico → Laboratorio Honda → *Medir 20 s*.
   Con la v0.10.1 deben salir lecturas válidas (alrededor de 20 a 25 por segundo) y 0 % de fallas.
2. Haz primero una consulta del **Laboratorio Honda** (ruta *Motor · DA0E (29 bits)*) y después la
   prueba de velocidad. Antes de la v0.10.1 eso dejaba todo en NO DATA.
3. **Inventario de PIDs:** Datos Honda debe mostrar 38.
4. **Check Engine:** escribe `falla P0420` en la ventana del emulador y lee los códigos en
   Diagnóstico. Para borrarlos desde la app escribe antes `apagado` (con motor encendido la
   computadora rechaza el borrado, como en el auto).

## Comandos de la ventana del emulador

| Escribe | Qué hace |
|---|---|
| `manejo` | Ciclo de manejo: parado, 60 km/h, 90 km/h, frena, parado (70 s) |
| `estacionado` | Motor en ralentí, 0 km/h |
| `apagado` | Llave en ON con el motor apagado |
| `falla P0301` | Enciende el Check Engine con ese código (puedes agregar varios) |
| `borrar` | Borra los códigos |
| `bus11` / `bus29` | Cambia el auto a CAN de 11 o 29 bits (para comparar; aplica al reconectar) |
| `palanca D3` / `palanca auto` | Fija la palanca o la deja automática |
| `aire on` / `aire off` | Prende o apaga el aire acondicionado |
| `estado` | RPM, velocidad, temperatura y peticiones por segundo |
| `detalle` | Muestra cada comando y su respuesta |
| `salir` | Cierra el emulador |

Opciones al arrancar (`python civic_emulador.py --help`): `--puerto`, `--escenario`,
`--falla P0420`, `--bus 11`, `--latencia 35` (ms por respuesta), `--barometrica 78` (para
simular la altura de la CDMX), `--detalle`, `--palanca P`, `--aire`, `--sin-perdidas`.

Como el escáner real, entrega máximo 5 tramas por respuesta y a veces pierde la segunda; `--sin-perdidas` lo
evita. También contesta el módulo de bolsas de aire (53) con un código guardado B0002-13.

## 5. Si el estéreo no conecta

- Revisa que el estéreo y la PC estén en la misma red (no en la de invitados).
- Firewall de Windows: *Configuración → Privacidad y seguridad → Seguridad de Windows →
  Firewall → Permitir una aplicación* y marca **Python** en *Privada*.
- Prueba desde la PC: `Test-NetConnection 127.0.0.1 -Port 35000` en PowerShell debe decir
  `TcpTestSucceeded : True`.
- El registro de comunicación (abajo en la pantalla OBD2) muestra cada comando que manda la app.

## Otras opciones

[ELM327-emulator](https://github.com/Ircama/ELM327-emulator) (Python, `pip install ELM327-emulator`)
es un emulador general muy completo que además puede abrir un puerto COM. Este emulador propio se
hizo porque es más fácil dejarlo idéntico a tu Civic (29 bits, tus 38 PIDs y la regla de los
encabezados) y no necesita instalar nada.

## Prueba automática

`vehicle/obd/src/test/.../CivicEmulatorIntegrationTest.kt` arranca este emulador y conecta la app por
TCP: revisa que detecte 29 bits y 38 PIDs, que `ATSH 7DF` dé NO DATA y que la prueba de velocidad
después de una consulta Honda dé respuestas válidas. Si la PC no tiene Python, la prueba se salta.
