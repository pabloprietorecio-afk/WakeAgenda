#!/usr/bin/env python3
"""
Datos del paisaje de fondo de WakeAgenda (gran ciudad, ciudad, pueblo, montaña, campo o costa).

Se ejecuta en GitHub Actions (.github/workflows/build-scenery-data.yml), que guarda el resultado en la rama:

  app/src/main/assets/scenery/places.bin   Poblaciones de 10.000 habitantes o más de todo el mundo.
                                            Fuente: GeoNames (cities5000), CC BY 4.0.
  app/src/main/assets/scenery/terrain.bin  Rejilla mundial con el terreno de cada celda: mar, llano, montaña o costa.
                                            Costa: tierras de Natural Earth (dominio público).
                                            Relieve: Terrain Tiles de AWS Open Data (Mapzen; SRTM, ETOPO1, EU-DEM…).
  tools/scenery_report.txt                  Cómo quedan unas cuantas localidades conocidas (para ajustar umbrales).

La app no envía la ubicación a nadie: con «Mi ciudad» mira estos dos ficheros y decide el paisaje.

Formatos (enteros en big-endian):
  places.bin   "WAP1", u32 n, y n registros ordenados por latitud: i24 lat·1e4, i24 lon·1e4,
               u16 (bit 15: capital administrativa; bits 0-14: habitantes / 100, tope 32.767).
  terrain.bin  "WAT1", u16 celdas por grado, i16 latitud norte, u16 ancho, u16 alto, u32 desplazamiento de cada fila
               (desde el inicio de los datos) y, por fila, tramos en varint: (longitud << 2) | clase.
               Clases: 0 mar, 1 llano, 2 montaña, 3 costa. Las columnas empiezan en la longitud -180.

Uso: python tools/build_scenery_data.py          (descarga y genera)
     python tools/build_scenery_data.py --selftest  (prueba sin red de los formatos y del clasificador)
"""
from __future__ import annotations

import argparse
import io
import math
import os
import struct
import sys
import time
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor

import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "scenery")
REPORT = os.path.join(ROOT, "tools", "scenery_report.txt")

GEONAMES_URL = "https://download.geonames.org/export/dump/cities5000.zip"
LAND_URLS = [
    "https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/10m_physical/ne_10m_land.shp",
    "https://naciscdn.org/naturalearth/10m/physical/ne_10m_land.zip",
]
TILE_URL = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"
TILE_ZOOM = 6

# Rejilla de trabajo: 1/32 de grado (≈3,5 km de norte a sur) entre estas latitudes; se guarda a 1/OUT_RES.
WORK_RES = 32
OUT_RES = 16
LAT_NORTH = 72
LAT_SOUTH = -56

# Umbrales (los mismos que SceneryClassifier.kt).
MIN_POPULATION = 10_000
METROPOLIS = 500_000
CITY = 100_000
CAPITAL_CITY = 30_000          # Capitales (de provincia, región o país) con al menos estos habitantes: ciudad.
METRO_RADIUS_KM = 25.0         # Pueblos grandes a esta distancia de una gran ciudad: su área metropolitana → ciudad.
RELIEF_RADIUS_KM = 8.0         # Desnivel alrededor que se mira para «montaña».
MOUNTAIN_RELIEF_M = 450
MOUNTAIN_ALTITUDE_M = 1600     # Por encima de esta altitud es montaña aunque sea llano (altiplanos).
COAST_KM = 5.0                 # A esta distancia del mar o menos: costa.

SEA, FLAT, MOUNTAIN, COAST = 0, 1, 2, 3
TERRAIN_NAMES = {SEA: "mar", FLAT: "llano", MOUNTAIN: "montaña", COAST: "costa"}

EXCLUDED_CODES = {"PPLX", "PPLH", "PPLQ", "PPLW", "PPLCH"}   # barrios, históricos, abandonados, destruidos
CAPITAL_CODES = {"PPLC", "PPLA", "PPLA2"}


def log(msg: str) -> None:
    print(msg, flush=True)


