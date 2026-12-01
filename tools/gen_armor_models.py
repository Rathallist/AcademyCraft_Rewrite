"""Generates the Phase 6b GeckoLib ARMOR (worn 3D models) + inventory icons.

Outputs (per set): geo/armor/<set>.geo.json, textures/armor/<set>.png (colour palette), animations/armor/<set>.animation.json
(empty); per item: textures/item/<item>.png (vanilla iron armour sprite gradient-mapped to the set's colours, read from
the NeoForge resources jar) + models/item/<item>.json. Also the Judgment armband icon.

Usage: python tools/gen_armor_models.py <project_root> [--force]   (--force also overwrites the PNGs)

Coordinate convention (same as the Fate addon's golden_armor.geo.json, checked 2026-11-15): absolute PLAYER-MODEL space,
y up from the feet (legs 0..12, body 12..24, head 24..32), the RIGHT arm/leg at NEGATIVE x (right arm x -8..-4, right
leg x -4..0). Bones: armorHead (pivot 0,24,0), armorBody (0,24,0), armorRightArm (-5,22,0), armorLeftArm (5,22,0),
armorRightLeg / armorRightBoot (-1.9,12,0), armorLeftLeg / armorLeftBoot (1.9,12,0). Write the RIGHT side only:
"arm" / "leg" / "boot" lists are mirrored (x -> -(x+w)) onto the left bone. Faces sample a 2x2 palette patch.
"""
import io
import json
import os
import sys
import zipfile

from PIL import Image

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
A = os.path.join(ROOT, "src/main/resources/assets/academycraft")
JAR = os.path.join(ROOT, "build/moddev/artifacts")

# ---- palettes: name -> colour (patches are laid out automatically, 4x4 each) -------------------------------------
PAL = {
    "riot": {"shell": (62, 68, 64), "rim": (24, 24, 26), "visor": (170, 205, 225, 90), "steel": (150, 156, 166),
             "pants": (38, 44, 80),
             "vest": (34, 36, 42), "stripe": (232, 232, 236), "pouch": (68, 72, 62), "pad": (46, 48, 54),
             "glove": (22, 22, 24), "boot": (118, 96, 66), "sole": (30, 28, 26)},
    "insulated": {"rubber": (58, 60, 66), "yellow": (232, 186, 34), "visor": (28, 38, 58), "glove": (226, 150, 28),
                  "boot": (26, 26, 28), "seam": (40, 42, 46)},
    "judgment": {"vest": (206, 190, 150), "shirt": (236, 236, 238), "tie": (36, 128, 100), "trousers": (84, 86, 96),
                 "belt": (28, 28, 30), "shoe": (92, 58, 38), "sock": (240, 240, 240)},
}

