"""Generates the Academy City building block set: 16x16 textures + blockstates + block/item models + loot tables.

Usage: python tools/gen_city_blocks.py <project_root> [--force]   (--force also regenerates existing PNGs)
Procedural placeholder art (deterministic) -- replace any PNG by hand later; re-running overwrites them.
Java registration lives in block/ModBlocks.java ("City building blocks"), tags/lang are edited by hand.
"""
import json
import os
import random
import sys

from PIL import Image

ROOT = sys.argv[1]
RES = os.path.join(ROOT, "src/main/resources")
TEX = os.path.join(RES, "assets/academycraft/textures/block")
BS = os.path.join(RES, "assets/academycraft/blockstates")
BM = os.path.join(RES, "assets/academycraft/models/block")
IM = os.path.join(RES, "assets/academycraft/models/item")
LT = os.path.join(RES, "data/academycraft/loot_table/blocks")
for d in (TEX, BS, BM, IM, LT):
    os.makedirs(d, exist_ok=True)


def clamp(v):
    return max(0, min(255, int(v)))


def new(base, noise, seed, alpha=255):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            n = rng.randint(-noise, noise)
            img.putpixel((x, y), tuple(clamp(c + n) for c in base) + (alpha,))
    return img, rng


def shade(img, x, y, f):
    r, g, b, a = img.getpixel((x, y))
    img.putpixel((x, y), (clamp(r * f), clamp(g * f), clamp(b * f), a))


def concrete(base, seed):
    img, rng = new(base, 4, seed)
    for i in range(16):  # panel seams on two edges (tile into a joint grid)
        shade(img, i, 0, 0.9)
        shade(img, 0, i, 0.9)
    for x, y in ((4, 4), (11, 4), (4, 11), (11, 11)):  # formwork tie holes
        shade(img, x, y, 0.78)
    return img, rng


def cracks(img, rng, n, dark):
    for _ in range(n):
        x, y = rng.randint(1, 14), rng.randint(1, 14)
        for _ in range(rng.randint(5, 10)):
            img.putpixel((x, y), dark + (255,))
            x = max(0, min(15, x + rng.choice((-1, 0, 1))))
            y = max(0, min(15, y + rng.choice((0, 1, 1))))


FORCE = "--force" in sys.argv


def save(name, img):
    """Never overwrites a texture that already exists (hand-repainted art is kept) unless --force."""
    path = os.path.join(TEX, name + ".png")
    if FORCE or not os.path.exists(path):
        img.save(path)


# ---- textures ----------------------------------------------------------------------------------------
save("city_concrete", concrete((232, 232, 226), 1)[0])
save("city_concrete_grey", concrete((178, 180, 183), 2)[0])

img, rng = concrete((206, 205, 198), 3)
for _ in range(20):
    shade(img, rng.randint(0, 15), rng.randint(0, 15), 0.85)
cracks(img, rng, 3, (110, 108, 104))
save("cracked_city_concrete", img)
mossy = img.copy()
for x in range(16):
    for y in range(16):
        if rng.random() < (0.15 + y / 22.0) * 0.8:
            g = rng.randint(-12, 12)
            mossy.putpixel((x, y), (clamp(84 + g), clamp(118 + g), clamp(52 + g), 255))
save("mossy_city_concrete", mossy)

img, rng = new((220, 222, 225), 3, 4)
for i in range(16):
    for k in (0, 8):
        img.putpixel((i, k), (168, 172, 178, 255))
        img.putpixel((k, i), (168, 172, 178, 255))
        img.putpixel((i, k + 1), (238, 240, 242, 255))
        img.putpixel((k + 1, i), (238, 240, 242, 255))
save("concrete_panel", img)

# Steel I-beam: side = flanges + web with rivets, end = I cross-section.
img, rng = new((112, 117, 124), 4, 5)
for y in range(16):
    for x in (0, 1, 2, 13, 14, 15):
        img.putpixel((x, y), tuple(clamp(c + rng.randint(-4, 4)) for c in (152, 157, 164)) + (255,))
    shade(img, 3, y, 0.7)
    shade(img, 12, y, 0.7)
for y in (2, 6, 10, 14):
    for x in (1, 14):
        img.putpixel((x, y), (92, 96, 102, 255))
