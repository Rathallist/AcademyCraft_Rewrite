"""Generates the GeckoLib 3D gun models (Phase 6): geo/item/<gun>.geo.json, textures/item/<gun>_model.png (colour
palette), animations/item/<gun>.animation.json (empty), and models/item/<gun>.json (3D in hand, the 2D sprite from
tools/gen_guns.py in the inventory).

Usage: python tools/gen_gun_models.py <project_root> [--force]   (--force also regenerates the palette PNGs)
Orientation (fix 2026-11-15, the 45-deg sprite convention made the guns point UP in hand): same as the petal addon's
GeckoLib Japanese rifle -- the gun lies along X with the MUZZLE toward -X and its rear end (stock / grip) at x = +3.5,
thin in Z around z = 4.8, receiver top near y = +1.2; the display transforms (copied from that rifle) turn it into the
hand. Guns are written below barrel-along-+X for readability and mirrored on export. Faces sample 2x2 palette patches.
To tune how a gun sits in the hand, edit DISPLAY / SCALE below (or the generated models/item/<gun>.json).
"""
import json
import os
import sys

from PIL import Image

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
A = os.path.join(ROOT, "src/main/resources/assets/academycraft")

# Palette: name -> (patch x, patch y, colour). Each patch is 4x4 at (x, y); faces read its centre 2x2.
PAL = {
    "dark": (0, 0, (52, 54, 60)), "light": (4, 0, (104, 110, 120)), "grip": (8, 0, (36, 32, 30)), "wood": (12, 0, (118, 78, 44)),
    "yellow": (16, 0, (230, 196, 40)), "blue": (20, 0, (70, 160, 240)), "black": (24, 0, (20, 20, 22)), "red": (28, 0, (220, 40, 40)),
    "steel": (0, 4, (150, 156, 166)), "tan": (4, 4, (170, 150, 110)),
}

GUNS = {
    "pistol": [
        ("dark", [-4, 1, -1], [10, 2.5, 2]),          # slide
        ("light", [-3.5, 3.5, -0.5], [9, 0.4, 1]),    # slide top
        ("black", [6, 1.7, -0.5], [0.8, 1, 1]),       # muzzle
        ("dark", [-4, -0.5, -0.9], [9, 1.5, 1.8]),    # frame
        ("grip", [-4, -5, -0.95], [3, 4.5, 1.9]),     # grip
        ("dark", [-0.8, -2.2, -0.4], [3, 0.5, 0.8]),  # trigger guard
        ("dark", [1.7, -2.2, -0.4], [0.5, 1.7, 0.8]),
        ("black", [0, -1.8, -0.25], [0.4, 1.3, 0.5]),  # trigger
        ("black", [5, 3.5, -0.3], [0.6, 0.6, 0.6]),   # front sight
        ("black", [-3.6, 3.5, -0.4], [0.8, 0.6, 0.8]),  # rear sight
    ],
    "assault_rifle": [
        ("dark", [-5, 0, -1.2], [10, 3, 2.4]),         # receiver
        ("light", [5, 0.5, -1], [6, 2, 2]),            # handguard
        ("black", [11, 1.1, -0.5], [3.5, 0.8, 1]),     # barrel
        ("black", [14, 0.9, -0.6], [0.8, 1.2, 1.2]),   # muzzle brake
        ("grip", [-11, -0.5, -1], [6, 2.5, 2]),        # stock
        ("black", [-12, -1.8, -1.1], [1, 4.2, 2.2]),   # butt pad
        ("grip", [-3, -4, -0.9], [2, 4, 1.8]),         # pistol grip
        ("dark", [1, -5, -0.8], [2, 5, 1.6]),          # magazine
        ("dark", [1.6, -7, -0.8], [2, 2.2, 1.6]),      # magazine curve
        ("black", [-4, 3, -0.6], [8, 0.6, 1.2]),       # top rail
        ("black", [1.5, 3.6, -0.5], [2, 1.3, 1]),      # optic
        ("blue", [3.6, 4.0, -0.3], [0.2, 0.6, 0.6]),   # optic lens
        ("black", [10, 2.5, -0.2], [0.5, 1.1, 0.4]),   # front sight
        ("blue", [-4.5, 1, -1.25], [3, 0.6, 0.1]),     # Academy stripe (both sides)
        ("blue", [-4.5, 1, 1.15], [3, 0.6, 0.1]),
        ("black", [-1.5, -1.8, -0.25], [0.4, 1.3, 0.5]),  # trigger
    ],
    "shotgun": [
        ("dark", [-4, 0, -1.1], [7, 2.6, 2.2]),         # receiver
        ("dark", [3, 1.4, -0.6], [11, 1.1, 1.2]),       # barrel
        ("light", [3, 0.2, -0.6], [9, 1, 1.2]),         # magazine tube
        ("wood", [5, -0.3, -1], [5, 1.7, 2]),           # pump
        ("wood", [-11, -0.8, -1], [7, 2.6, 2]),         # stock
        ("black", [-12, -1.8, -1.1], [1, 3.9, 2.2]),    # butt pad
        ("wood", [-4, -3.4, -0.9], [2, 3.5, 1.8]),      # grip
        ("dark", [-1.5, -2.0, -0.4], [3, 0.5, 0.8]),    # trigger guard
        ("black", [-0.8, -1.7, -0.25], [0.4, 1.2, 0.5]),
        ("black", [13.3, 2.5, -0.2], [0.5, 0.6, 0.4]),  # bead sight
    ],
    "stun_gun": [
        ("yellow", [-3, 0.5, -1.1], [8, 2.8, 2.2]),     # body
        ("black", [5, 0.3, -1.2], [2.2, 3.2, 2.4]),     # cartridge
        ("blue", [7.2, 0.9, -0.6], [0.4, 0.5, 0.5]),    # electrodes
        ("blue", [7.2, 2.3, -0.6], [0.4, 0.5, 0.5]),
        ("black", [-3, -4.5, -1], [3, 5, 2]),           # grip
        ("black", [-0.2, -2.2, -0.4], [3, 0.5, 0.8]),   # trigger guard
        ("yellow", [0.6, -1.8, -0.25], [0.4, 1.3, 0.5]),  # trigger
        ("black", [1.5, -0.6, -0.5], [2.5, 1.1, 1]),    # laser module
        ("red", [4.0, -0.4, -0.2], [0.2, 0.5, 0.4]),    # laser
        ("black", [-2.8, 3.3, -0.4], [6, 0.4, 0.8]),    # top strip
    ],
}