# ---- models (right side only for limbs) ---------------------------------------------------------------------------
SETS = {
    "riot": {
        "head": [
            ("shell", [-4.6, 28.4, -4.6], [9.2, 3.8, 9.2]),       # helmet dome
            ("rim", [-4.8, 28.2, -4.8], [9.6, 0.4, 9.6]),          # rim band
            ("shell", [-4.6, 25.0, 3.4], [9.2, 3.4, 1.2]),         # neck guard
            ("shell", [-4.8, 25.6, -2.6], [0.6, 2.8, 5.8]),        # ear covers
            ("shell", [4.2, 25.6, -2.6], [0.6, 2.8, 5.8]),
            ("visor", [-4.4, 24.4, -5.1], [8.8, 3.9, 0.4]),        # clear face shield, down over the face (translucent)
            ("rim", [-4.5, 28.0, -5.2], [9.0, 0.4, 0.6]),          # shield top edge, under the helmet rim
            ("steel", [-5.0, 27.4, -5.1], [0.4, 0.9, 2.6]),        # shield arms back to the hinges
            ("steel", [4.6, 27.4, -5.1], [0.4, 0.9, 2.6]),
            ("steel", [-5.1, 27.2, -2.8], [0.5, 1.3, 1.3]),        # hinges on the ear covers
            ("steel", [4.6, 27.2, -2.8], [0.5, 1.3, 1.3]),
            ("rim", [-4.4, 24.3, -1.2], [0.3, 1.8, 0.5]),          # chin straps
            ("rim", [4.1, 24.3, -1.2], [0.3, 1.8, 0.5]),
        ],
        "body": [
            # Cloth layers clear the skin's OUTER layer (jacket/sleeve/pants overlay = +0.25 px) or it pokes through.
            ("pants", [-4.45, 11.6, -2.45], [8.9, 12.8, 4.9]),     # dark-blue tunic under the plates, meets the pants
            ("vest", [-4.5, 14.0, -2.9], [9.0, 9.8, 0.9]),         # front plate
            ("vest", [-4.5, 14.0, 2.0], [9.0, 9.8, 0.9]),          # back plate
            ("vest", [-4.7, 14.0, -2.0], [0.7, 9.8, 4.0]),         # sides
            ("vest", [4.0, 14.0, -2.0], [0.7, 9.8, 4.0]),
            ("vest", [-3.0, 23.2, -3.0], [6.0, 1.0, 0.7]),         # collar
            ("stripe", [-3.6, 20.8, -2.95], [3.0, 0.45, 0.1]),     # reflective stripes (wearer's right chest)
            ("stripe", [-3.6, 20.0, -2.95], [3.0, 0.45, 0.1]),
            ("stripe", [-3.6, 19.2, -2.95], [3.0, 0.45, 0.1]),
            ("stripe", [0.8, 19.0, -2.95], [0.5, 2.3, 0.1]),       # emblem on the left chest
            ("stripe", [1.6, 19.0, -2.95], [0.5, 2.3, 0.1]),
            ("stripe", [2.4, 19.0, -2.95], [0.5, 2.3, 0.1]),
            ("stripe", [0.8, 19.0, -2.95], [2.1, 0.45, 0.1]),
            ("stripe", [-3.0, 20.2, 2.85], [6.0, 0.9, 0.1]),       # back stripe
            ("pouch", [-3.7, 14.6, -3.6], [2.2, 2.4, 0.8]),        # waist pouches
            ("pouch", [-1.1, 14.6, -3.6], [2.2, 2.4, 0.8]),
            ("pouch", [1.5, 14.6, -3.6], [2.2, 2.4, 0.8]),
        ],
        "arm": [
            # Pads overlap the arm surface so they stay attached (slim arms: the renderer narrows the arm bone).
            ("pants", [-8.5, 14.2, -2.45], [5.0, 10.0, 4.9]),      # dark-blue sleeve (same cloth as tunic / pants)
            ("pad", [-8.6, 23.6, -2.7], [5.2, 1.2, 5.4]),          # shoulder cap, resting on the arm top
            ("pad", [-8.6, 21.4, -2.7], [0.7, 2.3, 5.4]),          # shoulder flap down the outer side
            ("pad", [-8.55, 16.4, -2.3], [0.7, 2.4, 4.6]),         # elbow pad (outer side)
            ("glove", [-8.4, 11.5, -2.4], [4.8, 2.9, 4.8]),        # glove (closes past the hand's end + skin overlay)
        ],
        "leg": [
            ("pants", [-4.4, 3.0, -2.45], [4.85, 9.25, 4.9]),      # plain dark-blue trousers (user 2026-11-15)
            ("pad", [-4.55, 4.4, -2.6], [5.15, 2.4, 5.2]),         # knee pad strap, all the way round the leg
            ("pad", [-4.3, 4.1, -3.0], [4.4, 3.0, 0.5]),           # knee pad cap on the front
        ],
        "boot": [
            ("boot", [-4.3, 0.0, -2.6], [4.6, 3.6, 5.0]),          # combat boot
            ("boot", [-4.2, 0.0, -3.4], [4.4, 1.6, 0.9]),          # toe
            ("sole", [-4.4, 0.0, -3.5], [4.8, 0.4, 6.0]),          # sole
            ("sole", [-4.4, 3.2, -2.7], [4.8, 0.5, 5.2]),          # boot top band
        ],
    },
    "insulated": {
        "head": [
            ("rubber", [-4.6, 23.4, -4.6], [9.2, 9.0, 9.2]),       # full hood (down past the chin)
            ("visor", [-3.4, 26.4, -4.85], [6.8, 2.6, 0.3]),       # tinted visor
            ("seam", [-3.6, 26.2, -4.9], [7.2, 0.25, 0.1]),        # visor frame
            ("seam", [-3.6, 29.0, -4.9], [7.2, 0.25, 0.1]),
            ("yellow", [-0.6, 32.3, -4.7], [1.2, 0.3, 9.4]),       # warning stripe over the top
            ("seam", [-1.5, 24.0, -4.9], [3.0, 1.2, 0.4]),         # breathing filter
        ],
        "body": [
            ("rubber", [-4.4, 11.8, -2.4], [8.8, 12.4, 4.8]),      # suit torso
            ("yellow", [-4.5, 18.6, -2.5], [9.0, 0.9, 5.0]),       # chest band
            ("yellow", [-0.2, 20.4, -2.55], [0.9, 2.0, 0.1]),      # lightning bolt emblem
            ("yellow", [-0.8, 19.8, -2.55], [1.0, 0.8, 0.1]),
            ("yellow", [-1.2, 21.7, -2.55], [1.0, 0.8, 0.1]),
            ("seam", [-0.15, 12.0, -2.5], [0.3, 6.5, 0.1]),        # zip
            ("seam", [-3.0, 14.2, 2.45], [6.0, 3.0, 0.4]),         # battery/ground pack
        ],
        "arm": [
            ("rubber", [-8.4, 13.6, -2.4], [4.8, 10.6, 4.8]),      # sleeve
            ("yellow", [-8.5, 14.0, -2.5], [5.0, 0.8, 5.0]),       # cuff band
            ("glove", [-8.6, 11.6, -2.6], [5.2, 2.6, 5.2]),        # lineman's glove
        ],
        "leg": [
            ("rubber", [-4.3, 2.8, -2.4], [4.6, 9.4, 4.8]),
            ("yellow", [-4.4, 5.6, -2.5], [4.8, 0.8, 5.0]),        # knee band
        ],
        "boot": [
            ("boot", [-4.4, 0.0, -2.6], [4.9, 4.4, 5.2]),          # rubber boot
            ("yellow", [-4.3, 0.0, -3.3], [4.6, 1.4, 0.8]),        # toe cap
            ("yellow", [-4.5, 3.8, -2.7], [5.1, 0.5, 5.4]),        # top rim
        ],
    },
    "judgment": {
        "head": [],
        "body": [
            # The white shirt stays UNDER the vest (thinner); the vest covers the shoulders' top face.
            ("vest", [-4.35, 13.4, -2.35], [8.7, 10.95, 4.7]),     # sweater vest
            ("tie", [-0.6, 19.2, -2.5], [1.2, 5.0, 0.2]),          # tie
            ("shirt", [-4.2, 11.8, -2.2], [8.4, 1.8, 4.4]),        # shirt hem below the vest
        ],
        "arm": [
            ("shirt", [-8.2, 14.6, -2.2], [4.4, 9.5, 4.4]),        # shirt sleeve
            ("shirt", [-8.25, 14.3, -2.25], [4.5, 0.6, 4.5]),      # cuff
        ],
        "leg": [
            ("trousers", [-4.25, 1.4, -2.25], [4.5, 10.8, 4.5]),
            ("belt", [-4.35, 10.9, -2.35], [4.7, 0.9, 4.7]),
        ],
        "boot": [
            ("sock", [-4.15, 1.2, -2.2], [4.3, 1.0, 4.4]),
            ("shoe", [-4.25, 0.0, -2.9], [4.5, 1.4, 5.2]),         # loafer
        ],
    },
}

