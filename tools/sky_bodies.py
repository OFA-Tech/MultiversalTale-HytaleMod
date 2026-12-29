"""Draws the balls and cubes that stand for planets and moons in open space. All our own, all grey.

The colour comes from a Hytale gradient: each body gets the one nearest its colours below, and each grey is the one that
gradient turns closest to the colour. Run from the repository root: py tools/sky_bodies.py (needs Pillow and an
installed game, whose Assets.zip holds the gradients). Prints how far each body ends up from its colours.
"""
import copy
import io
import json
import math
import os
import pathlib
import random
import re
import zipfile
from PIL import Image, ImageChops, ImageDraw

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


def ramps():
    """Every gradient that Hytale's own models use, as the colour it gives each grey from 0 to 255."""
    game = pathlib.Path(os.environ["APPDATA"]) / "Hytale/install/release/package/game/latest/Assets.zip"
    with zipfile.ZipFile(game) as assets:
        used = set()
        for entry in assets.namelist():
            if entry.startswith("Server/Models/") and entry.endswith(".json"):
                used.update(re.findall(r'"GradientSet"\s*:\s*"(\w+)"', assets.read(entry).decode("utf-8", "ignore")))
        found = {}
        for group in json.loads(assets.read("Cosmetics/CharacterCreator/GradientSets.json")):
            if group["Id"] not in used:
                continue
            for name, gradient in group["Gradients"].items():
                if "Texture" in gradient:
                    image = Image.open(io.BytesIO(assets.read("Common/" + gradient["Texture"]))).convert("RGB")
                    found[group["Id"], name] = [image.getpixel((x * image.width // 256, 0)) for x in range(256)]
    return found


def grey(ramp, colour):
    return min(range(256), key=lambda i: sum((a - b) ** 2 for a, b in zip(ramp[i], colour)))


def off(ramp, colour):
    """The most one channel of the colour is missed by."""
    return max(abs(a - b) for a, b in zip(ramp[grey(ramp, colour)], colour))


# A difference this small is not worth leaving the set whose tint has been seen in game.
NEAR = 6


def nearest(pool, colours):
    def score(key):
        worst = max(off(pool[key], c) for c in colours)
        return (worst > NEAR or key[0] != "Colored_Cotton", worst, sum(off(pool[key], c) for c in colours))

    return min(sorted(pool), key=score)


def fit(pool, base, second):
    """One gradient for both colours, or a second part with its own where one gradient misses by much."""
    both = nearest(pool, (base, second))
    worst = max(off(pool[both], base), off(pool[both], second))
    apart = nearest(pool, (base,)), nearest(pool, (second,))
    if worst > 8 and max(off(pool[apart[0]], base), off(pool[apart[1]], second)) <= worst - 4:
        return apart
    return both, both


RAMPS = ramps()


# The blocky style: one cube with its corners on the round ball's radius.
SIDE, TILE, BAR = 74, 74, 12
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


def skin(parts):
    """Each part's faces once more, a hair larger, hung on the part so that it turns with it."""
    hooks = []
    for part in parts:
        over = copy.deepcopy(part)
        over["id"] = over["name"] = "land" + part["name"]
        over["position"] = {"x": 0, "y": 0, "z": 0}
        over["shape"]["stretch"] = {k: round(v * 1.015, 4) for k, v in part["shape"]["stretch"].items()}
        hook = box(part["name"], 0, 1, 1, 1)
        hook["shape"] = {
            "type": "none", "offset": {"x": 0, "y": 0, "z": 0}, "stretch": {"x": 1, "y": 1, "z": 1},
            "settings": {"isPiece": True}, "textureLayout": {}, "unwrapMode": "custom", "visible": True,
            "doubleSided": False, "shadingMode": "fullbright",
        }
        hook["children"] = [over]
        hooks.append(hook)
    return {"nodes": hooks, "format": "character", "lod": "off"}


def plain(value):
    return (value, value, value)


def tiles(name, ground, mark, kind):
    """The cube's six faces in one picture; a ground of None leaves it clear, for the second part."""
    ringed = name in RINGED
    back = (0, 0, 0, 0) if ground is None else (ground,) * 3 + (255,)
    fill = (mark,) * 3 + (255,)
    image = Image.new("RGBA", (256, 256 if ringed else 160), back)
    for i in range(6):
        rng = random.Random(f"{name}{i}")
        tile = Image.new("RGBA", (TILE, TILE), back)
        draw = ImageDraw.Draw(tile)
        if name == "earth":
            rng = random.Random(f"land{i}")
            for _ in range(4):
                x, y = rng.randrange(12, TILE - 12), rng.randrange(12, TILE - 12)
                for _ in range(5):
                    cx, cy, r = x + rng.randint(-9, 9), y + rng.randint(-9, 9), rng.randint(4, 9)
                    draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=fill)
        elif kind == "bands" and i < 4:
            # The sides share one set of bands, so that they go round the cube.
            rng, y = random.Random(name), 0
            while y < TILE:
                high = rng.randint(3, 9)
                if rng.random() < 0.5:
                    draw.rectangle([0, y, TILE, y + high], fill=fill)
                y += high
        else:
            for _ in range(14):
                x, y, r = rng.randrange(TILE), rng.randrange(TILE), rng.randint(2, 8)
                draw.ellipse([x - r, y - r, x + r, y + r], fill=fill)
        image.paste(tile, (TILE * (i % 3), TILE * (i // 3)))
    if ringed:
        draw = ImageDraw.Draw(image)
        for y in range(160, 256, 4):
            draw.line([0, y, 255, y], fill=fill)
    return image


def asset_of(model, name, clip, gradient):
    asset = {
        "Model": f"VFX/MultiversalTale/Bodies/{model}.blockymodel",
        "Texture": f"VFX/MultiversalTale/Bodies/{name}.png",
        "HitBox": {"Min": {"X": -1, "Y": -1, "Z": -1}, "Max": {"X": 1, "Y": 1, "Z": 1}},
        "AnimationSets": {"Spin": {"Animations": [{"Animation": f"VFX/MultiversalTale/Bodies/{clip}.blockyanim", "Looping": True}]}},
    }
    asset["GradientSet"], asset["GradientId"] = gradient
    return asset


def second_part(asset, model, texture, image, gradient):
    # Hytale takes an attached part only from a few folders; Resources is one.
    ATTACHED.mkdir(parents=True, exist_ok=True)
    image.save(ATTACHED / f"{texture}.png")
    asset["DefaultAttachments"] = [{
        "Model": f"Resources/MultiversalTale/{model}.blockymodel",
        "Texture": f"Resources/MultiversalTale/{texture}.png",
        "GradientSet": gradient[0],
        "GradientId": gradient[1],
    }]


def write(path, value):
    path.write_text(json.dumps(value, indent=2) + "\n")


# The cubes are darker than the balls, so that they do not glow.
CUBES = {
    "mercury": ((134, 130, 151), (88, 84, 99)),
    "venus": ((198, 175, 117), (163, 136, 85)),
    "earth": ((30, 90, 169), (79, 131, 42)),
    "moon": ((175, 171, 197), (112, 109, 126)),
    "mars": ((208, 70, 71), (164, 37, 38)),
    "phobos": ((152, 86, 54), (116, 54, 38)),
    "deimos": ((171, 104, 62), (139, 73, 47)),
    "ceres": ((118, 115, 134), (170, 166, 191)),
    "jupiter": ((198, 175, 117), (149, 121, 74)),
    "io": ((226, 173, 52), (164, 99, 19)),
    "europa": ((198, 175, 117), (143, 114, 68)),
    "ganymede": ((141, 137, 160), (175, 171, 197)),
    "callisto": ((128, 64, 44), (221, 152, 96)),
    "saturn": ((198, 175, 117), (163, 136, 85)),
    "enceladus": ((172, 179, 191), (112, 123, 153)),
    "titan": ((221, 139, 63), (201, 107, 46)),
    "uranus": ((94, 211, 204), (70, 188, 187)),
    "titania": ((140, 137, 159), (105, 102, 118)),
    "neptune": ((39, 108, 197), (24, 75, 142)),
    "triton": ((198, 175, 117), (163, 136, 85)),
    "pluto": ((226, 157, 99), (151, 85, 53)),
    "other": ((150, 147, 170), (110, 106, 123)),
}

MODELS.mkdir(parents=True, exist_ok=True)
ASSETS.mkdir(parents=True, exist_ok=True)
ATTACHED.mkdir(parents=True, exist_ok=True)
write(MODELS / "Ball.blockymodel", ball())
for name, (base, second, kind) in BODIES.items():
    ringed = name in RINGED
    model = hytale_key(name)
    for style, shape_file, clip, art in (
        ("Body", ball(), name, name),
        ("Blocky", cube(ringed), f"blocky_{name}", f"blocky_{name}"),
    ):
        round_one = style == "Body"
        shape_name = "Ball" if round_one else "CubeRing" if ringed else "Cube"
        if not round_one:
            write(MODELS / f"{shape_name}.blockymodel", shape_file)
        write(MODELS / f"{clip}.blockyanim", spin(spin_days(name), [node["name"] for node in shape_file["nodes"]]))
        colour, other = (base, second) if round_one else CUBES[name]
        main, over = fit(RAMPS, colour, other)
        ground, mark = grey(RAMPS[main], colour), grey(RAMPS[over], other)
        if main == over and ground == mark:
            mark = ground + 1
        two = main != over
        under = ground if two else mark
        asset = asset_of(shape_name, art, clip, main)
        if round_one:
            picture(name, plain(ground), plain(under), kind).save(MODELS / f"{art}.png")
        else:
            tiles(name, ground, under, kind).save(MODELS / f"{art}.png")
        if two:
            land_name = "BallLand" if round_one else "CubeLand"
            write(ATTACHED / f"{land_name}.blockymodel", skin(shape_file["nodes"][: None if round_one else 1]))
            if round_one:
                marks = picture(name, (0, 0, 0), (255, 255, 255), kind).convert("L")
                image = Image.new("RGBA", (SIZE, SIZE), (mark,) * 3 + (0,))
                image.putalpha(marks)
                image = Image.composite(image, Image.new("RGBA", (SIZE, SIZE)), marks)
            else:
                image = tiles(name, None, mark, kind)
            second_part(asset, land_name, f"{art}_land", image, over)
        write(ASSETS / f"MT_{style}_{model}.json", asset)

        shown = picture(name, (0, 0, 0), (255, 255, 255), kind).convert("L").tobytes()
        marked = sum(1 for x in shown if x) / len(shown)
        misses = off(RAMPS[main], colour), off(RAMPS[over], other)
        names = "/".join(main) + (f" + {'/'.join(over)}" if two else "")
        average = (1 - marked) * misses[0] + marked * misses[1]
        print(f"{style} {name}: {names}; off on average {average:.1f}, at worst {max(misses)} of 255")

# The Sun takes its colour from its temperature. Its cube has the greys of the round sun.png, so that it glows as much.
sun_shape = cube(False)
write(MODELS / "Cube.blockymodel", sun_shape)
tiles("sun", 236, 214, "spots").save(MODELS / "blocky_sun.png")
write(MODELS / "blocky_sun.blockyanim", spin(spin_days("sun"), ["1"]))
write(ASSETS / "MT_Blocky_Sun.json", asset_of("Cube", "blocky_sun", "blocky_sun", ("Colored_Cotton", "White")))

# The small stars below the player: one colour, on a model of their own.
stars = (165, 168, 176)
key = nearest(RAMPS, (stars,))
value = grey(RAMPS[key], stars)
Image.new("RGBA", (SIZE, SIZE), (value,) * 3 + (255,)).save(MODELS / "lower_stars.png")
lower = json.loads((ASSETS / "MT_Body_Lower_Stars.json").read_text(encoding="utf-8"))
lower["GradientSet"], lower["GradientId"] = key
write(ASSETS / "MT_Body_Lower_Stars.json", lower)
print(f"lower_stars: {'/'.join(key)}; off {off(RAMPS[key], stars)} of 255")
