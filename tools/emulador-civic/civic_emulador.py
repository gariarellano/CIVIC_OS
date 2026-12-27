#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Emulador de la computadora del Civic LX 2013 detrás de un escáner ELM327 v2.1.

Sirve para probar Civic OS sin ir al auto. Abre un puerto TCP (igual que los
escáneres ELM327 WiFi) y contesta como lo hace el Civic de Garibaldi:

- ELM327 v2.1, protocolo ISO 15765-4 CAN 29 bits a 500 kbps (ATDPN = A7).
- Los mismos 38 PIDs de modo 01 que anuncia el auto real.
- La computadora del motor sólo contesta si el encabezado es el correcto:
  18 DB 33 F1 (funcional) o 18 DA 0E F1 (directo al motor). Con ATSH 7DF en
  un bus de 29 bits el ELM327 real manda 18 00 07 DF y nadie contesta: aquí
  pasa lo mismo (NO DATA). Ese fue el error de la v0.10.0.
- Valores que cambian solos: el motor se calienta, el auto arranca, acelera,
  cambia de marcha, frena y se detiene en un ciclo de unos 70 segundos.

Sólo usa la biblioteca estándar de Python 3.8 o más nuevo. No necesita pip.

Uso rápido:
    python civic_emulador.py                # puerto 35000, auto en ciclo de manejo
    python civic_emulador.py --escenario estacionado
    python civic_emulador.py --falla P0420  # con Check Engine encendido

Mientras corre puedes escribir en la ventana: manejo, estacionado, apagado,
falla P0301, borrar, bus11, bus29, detalle, ayuda, salir.

