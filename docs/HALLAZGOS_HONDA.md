# Datos propios de Honda confirmados en el Civic 2013

Leídos el 26 de diciembre de 2026 con el ELM327 v2.1 (clon) del auto. CAN de 29 bits a 500 kbps. Todo es
lectura: servicio 22 al motor (módulo 0E) y servicio 19 a las bolsas de aire (módulo 53).

Los índices de byte empiezan en 0 y se cuentan después de `62` y los dos bytes del identificador.

| Dato | Identificador | Cómo se lee | Certeza |
|---|---|---|---|
| Palanca | 2221 | bytes 13/15: P 80/00, R 40/00, N 20/00, D 10/00, D3 00/20, 2 00/10, 1 00/08 | Confirmado moviendo la palanca |
| Freno | 2221 | byte 25, máscara 0x40 | Confirmado con el auto detenido |
| Aire acondicionado | 2610 | byte 32: 00 apagado, 03 encendido | Confirmado; falta saber si es el botón o el compresor |
| Presión del A/C | 2613 | bytes 15 y 16 (alto, bajo) | Sube con el A/C (741 a 1351). La unidad, kPa, está **sin confirmar** |
| Temperatura de la transmisión | 2201 | byte 26 menos 40, en °C | Subió de 30 a 54 al calentar. Falta compararla con otro medidor |
| Bolsas de aire | módulo 53, `1902FF` | código, terminación y estado | Contestó B0002-13, guardado y sin fallar en ese momento |
| Km desde que se borraron los códigos | 0131 (estándar) | dos bytes, en km | Contestó 142 km |

## Lo que todavía no se sabe
- **La marcha real (1 a 5).** No se ha encontrado. La app muestra la posición de la palanca y nada más.

## Cosas del escáner
- El clon entrega como máximo 5 tramas por respuesta y seguido pierde la 21. Por eso los datos se arman con el
  número de secuencia de cada trama (`IsoTpFrames.assembleSparse`) y se usan sólo los bytes que sí llegaron.
- La trama 25, donde viene el A/C, sólo llega cuando se perdió la 21. El A/C puede tardar en aparecer.
- Una lectura de bolsas de aire incompleta o sin respuesta nunca se muestra como «sin códigos».

## Kilometraje
El usuario captura una vez los km del tablero y la app les suma lo que avance el contador 0131, que la
computadora lleva aunque Civic OS esté apagado. Si el contador baja (borrado de códigos o cambio de batería) se
conserva el último kilometraje conocido y se pide capturarlo otra vez. Es aproximado: cuenta de km en km.

## Tiempo de respuesta (v0.13.1)
- En la laptop un bloque Honda tardó unos 800 ms, contra unos 100 ms de un dato estándar. En el estéreo no se ha medido.
- La 0.13.0 esperaba 1 s: en simulación, con bloques de 1.1 s o más, palanca, transmisión y A/C quedan siempre en N/D, que es
  lo que se vio en el auto. Con la 0.13.1, en el auto
  (2026-12-26, motor encendido, detenido) ya llegan palanca, freno, transmisión, A/C y presión. PENDIENTE: medir cuánto tardan
  (Modo técnico → Escáner OBD2 → «Datos Honda») y confirmar que ya no salgan «DATOS OBSOLETOS».
