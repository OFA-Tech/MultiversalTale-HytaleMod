"""Draws our eight moons, in the order of MoonPhase. Nothing is copied from Hytale's pictures.
They are pure grey, as Hytale's are: the weather's moon colour tints them all.

Run from the repository root: py tools/moon_pictures.py (needs Pillow).
"""
import math
import random
import pathlib
from PIL import Image, ImageDraw, ImageFilter

S, R, K = 256, 103, 3
OUT = pathlib.Path("src/main/resources/Common/Sky/MoonCycle")
NAMES = ["New", "Waxing_Crescent", "First_Quarter", "Waxing_Gibbous", "Full", "Waning_Gibbous", "Last_Quarter",
         "Waning_Crescent"]

# the face: seas, then craters with a lit and a shaded rim
face = Image.new("RGB", (S * K, S * K), (226, 228, 224))
draw = ImageDraw.Draw(face)
c = S * K / 2
rng = random.Random(29)
for x, y, rx, ry in [(-38, -42, 34, 26), (16, -50, 24, 20), (34, -12, 28, 30), (-52, 8, 22, 34), (-8, 22, 26, 18),
                     (50, 34, 14, 18)]:
    draw.ellipse([c + (x - rx) * K, c + (y - ry) * K, c + (x + rx) * K, c + (y + ry) * K], fill=(184, 188, 190))
face = face.filter(ImageFilter.GaussianBlur(7 * K))
draw = ImageDraw.Draw(face)
for _ in range(70):
    a, d = rng.uniform(0, math.tau), R * math.sqrt(rng.random()) * 0.92
    x, y, r = c + d * math.cos(a) * K, c + d * math.sin(a) * K, rng.choice([2, 3, 3, 4, 5, 7, 10]) * K
    draw.ellipse([x - r, y - r, x + r, y + r], fill=(244, 244, 238))
    draw.ellipse([x - r + K, y - r + K, x + r, y + r], fill=(168, 172, 172))
    draw.ellipse([x - r * 0.6, y - r * 0.6, x + r * 0.75, y + r * 0.75], fill=(202, 205, 202))
face = face.resize((S, S), Image.LANCZOS)

OUT.mkdir(parents=True, exist_ok=True)
for index, name in enumerate(NAMES):
    angle = math.radians(index * 45)
    # where the Sun is, seen from us: full moon has it behind us, growing lights the right side
    sun_x, sun_z = math.sin(angle), -math.cos(angle)
    picture = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    for py in range(S):
        for px in range(S):
            x, y = (px + 0.5 - S / 2) / R, (py + 0.5 - S / 2) / R
            d = math.hypot(x, y)
            edge = min(1.0, max(0.0, (1 - d) * R + 0.5))
            if not edge:
                continue
            z = math.sqrt(max(0.0, 1 - d * d))
            light = min(1.0, max(0.0, (x * sun_x + z * sun_z) / 0.22 + 0.15))
            shade = 0.78 + 0.22 * z
            lit = [v * shade for v in face.getpixel((px, py))]
            if index == 0:
                picture.putpixel((px, py), (38, 38, 38, round(255 * edge)))
            else:
                picture.putpixel((px, py), (*[round(0.21 * lit[0] + 0.72 * lit[1] + 0.07 * lit[2])] * 3, round(255 * edge * light)))
    picture.save(OUT / f"MT_Moon_{name}.png", optimize=True)