# ---- items: id -> (set, piece kind for the icon sprite, gradient dark, gradient light) ------------------------------
ITEMS = {
    "riot_helmet": ("riot", "helmet", (20, 22, 22), (120, 130, 124)),
    "riot_vest": ("riot", "chestplate", (16, 16, 20), (96, 100, 112)),
    "riot_leggings": ("riot", "leggings", (18, 22, 44), (70, 80, 140)),
    "riot_boots": ("riot", "boots", (52, 38, 24), (178, 150, 108)),
    "insulated_hood": ("insulated", "helmet", (24, 24, 28), (130, 132, 140)),
    "insulated_suit": ("insulated", "chestplate", (24, 24, 28), (130, 132, 140)),
    "insulated_leggings": ("insulated", "leggings", (24, 24, 28), (130, 132, 140)),
    "insulated_boots": ("insulated", "boots", (12, 12, 14), (90, 90, 96)),
    "judgment_jacket": ("judgment", "chestplate", (110, 96, 64), (236, 224, 190)),
    "judgment_trousers": ("judgment", "leggings", (34, 36, 44), (130, 132, 146)),
    "judgment_shoes": ("judgment", "boots", (40, 22, 12), (150, 100, 66)),
}
# Accent painted over the recoloured sprite: item -> list of (x, y, colour) pixels.
ACCENT = {
    "insulated_hood": [(x, 6, (232, 186, 34)) for x in range(5, 11)],
    "insulated_suit": [(x, 8, (232, 186, 34)) for x in range(3, 13)],
    "insulated_boots": [(x, 12, (232, 186, 34)) for x in range(2, 14)],
    "riot_vest": [(x, 6, (232, 232, 236)) for x in range(4, 8)] + [(x, 8, (232, 232, 236)) for x in range(4, 8)],
    "judgment_jacket": [(7, y, (36, 128, 100)) for y in range(4, 10)] + [(8, y, (36, 128, 100)) for y in range(4, 10)],
}


