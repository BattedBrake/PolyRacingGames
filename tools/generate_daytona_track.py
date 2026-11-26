"""Generate the bundled low-poly Daytona-inspired tri-oval.

The geometry is a lightweight parametric approximation. Published dimensions
from Daytona International Speedway are used for overall lap length and visual
proportions; this is not survey or simulation-grade circuit data.
"""

from __future__ import annotations

import json
import math
from pathlib import Path


TARGET_LENGTH_METRES = 4023.36  # Official 2.5-mile tri-oval.
SAMPLE_SPACING_METRES = 15.0

# Start/finish is on the bowed front stretch and proceeds toward Turn 1.
# The clockwise list in screen coordinates is counter-clockwise in game X/Z.
CONTROL_POINTS = [
    (0.0, -520.0),
    (285.0, -480.0),
    (555.0, -385.0),
    (720.0, -230.0),
    (770.0, 0.0),
    (720.0, 230.0),
    (555.0, 385.0),
    (300.0, 445.0),
    (0.0, 455.0),
    (-300.0, 445.0),
    (-555.0, 385.0),
    (-720.0, 230.0),
    (-770.0, 0.0),
    (-720.0, -230.0),
    (-555.0, -385.0),
    (-285.0, -480.0),
]


def catmull_rom(p0, p1, p2, p3, t):
    t2 = t * t
    t3 = t2 * t
    x = 0.5 * (
        2 * p1[0]
        + (-p0[0] + p2[0]) * t
        + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2
        + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3
    )
    z = 0.5 * (
        2 * p1[1]
        + (-p0[1] + p2[1]) * t
        + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2
        + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3
    )
    return x, z


def dense_loop():
    result = []
    count = len(CONTROL_POINTS)
    for index in range(count):
        p0 = CONTROL_POINTS[(index - 1) % count]
        p1 = CONTROL_POINTS[index]
        p2 = CONTROL_POINTS[(index + 1) % count]
        p3 = CONTROL_POINTS[(index + 2) % count]
        for step in range(80):
            result.append(catmull_rom(p0, p1, p2, p3, step / 80.0))
    return result


def loop_length(points):
    return sum(
        math.dist(points[index], points[(index + 1) % len(points)])
        for index in range(len(points))
    )


def resample(points):
    scale = TARGET_LENGTH_METRES / loop_length(points)
    scaled = [(x * scale, z * scale) for x, z in points]
    distances = [0.0]
    for index in range(len(scaled)):
        distances.append(
            distances[-1]
            + math.dist(scaled[index], scaled[(index + 1) % len(scaled)])
        )

    result = []
    segment = 0
    sample_count = round(TARGET_LENGTH_METRES / SAMPLE_SPACING_METRES)
    for sample_index in range(sample_count):
        wanted = TARGET_LENGTH_METRES * sample_index / sample_count
        while distances[segment + 1] < wanted:
            segment += 1
        a = scaled[segment]
        b = scaled[(segment + 1) % len(scaled)]
        segment_length = distances[segment + 1] - distances[segment]
        t = 0.0 if segment_length == 0 else (wanted - distances[segment]) / segment_length
        result.append((a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t))
    return result


def target_speed(points, index):
    previous = points[(index - 2) % len(points)]
    current = points[index]
    following = points[(index + 2) % len(points)]
    first = math.atan2(current[1] - previous[1], current[0] - previous[0])
    second = math.atan2(following[1] - current[1], following[0] - current[0])
    turn = abs((second - first + math.pi) % (2 * math.pi) - math.pi)
    # High-speed superspeedway: bots lift slightly through the banked turns.
    return round(max(61.0, min(79.0, 79.0 - turn * 105.0)), 1)


def smoothstep(edge0, edge1, value):
    t = max(0.0, min(1.0, (value - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


def banking_degrees(x, z):
    # Daytona publishes 31 degrees in Turns 1-4 and 18 degrees through the
    # front tri-oval. The back straight stays nearly flat, with broad blends.
    turn_weight = smoothstep(420.0, 610.0, abs(x))
    front_weight = smoothstep(350.0, 455.0, -z) * (1.0 - turn_weight)
    return round(min(31.0, 2.0 + 29.0 * turn_weight + 16.0 * front_weight), 1)


def main():
    points = resample(dense_loop())
    data = {
        "name": "Daytona International Speedway Low Poly",
        "laps": 3,
        "roadWidth": 18.0,
        "spawnHeadingDegrees": 0.0,
        "style": "speedway",
        "visualModel": "",
        "attribution": (
            "Parametric low-poly approximation based on Daytona International "
            "Speedway's published 2.5-mile tri-oval dimensions; not survey data."
        ),
        "waterAreas": [
            {
                "centerX": 0.0,
                "centerZ": 5.0,
                "halfWidth": 165.0,
                "halfLength": 65.0,
                "height": -1.9,
                "rotationDegrees": 0.0,
            }
        ],
        "waypoints": [
            {
                "x": round(x, 2),
                "y": 0.0,
                "z": round(z, 2),
                "targetSpeed": target_speed(points, index),
                "bankDegrees": banking_degrees(x, z),
            }
            for index, (x, z) in enumerate(points)
        ],
    }
    destination = Path(__file__).resolve().parents[1] / "tracks" / "sample" / "track.json"
    destination.write_text(json.dumps(data, separators=(",", ":")), encoding="utf-8")
    print(f"Generated {len(points)} waypoints at {destination}")


if __name__ == "__main__":
    main()