# Index of each gun's grip cube, and where the grip centre goes (x, y) -- the assault rifle's grip position.
GRIP = {"pistol": 4, "assault_rifle": 6, "shotgun": 6, "stun_gun": 4}
HAND = (-6.5, -3.8)

# Petal addon Japanese rifle display (GeckoLib, barrel along X), scaled per gun.
SCALE = {"pistol": 1.0, "assault_rifle": 0.9, "shotgun": 0.9, "stun_gun": 1.0}


# Extra first-person translation (x, y, z) per gun, on top of the shared values (pistol lowered 2026-11-15).
FP_OFFSET = {"pistol": (0, -1.5, 0), "assault_rifle": (0, 0, 0), "shotgun": (0, 0, 0), "stun_gun": (0, 0, 0)}


def display(k, name):
    s3 = lambda v: [round(v * k, 3)] * 3
    ox, oy, oz = FP_OFFSET[name]
    return {
        "thirdperson_righthand": {"rotation": [0, 88, 0], "translation": [-4, 0.5, 5.75], "scale": s3(0.85)},
        "thirdperson_lefthand": {"rotation": [0, -88, 0], "translation": [4, 1, 6.25], "scale": s3(0.85)},
        "firstperson_righthand": {"rotation": [-6, 91, 27], "translation": [-2.75 + ox, 2 + oy, 4.5 + oz], "scale": s3(1.0)},
        "firstperson_lefthand": {"rotation": [-6, -91, -27], "translation": [2.75 - ox, 2 + oy, 4.5 + oz], "scale": s3(1.0)},
        "ground": {"translation": [-4, 2, 0], "scale": s3(0.6)},
        "fixed": {"rotation": [0, 0, 37], "translation": [-6, -2, -10.75], "scale": s3(0.8)},
        "head": {"translation": [0, 10, 0], "scale": s3(0.6)},
    }


def wj(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)


for name, cubes in GUNS.items():
    out = []
    # Place the gun so its GRIP lands where the assault rifle's grip is (that one sits right in the fist; guns
    # aligned by their rear end instead held pistols ~8 px too far up the arm -- fix 2026-11-15).
    g_origin, g_size = cubes[GRIP[name]][1], cubes[GRIP[name]][2]
    gcx, gcy = g_origin[0] + g_size[0] / 2, g_origin[1] + g_size[1] / 2
    dx, dy = HAND[0] + gcx, HAND[1] - gcy
    for mat, origin, size in cubes:
        px, py, _ = PAL[mat]
        face = {"uv": [px + 1, py + 1], "uv_size": [2, 2]}
        x = -(origin[0] + size[0]) + dx              # mirror: muzzle toward -X
        y = origin[1] + dy
        z = origin[2] + 4.8
        out.append({"origin": [round(x, 3), round(y, 3), round(z, 3)], "size": size,
                    "uv": {d: dict(face) for d in ("north", "south", "east", "west", "up", "down")}})
    wj(os.path.join(A, "geo/item", name + ".geo.json"), {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry." + name, "texture_width": 32, "texture_height": 32,
                        "visible_bounds_width": 4, "visible_bounds_height": 4, "visible_bounds_offset": [0, 0, 0]},
        "bones": [{"name": "root", "pivot": [0, 0, 0]}, {"name": "body", "parent": "root", "pivot": [0, 0, 0], "cubes": out}]}]})
    wj(os.path.join(A, "animations/item", name + ".animation.json"), {"format_version": "1.8.0", "animations": {}})
    tex = os.path.join(A, "textures/item", name + "_model.png")
    if FORCE or not os.path.exists(tex):
        img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        for _, (x, y, c) in PAL.items():
            for dx in range(4):
                for dy in range(4):
                    img.putpixel((x + dx, y + dy), c + (255,))
        img.save(tex)
    wj(os.path.join(A, "models/item", name + ".json"), {
        "loader": "neoforge:separate_transforms", "gui_light": "front",
        "base": {"parent": "builtin/entity", "display": display(SCALE[name], name),
                 "textures": {"particle": "academycraft:item/" + name}},
        "perspectives": {"gui": {"parent": "minecraft:item/generated", "textures": {"layer0": "academycraft:item/" + name}}}})
print("gun models OK")