def wj(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)


def layout(pal):
    """Palette name -> (patch x, patch y): 8 patches per row of a 32x32 texture."""
    return {n: ((k % 8) * 4, (k // 8) * 4) for k, n in enumerate(pal)}


def cube(spot, origin, size):
    px, py = spot
    face = {"uv": [px + 1, py + 1], "uv_size": [2, 2]}
    return {"origin": [round(v, 3) for v in origin], "size": size,
            "uv": {d: dict(face) for d in ("north", "south", "east", "west", "up", "down")}}


def mirror(origin, size):
    return [-(origin[0] + size[0]), origin[1], origin[2]]


def bones_for(name, spec, spots):
    def cubes(lst, mirrored=False):
        return [cube(spots[m], mirror(o, s) if mirrored else o, s) for m, o, s in lst]

    return [
        {"name": "armorHead", "pivot": [0, 24, 0], "cubes": cubes(spec["head"])},
        {"name": "armorBody", "pivot": [0, 24, 0], "cubes": cubes(spec["body"])},
        {"name": "armorRightArm", "pivot": [-5, 22, 0], "cubes": cubes(spec["arm"])},
        {"name": "armorLeftArm", "pivot": [5, 22, 0], "cubes": cubes(spec["arm"], True)},
        {"name": "armorRightLeg", "pivot": [-1.9, 12, 0], "cubes": cubes(spec["leg"])},
        {"name": "armorLeftLeg", "pivot": [1.9, 12, 0], "cubes": cubes(spec["leg"], True)},
        {"name": "armorRightBoot", "pivot": [-1.9, 12, 0], "cubes": cubes(spec["boot"])},
        {"name": "armorLeftBoot", "pivot": [1.9, 12, 0], "cubes": cubes(spec["boot"], True)},
    ]


for name, spec in SETS.items():
    pal = PAL[name]
    spots = layout(pal)
    wj(os.path.join(A, "geo/armor", name + ".geo.json"), {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry." + name, "texture_width": 32, "texture_height": 32,
                        "visible_bounds_width": 3, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1.5, 0]},
        "bones": bones_for(name, spec, spots)}]})
    wj(os.path.join(A, "animations/armor", name + ".animation.json"), {"format_version": "1.8.0", "animations": {}})
    tex = os.path.join(A, "textures/armor", name + ".png")
    if FORCE or not os.path.exists(tex):
        os.makedirs(os.path.dirname(tex), exist_ok=True)
        img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        for n, (x, y) in spots.items():
            c = pal[n]
            for dx in range(4):
                for dy in range(4):
                    # A slightly lighter top-left pixel per quadrant gives big flat faces a hint of texture.
                    shade = 10 if (dx + dy) % 3 == 0 else 0
                    alpha = c[3] if len(c) > 3 else 255   # translucent patches (riot face shield)
                    img.putpixel((x + dx, y + dy), tuple(min(255, v + shade) for v in c[:3]) + (alpha,))
        img.save(tex)

