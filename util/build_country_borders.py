#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = ["httpx"]
# ///
"""
Country Borders Asset Builder

Packs the Natural Earth 1:10m country polygons (public domain) into the small binary the
share image draws its map from: app/src/main/assets/country_borders.bin

Natural Earth publishes one file per point of view on disputed borders. The German one is used
because it follows the positions most of the app's audience expects (Crimea as part of Ukraine,
Kosovo as a country of its own).

Borders are simplified arc by arc rather than polygon by polygon: a stretch shared by two
countries is simplified once, so both sides stay identical and no gaps open up between them.

Format, big-endian:
    u16 country count, then per country:
        2 bytes ISO 3166-1 alpha-2 code ("--" when it has none)
        i32 label longitude, i32 label latitude     (thousandths of a degree)
        u8  label zoom                              (Natural Earth MIN_LABEL x 10)
        u16 ring count, then per ring:
            u16 point count
            i32 longitude, i32 latitude of the first point
            i16 delta longitude, i16 delta latitude of each following point

Usage:
    ./build_country_borders.py [--input FILE.geojson] [--output FILE.bin]
"""

import argparse
import json
import struct
from collections import defaultdict
from pathlib import Path

URL = (
    "https://raw.githubusercontent.com/nvkelso/natural-earth-vector/"
    "v5.1.2/geojson/ne_10m_admin_0_countries_deu.geojson"
)
DEFAULT_OUTPUT = Path(__file__).parent.parent / "app/src/main/assets/country_borders.bin"

EPSILON = 0.01  # degrees, about 1 km: a couple of pixels at the closest scale it is drawn at
MIN_ISLAND_AREA = 0.0005  # square degrees, about 5 km2
SCALE = 1000


def simplify(points):
    """Iterative Douglas-Peucker."""
    keep = {0, len(points) - 1}
    stack = [(0, len(points) - 1)]
    while stack:
        start, end = stack.pop()
        ax, ay = points[start]
        dx, dy = points[end][0] - ax, points[end][1] - ay
        length = (dx * dx + dy * dy) ** 0.5
        worst, worst_index = 0.0, None
        for i in range(start + 1, end):
            px, py = points[i][0] - ax, points[i][1] - ay
            distance = abs(dx * py - dy * px) / length if length else (px * px + py * py) ** 0.5
            if distance > worst:
                worst, worst_index = distance, i
        if worst_index is not None and worst > EPSILON:
            keep.add(worst_index)
            stack += [(start, worst_index), (worst_index, end)]
    return [points[i] for i in sorted(keep)]


def area(ring):
    return abs(sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(ring, ring[1:]))) / 2


def simplify_ring(ring, owners):
    """Simplifies an open ring between its nodes, the points where the set of owners changes."""
    count = len(ring)
    nodes = [i for i in range(count) if owners[ring[i]] != owners[ring[i - 1]]
             or owners[ring[i]] != owners[ring[(i + 1) % count]]]
    if not nodes:
        # One neighbour at most. Starting from a canonical point keeps both sides identical.
        nodes = [ring.index(min(ring)), ring.index(max(ring))]
    result = []
    for start, end in zip(nodes, nodes[1:] + nodes[:1]):
        arc = [ring[(start + i) % count] for i in range((end - start) % count + 1)]
        reverse = arc[0] > arc[-1]
        arc = simplify(arc[::-1] if reverse else arc)
        result += (arc[::-1] if reverse else arc)[:-1]
    return result


def encode_ring(ring):
    points = [(round(x * SCALE), round(y * SCALE)) for x, y in ring]
    out = [points[0]]
    for point in points[1:]:
        last = out[-1]
        steps = int(max(abs(point[0] - last[0]), abs(point[1] - last[1])) // 32000) + 1
        for step in range(1, steps + 1):
            out.append((last[0] + (point[0] - last[0]) * step // steps,
                        last[1] + (point[1] - last[1]) * step // steps))
    data = struct.pack(">Hii", len(out), *out[0])
    for a, b in zip(out, out[1:]):
        data += struct.pack(">hh", b[0] - a[0], b[1] - a[1])
    return data


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--input", type=Path, help="use this GeoJSON instead of downloading it")
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    args = parser.parse_args()

    if args.input:
        source = json.loads(args.input.read_text())
    else:
        import httpx
        source = httpx.get(URL, follow_redirects=True, timeout=60).raise_for_status().json()

    countries = []
    owners = defaultdict(frozenset)
    for index, feature in enumerate(source["features"]):
        geometry = feature["geometry"]
        polygons = geometry["coordinates"]
        if geometry["type"] == "Polygon":
            polygons = [polygons]
        rings = [[tuple(p[:2]) for p in ring[:-1]] for polygon in polygons for ring in polygon]
        for ring in rings:
            for point in ring:
                owners[point] |= {index}
        countries.append((feature["properties"], rings))

    out = struct.pack(">H", len(countries))
    for properties, rings in countries:
        rings = [simplify_ring(r, owners) for r in rings if area(r + r[:1]) >= MIN_ISLAND_AREA]
        rings = [r for r in rings if len(r) >= 3]
        iso = properties["ISO_A2_EH"]
        out += (iso if len(iso) == 2 and iso.isalpha() else "--").encode()
        out += struct.pack(">iiBH", round(properties["LABEL_X"] * SCALE),
                           round(properties["LABEL_Y"] * SCALE),
                           min(255, round(properties["MIN_LABEL"] * 10)), len(rings))
        for ring in rings:
            out += encode_ring(ring)

    args.output.write_bytes(out)
    print(f"{len(countries)} countries, {len(out) / 1024:.0f} KB -> {args.output}")


if __name__ == "__main__":
    main()
