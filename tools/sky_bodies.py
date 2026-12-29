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
ATTACHED = pathlib.Path("src/main/resources/Common/Resources/MultiversalTale")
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
# What Hytale 0.8.3's Colored_Cotton gradients make of a grey, read from the game's gradient pictures.
STOPS = (0, 50, 90, 120, 140, 170, 210, 255)
RAMPS = {
    "White": "394168 606c91 a3aab7 c7cdd6 dcdee4 f2f3f5 ffffff ffffff",
    "Grey": "1d181b 494550 716e80 8e8ba1 a09cb5 bcb8d2 d7d2ee e6e1fe",
    "Cream": "431f06 73532d a68c58 c9b277 dcc789 f1e0a2 fdf3c2 fefce4",
    "Blue": "0e222e 123660 1e57a2 2d79d1 3b96e4 54b9ef 64d2f9 67d6fb",
    "Red": "320203 5c0c0e 8d1c1d b02c2d c33839 d64f51 ef787a ffb4b6",
    "Brown": "391116 501e1d 6c3125 83432d 975434 b37043 d18d58 e29d63",
    "Yellow": "601604 8c490d ba7d1a d59c27 dda72f e6b63f ecc35c f1d68c",
    "Orange": "5f181e 7e2c1e a34a24 bf622a cf7533 e19244 eeb157 f4c564",
    "Turquoise": "082532 0f4550 1a6b74 248a91 2d9ca1 3fb5b5 5fd4cd 8ffdea",
    "Green": "072016 183a19 2f5b1f 457726 55892c 70a339 9dcb4f d5fc6b",
}
# Brighter than this a planet or a moon glows like a star.
GLOW = 175
# Blue turns to a pale cyan well before that, so it stops sooner.
CEILING = {"Blue": 135}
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


def land():
    """The cube's faces once more, a hair larger, hung on the cube so that it turns with it."""
    skin = cube(False)["nodes"][0]
    skin["id"] = skin["name"] = "land"
    skin["shape"]["stretch"] = {"x": 1.015, "y": 1.015, "z": 1.015}
    hook = box("1", 0, 1, 1, 1)
    hook["shape"] = {
        "type": "none", "offset": {"x": 0, "y": 0, "z": 0}, "stretch": {"x": 1, "y": 1, "z": 1},
        "settings": {"isPiece": True}, "textureLayout": {}, "unwrapMode": "custom", "visible": True,
        "doubleSided": False, "shadingMode": "fullbright",
    }
    hook["children"] = [skin]
    return {"nodes": [hook], "format": "character", "lod": "off"}


def light(colour):
    return 0.3 * colour[0] + 0.59 * colour[1] + 0.11 * colour[2]


def grey_for(gradient, wanted):
    """The grey that the gradient colours about as light as wanted."""
    shown = [light(bytes.fromhex(colour)) for colour in RAMPS[gradient].split()]

    def lightness(grey):
        i = next(i for i in range(1, len(STOPS)) if grey <= STOPS[i])
        part = (grey - STOPS[i - 1]) / (STOPS[i] - STOPS[i - 1])
        return shown[i - 1] + part * (shown[i] - shown[i - 1])

    return min(range(CEILING.get(gradient, 255) + 1), key=lambda grey: abs(lightness(grey) - min(wanted, GLOW)))


def greys(name, base, second):
    if name == "sun":
        return 170, 85  # a star glows
    # As light as the round ball of the same body; the marks stay 30 greys away to be seen.
    gradient = GRADIENTS[name]
    ground, mark = grey_for(gradient, light(base)), grey_for(gradient, light(second))
    if abs(mark - ground) < 30:
        mark = ground - 30 if light(second) < light(base) or ground + 30 > grey_for(gradient, GLOW) else ground + 30
    return ground, mark


def land_tiles():
    """The Earth's land: a second part over the sea, clear where the sea shows."""
    grey = grey_for("Green", light(BODIES["earth"][1]))
    image = Image.new("RGBA", (256, 160), (0, 0, 0, 0))
    for i in range(6):
        rng = random.Random(f"land{i}")
        tile = Image.new("RGBA", (TILE, TILE), (0, 0, 0, 0))
        draw = ImageDraw.Draw(tile)
        for _ in range(4):
            x, y = rng.randrange(12, TILE - 12), rng.randrange(12, TILE - 12)
            for _ in range(5):
                cx, cy, r = x + rng.randint(-9, 9), y + rng.randint(-9, 9), rng.randint(4, 9)
                draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(grey, grey, grey, 255))
        image.paste(tile, (TILE * (i % 3), TILE * (i // 3)))
    return image


def grey_tiles(name, base, second, kind):
    ground, mark = greys(name, base, second)
    ringed = name in RINGED
    image = Image.new("RGBA", (256, 256 if ringed else 160), (ground, ground, ground, 255))
    for i in range(6):
        rng = random.Random(f"{name}{i}")
        tile = Image.new("RGBA", (TILE, TILE), (ground, ground, ground, 255))
        draw = ImageDraw.Draw(tile)
        if kind == "bands" and i < 4:
            # The sides share one set of bands, so that they go round the cube.
            rng, y = random.Random(name), 0
            while y < TILE:
                high = rng.randint(3, 9)
                if rng.random() < 0.5:
                    draw.rectangle([0, y, TILE, y + high], fill=(mark, mark, mark, 255))
                y += high
        elif name != "earth":  # its marks are the land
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
    if name == "earth":
        # Hytale takes an attached part only from a few folders; Resources is one.
        ATTACHED.mkdir(parents=True, exist_ok=True)
        land_tiles().save(ATTACHED / "blocky_earth_land.png")
        (ATTACHED / "CubeLand.blockymodel").write_text(json.dumps(land(), indent=2) + "\n")
        asset["DefaultAttachments"] = [{
            "Model": "Resources/MultiversalTale/CubeLand.blockymodel",
            "Texture": "Resources/MultiversalTale/blocky_earth_land.png",
            "GradientSet": "Colored_Cotton",
            "GradientId": "Green",
        }]
    (ASSETS / f"MT_Blocky_{hytale_key(name)}.json").write_text(json.dumps(asset, indent=2) + "\n")
