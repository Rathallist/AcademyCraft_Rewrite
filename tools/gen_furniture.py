"""Generates the city furniture / decoration assets (2026-11-15): blackboard, school desk + chair, floor markings,
large plant pot, planter box -- 16x16 textures, block + item models, blockstates, loot tables, recipes.

Usage: python tools/gen_furniture.py <project_root> [--force]   (--force also regenerates existing PNGs)
Procedural placeholder art; repaint any PNG by hand (kept unless --force).
"""
import json
import os
import random
import sys

from PIL import Image

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
RES = os.path.join(ROOT, "src/main/resources")
A = os.path.join(RES, "assets/academycraft")
D = os.path.join(RES, "data/academycraft")
TEX = os.path.join(A, "textures/block")


def wj(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)


def clamp(v):
    return max(0, min(255, int(v)))


def tex(name, fn):
    path = os.path.join(TEX, name + ".png")
    if not FORCE and os.path.exists(path):
        return
    rng = random.Random(name)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), fn(x, y, rng))
    img.save(path)


def noisy(base, n):
    def f(x, y, rng):
        k = rng.randint(-n, n)
        return (clamp(base[0] + k), clamp(base[1] + k), clamp(base[2] + k), 255)
    return f


# ---- textures ----
def board(x, y, rng):
    k = rng.randint(-6, 6)
    c = (38 + k, 66 + k, 50 + k, 255)
    if rng.random() < 0.03:  # chalk dust
        c = (120, 140, 125, 255)
    return c


tex("blackboard", board)
tex("blackboard_frame", noisy((120, 82, 48), 8))
tex("furniture_wood", lambda x, y, rng: (clamp(196 + (6 if y % 4 == 0 else 0) + rng.randint(-5, 5)),
                                        clamp(160 + rng.randint(-5, 5)), clamp(112 + rng.randint(-5, 5)), 255))
tex("furniture_metal", noisy((110, 118, 128), 6))
tex("yellow_floor_marking", noisy((232, 196, 40), 10))
tex("white_floor_marking", noisy((236, 236, 230), 6))


def pot_side(x, y, rng):
    k = rng.randint(-6, 6)
    if y in (2, 3):
        return (clamp(120 + k), clamp(62 + k), clamp(40 + k), 255)  # rim band
    return (clamp(176 + k), clamp(96 + k), clamp(62 + k), 255)


tex("large_pot_side", pot_side)


def soil_rim(rim):
    def f(x, y, rng):
        if x in (0, 15) or y in (0, 15):
            k = rng.randint(-5, 5)
            return (clamp(rim[0] + k), clamp(rim[1] + k), clamp(rim[2] + k), 255)
        k = rng.randint(-10, 10)
        return (clamp(78 + k), clamp(54 + k), clamp(36 + k), 255)
    return f


tex("large_pot_top", soil_rim((150, 80, 50)))
tex("planter_side", lambda x, y, rng: (clamp(206 + rng.randint(-5, 5) - (12 if y in (0, 15) else 0)),) * 3 + (255,))
tex("planter_top", soil_rim((206, 206, 206)))


# ---- models ----
def el(f, t, faces, tint=None):
    return {"from": f, "to": t, "faces": {k: dict({"texture": v}, **({"cullface": None} if False else {})) for k, v in faces.items()}}


def box(f, t, texture, sides="all"):
    faces = {}
    for d in ("north", "south", "east", "west", "up", "down"):
        faces[d] = {"texture": texture}
    return {"from": f, "to": t, "faces": faces}


M = os.path.join(A, "models/block")
B = "academycraft:block/"

# Blackboard (facing north: board against the south wall). Viewer's left = east (x high).
wj(os.path.join(M, "blackboard_board.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "blackboard",
   "board": B + "blackboard", "frame": B + "blackboard_frame"},
   "elements": [{"from": [0, 0, 15], "to": [16, 16, 16], "faces": {
       "north": {"texture": "#board", "uv": [0, 0, 16, 16]}, "south": {"texture": "#frame", "cullface": "south"},
       "up": {"texture": "#frame"}, "down": {"texture": "#frame"}, "east": {"texture": "#frame"}, "west": {"texture": "#frame"}}}]})
wj(os.path.join(M, "blackboard_top.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "blackboard_frame",
   "frame": B + "blackboard_frame"}, "elements": [box([0, 14.5, 14], [16, 16, 16], "#frame")]})
