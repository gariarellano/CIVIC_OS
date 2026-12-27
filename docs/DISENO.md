# Diseño de Civic OS

Idea: el tablero del Civic 2013 cambia la luz ambiental según cómo se maneja. Civic OS hace lo mismo con
toda la pantalla. En **Confort** es una cabina azul de noche; en **Sport** la cabina completa se enciende en
rojo Honda y los números pasan a blanco «Championship White». Ese cambio es el único gesto fuerte; lo demás es
callado.

## Color
| Papel | Confort | Sport |
|---|---|---|
| Fondo | `#0F2238` | `#4B0710` |
| Panel | `#17314E` | `#6B0E1A` |
| Panel alto | `#214264` | `#871925` |
| Texto | `#F2F6FA` | `#FFF6EA` |
| Texto secundario | `#A9C0D6` | `#EDB9AF` |
| Acento | `#5CB8FF` | `#FFF1DC` |

El rojo `#D9152A` sólo aparece en Confort como invitación a entrar a Sport. Verde, ámbar y coral son estados,
nunca decoración.

## Tipografía
- Cifras: condensada del sistema, negrita. En Sport se inclinan.
- Texto: la del sistema. Frases normales, sin rótulos en mayúsculas (salvo las etiquetas obligatorias
  «DATOS SIMULADOS» y «DATOS OBSOLETOS»).

## Inicio
```
┌──────┬───────────────────────────────────────┬────────────┐
│ menú │      arco de RPM (como el S2000)      │  gasolina  │
│      │   64 km/h          foto del Civic     │  (tanque   │
│      │   P R N D D3 2 1                      │   grande)  │
│      │   motor  transmisión  batería  A/C    │            │
│      ├───────────────────┬───────────────────┼────────────┤
│      │ música            │ Sport             │ favoritos  │
└──────┴───────────────────┴───────────────────┴────────────┘
```

## Reglas
- Un dato que falta sale como N/D. La palanca muestra dónde está la palanca, no la marcha 1–5.
- Lo técnico (PIDs, registro de comunicación, simulador, laboratorio) sólo aparece con Ajustes → Modo técnico.
- Movimiento sólo cuando dice algo: barrido del arco al abrir, aguja, gasolina y el destello al cambiar de modo.
