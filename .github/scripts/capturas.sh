#!/usr/bin/env bash
# Instala el APK en el emulador 1280x720 y saca capturas de las pantallas principales.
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
# Funciona con la barra lateral (v0.7) o con el dock (v0.8).
tap "Vehículo"; tap "Datos del Auto"; shot 03-vehiculo
tap "Datos Honda"; shot 04-laboratorio-honda
tap "PIDs de tu auto"; shot 05-lab-pids
tap "Adaptador"; shot 06-lab-adaptador
tap "Herramientas"; shot 07-lab-herramientas
tap "Deportivo"; sleep 2; shot 12-deportivo
tap "Ajustes"; shot 08-ajustes
tap "Apps"; shot 09-apps
tap "Música"; shot 10-musica
tap "Inicio"; sleep 3; shot 11-inicio-otra-vez

adb logcat -d > "$OUT/logcat.txt"
grep -E "FATAL EXCEPTION|AndroidRuntime" -A20 "$OUT/logcat.txt" > "$OUT/errores.txt" || echo "Sin errores fatales" > "$OUT/errores.txt"
cat "$OUT/errores.txt" | head -40