wj(os.path.join(M, "blackboard_bottom.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "blackboard_frame",
   "frame": B + "blackboard_frame"}, "elements": [box([0, 0, 12.5], [16, 1.5, 16], "#frame")]})
wj(os.path.join(M, "blackboard_left.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "blackboard_frame",
   "frame": B + "blackboard_frame"}, "elements": [box([14.5, 0, 14], [16, 16, 16], "#frame")]})
wj(os.path.join(M, "blackboard_right.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "blackboard_frame",
   "frame": B + "blackboard_frame"}, "elements": [box([0, 0, 14], [1.5, 16, 16], "#frame")]})
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
parts = []
for f, r in ROT.items():
    parts.append({"when": {"facing": f}, "apply": {"model": "academycraft:block/blackboard_board", "y": r}})
    for prop, model in (("up", "top"), ("down", "bottom"), ("left", "left"), ("right", "right")):
        parts.append({"when": {"facing": f, prop: "false"}, "apply": {"model": "academycraft:block/blackboard_" + model, "y": r}})
wj(os.path.join(A, "blockstates/blackboard.json"), {"multipart": parts})
wj(os.path.join(A, "models/item/blackboard.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "blackboard",
   "board": B + "blackboard", "frame": B + "blackboard_frame"}, "elements": [
    {"from": [0, 0, 7.5], "to": [16, 16, 8.5], "faces": {"north": {"texture": "#board"}, "south": {"texture": "#board"},
     "up": {"texture": "#frame"}, "down": {"texture": "#frame"}, "east": {"texture": "#frame"}, "west": {"texture": "#frame"}}},
    box([0, 14.5, 7], [16, 16, 9], "#frame"), box([0, 0, 6], [16, 1.5, 10], "#frame")],
   "display": {"gui": {"rotation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]}}})

# Desk (facing north = the pupil looks north; the desk is symmetric anyway).
legs = [box([1, 0, 1], [3, 12, 3], "#metal"), box([13, 0, 1], [15, 12, 3], "#metal"), box([1, 0, 13], [3, 12, 15], "#metal"),
        box([13, 0, 13], [15, 12, 15], "#metal")]
wj(os.path.join(M, "school_desk.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "furniture_wood",
   "wood": B + "furniture_wood", "metal": B + "furniture_metal"},
   "elements": [box([0, 12, 0], [16, 14, 16], "#wood"), box([2, 8, 6], [14, 9, 15], "#metal")] + legs})
# Chair (facing north = the sitter looks north; backrest on the south side).
cl = [box([2, 0, 2], [3.5, 7, 3.5], "#metal"), box([12.5, 0, 2], [14, 7, 3.5], "#metal"), box([2, 0, 12.5], [3.5, 7, 14], "#metal"),
      box([12.5, 0, 12.5], [14, 7, 14], "#metal")]
wj(os.path.join(M, "school_chair.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "furniture_wood",
   "wood": B + "furniture_wood", "metal": B + "furniture_metal"},
   "elements": [box([2, 7, 2], [14, 8.5, 14], "#wood"), box([3, 11, 12.5], [13, 17, 13.5], "#wood"),
                box([3.5, 8.5, 12.75], [4.5, 11, 13.25], "#metal"), box([11.5, 8.5, 12.75], [12.5, 11, 13.25], "#metal")] + cl})
for name in ("school_desk", "school_chair"):
    wj(os.path.join(A, "blockstates", name + ".json"),
       {"variants": {f"facing={f}": {"model": "academycraft:block/" + name, "y": r} for f, r in ROT.items()}})
    wj(os.path.join(A, "models/item", name + ".json"), {"parent": "academycraft:block/" + name})

# Floor markings: carpet-thin.
for c in ("yellow", "white"):
    name = c + "_floor_marking"
    wj(os.path.join(M, name + ".json"), {"parent": "minecraft:block/carpet", "textures": {"wool": B + name}})
    wj(os.path.join(A, "blockstates", name + ".json"), {"variants": {"": {"model": "academycraft:block/" + name}}})
    wj(os.path.join(A, "models/item", name + ".json"), {"parent": "academycraft:block/" + name})

# Large pot: tapered body, rim, soil.
wj(os.path.join(M, "large_pot.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "large_pot_side",
   "side": B + "large_pot_side", "top": B + "large_pot_top"},
   "elements": [box([3, 0, 3], [13, 3, 13], "#side"), box([2, 3, 2], [14, 14, 14], "#side"),
                {"from": [1.5, 14, 1.5], "to": [14.5, 16, 14.5], "faces": {d: {"texture": "#side"} for d in ("north", "south", "east", "west", "down")}
                 | {"up": {"texture": "#top"}}}]})