save("steel_beam", img)
img, rng = new((44, 46, 50), 3, 6)
for x in range(16):
    for y in range(16):
        if y <= 2 or y >= 13 or 6 <= x <= 9:
            img.putpixel((x, y), tuple(clamp(c + rng.randint(-4, 4)) for c in (150, 155, 162)) + (255,))
save("steel_beam_end", img)

# Girder: transparent lattice (border + X).
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
rng = random.Random(7)
for x in range(16):
    for y in range(16):
        if x <= 1 or y <= 1 or x >= 14 or y >= 14 or abs(x - y) <= 1 or abs(x + y - 15) <= 1:
            img.putpixel((x, y), tuple(clamp(c + rng.randint(-6, 6)) for c in (128, 120, 112)) + (255,))
for x, y in ((1, 1), (14, 1), (1, 14), (14, 14), (7, 7), (8, 8)):
    img.putpixel((x, y), (80, 76, 72, 255))
save("steel_girder", img)

img, rng = new((138, 143, 149), 4, 8)
for x in range(16):
    for y in range(16):
        if (x + 2 * (y // 4)) % 4 == 0 and y % 4 in (1, 2):
            img.putpixel((x, y), (176, 181, 188, 255))
            if x + 1 < 16:
                shade(img, x + 1, y, 0.82)
save("steel_floor_plate", img)

img = Image.new("RGBA", (16, 16))
for x in range(16):
    for y in range(16):
        if x == 0 or y == 0 or x == 15 or y == 15:
            img.putpixel((x, y), (204, 208, 214, 255))
        elif 3 <= (x + y) <= 5 or 9 <= (x + y) <= 9:
            img.putpixel((x, y), (225, 240, 250, 150))
        else:
            img.putpixel((x, y), (140, 190, 228, 105))
save("window_glass", img)

img, rng = new((50, 50, 54), 7, 9)
for _ in range(14):
    shade(img, rng.randint(0, 15), rng.randint(0, 15), 1.5)
save("asphalt", img)
asphalt = img
img = asphalt.copy()
for x in range(16):
    for y in range(16):
        if 2 <= x <= 13 and rng.random() > 0.06:
            img.putpixel((x, y), (clamp(232 + rng.randint(-6, 4)),) * 3 + (255,))
save("road_paint", img)

img, rng = new((194, 187, 172), 3, 10)
tones = {}
for x in range(16):
    for y in range(16):
        t = tones.setdefault((x // 8, y // 8), rng.randint(-10, 10))
        r, g, b, a = img.getpixel((x, y))
        img.putpixel((x, y), (clamp(r + t), clamp(g + t), clamp(b + t), 255))
        if x % 8 == 0 or y % 8 == 0:
            img.putpixel((x, y), (148, 143, 133, 255))
save("sidewalk_tiles", img)

img, rng = new((250, 250, 244), 2, 13)
for i in range(16):
    for p in ((i, 0), (0, i), (i, 15), (15, i)):
        img.putpixel(p, (196, 198, 200, 255))
    for p in ((i, 1), (1, i), (i, 14), (14, i)):
        if 1 <= i <= 14:
            img.putpixel(p, (232, 232, 228, 255))
save("light_panel", img)


# ---- models / blockstates / loot -----------------------------------------------------------------------
def write(path, data):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def ac(p):
    return "academycraft:" + p


def simple(name, parent="minecraft:block/cube_all", textures=None, render_type=None):
    model = {"parent": parent, "textures": textures or {"all": ac("block/" + name)}}
    if render_type:
        model["render_type"] = render_type
    write(os.path.join(BM, name + ".json"), model)
    write(os.path.join(BS, name + ".json"), {"variants": {"": {"model": ac("block/" + name)}}})


for n in ("city_concrete", "city_concrete_grey", "cracked_city_concrete", "mossy_city_concrete", "concrete_panel",
          "steel_floor_plate", "asphalt", "sidewalk_tiles", "light_panel"):
    simple(n)
simple("window_glass", render_type="minecraft:translucent")
simple("steel_girder", render_type="minecraft:cutout")
simple("road_paint", "minecraft:block/cube_bottom_top",
       {"top": ac("block/road_paint"), "side": ac("block/asphalt"), "bottom": ac("block/asphalt")})

# Steel beam: log-style pillar.
write(os.path.join(BM, "steel_beam.json"), {"parent": "minecraft:block/cube_column",
                                            "textures": {"end": ac("block/steel_beam_end"), "side": ac("block/steel_beam")}})
write(os.path.join(BM, "steel_beam_horizontal.json"), {"parent": "minecraft:block/cube_column_horizontal",
                                                       "textures": {"end": ac("block/steel_beam_end"), "side": ac("block/steel_beam")}})
write(os.path.join(BS, "steel_beam.json"), {"variants": {
    "axis=y": {"model": ac("block/steel_beam")},
    "axis=z": {"model": ac("block/steel_beam_horizontal"), "x": 90},
    "axis=x": {"model": ac("block/steel_beam_horizontal"), "x": 90, "y": 90}}})

# ---- Street lamp (wind-generator styling: smooth white plastic, dark panels, octagonal pole) ----------------
# One 16x16 atlas, 4 quadrants (model UVs): white [0,0,8,8], dark [8,0,16,8], glow [0,8,8,16], band [8,8,16,16].
img = Image.new("RGBA", (16, 16))
rng = random.Random(14)
for x in range(16):
    for y in range(16):
        q = (x >= 8) + 2 * (y >= 8)
        base = [(236, 236, 234), (58, 60, 64), (255, 248, 222), (150, 154, 160)][q]
        n = 0 if q == 2 else rng.randint(-3, 3)
        img.putpixel((x, y), tuple(clamp(c + n) for c in base) + (255,))
save("street_lamp", img)
T = ac("block/street_lamp")
WHITE, DARK, GLOW, BAND = [0, 0, 8, 8], [8, 0, 16, 8], [0, 8, 8, 16], [8, 8, 16, 16]


def box(frm, to, uv, cull=None, glow=False, faces="nsewud"):
    names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}
    f = {}
    for c in faces:
        face = {"texture": "#t", "uv": uv}
        if cull and c in cull:
            face["cullface"] = names[c] if cull[c] is True else cull[c]
        f[names[c]] = face
    el = {"from": frm, "to": to, "faces": f}
    if glow:
        el["neoforge_data"] = {"block_light": 15, "sky_light": 15}
    return el


def pole(y0, y1, cull_ends):
    cull = {"u": True, "d": True} if cull_ends else None
    return [box([6.5, y0, 6], [9.5, y1, 10], WHITE, cull), box([6, y0, 6.5], [10, y1, 9.5], WHITE, cull, faces="nsew")]


post = pole(0, 16, True) + [box([5.75, 11, 5.75], [10.25, 12, 10.25], BAND)]
post_base = [box([4, 0, 4], [12, 2, 12], DARK, {"d": True}), box([5, 2, 5], [11, 4, 11], WHITE)] + pole(4, 16, False) \
    + [box([5.75, 11, 5.75], [10.25, 12, 10.25], BAND)]
head = pole(0, 9, False) + [
    box([5.5, 9, 5.5], [10.5, 10, 10.5], DARK),
    box([7, 10, -11], [9, 11.5, 9], WHITE),                      # arm toward -Z (north)
    box([5, 9.5, -16], [11, 12, -9], WHITE),                     # lamp housing
    box([5.5, 9, -15.5], [10.5, 9.5, -9.5], GLOW, glow=True),    # diffuser (fullbright)
    box([6.5, 12, -15], [9.5, 12.5, -10], DARK),                 # top fin
    box([7, 11.5, 7], [9, 12.5, 9], DARK)]
for name, els in (("street_lamp_post", post), ("street_lamp_post_base", post_base), ("street_lamp", head)):
    write(os.path.join(BM, name + ".json"), {"parent": "minecraft:block/block", "textures": {"t": T, "particle": T},
                                             "elements": els})
write(os.path.join(BS, "street_lamp_post.json"), {"variants": {
    "base=false": {"model": ac("block/street_lamp_post")}, "base=true": {"model": ac("block/street_lamp_post_base")}}})
write(os.path.join(BS, "street_lamp.json"), {"variants": {
    f"facing={d}": ({"model": ac("block/street_lamp")} | ({"y": r} if r else {}))
    for d, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})

ALL = ["city_concrete", "city_concrete_grey", "cracked_city_concrete", "mossy_city_concrete", "concrete_panel",
       "steel_beam", "steel_girder", "steel_floor_plate", "window_glass", "asphalt", "road_paint", "sidewalk_tiles",
       "light_panel", "street_lamp", "street_lamp_post"]
ITEM_MODEL = {"street_lamp_post": "street_lamp_post_base"}
for n in ALL:
    write(os.path.join(IM, n + ".json"), {"parent": ac("block/" + ITEM_MODEL.get(n, n))})
    write(os.path.join(LT, n + ".json"), {
        "type": "minecraft:block",
        "pools": [{"bonus_rolls": 0.0, "rolls": 1.0, "entries": [{"type": "minecraft:item", "name": ac(n)}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": ac("blocks/" + n)})
print("ok", len(ALL))


# ---- Phase 4a: Network Terminal block, quest items, Contract app icon -------------------------------------
ITX = os.path.join(RES, "assets/academycraft/textures/item")
APPS = os.path.join(RES, "assets/academycraft/textures/gui/apps/contract")
os.makedirs(ITX, exist_ok=True)
os.makedirs(APPS, exist_ok=True)


def save_to(path, img):
    if FORCE or not os.path.exists(path):
        img.save(path)


img, rng = new((70, 74, 82), 3, 20)  # front: dark bezel + glowing cyan UI
for x in range(2, 14):
    for y in range(2, 11):
        img.putpixel((x, y), (18, 40, 58, 255))
for y in (3, 5, 7, 9):
    for x in range(3, 3 + rng.randint(5, 10)):
        img.putpixel((x, y), (90, 220, 255, 255))
for x in range(5, 11):
    img.putpixel((x, 13), (150, 155, 162, 255))
save("network_terminal_front", img)
img, rng = new((150, 155, 162), 4, 21)
for i in range(16):
    shade(img, i, 0, 0.8)
    shade(img, 0, i, 0.8)
save("network_terminal_side", img)
img, rng = new((120, 125, 132), 4, 22)
save("network_terminal_top", img)
write(os.path.join(BM, "network_terminal.json"), {"parent": "minecraft:block/orientable", "textures": {
    "front": ac("block/network_terminal_front"), "side": ac("block/network_terminal_side"), "top": ac("block/network_terminal_top")}})
write(os.path.join(BS, "network_terminal.json"), {"variants": {
    f"facing={d}": ({"model": ac("block/network_terminal")} | ({"y": r} if r else {}))
    for d, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
write(os.path.join(IM, "network_terminal.json"), {"parent": ac("block/network_terminal")})

# Research Data: a data chip; Sealed Package: a taped box.
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for x in range(3, 13):
    for y in range(4, 12):
        img.putpixel((x, y), (40, 110, 70, 255) if (x + y) % 5 else (60, 140, 90, 255))
for x in range(4, 12, 2):
    img.putpixel((x, 3), (210, 180, 80, 255))
    img.putpixel((x, 12), (210, 180, 80, 255))
for x in range(6, 10):
    for y in range(6, 10):
        img.putpixel((x, y), (30, 30, 34, 255))
img.putpixel((7, 7), (90, 220, 255, 255))
save_to(os.path.join(ITX, "research_data.png"), img)
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for x in range(2, 14):
    for y in range(4, 14):
        img.putpixel((x, y), (176, 136, 92, 255) if y > 4 else (196, 156, 110, 255))
for y in range(4, 14):
    img.putpixel((7, y), (220, 210, 190, 255))
    img.putpixel((8, y), (220, 210, 190, 255))
for x in range(2, 14):
    img.putpixel((x, 13), (130, 98, 64, 255))
img.putpixel((11, 6), (200, 40, 40, 255))
save_to(os.path.join(ITX, "sealed_package.png"), img)
for n in ("research_data", "sealed_package"):
    write(os.path.join(IM, n + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": ac("item/" + n)}})

# App icons: white silhouettes on transparent (same style as the original apps), drawn 4x then downscaled.
from PIL import ImageDraw


def silhouette(draw_fn, path):
    big = Image.new("L", (512, 512), 0)
    draw_fn(ImageDraw.Draw(big))
    mask = big.resize((128, 128), Image.LANCZOS)
    icon = Image.new("RGBA", (128, 128), (255, 255, 255, 0))
    icon.putalpha(mask)
    save_to(path, icon)


def contract(d):
    # Document with a folded corner, cut-out text lines and a seal.
    d.polygon([(110, 40), (330, 40), (410, 120), (410, 470), (110, 470)], fill=255)
    d.polygon([(330, 40), (330, 120), (410, 120)], fill=0)
    d.line([(330, 40), (330, 120), (410, 120)], fill=255, width=14)
    for y in (170, 230, 290):
        d.rectangle([(160, y), (360, y + 22)], fill=0)
    d.rectangle([(160, 350), (250, 372)], fill=0)
    d.ellipse([(275, 335), (385, 445)], fill=0)
    d.ellipse([(295, 355), (365, 425)], fill=255)


def bank(d):
    # Classical bank: pediment, frieze, four columns, base steps.
    d.polygon([(256, 50), (450, 160), (62, 160)], fill=255)
    d.polygon([(256, 95), (360, 145), (152, 145)], fill=0)
    d.rectangle([(80, 175), (432, 200)], fill=255)
    for x in (105, 190, 275, 360):
        d.rectangle([(x, 215), (x + 47, 400)], fill=255)
    d.rectangle([(80, 410), (432, 435)], fill=255)
    d.rectangle([(55, 445), (457, 470)], fill=255)


silhouette(contract, os.path.join(APPS, "icon.png"))
BANK = os.path.join(RES, "assets/academycraft/textures/gui/apps/bank")
os.makedirs(BANK, exist_ok=True)
silhouette(bank, os.path.join(BANK, "icon.png"))
print("phase 4a assets ok")


# ---- Security Gate panel: ribbed steel with a yellow/black hazard band at the bottom ----------------------
img, rng = new((128, 134, 142), 4, 30)
for x in range(16):
    for y in range(16):
        if x % 4 == 0:
            shade(img, x, y, 0.8)  # vertical ribs
        if y >= 12:
            img.putpixel((x, y), (230, 190, 30, 255) if ((x + y) // 2) % 2 else (30, 30, 34, 255))
        if y in (0, 11):
            shade(img, x, y, 0.65)
save("security_gate", img)
simple("security_gate")
write(os.path.join(BS, "security_gate.json"), {"variants": {"open=false": {"model": ac("block/security_gate")},
                                                            "open=true": {"model": ac("block/security_gate")}}})
write(os.path.join(IM, "security_gate.json"), {"parent": ac("block/security_gate")})
write(os.path.join(LT, "security_gate.json"), {
    "type": "minecraft:block",
    "pools": [{"bonus_rolls": 0.0, "rolls": 1.0, "entries": [{"type": "minecraft:item", "name": ac("security_gate")}],
               "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    "random_sequence": ac("blocks/security_gate")})
print("gate ok")


# ---- Glass door (steel frame, glass, handle bar) + barbed wire (cross, cutout) -----------------------------
img = Image.new("RGBA", (16, 16))
for x in range(16):
    for y in range(16):
        if x in (0, 15) or y in (0, 15):
            img.putpixel((x, y), (150, 156, 164, 255))
        elif x == 12 and 5 <= y <= 10:
            img.putpixel((x, y), (200, 205, 210, 255))  # handle
        elif 3 <= (x + y) <= 4 or (x + y) == 9:
            img.putpixel((x, y), (225, 240, 250, 150))
        else:
            img.putpixel((x, y), (150, 200, 228, 90))
save("glass_door", img)
simple("glass_door", render_type="minecraft:translucent")
write(os.path.join(BS, "glass_door.json"), {"variants": {"open=false": {"model": ac("block/glass_door")},
                                                         "open=true": {"model": ac("block/glass_door")}}})
write(os.path.join(IM, "glass_door.json"), {"parent": ac("block/glass_door")})

import math
# Barbed wire: an iron-bars-style connecting block. Texture = a horizontal coil with barbs; models: a small post
# (crossed coil planes at the centre) and a side run (two planes crossed at 45 degrees from the centre to the edge).
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for t in range(0, 320):
    xf = t / 320 * 16
    y = 8 + 4.5 * math.sin(xf / 16 * math.pi * 6)
    x = int(xf)
    if 0 <= x < 16:
        img.putpixel((x, int(round(y))), (125, 129, 136, 255) if t % 29 else (185, 189, 196, 255))
for x in (2, 7, 12):
    for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        img.putpixel((x + dx, 8 + dy), (205, 208, 214, 255))
save("barbed_wire", img)
T = ac("block/barbed_wire")


def plane(frm, to, angle, axis, faces):
    return {"from": frm, "to": to, "rotation": {"origin": [8, 8, 8], "axis": axis, "angle": angle},
            "faces": {f: {"texture": "#w", "uv": [0, 2, 16, 14]} for f in faces}}


post = [plane([8, 2, 6], [8, 14, 10], 45, "y", ["east", "west"]), plane([8, 2, 6], [8, 14, 10], -45, "y", ["east", "west"])]
side = [plane([8, 2, 0], [8, 14, 8], 45, "z", ["east", "west"]), plane([8, 2, 0], [8, 14, 8], -45, "z", ["east", "west"])]
for name, els in (("barbed_wire_post", post), ("barbed_wire_side", side)):
    write(os.path.join(BM, name + ".json"), {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
                                             "ambientocclusion": False, "textures": {"w": T, "particle": T}, "elements": els})
write(os.path.join(BS, "barbed_wire.json"), {"multipart": [
    {"apply": {"model": ac("block/barbed_wire_post")}},
    {"when": {"north": "true"}, "apply": {"model": ac("block/barbed_wire_side")}},
    {"when": {"east": "true"}, "apply": {"model": ac("block/barbed_wire_side"), "y": 90}},
    {"when": {"south": "true"}, "apply": {"model": ac("block/barbed_wire_side"), "y": 180}},
    {"when": {"west": "true"}, "apply": {"model": ac("block/barbed_wire_side"), "y": 270}}]})
write(os.path.join(IM, "barbed_wire.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": T}})
import glob
for old in glob.glob(os.path.join(BM, "barbed_wire.json")):
    os.remove(old)
for n in ("glass_door", "barbed_wire"):
    write(os.path.join(LT, n + ".json"), {
        "type": "minecraft:block",
        "pools": [{"bonus_rolls": 0.0, "rolls": 1.0, "entries": [{"type": "minecraft:item", "name": ac(n)}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": ac("blocks/" + n)})
print("door+wire ok")


# ---- Screening Device (Power Curriculum step 1): white medical scanner with a cyan scan window ------------
img, rng = new((232, 236, 240), 3, 40)
for x in range(2, 14):
    for y in range(3, 10):
        img.putpixel((x, y), (20, 50, 70, 255))
for x in range(3, 13):
    img.putpixel((x, 6), (90, 230, 255, 255))
for y in range(4, 9):
    img.putpixel((7, y), (90, 230, 255, 255))
for x in range(4, 12):
    img.putpixel((x, 12), (160, 165, 175, 255))
save("screening_device_front", img)
img, rng = new((222, 226, 230), 3, 41)
for i in range(16):
    shade(img, i, 15, 0.8)
save("screening_device_side", img)
write(os.path.join(BM, "screening_device.json"), {"parent": "minecraft:block/orientable", "textures": {
    "front": ac("block/screening_device_front"), "side": ac("block/screening_device_side"), "top": ac("block/screening_device_side")}})
write(os.path.join(BS, "screening_device.json"), {"variants": {
    f"facing={d}": ({"model": ac("block/screening_device")} | ({"y": r} if r else {}))
    for d, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
write(os.path.join(IM, "screening_device.json"), {"parent": ac("block/screening_device")})
write(os.path.join(LT, "screening_device.json"), {
    "type": "minecraft:block",
    "pools": [{"bonus_rolls": 0.0, "rolls": 1.0, "entries": [{"type": "minecraft:item", "name": ac("screening_device")}],
               "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    "random_sequence": ac("blocks/screening_device")})
print("screening ok")