# ---- icons -------------------------------------------------------------------------------------------------------
jar = next((os.path.join(JAR, f) for f in os.listdir(JAR) if f.endswith("minecraft-resources.jar")), None)
if jar is None:
    sys.exit("resources jar not found under build/moddev/artifacts (run a gradle build once)")
with zipfile.ZipFile(jar) as z:
    vanilla = {k: Image.open(io.BytesIO(z.read("assets/minecraft/textures/item/iron_%s.png" % k))).convert("RGBA")
               for k in ("helmet", "chestplate", "leggings", "boots")}


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


for item, (_set, kind, dark, light) in ITEMS.items():
    out = os.path.join(A, "textures/item", item + ".png")
    if FORCE or not os.path.exists(out):
        src = vanilla[kind]
        img = Image.new("RGBA", src.size, (0, 0, 0, 0))
        lum = [sum(src.getpixel((x, y))[:3]) / 765 for x in range(16) for y in range(16) if src.getpixel((x, y))[3]]
        lo, hi = min(lum), max(lum)
        for x in range(16):
            for y in range(16):
                r, g, b, a = src.getpixel((x, y))
                if a:
                    t = ((r + g + b) / 765 - lo) / max(1e-6, hi - lo)
                    img.putpixel((x, y), lerp(dark, light, t) + (a,))
        for x, y, c in ACCENT.get(item, []):
            if img.getpixel((x, y))[3]:
                img.putpixel((x, y), c + (255,))
        img.save(out)
    wj(os.path.join(A, "models/item", item + ".json"),
       {"parent": "minecraft:item/generated", "textures": {"layer0": "academycraft:item/" + item}})

# Judgment armband icon: teal-green band, two white stripes, white-outlined shield.
out = os.path.join(A, "textures/item/judgment_armband.png")
if FORCE or not os.path.exists(out):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    band, dark, white = (38, 150, 120), (24, 100, 80), (240, 240, 240)
    for x in range(1, 15):
        for y in range(4, 12):
            img.putpixel((x, y), (dark if y in (4, 11) else band) + (255,))
    for x in range(1, 15):
        img.putpixel((x, 5), white + (255,))
        img.putpixel((x, 10), white + (255,))
    shield = ["0110", "1001", "1001", "0110"]
    for dy, row in enumerate(shield):
        for dx, ch in enumerate(row):
            if ch == "1":
                img.putpixel((6 + dx, 6 + dy), white + (255,))
    img.save(out)
wj(os.path.join(A, "models/item/judgment_armband.json"),
   {"parent": "minecraft:item/generated", "textures": {"layer0": "academycraft:item/judgment_armband"}})
print("armor models OK")
