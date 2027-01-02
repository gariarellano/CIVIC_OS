# Diseño de Civic OS

Idea: una cabina de noche con la luz ambiental encendida. En **Confort** es negra con luz roja detrás del auto; en
**Sport** la cabina completa se enciende en rojo Honda y los números pasan a blanco «Championship White».

## Color
| Papel | Confort | Sport |
|---|---|---|
| Fondo | `#08090C` | `#4B0710` |
| Panel | `#14161C` | `#6B0E1A` |
| Panel alto | `#242731` | `#871925` |
| Luz | `#FF1F33` | `#FF4A55` |
| Texto | `#F6F7F9` | `#FFF6EA` |
| Texto secundario | `#ABB1BE` | `#EDB9AF` |
| Acento | `#FF2E3E` | `#FFF1DC` |

El rojo es la luz de la cabina, así que nunca significa falla por sí solo: las alertas van en naranja o ámbar y
siempre con texto. Verde, ámbar y naranja son estados, nunca decoración.

## Profundidad
- `CockpitBackground`: imagen `cabina_fondo` con hexágonos, haces de luz y piso que refleja. Se compone una vez; en
  Inicio va casi a toda intensidad y en las demás pantallas a la mitad.
- Auto de Inicio en tres capas del mismo tamaño: `civic_piso` (aro y reflejos), `civic_hero` (auto con faros apagados) y
  `civic_luces` (faros encendidos, sólo con el motor en marcha).
- `glassPanel`: tarjeta de cristal con luz arriba. La orilla roja (`neon`) es sólo para los paneles de Inicio.

## Tipografía
- Cifras: condensada del sistema, negrita. En Sport se inclinan.
- Texto: la del sistema. Frases normales, sin rótulos en mayúsculas (salvo las etiquetas obligatorias
  «DATOS SIMULADOS» y «DATOS OBSOLETOS»).

## Inicio
```
┌──────────────────────╲  CIVIC OS  ╱──────────────────────┐
│ menú │        arco de RPM                   │  gasolina  │
│      │           64 km/h                    │  (tanque   │
│      │  P R N D  foto del Civic  RPM        │   grande)  │
│      │  motor  transmisión  batería  aire   │            │
│      ├───────────────────┬──────────────────┼────────────┤
│      │ música            │ mapa en vivo     │ favoritos  │
└──────┴───────────────────┴──────────────────┴────────────┘
```
Sport no tiene botón en Inicio: se entra por el menú y ahí la barra superior muestra el interruptor.
Cuando hay un aviso, en Inicio ocupa el lugar del logotipo.

## Reglas
- Un dato que falta sale como N/D. La palanca muestra dónde está la palanca, no la marcha 1–5.
- Lo técnico (PIDs, registro de comunicación, simulador, laboratorio) sólo aparece con Ajustes → Modo técnico.
- Movimiento sólo cuando dice algo: barrido del arco al abrir, aguja, gasolina y el destello al cambiar de modo.
