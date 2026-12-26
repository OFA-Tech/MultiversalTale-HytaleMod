"""Draws the balls that stand for planets and moons in open space: one model, one picture each. All our own.

Run from the repository root: py tools/sky_bodies.py (needs Pillow).
"""
import json
import math
import pathlib
import random
from PIL import Image, ImageDraw

MODELS = pathlib.Path("src/main/resources/Common/VFX/MultiversalTale/Bodies")
ASSETS = pathlib.Path("src/main/resources/Server/Models/MultiversalTale")
# 64 model units are a block, so the ball is one block in radius and its scale is its radius in blocks.
R, SLAB, SIZE = 64, 16, 128

# base colour, second colour, "bands" for a giant or a clouded world and "spots" for a rocky or icy one
BODIES = {
    "mercury": ((140, 132, 124), (92, 86, 82), "spots"),
    "venus": ((222, 190, 120), (240, 218, 160), "bands"),
    "earth": ((38, 88, 168), (74, 128, 66), "spots"),
    "moon": ((176, 176, 170), (112, 112, 112), "spots"),
    "mars": ((186, 86, 46), (124, 58, 38), "spots"),
    "phobos": ((112, 100, 90), (78, 70, 64), "spots"),
    "deimos": ((132, 118, 102), (98, 88, 76), "spots"),
    "ceres": ((118, 118, 116), (170, 170, 168), "spots"),
    "jupiter": ((214, 184, 146), (160, 112, 80), "bands"),
    "io": ((224, 196, 84), (168, 92, 40), "spots"),
    "europa": ((208, 204, 190), (146, 108, 84), "spots"),
    "ganymede": ((150, 140, 128), (196, 192, 184), "spots"),
    "callisto": ((88, 80, 72), (170, 164, 152), "spots"),
    "saturn": ((224, 204, 150), (184, 154, 106), "bands"),
    "enceladus": ((236, 240, 244), (180, 204, 220), "spots"),
    "titan": ((206, 146, 60), (180, 120, 48), "bands"),
    "uranus": ((164, 216, 220), (142, 198, 208), "bands"),
    "titania": ((148, 138, 134), (110, 102, 100), "spots"),
    "neptune": ((62, 98, 200), (100, 142, 226), "bands"),
    "triton": ((204, 188, 184), (150, 134, 140), "spots"),
    "pluto": ((198, 170, 140), (120, 96, 80), "spots"),
    "other": ((150, 150, 150), (110, 110, 110), "spots"),
}


def box(name, y, width, depth, stretch):
    faces = {}
    for face in ("front", "back", "left", "right", "top", "bottom"):
        # The sides show the picture's row of their height, so that bands go round the ball.
        row = 0 if face in ("top", "bottom") else SIZE - R - y - SLAB // 2
        faces[face] = {"offset": {"x": 0, "y": row}, "mirror": {"x": False, "y": False}, "angle": 0}
    return {
        "id": name,
        "name": name,
        "position": {"x": 0, "y": y, "z": 0},
        "orientation": {"x": 0, "y": 0, "z": 0, "w": 1},
        "shape": {
            "type": "box",
            "offset": {"x": 0, "y": 0, "z": 0},
            "stretch": {"x": 1, "y": stretch, "z": 1},
            "settings": {"isPiece": False, "size": {"x": width, "y": SLAB, "z": depth}},
            "textureLayout": faces,
            "unwrapMode": "custom",
            "visible": True,
            "doubleSided": False,
            "shadingMode": "standard",
        },
    }


def ball():
    nodes = []
    for i, y in enumerate(range(-R + SLAB // 2, R, SLAB)):
        wide = 2 * round(math.sqrt(R * R - y * y))
        narrow = 2 * round(wide * 0.35)
        # Two boxes crossed make a slab rounder than one; the second is a little flatter so the tops do not flicker.
        nodes.append(box(str(2 * i + 1), y, wide, narrow, 1))
        nodes.append(box(str(2 * i + 2), y, narrow, wide, 0.99))
    return {"nodes": nodes, "format": "character", "lod": "off"}


def picture(name, base, second, kind):
    rng = random.Random(name)
    image = Image.new("RGBA", (SIZE, SIZE), base + (255,))
    draw = ImageDraw.Draw(image)
    if kind == "bands":
        y = 0
        while y < SIZE:
            high = rng.randint(4, 12)
            if rng.random() < 0.5:
                draw.rectangle([0, y, SIZE, y + high], fill=second + (255,))
            y += high
    else:
        for _ in range(90):
            x, y, r = rng.randrange(SIZE), rng.randrange(SIZE), rng.randint(2, 10)
            draw.ellipse([x - r, y - r, x + r, y + r], fill=second + (255,))
    return image


MODELS.mkdir(parents=True, exist_ok=True)
ASSETS.mkdir(parents=True, exist_ok=True)
(MODELS / "Ball.blockymodel").write_text(json.dumps(ball(), indent=2) + "\n")
for name, (base, second, kind) in BODIES.items():
    picture(name, base, second, kind).save(MODELS / f"{name}.png")
    asset = {
        "Model": "VFX/MultiversalTale/Bodies/Ball.blockymodel",
        "Texture": f"VFX/MultiversalTale/Bodies/{name}.png",
        "HitBox": {"Min": {"X": -1, "Y": -1, "Z": -1}, "Max": {"X": 1, "Y": 1, "Z": 1}},
    }
    model = "Other" if name == "other" else name
    (ASSETS / f"MT_Body_{model}.json").write_text(json.dumps(asset, indent=2) + "\n")
