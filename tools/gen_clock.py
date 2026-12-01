"""Generates the wall clock assets: the face texture used by WallClockRenderer, the inventory icon, and the
blockstate / block + item models / loot table / recipe JSON.

Usage: python tools/gen_clock.py <project_root> [--force]   (--force also regenerates existing PNGs)
Face: textures/entity/wall_clock.png, 64x80 -- the 64x64 face on top, hand colours below (black at x 2..6,
red at x 10..14, rows 66..70; the renderer samples their centres).
"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
RES = os.path.join(ROOT, "src/main/resources")
A = os.path.join(RES, "assets/academycraft")
D = os.path.join(RES, "data/academycraft")


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)


face = os.path.join(A, "textures/entity/wall_clock.png")
os.makedirs(os.path.dirname(face), exist_ok=True)
if FORCE or not os.path.exists(face):
    img = Image.new("RGBA", (64, 80), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([0, 0, 63, 63], fill=(60, 70, 80, 255))        # rim
    d.ellipse([3, 3, 60, 60], fill=(245, 245, 240, 255))     # dial
    d.ellipse([5, 5, 58, 58], outline=(200, 205, 210, 255))
    for k in range(60):
        a = k / 60 * 2 * math.pi
        r0 = 22 if k % 5 == 0 else 25
        x0, y0 = 31.5 + math.sin(a) * r0, 31.5 - math.cos(a) * r0
        x1, y1 = 31.5 + math.sin(a) * 27, 31.5 - math.cos(a) * 27
        d.line([x0, y0, x1, y1], fill=(30, 30, 35, 255), width=2 if k % 5 == 0 else 1)
    d.rectangle([2, 66, 6, 70], fill=(25, 25, 30, 255))      # hand colour
    d.rectangle([10, 66, 14, 70], fill=(200, 40, 40, 255))   # centre cap
    img.save(face)

icon = os.path.join(A, "textures/item/wall_clock.png")
if FORCE or not os.path.exists(icon):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([1, 1, 14, 14], fill=(60, 70, 80, 255))
    d.ellipse([2, 2, 13, 13], fill=(245, 245, 240, 255))
    d.line([7, 7, 7, 3], fill=(25, 25, 30, 255))
    d.line([8, 8, 11, 8], fill=(25, 25, 30, 255))
    for x, y in ((7, 2), (13, 7), (7, 13), (2, 7)):
        img.putpixel((x, y), (30, 30, 35, 255))
    img.putpixel((7, 8), (200, 40, 40, 255))
    img.save(icon)

write_json(os.path.join(A, "blockstates/wall_clock.json"),
           {"variants": {f"facing={f}": {"model": "academycraft:block/wall_clock"} for f in ("north", "south", "east", "west")}})
write_json(os.path.join(A, "models/block/wall_clock.json"), {"textures": {"particle": "minecraft:block/white_concrete"}})
write_json(os.path.join(A, "models/item/wall_clock.json"),
           {"parent": "minecraft:item/generated", "textures": {"layer0": "academycraft:item/wall_clock"}})
write_json(os.path.join(D, "loot_table/blocks/wall_clock.json"), {
    "type": "minecraft:block",
    "pools": [{"bonus_rolls": 0.0, "rolls": 1.0, "entries": [{"type": "minecraft:item", "name": "academycraft:wall_clock"}],
               "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    "random_sequence": "academycraft:blocks/wall_clock"})
write_json(os.path.join(D, "recipe/wall_clock.json"), {
    "type": "minecraft:crafting_shaped", "category": "misc",
    "pattern": ["QQQ", "QCQ", "QQQ"],
    "key": {"Q": {"item": "minecraft:quartz"}, "C": {"item": "minecraft:clock"}},
    "result": {"id": "academycraft:wall_clock", "count": 1}})
print("clock assets OK")