def download(url: str, tries: int = 4) -> bytes:
    last = None
    for attempt in range(tries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "WakeAgenda-data-builder/1.0 (GitHub Actions)"})
            with urllib.request.urlopen(req, timeout=90) as r:
                return r.read()
        except Exception as e:  # noqa: BLE001
            last = e
            time.sleep(2 + attempt * 3)
    raise RuntimeError(f"No se pudo descargar {url}: {last}")


# ───────────────────────────── Poblaciones ─────────────────────────────

def load_places() -> list[tuple[float, float, int, bool, str, str]]:
    raw = download(GEONAMES_URL)
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        text = z.read("cities5000.txt").decode("utf-8")
    places = []
    for line in text.splitlines():
        f = line.split("\t")
        if len(f) < 15 or f[6] != "P" or f[7] in EXCLUDED_CODES:
            continue
        pop = int(f[14] or 0)
        if pop < MIN_POPULATION:
            continue
        places.append((float(f[4]), float(f[5]), pop, f[7] in CAPITAL_CODES, f[1], f[8]))
    places.sort(key=lambda p: p[0])
    return places


def encode_places(places) -> bytes:
    out = bytearray(b"WAP1")
    out += struct.pack(">I", len(places))
    for lat, lon, pop, capital, *_ in places:
        la = int(round(lat * 1e4))
        lo = int(round(lon * 1e4))
        p = min(32767, max(1, (pop + 50) // 100)) | (0x8000 if capital else 0)
        out += (la & 0xFFFFFF).to_bytes(3, "big") + (lo & 0xFFFFFF).to_bytes(3, "big") + struct.pack(">H", p)
    return bytes(out)


def decode_places(data: bytes):
    assert data[:4] == b"WAP1"
    n = struct.unpack(">I", data[4:8])[0]
    res = []
    for i in range(n):
        o = 8 + i * 8
        la = int.from_bytes(data[o:o + 3], "big")
        lo = int.from_bytes(data[o + 3:o + 6], "big")
        if la & 0x800000:
            la -= 0x1000000
        if lo & 0x800000:
            lo -= 0x1000000
        p = struct.unpack(">H", data[o + 6:o + 8])[0]
        res.append((la / 1e4, lo / 1e4, (p & 0x7FFF) * 100, bool(p & 0x8000)))
    return res


# ───────────────────────────── Tierra (Natural Earth) ─────────────────────────────

def load_land_rings() -> list[np.ndarray]:
    shp = None
    for url in LAND_URLS:
        try:
            data = download(url)
            if url.endswith(".zip"):
                with zipfile.ZipFile(io.BytesIO(data)) as z:
                    name = next(n for n in z.namelist() if n.endswith(".shp"))
                    data = z.read(name)
            shp = data
            break
        except Exception as e:  # noqa: BLE001
            log(f"  aviso: {e}")
    if shp is None:
        raise RuntimeError("No se pudo descargar Natural Earth")
    return parse_polygon_shp(shp)


def parse_polygon_shp(data: bytes) -> list[np.ndarray]:
    """Anillos (x=lon, y=lat) de un .shp de polígonos, sin dependencias."""
    rings = []
    pos = 100
    while pos + 8 <= len(data):
        _, length_words = struct.unpack(">ii", data[pos:pos + 8])
        content = data[pos + 8:pos + 8 + length_words * 2]
        pos += 8 + length_words * 2
        if len(content) < 44:
            continue
        shape_type = struct.unpack("<i", content[:4])[0]
        if shape_type not in (5, 15, 25):
            continue
        num_parts, num_points = struct.unpack("<ii", content[36:44])
        parts = list(struct.unpack(f"<{num_parts}i", content[44:44 + 4 * num_parts]))
        pts_off = 44 + 4 * num_parts
        pts = np.frombuffer(content[pts_off:pts_off + 16 * num_points], dtype="<f8").reshape(-1, 2)
        parts.append(num_points)
        for a, b in zip(parts[:-1], parts[1:]):
            if b - a >= 3:
                rings.append(pts[a:b])
    return rings


def ring_area(r: np.ndarray) -> float:
    x, y = r[:, 0], r[:, 1]
    return 0.5 * float(np.sum(x * np.roll(y, -1) - np.roll(x, -1) * y))


def rasterize_land(rings, res: int, lat_north: float, lat_south: float) -> np.ndarray:
    """Máscara de tierra: True donde el centro de la celda cae en tierra."""
    from PIL import Image, ImageDraw

    width = 360 * res
    height = int((lat_north - lat_south) * res)
    img = Image.new("L", (width, height), 0)
    draw = ImageDraw.Draw(img)
    outer = [r for r in rings if ring_area(r) < 0]   # en .shp los exteriores van en el sentido de las agujas del reloj
    holes = [r for r in rings if ring_area(r) >= 0]
    for group, value in ((outer, 1), (holes, 0)):
        for r in group:
            xs = (r[:, 0] + 180.0) * res - 0.5
            ys = (lat_north - r[:, 1]) * res - 0.5
            if ys.max() < -1 or ys.min() > height + 1:
                continue
            draw.polygon(list(zip(xs.tolist(), ys.tolist())), fill=value)
    return np.asarray(img, dtype=np.uint8) > 0


# ───────────────────────────── Relieve (Terrain Tiles) ─────────────────────────────

def tile_lat(y: float, z: int) -> float:
    n = math.pi * (1 - 2 * y / (2 ** z))
    return math.degrees(math.atan(math.sinh(n)))


def load_elevation(res: int, lat_north: float, lat_south: float):
    """Altitud máxima y mínima (m) de cada celda de la rejilla, a partir de las teselas Terrarium."""
    from PIL import Image

    z = TILE_ZOOM
    n = 2 ** z
    width = 360 * res
    height = int((lat_north - lat_south) * res)
    hi = np.full(height * width, -32768, dtype=np.int32)
    lo = np.full(height * width, 32767, dtype=np.int32)
    ys = [y for y in range(n) if tile_lat(y + 1, z) < lat_north and tile_lat(y, z) > lat_south]
    jobs = [(x, y) for y in ys for x in range(n)]
    log(f"  {len(jobs)} teselas de relieve (zoom {z})")

    def fetch(xy):
        x, y = xy
        return xy, download(TILE_URL.format(z=z, x=x, y=y))

    px = np.arange(256, dtype=np.float64) + 0.5
    done = 0
    with ThreadPoolExecutor(max_workers=24) as pool:
        for (x, y), png in pool.map(fetch, jobs):
            rgb = np.asarray(Image.open(io.BytesIO(png)).convert("RGB"), dtype=np.float64)
            elev = rgb[:, :, 0] * 256 + rgb[:, :, 1] + rgb[:, :, 2] / 256 - 32768
            gx = (x * 256 + px) / (256 * n)                       # 0..1
            gy = (y * 256 + px) / (256 * n)
            lons = gx * 360 - 180
            lats = np.degrees(np.arctan(np.sinh(np.pi * (1 - 2 * gy))))
            rows = np.floor((lat_north - lats) * res).astype(np.int64)
            cols = np.floor((lons + 180) * res).astype(np.int64) % width
            ok = (rows >= 0) & (rows < height)
            if not ok.any():
                continue
            rr, cc = np.meshgrid(rows, cols, indexing="ij")
            mask = np.broadcast_to(ok[:, None], rr.shape)
            idx = (rr * width + cc)[mask]
            e = np.round(elev[mask]).astype(np.int32)
            np.maximum.at(hi, idx, e)
            np.minimum.at(lo, idx, e)
            done += 1
            if done % 500 == 0:
                log(f"    {done}/{len(jobs)}")
    hi = hi.reshape(height, width)
    lo = lo.reshape(height, width)
    missing = hi == -32768
    hi[missing] = 0
    lo[missing] = 0
    return hi, lo


def row_half_widths(radius_km: float, res: int, lat_north: float, height: int) -> tuple[int, np.ndarray]:
    """Semiancho del vecindario en filas (fijo) y en columnas (depende de la latitud de cada fila)."""
    cell_km = 111.32 / res
    half_rows = max(1, int(round(radius_km / cell_km)))
    lats = lat_north - (np.arange(height) + 0.5) / res
    half_cols = np.maximum(1, np.round(radius_km / (cell_km * np.maximum(np.cos(np.radians(lats)), 0.05)))).astype(int)
    return half_rows, half_cols


def neighborhood(values: np.ndarray, radius_km: float, res: int, lat_north: float, op: str) -> np.ndarray:
    from scipy.ndimage import maximum_filter1d, minimum_filter1d

    f = maximum_filter1d if op == "max" else minimum_filter1d
    height = values.shape[0]
    half_rows, half_cols = row_half_widths(radius_km, res, lat_north, height)
    v = f(values, size=2 * half_rows + 1, axis=0, mode="nearest")
    out = np.empty_like(v)
    for i in range(height):
        out[i] = f(v[i], size=2 * int(half_cols[i]) + 1, mode="wrap")
    return out


def classify_terrain(land: np.ndarray, hi: np.ndarray, lo: np.ndarray, res: int, lat_north: float) -> np.ndarray:
    top = np.where(land, hi, 0)
    bottom = np.where(land, np.maximum(lo, 0), 0)
    relief = neighborhood(top, RELIEF_RADIUS_KM, res, lat_north, "max") - neighborhood(bottom, RELIEF_RADIUS_KM, res, lat_north, "min")
    near_sea = neighborhood((~land).astype(np.uint8), COAST_KM, res, lat_north, "max") > 0
    terrain = np.full(land.shape, FLAT, dtype=np.uint8)
    terrain[(relief >= MOUNTAIN_RELIEF_M) | (top >= MOUNTAIN_ALTITUDE_M)] = MOUNTAIN
    terrain[near_sea] = COAST
    terrain[~land] = SEA
    return terrain


def downsample(terrain: np.ndarray, factor: int) -> np.ndarray:
    if factor == 1:
        return terrain
    h, w = terrain.shape
    t = terrain[: h - h % factor, : w - w % factor].reshape(h // factor, factor, w // factor, factor)
    t = t.transpose(0, 2, 1, 3).reshape(h // factor, w // factor, factor * factor)
    land = (t != SEA).any(axis=2)
    coast = (t == COAST).any(axis=2)
    mountain = (t == MOUNTAIN).sum(axis=2) * 2 >= (t != SEA).sum(axis=2)
    out = np.full(land.shape, FLAT, dtype=np.uint8)
    out[mountain] = MOUNTAIN
    out[coast] = COAST
    out[~land] = SEA
    return out


# ───────────────────────────── Formato de la rejilla ─────────────────────────────

def varint(v: int) -> bytes:
    out = bytearray()
    while True:
        b = v & 0x7F
        v >>= 7
        if v:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def encode_terrain(grid: np.ndarray, res: int, lat_north: int) -> bytes:
    height, width = grid.shape
    rows = []
    for row in grid:
        change = np.flatnonzero(np.diff(row)) + 1
        starts = np.concatenate(([0], change))
        ends = np.concatenate((change, [width]))
        buf = bytearray()
        for s, e in zip(starts.tolist(), ends.tolist()):
            buf += varint(((e - s) << 2) | int(row[s]))
        rows.append(bytes(buf))
    header = bytearray(b"WAT1") + struct.pack(">HhHH", res, lat_north, width, height)
    offsets = bytearray()
    data = bytearray()
    for r in rows:
        offsets += struct.pack(">I", len(data))
        data += r
    return bytes(header + offsets + data)


class TerrainGrid:
    """Lector de terrain.bin (el mismo algoritmo que SceneryData.kt)."""

    def __init__(self, data: bytes):
        assert data[:4] == b"WAT1"
        self.res, self.lat_north, self.width, self.height = struct.unpack(">HhHH", data[4:12])
        self.offsets = struct.unpack(f">{self.height}I", data[12:12 + 4 * self.height])
        self.base = 12 + 4 * self.height
        self.data = data

    def at(self, lat: float, lon: float):
        row = int(math.floor((self.lat_north - lat) * self.res))
        if row < 0 or row >= self.height:
            return None
        col = int(math.floor((lon + 180) * self.res)) % self.width
        pos = self.base + self.offsets[row]
        x = 0
        while True:
            v = 0
            shift = 0
            while True:
                b = self.data[pos]
                pos += 1
                v |= (b & 0x7F) << shift
                shift += 7
                if not b & 0x80:
                    break
            run, cls = v >> 2, v & 3
            if col < x + run:
                return cls
            x += run


# ───────────────────────────── Clasificador (igual que SceneryClassifier.kt) ─────────────────────────────

def distance_km(lat1, lon1, lat2, lon2) -> float:
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp, dl = p2 - p1, math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 6371.0 * 2 * math.asin(min(1.0, math.sqrt(a)))


def urban_radius_km(pop: int) -> float:
    # Núcleo urbano aproximado con unos 5.000 habitantes por km², más 1 km de margen.
    return max(1.5, math.sqrt(pop / 5000.0 / math.pi)) + 1.0


def terrain_here(grid: TerrainGrid, lat, lon) -> int:
    t = grid.at(lat, lon)
    if t is None:
        return FLAT
    if t == SEA:
        return COAST       # El centro de una ciudad costera puede caer en una celda casi toda de mar.
    return t


def classify(places, grid: TerrainGrid, lat: float, lon: float):
    terrain = terrain_here(grid, lat, lon)
    best = None
    big_near = False
    for plat, plon, pop, capital in places_near(places, lat, lon, METRO_RADIUS_KM + 5):
        d = distance_km(lat, lon, plat, plon)
        if pop >= METROPOLIS and d <= METRO_RADIUS_KM:
            big_near = True
        r = urban_radius_km(pop)
        if d <= r:
            score = d / r
            if best is None or score < best[0]:
                best = (score, pop, capital)
    if best is not None:
        _, pop, capital = best
        if pop >= METROPOLIS:
            scene = "gran ciudad"
        elif pop >= CITY or (capital and pop >= CAPITAL_CITY) or big_near:
            scene = "ciudad"
        else:
            scene = "pueblo"
    else:
        scene = {COAST: "costa", MOUNTAIN: "montaña"}.get(terrain, "campo")
    return scene, TERRAIN_NAMES[terrain]


_lat_index = None


def places_near(places, lat, lon, km):
    import bisect

    global _lat_index
    if _lat_index is None or len(_lat_index) != len(places):
        _lat_index = [p[0] for p in places]
    dlat = km / 111.0
    dlon = km / (111.0 * max(math.cos(math.radians(lat)), 0.05))
    i = bisect.bisect_left(_lat_index, lat - dlat)
    while i < len(places) and places[i][0] <= lat + dlat:
        p = places[i]
        dl = abs(p[1] - lon)
        if min(dl, 360 - dl) <= dlon:
            yield p
        i += 1


# Localidades de prueba: (nombre, lat, lon, paisaje esperado).
SAMPLES = [
    ("Madrid", 40.4168, -3.7038, "gran ciudad"),
    ("Barcelona", 41.3874, 2.1686, "gran ciudad"),
    ("Valencia", 39.4699, -0.3763, "gran ciudad"),
    ("Sevilla", 37.3891, -5.9845, "gran ciudad"),
    ("Málaga", 36.7213, -4.4214, "gran ciudad"),
    ("Córdoba", 37.8882, -4.7794, "ciudad"),
    ("Granada", 37.1773, -3.5986, "ciudad"),
    ("Toledo", 39.8628, -4.0273, "ciudad"),
    ("Soria", 41.7636, -2.4649, "ciudad"),
    ("Pozuelo de Alarcón", 40.4351, -3.8137, "ciudad"),
    ("Getafe", 40.3057, -3.7329, "ciudad"),
    ("Tres Cantos", 40.6009, -3.7085, "ciudad"),
    ("Benidorm", 38.5411, -0.1225, "pueblo"),
    ("Ronda", 36.7423, -5.1671, "pueblo"),
    ("Medina del Campo", 41.3120, -4.9140, "pueblo"),
    ("Sanxenxo", 42.3990, -8.8070, "pueblo"),
    ("Navacerrada", 40.7280, -4.0130, "montaña"),
    ("Cercedilla", 40.7400, -4.0563, "montaña"),
    ("Benasque", 42.6047, 0.5236, "montaña"),
    ("Cangas de Onís", 43.3510, -5.1290, "montaña"),
    ("Ansó", 42.7570, -0.8290, "montaña"),
    ("Trevélez", 36.9990, -3.2660, "montaña"),
    ("Tembleque", 39.6950, -3.5040, "campo"),
    ("Almagro", 38.8889, -3.7120, "campo"),
    ("Peñafiel", 41.5960, -4.1180, "campo"),
    ("Écija (campiña, alrededores)", 37.6000, -5.1500, "campo"),
    ("Cadaqués", 42.2888, 3.2779, "costa"),
    ("Zahara de los Atunes", 36.1366, -5.8460, "costa"),
    ("Mojácar", 37.1400, -1.8510, "costa"),
    ("Cudillero", 43.5630, -6.1450, "costa"),
    ("París", 48.8566, 2.3522, "gran ciudad"),
    ("Niza", 43.7102, 7.2620, "ciudad"),
    ("Chamonix", 45.9237, 6.8694, "montaña"),
    ("Zermatt", 46.0207, 7.7491, "montaña"),
    ("Pienza (Toscana)", 43.0769, 11.6787, "campo"),
    ("Cimarron (Kansas)", 37.8069, -100.3482, "campo"),
    ("Aspen", 39.1911, -106.8175, "montaña"),
    ("Carmel-by-the-Sea", 36.5552, -121.9233, "costa"),
    ("Nueva York", 40.7128, -74.0060, "gran ciudad"),
    ("Ciudad de México", 19.4326, -99.1332, "gran ciudad"),
    ("Cusco", -13.5320, -71.9675, "ciudad"),
]


def report(places, grid: TerrainGrid, sizes: dict) -> str:
    lines = ["Informe del paisaje de fondo (tools/build_scenery_data.py)", ""]
    for k, v in sizes.items():
        lines.append(f"{k}: {v}")
    lines.append("")
    ok = 0
    for name, lat, lon, expected in SAMPLES:
        scene, terrain = classify(places, grid, lat, lon)
        mark = "OK " if scene == expected else "XX "
        ok += scene == expected
        lines.append(f"{mark} {name:32s} → {scene:12s} (terreno: {terrain}; esperado: {expected})")
    lines.append("")
    lines.append(f"Aciertos: {ok}/{len(SAMPLES)}")
    return "\n".join(lines) + "\n"


# ───────────────────────────── Principal ─────────────────────────────

def build() -> None:
    os.makedirs(ASSETS, exist_ok=True)
    log("Poblaciones (GeoNames)…")
    places = load_places()
    places_bin = encode_places(places)
    log(f"  {len(places)} poblaciones ≥ {MIN_POPULATION}, {len(places_bin) // 1024} KB")

    log("Tierra y mar (Natural Earth)…")
    rings = load_land_rings()
    land = rasterize_land(rings, WORK_RES, LAT_NORTH, LAT_SOUTH)
    log(f"  {len(rings)} anillos; tierra {land.mean() * 100:.1f} % de la rejilla")

    log("Relieve (Terrain Tiles)…")
    hi, lo = load_elevation(WORK_RES, LAT_NORTH, LAT_SOUTH)

    log("Clasificando el terreno…")
    terrain = classify_terrain(land, hi, lo, WORK_RES, LAT_NORTH)
    grid = downsample(terrain, WORK_RES // OUT_RES)
    terrain_bin = encode_terrain(grid, OUT_RES, LAT_NORTH)
    fine_size = len(encode_terrain(terrain, WORK_RES, LAT_NORTH))
    counts = {TERRAIN_NAMES[c]: int((grid == c).sum()) for c in (SEA, FLAT, MOUNTAIN, COAST)}
    log(f"  terrain.bin {len(terrain_bin) // 1024} KB (a 1/{WORK_RES}° serían {fine_size // 1024} KB); {counts}")

    with open(os.path.join(ASSETS, "places.bin"), "wb") as f:
        f.write(places_bin)
    with open(os.path.join(ASSETS, "terrain.bin"), "wb") as f:
        f.write(terrain_bin)

    decoded = decode_places(places_bin)
    sizes = {
        "poblaciones": len(places),
        "places.bin (KB)": len(places_bin) // 1024,
        f"terrain.bin a 1/{OUT_RES}° (KB)": len(terrain_bin) // 1024,
        f"terrain.bin a 1/{WORK_RES}° (KB, no se usa)": fine_size // 1024,
        "celdas": counts,
    }
    text = report(decoded, TerrainGrid(terrain_bin), sizes)
    with open(REPORT, "w", encoding="utf-8") as f:
        f.write(text)
    log(text)


def selftest() -> None:
    """Formatos y clasificador con datos inventados (sin red)."""
    # Poblaciones: ida y vuelta.
    places = [(40.4168, -3.7038, 3_255_944, True, "Madrid", "ES"), (40.4351, -3.8137, 86_000, False, "Pozuelo", "ES"),
              (37.8882, -4.7794, 325_000, True, "Córdoba", "ES"), (-33.86, 151.21, 4_600_000, True, "Sídney", "AU")]
    places.sort(key=lambda p: p[0])
    dec = decode_places(encode_places(places))
    for (a, b, *_), (c, d, pop, cap) in zip(places, dec):
        assert abs(a - c) < 1e-4 and abs(b - d) < 1e-4, (a, b, c, d)
    assert dec[0][2] == 3_276_700 and dec[0][3]  # Sídney: tope de habitantes y capital
    # Rejilla: mar a la izquierda, costa, llano y montaña.
    res, north = 4, 50
    g = np.zeros((40, 1440), dtype=np.uint8)
    g[:, 720:724] = COAST
    g[:, 724:740] = FLAT
    g[:, 740:760] = MOUNTAIN
    grid = TerrainGrid(encode_terrain(g, res, north))
    assert grid.at(45.1, 0.1) == COAST, grid.at(45.1, 0.1)
    assert grid.at(45.1, 2.0) == FLAT
    assert grid.at(45.1, 5.5) == MOUNTAIN
    assert grid.at(45.1, -3.0) == SEA
    assert grid.at(80, 0) is None
    # Clasificador.
    places = [(40.4168, -3.7038, 3_255_900, True), (40.4351, -3.8137, 86_000, False), (39.8628, -4.0273, 85_000, True)]
    places.sort(key=lambda p: p[0])
    flat = np.full((40, 1440), FLAT, dtype=np.uint8)
    flat[:, 700:705] = MOUNTAIN
    tg = TerrainGrid(encode_terrain(flat, res, north))
    assert classify(places, tg, 40.4168, -3.7038)[0] == "gran ciudad"
    assert classify(places, tg, 40.4351, -3.8137)[0] == "ciudad", classify(places, tg, 40.4351, -3.8137)
    assert classify(places, tg, 39.8628, -4.0273)[0] == "ciudad"
    assert classify(places, tg, 41.0, -4.8)[0] == "montaña"
    assert classify(places, tg, 41.0, -2.0)[0] == "campo"
    # Polígono de un .shp mínimo: un cuadrado en el sentido de las agujas del reloj.
    sq = np.array([[0, 0], [0, 10], [10, 10], [10, 0], [0, 0]], dtype=float)
    assert ring_area(sq) < 0
    m = rasterize_land([sq], 4, 50, -10)
    assert m[(50 - 5) * 4, (180 + 5) * 4] and not m[(50 - 5) * 4, (180 - 5) * 4]
    # Vecindario y clasificación del terreno con relieve inventado.
    land = np.ones((64, 360 * 8), dtype=bool)
    land[:, :1440] = False
    hi = np.full(land.shape, 300, dtype=np.int32)
    lo = np.full(land.shape, 250, dtype=np.int32)
    hi[30:34, 2000:2004] = 2000
    t = classify_terrain(land, hi, lo, 8, 40)
    assert t[32, 2002] == MOUNTAIN and t[32, 2600] == FLAT and t[32, 1440] == COAST and t[32, 1443] != COAST and t[32, 100] == SEA, (t[32, 2002], t[32, 2600], t[32, 1440])
    print("selftest OK")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args()
    if args.selftest:
        selftest()
    else:
        build()
        sys.exit(0)