wj(os.path.join(A, "blockstates/large_pot.json"), {"variants": {"": {"model": "academycraft:block/large_pot"}}})
wj(os.path.join(A, "models/item/large_pot.json"), {"parent": "academycraft:block/large_pot"})
wj(os.path.join(M, "planter.json"), {"parent": "minecraft:block/cube_bottom_top", "textures": {"side": B + "planter_side",
   "bottom": B + "planter_side", "top": B + "planter_top"}})
wj(os.path.join(A, "blockstates/planter.json"), {"variants": {"": {"model": "academycraft:block/planter"}}})
wj(os.path.join(A, "models/item/planter.json"), {"parent": "academycraft:block/planter"})

# Loot (drop self) + recipes.
for name in ("blackboard", "school_desk", "school_chair", "yellow_floor_marking", "white_floor_marking", "large_pot", "planter"):
    wj(os.path.join(D, "loot_table/blocks", name + ".json"), {"type": "minecraft:block", "pools": [{"bonus_rolls": 0.0, "rolls": 1.0,
        "entries": [{"type": "minecraft:item", "name": "academycraft:" + name}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": "academycraft:blocks/" + name})


def shaped(name, pattern, key, count):
    wj(os.path.join(D, "recipe", name + ".json"), {"type": "minecraft:crafting_shaped", "category": "building", "pattern": pattern,
        "key": {k: {"item": v} for k, v in key.items()}, "result": {"id": "academycraft:" + name, "count": count}})


shaped("blackboard", ["SSS", "GGG", "SSS"], {"S": "minecraft:stick", "G": "minecraft:green_concrete"}, 3)
shaped("school_desk", ["PPP", "N N", "N N"], {"P": "minecraft:birch_slab", "N": "minecraft:iron_nugget"}, 2)
shaped("school_chair", ["P  ", "PPP", "N N"], {"P": "minecraft:birch_slab", "N": "minecraft:iron_nugget"}, 2)
shaped("yellow_floor_marking", ["DDD", "SSS"], {"D": "minecraft:yellow_dye", "S": "minecraft:smooth_stone_slab"}, 12)
shaped("white_floor_marking", ["DDD", "SSS"], {"D": "minecraft:white_dye", "S": "minecraft:smooth_stone_slab"}, 12)
shaped("large_pot", ["B B", "BDB", " B "], {"B": "minecraft:brick", "D": "minecraft:dirt"}, 1)
shaped("planter", ["C C", "CDC", "CCC"], {"C": "academycraft:city_concrete", "D": "minecraft:dirt"}, 2)
print("furniture assets OK")


# ---- pass 3 (2026-11-15): privacy curtain, desktop computer, display shelf ----
def curtain(x, y, rng):
    fold = (x % 4) in (0, 3)
    base = (176, 214, 216) if not fold else (150, 190, 194)
    k = rng.randint(-4, 4)
    return (clamp(base[0] + k), clamp(base[1] + k), clamp(base[2] + k), 255)


tex("curtain", curtain)
tex("curtain_edge", noisy((140, 180, 184), 4))


def screen(x, y, rng):
    if x in (0, 15) or y in (0, 15):
        return (30, 32, 36, 255)
    if y == 14:
        return (60, 90, 140, 255)  # taskbar
    if 3 <= x <= 9 and 3 <= y <= 8:
        return (235, 240, 245, 255) if y > 3 else (70, 130, 200, 255)  # window
    if 10 <= x <= 13 and 5 <= y <= 11:
        return (225, 230, 235, 255) if y > 5 else (200, 80, 80, 255)
    k = rng.randint(-6, 6)
    return (clamp(40 + k), clamp(120 + k), clamp(190 + k), 255)  # wallpaper


tex("computer_screen", screen)
tex("computer_case", noisy((48, 50, 56), 5))
tex("computer_keys", lambda x, y, rng: (210, 212, 216, 255) if (x % 2 == 0 and y % 2 == 0) else (70, 72, 78, 255))

# Curtain: vanilla pane templates (connects like glass panes), cutout.
for part in ("post", "side", "side_alt", "noside", "noside_alt"):
    wj(os.path.join(M, "curtain_" + part + ".json"), {"parent": "minecraft:block/template_glass_pane_" + part,
       "render_type": "minecraft:cutout", "textures": {"pane": B + "curtain", "edge": B + "curtain_edge"}})
wj(os.path.join(A, "blockstates/curtain.json"), {"multipart": [
    {"apply": {"model": "academycraft:block/curtain_post"}},
    {"when": {"north": "true"}, "apply": {"model": "academycraft:block/curtain_side"}},
    {"when": {"east": "true"}, "apply": {"model": "academycraft:block/curtain_side", "y": 90}},
    {"when": {"south": "true"}, "apply": {"model": "academycraft:block/curtain_side_alt"}},
    {"when": {"west": "true"}, "apply": {"model": "academycraft:block/curtain_side_alt", "y": 90}},
    {"when": {"north": "false"}, "apply": {"model": "academycraft:block/curtain_noside"}},
    {"when": {"east": "false"}, "apply": {"model": "academycraft:block/curtain_noside_alt"}},
    {"when": {"south": "false"}, "apply": {"model": "academycraft:block/curtain_noside_alt", "y": 90}},
    {"when": {"west": "false"}, "apply": {"model": "academycraft:block/curtain_noside", "y": 270}}]})
wj(os.path.join(A, "models/item/curtain.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": B + "curtain"}})

# Computer (facing north = the user looks north: screen on the north part of the desk showing its SOUTH face,
# keyboard in front of the user). Sits 2 px low, on the desk top.
wj(os.path.join(M, "computer.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "computer_case",
   "case": B + "computer_case", "screen": B + "computer_screen", "keys": B + "computer_keys"},
   "elements": [
       {"from": [2, 2, 4], "to": [14, 11, 5.5], "faces": {"south": {"texture": "#screen"}, "north": {"texture": "#case"},
        "east": {"texture": "#case"}, "west": {"texture": "#case"}, "up": {"texture": "#case"}, "down": {"texture": "#case"}}},
       box([7, -1.5, 5], [9, 2, 6.5], "#case"), box([5, -2, 4.5], [11, -1.5, 7.5], "#case"),
       {"from": [3, -2, 9], "to": [13, -1.2, 13], "faces": {"up": {"texture": "#keys"}, "north": {"texture": "#case"},
        "south": {"texture": "#case"}, "east": {"texture": "#case"}, "west": {"texture": "#case"}, "down": {"texture": "#case"}}}],
   "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, 2, 0], "scale": [0.625, 0.625, 0.625]}}})
wj(os.path.join(A, "blockstates/computer.json"),
   {"variants": {f"facing={f}": {"model": "academycraft:block/computer", "y": r} for f, r in ROT.items()}})
wj(os.path.join(A, "models/item/computer.json"), {"parent": "academycraft:block/computer"})

# Display shelf (facing north = front open to the north): base board, top board, side panels, back panel.
wj(os.path.join(M, "display_shelf.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "furniture_wood",
   "wood": B + "furniture_wood", "metal": B + "furniture_metal"},
   "elements": [box([0, 0, 0], [16, 2, 16], "#wood"), box([0, 14, 0], [16, 16, 16], "#wood"), box([0, 2, 0], [1, 14, 16], "#metal"),
                box([15, 2, 0], [16, 14, 16], "#metal"), box([1, 2, 15], [15, 14, 16], "#wood")]})
wj(os.path.join(A, "blockstates/display_shelf.json"),
   {"variants": {f"facing={f}": {"model": "academycraft:block/display_shelf", "y": r} for f, r in ROT.items()}})
wj(os.path.join(A, "models/item/display_shelf.json"), {"parent": "academycraft:block/display_shelf"})

for name in ("curtain", "computer", "display_shelf"):
    wj(os.path.join(D, "loot_table/blocks", name + ".json"), {"type": "minecraft:block", "pools": [{"bonus_rolls": 0.0, "rolls": 1.0,
        "entries": [{"type": "minecraft:item", "name": "academycraft:" + name}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": "academycraft:blocks/" + name})
shaped("curtain", ["NNN", "WWW", "WWW"], {"N": "minecraft:iron_nugget", "W": "minecraft:light_blue_wool"}, 8)
shaped("computer", ["GGG", "GRG", "CIC"], {"G": "minecraft:glass_pane", "R": "minecraft:redstone", "C": "academycraft:circuit_board",
                                          "I": "minecraft:iron_ingot"}, 1)
shaped("display_shelf", ["PPP", "N N", "PPP"], {"P": "minecraft:birch_slab", "N": "minecraft:iron_nugget"}, 2)
print("pass 3 assets OK")


# ---- pass 4 (2026-11-15): reworked desk underside + computer (thin bezel monitor, stand, fine keyboard, mouse) ----
tex("furniture_tray", noisy((150, 156, 164), 4))
tex("computer_stand", noisy((58, 60, 66), 3))


def screen2(x, y, rng):
    if x in (0, 15) or y in (0, 15):
        return (22, 24, 28, 255)                       # bezel
    if y in (13, 14):
        return (28, 46, 80, 255) if x != 2 else (90, 200, 255, 255)  # taskbar + start button
    if 2 <= x <= 9 and 2 <= y <= 9:
        if y == 2:
            return (60, 120, 200, 255) if x < 9 else (210, 70, 70, 255)  # title bar + close
        return (238, 242, 246, 255) if not (y in (4, 6, 8) and 3 <= x <= 8 - (y % 3)) else (150, 160, 175, 255)  # text lines
    if x == 12 and y in (3, 6, 9):
        return (240, 200, 90, 255)                     # desktop icons
    t = y / 15
    return (clamp(30 + 40 * t), clamp(90 + 60 * t), clamp(170 + 40 * t), 255)  # wallpaper gradient


tex("computer_screen2", screen2)
tex("computer_keys2", lambda x, y, rng: (196, 198, 202, 255) if (x % 2 == 1 or y % 3 == 2) else (92, 96, 104, 255))

# Desk (facing north = the pupil sits on the SOUTH side looking north): thin metal legs with side rails and a
# footrest, and an open book tray under the top (opening toward the pupil).
wj(os.path.join(M, "school_desk.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "furniture_wood",
   "wood": B + "furniture_wood", "metal": B + "furniture_metal", "tray": B + "furniture_tray"},
   "elements": [
       box([0, 12, 0], [16, 14, 16], "#wood"),
       box([1, 0, 1], [2.5, 12, 2.5], "#metal"), box([13.5, 0, 1], [15, 12, 2.5], "#metal"),
       box([1, 0, 13.5], [2.5, 12, 15], "#metal"), box([13.5, 0, 13.5], [15, 12, 15], "#metal"),
       box([1.25, 2.5, 2.5], [2.25, 3.5, 13.5], "#metal"), box([13.75, 2.5, 2.5], [14.75, 3.5, 13.5], "#metal"),
       box([2.5, 2, 13.75], [13.5, 3, 14.75], "#metal"),
       box([2.5, 8.5, 2.5], [13.5, 9, 13], "#tray"),
       box([2.5, 9, 2.5], [3, 12, 13], "#tray"), box([13, 9, 2.5], [13.5, 12, 13], "#tray"),
       box([3, 9, 2.5], [13, 12, 3], "#tray")]})

# Computer (facing north = the user sits south, looking north): thin monitor on the north half, its screen on the
# SOUTH face; small shell behind, slim neck + foot; keyboard and mouse in front of the user. Sits 2 px low (desk top).
wj(os.path.join(M, "computer.json"), {"parent": "minecraft:block/block", "textures": {"particle": B + "computer_stand",
   "case": B + "computer_stand", "screen": B + "computer_screen2", "keys": B + "computer_keys2", "tray": B + "furniture_tray"},
   "elements": [
       {"from": [1.5, 2, 4], "to": [14.5, 11, 4.75], "faces": {"south": {"texture": "#screen", "uv": [0, 0, 16, 16]},
        "north": {"texture": "#case"}, "east": {"texture": "#case"}, "west": {"texture": "#case"}, "up": {"texture": "#case"},
        "down": {"texture": "#case"}}},
       box([3, 3, 3.25], [13, 10, 4], "#case"),         # shell BEHIND the screen (north side)
       box([7.25, -1.5, 2.25], [8.75, 4.5, 3.25], "#case"),  # neck behind the shell
       box([5, -2, 1.5], [11, -1.5, 5.5], "#case"),        # foot under the monitor
       {"from": [3, -2, 9], "to": [12, -1.5, 12.5], "faces": {"up": {"texture": "#keys", "uv": [0, 0, 16, 16]},
        "north": {"texture": "#tray"}, "south": {"texture": "#tray"}, "east": {"texture": "#tray"}, "west": {"texture": "#tray"},
        "down": {"texture": "#tray"}}},
       box([13, -2, 10], [14.5, -1.25, 12], "#tray")],
   "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, 2, 0], "scale": [0.625, 0.625, 0.625]}}})
print("pass 4 assets OK")
