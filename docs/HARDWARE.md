# Hardware y limitaciones conocidas

## Estéreo Android (pendiente de verificar)
Especificaciones **anunciadas**: 6 GB RAM, 128 GB, 1280×720. Muchos estéreos genéricos anuncian
valores mayores a los reales. Antes de depender de ellos, verifique con una app como *CPU-Z* o con:

```bash
adb shell getprop ro.build.version.release   # versión de Android
adb shell wm size; adb shell wm density       # resolución y densidad reales
adb shell cat /proc/meminfo | head -1         # RAM real
adb shell df -h /data                          # almacenamiento real
```

Con densidad 240 dpi, 1280×720 px equivale a 853×480 dp: la interfaz usa pesos y
desplazamiento vertical para adaptarse.

## ELM327
- Muchos clones «v1.5» son v2.1 con firmware recortado; algunos fallan con `ATAT1` o multitrama.
- La frecuencia real ronda 5–15 consultas/s; por eso el voltaje mínimo de arranque puede no capturarse.
- `ATRV` mide el voltaje en el pin 16 del conector (puede diferir unas décimas del borne).
- Desconecte o apague el adaptador si el auto quedará estacionado varios días (consumo parásito).

## Honda Civic 2013 (EE. UU.)
- OBD2 sobre CAN (ISO 15765-4, 11 bits, 500 kbps) — se detecta automáticamente.
- La posición de la palanca, puertas, luces y TPMS **no** están en los PIDs estándar: se muestran N/D
  con datos reales hasta investigar PIDs propietarios (modo 22) o el bus CAN en modo escucha.
- El TPMS del Civic 2013 es indirecto (compara la velocidad de las ruedas con el ABS y se calibra en el
  i-MID): no hay sensores de presión, así que no hay presiones que leer. Civic OS ya no muestra llantas.
- Datos Honda (pestaña "Datos Honda"): se consultan con el servicio 0x22 (ReadDataByIdentifier, sólo
  lectura). Con "Motor y transmisión" se envía `ATSH7E0` antes de la consulta y `ATSH7DF` después,
  dentro de la misma reserva de la cola de comandos. El identificador 2201 (ATF, A−40 °C) viene de
  VCMTUNER y está confirmado en Honda recientes, no en el Civic 2013.
- El consumo se calcula con el MAF (PID 10) suponiendo mezcla 14.7:1; si el auto no reporta el PID 10,
  el consumo queda en N/D.
- Sistema de carga variable (ELD): 12.4–13.2 V con motor encendido puede ser normal.
