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
            "shadingMode": "fullbright",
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


# Game days for one turn: the sheet's turn about its own axis, else its day, else a moon's orbit, else one day.
SHEETS = pathlib.Path("src/main/resources/sheets")
# shortcut: seconds of Hytale's default day; a server with longer days still spins at this speed.
DAY_SECONDS, FPS = 2880, 60


def hytale_key(name):
    # Hytale's asset-key rule: uppercase the first letter and the first letter after each "_".
    out = []
    next_upper = True
    for ch in name:
        if next_upper:
            out.append(ch.upper())
        else:
            out.append(ch)
        next_upper = ch == "_"
    return "".join(out)


def spin_days(name):
    sheet = SHEETS / f"{name}.json"
    facts = json.loads(sheet.read_text(encoding="utf-8")) if sheet.exists() else {}
    for field in ("rotationPeriod", "dayLength"):
        if "value" in facts.get(field, {}):
            return facts[field]["value"]
    orbit = facts.get("orbit", {})
    if orbit.get("around", "multiversaltale:sun") != "multiversaltale:sun":
        return orbit["period"]["value"]
    return 1


def spin(days, nodes):
    frames = 4 * round(days * DAY_SECONDS * FPS / 4)
    # The same way round as the orbits; a tilt over 90 degrees turns it backward by itself.
    keys = [
        {
            "time": frames * i // 4,
            "delta": {"x": 0, "y": round(-math.sin(i * math.pi / 4), 6), "z": 0, "w": round(math.cos(i * math.pi / 4), 6)},
            "interpolationType": "linear",
        }
        for i in range(4)
    ]
    turn = {"position": [], "orientation": keys, "shapeStretch": [], "shapeVisible": [], "shapeUvOffset": []}
    return {"formatVersion": 1, "duration": frames, "holdLastKeyframe": False, "nodeAnimations": {n: turn for n in nodes}}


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
        "AnimationSets": {
            "Spin": {"Animations": [{"Animation": f"VFX/MultiversalTale/Bodies/{name}.blockyanim", "Looping": True}]}
        },
    }
    nodes = [node["name"] for node in ball()["nodes"]]
    (MODELS / f"{name}.blockyanim").write_text(json.dumps(spin(spin_days(name), nodes), indent=2) + "\n")
    model = hytale_key(name)
    (ASSETS / f"MT_Body_{model}.json").write_text(json.dumps(asset, indent=2) + "\n")

# The blocky style: one cube with its corners on the round ball's radius, grey art that the game colours.
SIDE, TILE, BAR = 74, 74, 12
GRADIENTS = {
    "sun": "White", "mercury": "Grey", "venus": "Cream", "earth": "Blue", "moon": "Grey", "mars": "Red",
    "phobos": "Brown", "deimos": "Brown", "ceres": "Grey", "jupiter": "Cream", "io": "Yellow", "europa": "Cream",
    "ganymede": "Grey", "callisto": "Brown", "saturn": "Cream", "enceladus": "White", "titan": "Orange",
    "uranus": "Turquoise", "titania": "Grey", "neptune": "Blue", "triton": "Cream", "pluto": "Brown",
    "other": "Grey",
}
RINGED = ("saturn",)
FACES = ("front", "back", "left", "right", "top", "bottom")


def shape(name, position, size, offsets):
    node = box(name, 0, 1, 1, 1)
    node["position"] = dict(zip("xyz", position))
    node["shape"]["settings"]["size"] = dict(zip("xyz", size))
    for face, at in zip(FACES, offsets):
        node["shape"]["textureLayout"][face]["offset"] = {"x": at[0], "y": at[1]}
    return node


def cube(ringed):
    nodes = [shape("1", (0, 0, 0), (SIDE,) * 3, [(TILE * (i % 3), TILE * (i // 3)) for i in range(6)])]
    if ringed:
        # A square ring in four bars, with a gap round the cube.
        ring = [(0, 160)] * 6
        nodes += [shape("2", (0, 0, 54), (120, 4, BAR), ring), shape("3", (0, 0, -54), (120, 4, BAR), ring),
                  shape("4", (54, 0, 0), (BAR, 4, 96), ring), shape("5", (-54, 0, 0), (BAR, 4, 96), ring)]
    return {"nodes": nodes, "format": "character", "lod": "off"}


def grey_tiles(name, base, second, kind):
    def light(colour):
        return 0.3 * colour[0] + 0.59 * colour[1] + 0.11 * colour[2]

    # The middle of a gradient shows its own colour; the marks stay at least 40 away from it to be seen.
    mark = light(second) - light(base)
    mark = round(170 + math.copysign(max(40, abs(mark)), mark))
    ringed = name in RINGED
    image = Image.new("RGBA", (256, 256 if ringed else 160), (170, 170, 170, 255))
    for i in range(6):
        rng = random.Random(f"{name}{i}")
        tile = Image.new("RGBA", (TILE, TILE), (170, 170, 170, 255))
        draw = ImageDraw.Draw(tile)
        if kind == "bands" and i < 4:
            # The sides share one set of bands, so that they go round the cube.
            rng, y = random.Random(name), 0
            while y < TILE:
                high = rng.randint(3, 9)
                if rng.random() < 0.5:
                    draw.rectangle([0, y, TILE, y + high], fill=(mark, mark, mark, 255))
                y += high
        else:
            for _ in range(14):
                x, y, r = rng.randrange(TILE), rng.randrange(TILE), rng.randint(2, 8)
                draw.ellipse([x - r, y - r, x + r, y + r], fill=(mark, mark, mark, 255))
        image.paste(tile, (TILE * (i % 3), TILE * (i // 3)))
    if ringed:
        draw = ImageDraw.Draw(image)
        for y in range(160, 256, 4):
            draw.line([0, y, 255, y], fill=(mark, mark, mark, 255))
    return image


def asset_of(model, name, clip, gradient=None):
    asset = {
        "Model": f"VFX/MultiversalTale/Bodies/{model}.blockymodel",
        "Texture": f"VFX/MultiversalTale/Bodies/{name}.png",
        "HitBox": {"Min": {"X": -1, "Y": -1, "Z": -1}, "Max": {"X": 1, "Y": 1, "Z": 1}},
        "AnimationSets": {"Spin": {"Animations": [{"Animation": f"VFX/MultiversalTale/Bodies/{clip}.blockyanim", "Looping": True}]}},
    }
    if gradient:
        asset["GradientSet"], asset["GradientId"] = "Colored_Cotton", gradient
    return asset


for name, (base, second, kind) in {**BODIES, "sun": ((255, 255, 255), (170, 170, 170), "spots")}.items():
    ringed = name in RINGED
    model, art = "CubeRing" if ringed else "Cube", f"blocky_{name}"
    shape_file = cube(ringed)
    (MODELS / f"{model}.blockymodel").write_text(json.dumps(shape_file, indent=2) + "\n")
    grey_tiles(name, base, second, kind).save(MODELS / f"{art}.png")
    turn = spin(spin_days(name), [node["name"] for node in shape_file["nodes"]])
    (MODELS / f"{art}.blockyanim").write_text(json.dumps(turn, indent=2) + "\n")
    asset = asset_of(model, art, art, GRADIENTS[name])
    (ASSETS / f"MT_Blocky_{hytale_key(name)}.json").write_text(json.dumps(asset, indent=2) + "\n")
