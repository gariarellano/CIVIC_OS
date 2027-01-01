#!/usr/bin/env bash
# Instala el APK en el emulador 1280x720 y saca capturas de las pantallas principales.
# Con el argumento "simulador" arranca con el simulador encendido (sólo en el APK de prueba,
# porque hay que escribir los ajustes de la app antes de abrirla).
set -u
OUT=capturas
mkdir -p "$OUT"
adb wait-for-device
adb shell wm size 1280x720
adb shell wm density 160
adb shell settings put system screen_off_timeout 1800000
# Evita el aviso de Android "Viewing full screen" en las capturas.
adb shell settings put secure immersive_mode_confirmations confirmed
adb install -r -g apk/*.apk
# Escribe los ajustes de la app: pares clave=valor (texto, o "si" para un interruptor).
ajustes() {
  python3 - "$@" > ajustes.pb <<'PY'
import sys
def field(n, b): return bytes([n << 3 | 2, len(b)]) + b
text = lambda v: field(5, v.encode())
yes = b"\x08\x01"
prefs = {k: yes if v == "si" else text(v) for k, v in (a.split("=") for a in sys.argv[1:])}
sys.stdout.buffer.write(b"".join(field(1, field(1, k.encode()) + field(2, v)) for k, v in prefs.items()))
PY
  adb push ajustes.pb /data/local/tmp/ajustes.pb
  adb shell "run-as com.civicos.app mkdir -p files/datastore && run-as com.civicos.app cp /data/local/tmp/ajustes.pb files/datastore/civic_os_preferences.preferences_pb"
}
if [ "${1:-}" = simulador ]; then ajustes data_source=SIMULATOR technical_mode=si; fi
# GPS de mentira: un auto que va por el centro de Morelia, para que el mapa tenga qué mostrar.
manejar() {
  local i=0
  while true; do
    adb emu geo fix "$(awk -v i=$i 'BEGIN { printf "%.6f", -101.2010 + (i % 120) * 0.000100 }')" "$(awk -v i=$i 'BEGIN { printf "%.6f", 19.7023 + (i % 120) * 0.000004 }')" 1900 8 20 >/dev/null 2>&1
    i=$((i + 1)); sleep 1
  done
}
manejar &
MANEJAR=$!
trap 'kill $MANEJAR 2>/dev/null' EXIT
adb logcat -c
adb shell monkey -p com.civicos.app -c android.intent.category.LAUNCHER 1
sleep 12

shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "captura $1"; }

# Toca el elemento cuyo texto o descripción sea exactamente $1 (vía uiautomator).
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  b=$(python3 - "$1" <<'PY'
import re, sys
t = sys.argv[1]
s = open("ui.xml", encoding="utf-8").read()
for node in re.findall(r"<node [^>]*>", s):
    if f'text="{t}"' in node or f'content-desc="{t}"' in node:
        m = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        x1, y1, x2, y2 = map(int, m.groups())
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  if [ -n "$b" ]; then adb shell input tap $b; echo "toque '$1' en $b"; else echo "NO se encontró '$1'"; fi
  sleep 4
}

tap "Got it"
shot 01-inicio
sleep 10
shot 02-inicio-10s
tap "Salud"; shot 03-salud
tap "Códigos y datos"; shot 04-codigos
tap "Sport"; sleep 2; shot 05-sport
# Ya en la sección, el primer "Sport" es el interruptor de la barra.
tap "Sport"; shot 05b-sport-encendido
tap "Inicio"; sleep 3; shot 05c-inicio-sport
tap "Sport"; tap "Confort"
tap "Viajes"; shot 06-viajes
tap "Mapa"; sleep 3; shot 06b-mapa
tap "Media"; shot 07-media
tap "Apps"; shot 08-apps
tap "Ajustes"; shot 09-ajustes
tap "Inicio"; sleep 3; shot 10-inicio-otra-vez
if [ "${1:-}" = simulador ]; then
  abrir() { adb shell am force-stop com.civicos.app; ajustes "$@"; adb shell monkey -p com.civicos.app -c android.intent.category.LAUNCHER 1; sleep 16; }
  abrir data_source=SIMULATOR technical_mode=si theme_mode=LIGHT; shot 11-inicio-dia
  abrir technical_mode=si; shot 12-sin-escaner
fi

adb logcat -d > "$OUT/logcat.txt"
grep -E "FATAL EXCEPTION" -A20 "$OUT/logcat.txt" > "$OUT/errores.txt" || echo "Sin errores fatales" > "$OUT/errores.txt"
cat "$OUT/errores.txt" | head -40
