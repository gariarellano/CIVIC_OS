"""Recorta las calles de un estado para llevarlas dentro de Civic OS.

    python -m pip install osmium
    python tools/mapa/recortar_estado.py mexico-latest.osm.pbf "Michoacán" app/src/main/assets/michoacan.civmap

El archivo de México sale de https://download.geofabrik.de/north-america/mexico.html
Datos © OpenStreetMap contributors, licencia ODbL. El formato lo lee StreetPack.kt.
"""
import math
import struct
import sys
import zlib

import osmium
import osmium.filter
from osmium import osm

CELL = 0.03
UNITS = 200_000
KINDS = {"motorway": 0, "trunk": 0, "primary": 0, "secondary": 1, "tertiary": 1,
         "unclassified": 2, "residential": 2, "living_street": 2}


def cell_of(lat, lon):
    return math.floor(lat / CELL), math.floor(lon / CELL)


def cells_of_segment(a, b):
    r0, c0 = cell_of(min(a[0], b[0]), min(a[1], b[1]))
    r1, c1 = cell_of(max(a[0], b[0]), max(a[1], b[1]))
    return [(r, c) for r in range(r0, r1 + 1) for c in range(c0, c1 + 1)]


def varint(out, v):
    while v & ~0x7F:
        out.append(v & 0x7F | 0x80)
        v >>= 7
    out.append(v)


def encode(ways):
    out = bytearray()
    names = {}
    for _, name, _ in ways:
        if name:
            names.setdefault(name, len(names) + 1)
    varint(out, len(names))
    for n in names:
        b = n.encode()
        varint(out, len(b))
        out += b
    varint(out, len(ways))
    for kind, name, points in ways:
        varint(out, kind)
        varint(out, names.get(name, 0))
        varint(out, len(points))
        la = lo = 0
        for lat, lon in points:
            y, x = round(lat * UNITS), round(lon * UNITS)
            for d in (y - la, x - lo):
                varint(out, d << 1 if d >= 0 else (-d << 1) - 1)
            la, lo = y, x
    return zlib.compress(bytes(out), 9)


def covered_cells(border):
    """Cuadros que tocan el estado: los de la orilla más los de adentro (par o impar de cruces)."""
    cells = set()
    for a, b in border:
        cells.update(cells_of_segment(a, b))
    rows = [r for r, _ in cells]
    for r in range(min(rows), max(rows) + 1):
        lat = (r + 0.5) * CELL
        cuts = sorted(a[1] + (lat - a[0]) / (b[0] - a[0]) * (b[1] - a[1]) for a, b in border if (a[0] > lat) != (b[0] > lat))
        assert len(cuts) % 2 == 0, "el límite del estado no cierra"
        for west, east in zip(cuts[::2], cuts[1::2]):
            cells.update((r, c) for c in range(math.floor(west / CELL), math.floor(east / CELL) + 1))
    return cells


def ways_with_points(source, wanted):
    """Sólo las calles pedidas, con la posición de sus puntos. Los puntos sueltos no pasan por Python."""
    return (osmium.FileProcessor(source, osm.NODE | osm.WAY).with_locations("sparse_mem_array")
            .with_filter(osmium.filter.EntityFilter(osm.WAY)).with_filter(wanted))


def main(source, state, target):
    border_ways = set()
    for o in osmium.FileProcessor(source, osm.RELATION):
        if o.tags.get("admin_level") == "4" and o.tags.get("boundary") == "administrative" and state in o.tags.get("name", ""):
            border_ways.update(m.ref for m in o.members if m.type == "w" and m.role in ("outer", "inner", ""))
    assert border_ways, "no se encontró el estado"
    border = []
    for o in ways_with_points(source, osmium.filter.IdFilter(border_ways)):
        points = [(n.lat, n.lon) for n in o.nodes if n.location.valid()]
        border += zip(points, points[1:])
    covered = covered_cells(border)
    print(f"{len(covered)} cuadros cubiertos", flush=True)
    roads, missing = [], 0
    for o in ways_with_points(source, osmium.filter.KeyFilter("highway")):
        kind = KINDS.get(o.tags.get("highway", "").removesuffix("_link"))
        if kind is None:
            continue
        points = [(n.lat, n.lon) for n in o.nodes if n.location.valid()]
        missing += len(o.nodes) - len(points)
        if len(points) > 1 and any(cell_of(*p) in covered for p in points):
            name = o.tags.get("name") or o.tags.get("ref")
            roads.append((kind, " ".join(name.split()) if name else None, points))
    cells = {c: [] for c in covered}
    for kind, name, points in roads:
        # Cada tramo va en todos los cuadros que toca; los seguidos se guardan unidos.
        runs = {}
        for i in range(len(points) - 1):
            for c in cells_of_segment(points[i], points[i + 1]):
                if c not in covered:
                    continue
                run = runs.get(c)
                if run and run[-1][-1] == i:
                    run[-1].append(i + 1)
                else:
                    runs.setdefault(c, []).append([i, i + 1])
        for c, parts in runs.items():
            cells[c] += [(kind, name, [points[i] for i in part]) for part in parts]
    order = sorted(cells)
    blobs = [encode(cells[c]) if cells[c] else b"" for c in order]
    position = 12 + 16 * len(order)
    with open(target, "wb") as f:
        f.write(b"CIVMAP1\n" + struct.pack(">i", len(order)))
        for (r, c), b in zip(order, blobs):
            f.write(struct.pack(">iiii", r, c, position, len(b)))
            position += len(b)
        f.writelines(blobs)
    ways = sum(map(len, cells.values()))
    print(f"{len(order)} cuadros, {sum(1 for b in blobs if b)} con calles, {ways} tramos, "
          f"{position / 1e6:.1f} MB, puntos sin ubicación: {missing}")


if __name__ == "__main__":
    main(*sys.argv[1:])
