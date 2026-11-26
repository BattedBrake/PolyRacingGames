"""Build tracks/monaco/track.json from OSM relation 148194 downloaded with /full."""

import json
import math
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


START_NODE = "4937755860"
OFFICIAL_LENGTH = 3337.0

# Ordered in racing direction: start -> Sainte-Devote -> Casino -> hairpin ->
# tunnel/harbour -> Rascasse -> Antony Noghes -> finish. True reverses a way.
ROUTE = [
    ("166399479", False, "start_to_end"),
    ("1453878835", False, None), ("1081401616", False, None),
    ("157719644", False, None), ("254596486", False, None),
    ("1551240830", False, None), ("1551240829", False, None),
    ("161775592", False, None), ("1082515450", True, None),
    ("161752645", True, None), ("4229658", True, None),
    ("4230009", False, None), ("4230006", False, None),
    ("434567309", False, None), ("166399501", False, None),
    ("568187257", True, None), ("4230007", True, None),
    ("1148675745", False, None), ("1470365906", False, None),
    ("1470365907", False, None), ("1148199871", False, None),
    ("41929969", True, None), ("4230891", True, None),
    ("1230247123", True, None), ("160004393", True, None),
    ("4229536", True, None), ("1451501763", True, None),
    ("348019480", True, None), ("1081401613", False, None),
    ("485746484", True, None), ("503475642", False, None),
    ("1081401614", False, None), ("214636589", False, None),
    ("1081401615", False, None), ("39839529", True, None),
    ("1081401617", False, None), ("168681959", False, None),
    ("60767229", False, None), ("4226740", False, None),
    ("1019174508", False, None), ("166399479", False, "begin_to_start"),
]


def distance(a, b):
    return math.hypot(b[0] - a[0], b[1] - a[1])


def elevation(metres):
    profile = [
        (0, 5), (210, 14), (620, 43), (790, 46), (980, 37),
        (1160, 28), (1450, 18), (1700, 20), (1940, 6),
        (2600, 5), (3040, 6), (3250, 9), (3337, 5),
    ]
    for (d0, y0), (d1, y1) in zip(profile, profile[1:]):
        if metres <= d1:
            t = (metres - d0) / (d1 - d0)
            return y0 + (y1 - y0) * max(0.0, min(1.0, t))
    return profile[-1][1]


def main(source, destination):
    root = ET.parse(source).getroot()
    nodes = {node.attrib["id"]: (float(node.attrib["lat"]), float(node.attrib["lon"]))
             for node in root.findall("node")}
    ways = {way.attrib["id"]: [nd.attrib["ref"] for nd in way.findall("nd")]
            for way in root.findall("way")}

    node_ids = []
    for way_id, reverse, section in ROUTE:
        refs = list(reversed(ways[way_id])) if reverse else ways[way_id][:]
        if section:
            start_index = refs.index(START_NODE)
            refs = refs[start_index:] if section == "start_to_end" else refs[:start_index + 1]
        if node_ids and refs and node_ids[-1] == refs[0]:
            refs = refs[1:]
        node_ids.extend(refs)

    start_lat, start_lon = nodes[START_NODE]
    metres_per_lon = 111_320.0 * math.cos(math.radians(start_lat))
    # Mirror sumbu X agar handedness layout cocok dengan kontrol/kamera game:
    # Sainte-Devote tampil sebagai tikungan kanan dari garis start.
    raw = [(-(nodes[node][1] - start_lon) * metres_per_lon,
            (nodes[node][0] - start_lat) * 111_320.0) for node in node_ids]
    raw_length = sum(distance(a, b) for a, b in zip(raw, raw[1:]))
    scale = OFFICIAL_LENGTH / raw_length
    raw = [(x * scale, z * scale) for x, z in raw]

    cumulative = [0.0]
    for a, b in zip(raw, raw[1:]):
        cumulative.append(cumulative[-1] + distance(a, b))

    spacing = 15.0
    samples = []
    segment = 0
    for wanted in [i * spacing for i in range(math.floor(OFFICIAL_LENGTH / spacing))]:
        while segment + 1 < len(cumulative) and cumulative[segment + 1] < wanted:
            segment += 1
        d0, d1 = cumulative[segment], cumulative[segment + 1]
        t = 0.0 if d1 == d0 else (wanted - d0) / (d1 - d0)
        x = raw[segment][0] + (raw[segment + 1][0] - raw[segment][0]) * t
        z = raw[segment][1] + (raw[segment + 1][1] - raw[segment][1]) * t
        samples.append((x, elevation(wanted), z, wanted))

    waypoints = []
    count = len(samples)
    for i, (x, y, z, travelled) in enumerate(samples):
        before = samples[(i - 3) % count]
        after = samples[(i + 3) % count]
        incoming = (x - before[0], z - before[2])
        outgoing = (after[0] - x, after[2] - z)
        len_a = math.hypot(*incoming)
        len_b = math.hypot(*outgoing)
        dot = (incoming[0] * outgoing[0] + incoming[1] * outgoing[1]) / max(0.001, len_a * len_b)
        angle = math.acos(max(-1.0, min(1.0, dot)))
        target = max(12.0, min(64.0, 64.0 - angle * 58.0))
        if 130 <= travelled <= 300:
            target = min(target, 22.0)
        if 1040 <= travelled <= 1230:
            target = min(target, 13.0)
        if 1840 <= travelled <= 2010:
            target = min(target, 19.0)
        if 2920 <= travelled <= 3160:
            target = min(target, 16.0)
        waypoints.append({"x": round(x, 2), "y": round(y, 2), "z": round(z, 2),
                          "targetSpeed": round(target, 1)})

    data = {
        "name": "Monaco Street Circuit Low Poly",
        "laps": 3,
        "roadWidth": 10.0,
        "spawnHeadingDegrees": 0.0,
        "style": "street",
        "visualModel": "",
        "attribution": "Road geometry © OpenStreetMap contributors (ODbL); layout/length checked against FIA circuit map; elevation approximated.",
        "waterAreas": [
            {"centerX": -285.0, "centerZ": 92.0, "halfWidth": 235.0,
             "halfLength": 62.0, "height": 3.35, "rotationDegrees": 12.0},
            {"centerX": -420.0, "centerZ": -430.0, "halfWidth": 760.0,
             "halfLength": 245.0, "height": 3.30, "rotationDegrees": 0.0},
        ],
        "tunnelSections": [
            {"startIndex": 98, "endIndex": 123, "height": 5.9, "extraWidth": 1.25},
        ],
        "barrierGaps": [
            {"startIndex": 138, "endIndex": 142, "side": 1},
            {"startIndex": 142, "endIndex": 146, "side": -1},
        ],
        "waypoints": waypoints,
    }
    destination = Path(destination)
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(json.dumps(data, separators=(",", ":")), encoding="utf-8")
    print(f"Wrote {len(waypoints)} waypoints; raw={raw_length:.1f}m scaled={OFFICIAL_LENGTH:.1f}m")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: generate_monaco_track.py source.osm tracks/monaco/track.json")
    main(sys.argv[1], sys.argv[2])