Todo lo que sale de aquí es SIMULADO. No representa lecturas reales del auto.
"""

import argparse
import math
import random
import select
import socket
import socketserver
import sys
import threading
import time

ELM_VERSION = "ELM327 v2.1"
# Protocolo del auto: 7 = ISO 15765-4 CAN 29 bits 500 kbps. Con --bus 11 es 6.
PROTOCOL_NAMES = {
    "1": "SAE J1850 PWM", "2": "SAE J1850 VPW", "3": "ISO 9141-2", "4": "ISO 14230-4 (KWP 5BAUD)",
    "5": "ISO 14230-4 (KWP FAST)", "6": "ISO 15765-4 (CAN 11/500)", "7": "ISO 15765-4 (CAN 29/500)",
    "8": "ISO 15765-4 (CAN 11/250)", "9": "ISO 15765-4 (CAN 29/250)", "A": "SAE J1939 (CAN 29/250)",
    "B": "USER1 CAN (11/125)", "C": "USER2 CAN (11/50)",
}

# Los 38 PIDs de modo 01 que anuncia el Civic (fotos de «PIDs estándar que anuncia tu Civic»).
CIVIC_PIDS = [
    0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13, 0x15,
    0x1C, 0x1F, 0x21, 0x2C, 0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x32, 0x33, 0x34, 0x3C,
    0x41, 0x42, 0x43, 0x44, 0x45, 0x47, 0x49, 0x4A, 0x4C, 0x51,
]

# Direcciones en 29 bits (la herramienta es F1). El motor de Honda es 0E y la transmisión 1D.
ECM, TCM, SRS, TESTER = 0x0E, 0x1D, 0x53, 0xF1
FUNCTIONAL_29 = 0x18DB33F1
# En 11 bits (sólo con --bus 11): 7DF funcional, 7E0 motor, respuesta 7E8.
FUNCTIONAL_11, ECM_11_REQ, ECM_11_RESP = 0x7DF, 0x7E0, 0x7E8

def _hex(text):
    return list(bytes.fromhex(text))


# Bloques Honda (servicio 0x22). 2241 y 2242: lo que tu Civic ya contestó en el Laboratorio Honda.
# 2660, 2662, 2613, 266D y 2240: escaneos reales de un Civic 2013 publicados en OBDb
# (github.com/OBDb/Honda-Civic, CC BY-SA 4.0), los mismos que usan las pruebas de la app.
HONDA_DIDS = {
    ECM: {
        0x2241: [0x01, 0x00, 0x00],
        0x2242: [0x00, 0x00, 0x00],
        0x2660: _hex("801FFFF3F7F3000000000000000000000000000B111E0001000400404083000101B1000008E2053C05A00003FAC2003200080000019E"),
        0x2662: _hex("2F0030017F84000000007D89061A00000000000000000000010100000028282800000000007F004942014E01061F0000000000420000"),
        0x2613: _hex("FFE0000000F00086007F4EBE02ED28010D0000000000000000000000000000000000000000000000000000000000FF61000000000000"),
        0x266D: _hex("FF0000E50000705B132E00D9000000000000000000000000000000000000118588000071009A00000000000000000000000000000000"),
        0x2240: _hex("FFFFFC008000000100000000FFFF2868BBB3326576FD0000000000000000000000000000"),
    },
    TCM: {},
}

# Datos vivos del Civic (26 de diciembre de 2026). Largos y bytes según docs/HALLAZGOS_HONDA.md.
LEVER = {"P": (0x80, 0x00), "R": (0x40, 0x00), "N": (0x20, 0x00), "D": (0x10, 0x00),
         "D3": (0x00, 0x20), "2": (0x00, 0x10), "1": (0x00, 0x08)}
# El escáner real entrega como máximo 5 tramas por respuesta y a veces pierde la 21.
MAX_FRAMES = 5
LOSE_FIRST_CF = 0.35

VIN = "EMULADORCIVIC2013"  # 17 caracteres, claramente falso.


def supported_bitmap(base, pids):
    """4 bytes de PIDs soportados para el bloque base (0x00, 0x20, 0x40...)."""
    bits = 0
    for p in pids:
        if base < p <= base + 0x20:
            bits |= 1 << (32 - (p - base))
    return [(bits >> 24) & 0xFF, (bits >> 16) & 0xFF, (bits >> 8) & 0xFF, bits & 0xFF]


def encode_dtc(code):
    """'P0420' -> (0x04, 0x20)."""
    code = code.strip().upper()
    system = "PCBU".index(code[0])
    value = int(code[1:], 16)
    return ((system << 6) | (value >> 8)) & 0xFF, value & 0xFF


class Civic:
    """Modelo sencillo del motor R18 1.8 con transmisión automática de 5 velocidades."""

    GEAR_RATIOS = [2.666, 1.534, 1.022, 0.721, 0.525]
    FINAL_DRIVE = 4.44
    TIRE_CIRCUMFERENCE_M = 1.97  # 205/55 R16

    def __init__(self, scenario="manejo", ambient_c=24.0, baro_kpa=101):
        self.lock = threading.Lock()
        self.scenario = scenario
        self.ambient = ambient_c
        self.baro = baro_kpa
        self.start_time = time.monotonic()
        self.engine_start = time.monotonic()
        self.coolant = ambient_c
        self.speed = 0.0
        self.rpm = 0.0
        self.throttle = 0.0
        self.gear = 1
        self.fuel_level = 63.0
        self.distance_since_clear = 1874.0
        self.warmups = 41
        self.dtcs = []
        self.mil_distance = 0.0
        self.freeze = None
        self.o2_phase = 0.0
        self.last = time.monotonic()
        self.cat_temp = ambient_c
        self.atf = ambient_c
        self.lever = None          # None = automática según el escenario
        self.ac = False
        self.ac_pressure = 741.0
        self.airbag = [(0x80, 0x02, 0x13, 0x08)]  # B0002-13 guardado, como en el auto

    # --- simulación -------------------------------------------------------
    def set_scenario(self, scenario):
        with self.lock:
            if scenario != "apagado" and self.scenario == "apagado":
                self.engine_start = time.monotonic()
            self.scenario = scenario
            self.start_time = time.monotonic()

    def set_fault(self, code):
        with self.lock:
            if code not in self.dtcs:
                self.dtcs.append(code)
            if self.freeze is None:
                self.freeze = dict(code=code, coolant=self.coolant, rpm=self.rpm, speed=self.speed,
                                   load=self._load(), throttle=self.throttle)

    def clear_faults(self):
        with self.lock:
            self.dtcs = []
            self.freeze = None
            self.mil_distance = 0.0
            self.distance_since_clear = 0.0
            self.warmups = 0

    @property
    def running(self):
        return self.scenario != "apagado"

    def _target_speed(self, t):
        """Ciclo de manejo de 70 s: parado, acelera a 60, sigue a 60, sube a 90, frena, parado."""
        t = t % 70.0
        if t < 8:
            return 0.0
        if t < 20:
            return (t - 8) / 12.0 * 60.0
        if t < 32:
            return 60.0 + 3.0 * math.sin(t)
        if t < 42:
            return 60.0 + (t - 32) / 10.0 * 30.0
        if t < 52:
            return 90.0 + 2.0 * math.sin(t * 0.7)
        if t < 62:
            return 90.0 - (t - 52) / 10.0 * 90.0
        return 0.0

    def update(self):
        with self.lock:
            now = time.monotonic()
            dt = min(now - self.last, 1.0)
            self.last = now
            self.atf += ((82.0 if self.running else self.ambient) - self.atf) * dt / 200.0
            self.ac_pressure += ((1351.0 if self.ac and self.running else 741.0) - self.ac_pressure) * min(1.0, dt / 5.0)
            if not self.running:
                self.rpm = 0.0
                self.speed = 0.0
                self.throttle = 0.0
                self.coolant += (self.ambient - self.coolant) * dt / 900.0
                self.cat_temp += (self.ambient - self.cat_temp) * dt / 300.0
                return
            # Calentamiento: de ambiente a 90 °C en unos 6 minutos.
            self.coolant += (90.0 - self.coolant) * dt / 120.0
            self.cat_temp += (420.0 + self.rpm / 12.0 - self.cat_temp) * dt / 60.0
            target = self._target_speed(now - self.start_time) if self.scenario == "manejo" else 0.0
            accel = target - self.speed
            self.speed = max(0.0, self.speed + max(-12.0, min(8.0, accel)) * dt)
            # Cambios de la automática por velocidad.
            for gear, limit in ((1, 18), (2, 35), (3, 55), (4, 75), (5, 999)):
                if self.speed < limit:
                    self.gear = gear
                    break
            idle = 750.0 + max(0.0, 60.0 - self.coolant) * 6.0  # ralentí alto en frío
            if self.speed < 3:
                wheel_rpm = 0.0
            else:
                wheel_rpm = (self.speed / 3.6) / self.TIRE_CIRCUMFERENCE_M * 60.0
            engine_rpm = wheel_rpm * self.GEAR_RATIOS[self.gear - 1] * self.FINAL_DRIVE
            if accel > 1.0:
                self.throttle = min(70.0, 15.0 + accel * 4.0)
                engine_rpm *= 1.08  # el convertidor de par patina un poco al acelerar
            elif accel < -1.0:
                self.throttle = 0.0
            else:
                self.throttle = 0.0 if self.speed < 3 else 9.0 + self.speed / 15.0
            target_rpm = max(idle, engine_rpm)
            self.rpm += (target_rpm - self.rpm) * min(1.0, dt * 5.0)
            self.rpm += random.uniform(-8, 8)
            km = self.speed * dt / 3600.0
            self.distance_since_clear += km
            if self.dtcs:
                self.mil_distance += km
            self.fuel_level = max(5.0, self.fuel_level - km * 0.15)
            self.o2_phase += dt * 6.0

    def _load(self):
        if not self.running:
            return 0.0
        return max(14.0, min(95.0, 18.0 + self.throttle * 0.9 + (self.rpm - 750) / 120.0))

    # --- respuestas OBD ---------------------------------------------------
    def mode01(self, pid):
        """Bytes de datos (sin 41 ni el PID) o None si el auto no soporta el PID."""
        with self.lock:
            if pid in (0x00, 0x20, 0x40, 0x60, 0x80, 0xA0, 0xC0):
                pids = CIVIC_PIDS + [0x20, 0x40]
                if not any(pid < p <= pid + 0x20 for p in pids):
                    return None
                return supported_bitmap(pid, pids)
            if pid not in CIVIC_PIDS:
                return None
            run = self.running
            load = self._load()
            rpm = self.rpm
            warm = self.coolant > 70
            maf = (rpm * load / 100.0 * 1.8 / 2.0 / 60.0 * 1.18 * (self.baro / 101.0)) if run else 0.0
            map_kpa = int(min(self.baro, 22 + load * 0.8)) if run else self.baro
            stft = int(128 + random.uniform(-6, 6)) if (run and warm) else 128
            o2_v = 0.45 + 0.4 * math.sin(self.o2_phase) if run else 0.0
            secs = int(time.monotonic() - self.engine_start) if run else 0
            n_dtc = len(self.dtcs)
            if pid == 0x01:
                a = (0x80 if n_dtc else 0x00) | min(n_dtc, 0x7F)
                return [a, 0x07, 0x65, 0x00]
            if pid == 0x03:
                return [0x02 if (run and warm) else 0x01 if run else 0x00, 0x00]
            if pid == 0x04:
                return [int(load * 255 / 100)]
            if pid == 0x05:
                return [int(self.coolant + 40)]
            if pid == 0x06:
                return [stft]
            if pid == 0x07:
                return [131]  # +2.3 %
            if pid == 0x0B:
                return [map_kpa]
            if pid == 0x0C:
                v = int(rpm * 4)
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x0D:
                return [int(self.speed)]
            if pid == 0x0E:
                adv = 12.0 + min(20.0, rpm / 250.0) if run else 0.0
                return [int((adv + 64) * 2)]
            if pid == 0x0F:
                return [int(self.ambient + (8 if run else 0) + 40)]
            if pid == 0x10:
                v = int(maf * 100)
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x11:
                return [int((self.throttle * 0.82 + 12) * 255 / 100)]
            if pid == 0x13:
                return [0x03]  # banco 1: sensor 1 y sensor 2
            if pid == 0x15:
                v = 0.65 + 0.05 * math.sin(self.o2_phase / 7) if (run and warm) else 0.1
                return [int(v * 200), 0xFF]
            if pid == 0x1C:
                return [0x01]  # OBD-II (CARB)
            if pid == 0x1F:
                return [(secs >> 8) & 0xFF, secs & 0xFF]
            if pid == 0x21:
                d = int(self.mil_distance)
                return [(d >> 8) & 0xFF, d & 0xFF]
            if pid == 0x2C:
                return [0x00]
            if pid == 0x2D:
                return [0x80]
            if pid == 0x2E:
                return [int((18 if (run and warm and self.speed > 20) else 0) * 255 / 100)]
            if pid == 0x2F:
                return [int(self.fuel_level * 255 / 100)]
            if pid == 0x30:
                return [min(self.warmups, 255)]
            if pid == 0x31:
                d = int(self.distance_since_clear)
                return [(d >> 8) & 0xFF, d & 0xFF]
            if pid == 0x32:
                v = int(-120 * 4) & 0xFFFF
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x33:
                return [self.baro]
            if pid == 0x34:
                lam = 1.0 + 0.02 * math.sin(self.o2_phase) if run else 1.0
                lv = int(lam * 32768)
                cur = int((128 + (0.02 * math.sin(self.o2_phase) if run else 0)) * 256)
                return [(lv >> 8) & 0xFF, lv & 0xFF, (cur >> 8) & 0xFF, cur & 0xFF]
            if pid == 0x3C:
                v = int((self.cat_temp + 40) * 10)
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x41:
                return [0x00, 0x07, 0x65, 0x04]
            if pid == 0x42:
                v = int((14.2 + random.uniform(-0.15, 0.15) if run else 12.45) * 1000)
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x43:
                v = int(load * 0.9 * 255 / 100)
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x44:
                v = int((1.0 if warm or not run else 1.08) * 32768)
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x45:
                return [int(self.throttle * 0.9 * 255 / 100)]
            if pid == 0x47:
                return [int((self.throttle * 0.82 + 12) * 255 / 100)]
            if pid == 0x49:
                return [int((self.throttle + 15) * 255 / 100)]
            if pid == 0x4A:
                return [int((self.throttle / 2 + 7.5) * 255 / 100)]
            if pid == 0x4C:
                return [int(self.throttle * 255 / 100)]
            if pid == 0x51:
                return [0x01]  # gasolina
            return None

    def adapter_voltage(self):
        with self.lock:
            return 14.2 + random.uniform(-0.1, 0.1) if self.running else 12.4 + random.uniform(-0.05, 0.05)

    def honda_live(self, did):
        """Bloques Honda que cambian: palanca y freno, A/C, presión del A/C y transmisión."""
        with self.lock:
            if did == 0x2221:
                data = [0x00] * 36
                pos = self.lever or ("D" if self.scenario == "manejo" else "P")
                data[13], data[15] = LEVER[pos]
                data[5] = data[13]
                braking = self.scenario == "manejo" and self.throttle == 0.0
                data[25] = 0x40 if braking else 0x00
                return data
            if did == 0x2610:
                data = [0x00] * 54
                data[11] = int(self.coolant + 40)
                data[32] = 0x03 if self.ac and self.running else 0x00
                return data
            if did == 0x2613:
                data = list(HONDA_DIDS[ECM][0x2613])
                p = int(self.ac_pressure)
                data[15], data[16] = p >> 8, p & 0xFF
                return data
            if did == 0x2201:
                data = [0xFF] * 36
                data[26] = int(self.atf + 40)
                return data
            return None

    def dtc_bytes(self):
        with self.lock:
            out = [len(self.dtcs)]
            for c in self.dtcs:
                out += list(encode_dtc(c))
            return out

    def freeze_frame(self, pid):
        with self.lock:
            f = self.freeze
            if pid == 0x02:
                return list(encode_dtc(f["code"])) if f else [0x00, 0x00]
            if f is None:
                return None
            if pid == 0x05:
                return [int(f["coolant"] + 40)]
            if pid == 0x0C:
                v = int(f["rpm"] * 4)
                return [(v >> 8) & 0xFF, v & 0xFF]
            if pid == 0x0D:
                return [int(f["speed"])]
            if pid == 0x04:
                return [int(f["load"] * 255 / 100)]
            if pid == 0x11:
                return [int((f["throttle"] * 0.82 + 12) * 255 / 100)]
            if pid in (0x06, 0x07):
                return [128]
            if pid == 0x0B:
                return [35]
            if pid == 0x0F:
                return [int(self.ambient + 48)]
            return None


class Elm327:
    """Estado de un ELM327 v2.1 y la lógica de encabezados CAN."""

    def __init__(self, car, bus_bits=29, latency_ms=35, verbose=False, lossy=True):
        self.car = car
        self.lossy = lossy
        self.bus_bits = bus_bits
        self.latency_ms = latency_ms
        self.honda_ms = 0
        self.verbose = verbose
        self.reset()

    @property
    def car_protocol(self):
        return "7" if self.bus_bits == 29 else "6"

    def reset(self):
        self.echo = True
        self.linefeeds = False
        self.spaces = True
        self.headers = False
        self.protocol = "0"        # 0 = automático
        self.detected = None       # protocolo encontrado en modo automático
        self.header = None         # None = encabezado por omisión del protocolo
        self.priority = 0x18       # ATCP
        self.receive_filter = None  # ATCRA
        self.last_command = ""

    # --- utilidades -------------------------------------------------------
    @property
    def nl(self):
        return "\r\n" if self.linefeeds else "\r"

    def fmt(self, data):
        sep = " " if self.spaces else ""
        return sep.join("%02X" % b for b in data)

    def active_protocol(self):
        if self.protocol == "0":
            return self.detected
        return self.protocol

    def request_id(self, proto):
        """Identificador CAN que el ELM327 pondría en la trama según ATSH/ATCP."""
        if proto in ("7", "9"):
            if self.header is None:
                return FUNCTIONAL_29
            h = self.header
            if len(h) == 8:
                return int(h, 16) & 0x1FFFFFFF
            # ATSH xyz equivale a ATSH 00 0x yz; los 24 bits bajos se completan con la prioridad (ATCP).
            return ((self.priority & 0x1F) << 24) | int(h, 16)
        if self.header is None:
            return FUNCTIONAL_11
        return int(self.header, 16) & 0x7FF

    # --- comandos ---------------------------------------------------------
    def handle(self, raw):
        cmd = raw.strip().upper().replace(" ", "")
        if cmd == "":
            cmd = self.last_command
        else:
            self.last_command = cmd
        if cmd.startswith("AT"):
            body = self.at(cmd[2:])
        elif cmd and all(c in "0123456789ABCDEF" for c in cmd):
            if cmd.startswith("22") and self.honda_ms:
                pass  # La espera la hace honda_block.
            elif self.latency_ms:
                # Con el número de respuestas al final no espera a más computadoras.
                time.sleep((0.4 if len(cmd) % 2 else 1.0) * max(0.0, random.gauss(self.latency_ms, self.latency_ms * 0.2)) / 1000.0)
            body = self.obd(cmd)
        else:
            body = "?"
        out = (raw.strip() + self.nl if self.echo else "") + body + self.nl + self.nl + ">"
        if self.verbose:
            print("  %-12s -> %s" % (raw.strip(), body.replace("\r", " | ").replace("\n", "")))
        return out

    def at(self, a):
        if a == "Z" or a == "WS":
            self.reset()
            if a == "Z":
                time.sleep(0.4)
            return self.nl + ELM_VERSION
        if a == "D":
            keep = self.protocol
            self.reset()
            self.protocol = keep
            return "OK"
        if a == "I":
            return ELM_VERSION
        if a == "@1":
            return "OBDII to RS232 Interpreter (emulador Civic OS)"
        if a in ("E0", "E1"):
            self.echo = a == "E1"
            return "OK"
        if a in ("L0", "L1"):
            self.linefeeds = a == "L1"
            return "OK"
        if a in ("S0", "S1"):
            self.spaces = a == "S1"
            return "OK"
        if a in ("H0", "H1"):
            self.headers = a == "H1"
            return "OK"
        if a.startswith("FCSH") or a.startswith("FCSD") or a.startswith("FCSM"):
            # Control de flujo ISO-TP (v0.10.3 pide 20 ms entre tramas): se acepta y no cambia nada aquí.
            return "OK"
        if a in ("AT0", "AT1", "AT2", "M0", "M1", "CAF1", "CAF0", "PC", "R1", "R0") or (a.startswith("ST") and len(a) == 4):
            return "OK"
        if a.startswith("SP") or a.startswith("TP"):
            p = a[2:].lstrip("A") or "0"
            if p not in PROTOCOL_NAMES and p != "0":
                return "?"
            self.protocol = p
            self.detected = None
            return "OK"
        if a == "DPN":
            p = self.active_protocol()
            if p is None:
                return "A0" if self.protocol == "0" else self.protocol
            return ("A" + p) if self.protocol == "0" else p
        if a == "DP":
            p = self.active_protocol()
            if p is None:
                return "AUTO"
            return ("AUTO, " if self.protocol == "0" else "") + PROTOCOL_NAMES[p]
        if a == "RV":
            return "%.1fV" % self.car.adapter_voltage()
        if a.startswith("SH"):
            h = a[2:]
            if len(h) not in (3, 6, 8) or any(c not in "0123456789ABCDEF" for c in h):
                return "?"
            self.header = h
            return "OK"
        if a.startswith("CP"):
            v = a[2:]
            if len(v) != 2:
                return "?"
            self.priority = int(v, 16)
            return "OK"
        if a.startswith("CRA"):
            v = a[3:]
            if v == "":
                self.receive_filter = None
                return "OK"
            if len(v) not in (3, 8):
                return "?"
            self.receive_filter = v
            return "OK"
        return "?"

    def obd(self, cmd):
        # Un dígito extra al final (p. ej. 010C1) es el número de respuestas esperadas.
        if len(cmd) % 2 == 1:
            cmd = cmd[:-1]
        if len(cmd) < 2:
            return "?"
        searching = ""
        proto = self.active_protocol()
        if proto is None:
            # Modo automático: el ELM327 prueba protocolos hasta encontrar el del auto.
            searching = "SEARCHING..." + self.nl
            time.sleep(0.6)
            self.detected = self.car_protocol
            proto = self.detected
        if proto in ("1", "2", "3", "4", "5"):
            return searching + "BUS INIT: ...ERROR" if proto in ("3", "4", "5") else searching + "NO DATA"
        if proto in ("A", "B", "C"):
            return searching + "NO DATA"
        car_bits = 29 if self.car_protocol == "7" else 11
        proto_bits = 29 if proto in ("7", "9") else 11
        if proto_bits != car_bits:
            # Tramas de otro formato: ninguna computadora las escucha.
            return searching + "NO DATA"
        if proto in ("8", "9"):
            # Velocidad equivocada (250 kbps contra 500 del auto).
            return searching + "CAN ERROR"
        request = [int(cmd[i:i + 2], 16) for i in range(0, len(cmd), 2)]
        targets = self.targets(self.request_id(proto))
        lines = []
        for ecu in targets:
            payload = self.ecu_answer(ecu, request)
            if payload is None:
                continue
            resp_id = self.response_id(ecu)
            if not self.passes_filter(resp_id):
                continue
            lines += self.frames(resp_id, payload)
        if not lines:
            return searching + "NO DATA"
        return searching + self.nl.join(lines)

    def targets(self, can_id):
        if self.bus_bits == 29:
            if can_id == FUNCTIONAL_29:
                return [ECM]
            if (can_id >> 16) == 0x18DA and (can_id & 0xFF) == TESTER:
                ecu = (can_id >> 8) & 0xFF
                return [ecu] if ecu in (ECM, TCM, SRS) else []
            return []
        if can_id == FUNCTIONAL_11:
            return [ECM]
        if can_id == ECM_11_REQ:
            return [ECM]
        return []

    def response_id(self, ecu):
        if self.bus_bits == 29:
            return 0x18DA0000 | (TESTER << 8) | ecu
        return ECM_11_RESP if ecu == ECM else 0x7E9

    def passes_filter(self, resp_id):
        f = self.receive_filter
        if f is None:
            return True
        return int(f, 16) == resp_id

    def ecu_answer(self, ecu, req):
        """Respuesta (bytes del servicio) de una computadora, o None si no contesta."""
        mode = req[0]
        if ecu == SRS:
            if req == [0x19, 0x02, 0xFF]:
                return [0x59, 0x02, 0xFF] + [b for dtc in self.car.airbag for b in dtc]
            return [0x7F, mode, 0x11]
        if ecu == TCM:
            if mode == 0x22 and len(req) == 3:
                did = (req[1] << 8) | req[2]
                data = HONDA_DIDS[TCM].get(did)
                return [0x62, req[1], req[2]] + data if data else [0x7F, 0x22, 0x31]
            return None
        if mode == 0x01 and len(req) >= 2:
            out = [0x41]
            for pid in req[1:7]:
                data = self.car.mode01(pid)
                if data is not None:
                    out += [pid] + data
            return out if len(out) > 1 else None
        if mode == 0x02 and len(req) >= 2:
            data = self.car.freeze_frame(req[1])
            if data is None:
                return None
            frame = req[2] if len(req) > 2 else 0
            return [0x42, req[1], frame] + data
        if mode in (0x03, 0x07, 0x0A) and len(req) == 1:
            dtcs = self.car.dtc_bytes() if mode == 0x03 else [0]
            return [mode + 0x40] + dtcs
        if mode == 0x04 and len(req) == 1:
            if self.car.running:
                return [0x7F, 0x04, 0x22]  # condiciones no correctas: motor encendido
            self.car.clear_faults()
            return [0x44]
        if mode == 0x09 and len(req) == 2:
            if req[1] == 0x00:
                return [0x49, 0x00, 0x54, 0x40, 0x00, 0x00]  # 02, 04, 06, 0A
            if req[1] == 0x02:
                return [0x49, 0x02, 0x01] + [ord(c) for c in VIN]
            if req[1] == 0x04:
                return [0x49, 0x04, 0x01] + [ord(c) for c in "EMULADOR-CIVIC\0\0"]
            if req[1] == 0x0A:
                return [0x49, 0x0A, 0x01] + [ord(c) for c in "ECM-EngineControl\0\0\0"]
            return None
        if mode == 0x22 and len(req) == 3:
            did = (req[1] << 8) | req[2]
            data = self.car.honda_live(did) or HONDA_DIDS[ECM].get(did)
            return [0x62, req[1], req[2]] + data if data else [0x7F, 0x22, 0x31]
        return [0x7F, mode, 0x11]  # servicio no soportado

    def frames(self, resp_id, payload):
        """Formatea como el ELM327 con formato CAN automático (ATCAF1)."""
        if self.bus_bits == 29:
            hdr = "%08X" % resp_id
            hdr = " ".join(hdr[i:i + 2] for i in range(0, 8, 2)) if self.spaces else hdr
        else:
            hdr = "%03X" % resp_id
        sep = " " if self.spaces else ""
        if len(payload) <= 7:
            if self.headers:
                return [hdr + sep + self.fmt([len(payload)] + payload)]
            return [self.fmt(payload)]
        # Mensaje largo (ISO-TP): primera trama + consecutivas.
        n = len(payload)
        chunks = [payload[:6]]
        rest = payload[6:]
        while rest:
            chunks.append(rest[:7])
            rest = rest[7:]
        if self.headers:
            out = [hdr + sep + self.fmt([0x10 | (n >> 8), n & 0xFF] + chunks[0])]
            for i, c in enumerate(chunks[1:], start=1):
                out.append(hdr + sep + self.fmt([0x20 | (i & 0x0F)] + c + [0x55] * (7 - len(c))))
            if self.lossy:
                # Igual que el escáner real: a veces no entrega la trama 21 y nunca más de 5.
                if len(out) > 1 and random.random() < LOSE_FIRST_CF:
                    del out[1]
                out = out[:MAX_FRAMES]
            return out
        out = ["%03X" % n]
        for i, c in enumerate(chunks):
            out.append("%X:%s%s" % (i & 0x0F, sep, self.fmt(c)))
        return out


class Handler(socketserver.BaseRequestHandler):
    def handle(self):
        server = self.server
        elm = Elm327(server.car, server.bus_bits, server.latency_ms, server.verbose, server.lossy)
        elm.honda_ms = server.honda_ms
        peer = "%s:%d" % self.client_address
        print("[+] Conectado: %s" % peer)
        self.request.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        buf = b""
        try:
            while True:
                data = self.request.recv(1024)
                if not data:
                    break
                buf += data
                while b"\r" in buf:
                    line, buf = buf.split(b"\r", 1)
                    text = line.decode("ascii", "replace").replace("\n", "")
                    server.stats_count += 1
                    if server.honda_ms and text.strip().startswith("22"):
                        buf = self.honda_block(elm, text, buf)
                    else:
                        self.request.sendall(elm.handle(text).encode("ascii"))
        except (ConnectionResetError, BrokenPipeError, OSError):
            pass
        print("[-] Desconectado: %s" % peer)

    def honda_block(self, elm, text, buf):
        """Como el ELM327: escribe las tramas al llegar, sigue esperando y suelta si recibe cualquier carácter."""
        out = elm.handle(text)
        tail = elm.nl + ">"
        time.sleep(0.15)
        self.request.sendall(out[:-len(tail)].encode("ascii"))
        wait = max(0.0, random.gauss(elm.honda_ms, elm.honda_ms * 0.1) / 1000.0 - 0.15)
        if not buf and select.select([self.request], [], [], wait)[0]:
            buf = self.request.recv(1024)
            self.request.sendall(("STOPPED" + elm.nl + tail).encode("ascii"))
            return buf[1:]
        self.request.sendall(tail.encode("ascii"))
        return buf


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


def local_ips():
    ips = set()
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("10.255.255.255", 1))
        ips.add(s.getsockname()[0])
        s.close()
    except OSError:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ips.add(info[4][0])
    except OSError:
        pass
    return sorted(i for i in ips if not i.startswith("127."))


HELP = """Comandos de esta ventana:
  manejo        el auto arranca, acelera a 60 y 90 km/h, frena y se detiene (ciclo de 70 s)
  estacionado   motor encendido en ralentí, 0 km/h
  apagado       llave en ON con el motor apagado (RPM 0)
  falla P0420   enciende el Check Engine con ese código (puedes poner varios)
  palanca D3    mueve la palanca (P R N D D3 2 1; "palanca auto" la suelta)
  aire on|off   enciende o apaga el aire acondicionado
  borrar        borra los códigos (como si lo hiciera un escáner)
  bus11 / bus29 cambia el auto a CAN de 11 o 29 bits (para comparar)
  detalle       muestra o esconde cada comando y respuesta
  estado        muestra RPM, velocidad, temperatura y peticiones por segundo
  salir         cierra el emulador"""


def console(server):
    last_count, last_time = 0, time.monotonic()
    while True:
        try:
            line = input().strip().lower()
        except (EOFError, KeyboardInterrupt):
            return
        parts = line.split()
        if not parts:
            continue
        c = parts[0]
        car = server.car
        if c in ("manejo", "estacionado", "apagado"):
            car.set_scenario(c)
            print("Escenario: " + c)
        elif c == "falla" and len(parts) > 1:
            try:
                encode_dtc(parts[1])
                car.set_fault(parts[1].upper())
                print("Check Engine encendido con " + parts[1].upper())
            except (ValueError, IndexError):
                print("Código no válido. Ejemplo: falla P0420")
        elif c == "palanca" and len(parts) > 1 and (parts[1].upper() in LEVER or parts[1] == "auto"):
            car.lever = None if parts[1] == "auto" else parts[1].upper()
            print("Palanca: " + parts[1].upper())
        elif c == "aire" and len(parts) > 1:
            car.ac = parts[1] == "on"
            print("Aire acondicionado " + ("encendido" if car.ac else "apagado"))
        elif c == "borrar":
            car.clear_faults()
            print("Códigos borrados")
        elif c in ("bus11", "bus29"):
            server.bus_bits = 11 if c == "bus11" else 29
            print("El auto ahora habla CAN de %d bits (vale para conexiones nuevas)" % server.bus_bits)
        elif c == "detalle":
            server.verbose = not server.verbose
            print("Detalle " + ("activado (reconecta la app para verlo)" if server.verbose else "desactivado"))
        elif c == "estado":
            now = time.monotonic()
            rate = (server.stats_count - last_count) / max(0.001, now - last_time)
            last_count, last_time = server.stats_count, now
            print("%s · %4.0f RPM · %3.0f km/h · %2.0f °C · marcha %d · %.1f peticiones/s · códigos: %s" % (
                car.scenario, car.rpm, car.speed, car.coolant, car.gear, rate, ", ".join(car.dtcs) or "ninguno"))
        elif c in ("salir", "exit", "quit"):
            server.shutdown()
            return
        else:
            print(HELP)


def main(argv=None):
    p = argparse.ArgumentParser(description="Emulador de la computadora del Civic LX 2013 (ELM327 v2.1, CAN 29 bits).")
    p.add_argument("--puerto", type=int, default=35000, help="Puerto TCP (35000 es el de los ELM327 WiFi)")
    p.add_argument("--host", default="0.0.0.0", help="Dirección donde escuchar (0.0.0.0 = toda la red)")
    p.add_argument("--escenario", choices=["manejo", "estacionado", "apagado"], default="manejo")
    p.add_argument("--falla", action="append", default=[], help="Código de falla activo, p. ej. P0420 (se puede repetir)")
    p.add_argument("--bus", type=int, choices=[11, 29], default=29, help="Bits del CAN del auto (tu Civic: 29)")
    p.add_argument("--latencia", type=int, default=35, help="Milisegundos que tarda el auto en contestar cada PID")
    p.add_argument("--latencia-honda", type=int, default=900, help="Milisegundos por bloque Honda largo (el escáner real: 800 o más)")
    p.add_argument("--temp-ambiente", type=float, default=24.0, help="Temperatura inicial del motor y del aire (°C)")
    p.add_argument("--barometrica", type=int, default=101, help="Presión barométrica en kPa (CDMX ronda 78)")
    p.add_argument("--detalle", action="store_true", help="Imprime cada comando y su respuesta")
    p.add_argument("--palanca", choices=list(LEVER), help="Posición fija de la palanca (si no, P estacionado y D en manejo)")
    p.add_argument("--aire", action="store_true", help="Empieza con el aire acondicionado encendido")
    p.add_argument("--sin-perdidas", action="store_true", help="Entrega todas las tramas (el escáner real pierde algunas)")
    p.add_argument("--sin-consola", action="store_true", help="No leer comandos del teclado")
    args = p.parse_args(argv)

    car = Civic(args.escenario, args.temp_ambiente, args.barometrica)
    for code in args.falla:
        car.set_fault(code.upper())

    def simulate():
        while True:
            car.update()
            time.sleep(0.05)

    threading.Thread(target=simulate, daemon=True).start()

    server = Server((args.host, args.puerto), Handler)
    server.car = car
    server.bus_bits = args.bus
    server.latency_ms = args.latencia
    server.verbose = args.detalle
    server.honda_ms = args.latencia_honda
    server.stats_count = 0
    server.lossy = not args.sin_perdidas
    car.lever = args.palanca
    car.ac = args.aire

    print("=" * 66)
    print(" Emulador Civic LX 2013 · %s · CAN %d bits · DATOS SIMULADOS" % (ELM_VERSION, args.bus))
    print("=" * 66)
    print(" Escuchando en el puerto %d. En Civic OS usa WiFi con:" % args.puerto)
    for ip in local_ips():
        print("   %s : %d   (estéreo o celular en la misma red WiFi)" % (ip, args.puerto))
    print("   10.0.2.2 : %d   (emulador de Android Studio en esta PC)" % args.puerto)
    print(" Escenario: %s. Escribe 'ayuda' para ver los comandos." % args.escenario)
    print("=" * 66)
    sys.stdout.flush()

    if not args.sin_consola:
        threading.Thread(target=console, args=(server,), daemon=True).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
