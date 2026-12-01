"""Generates the Phase 6 gun assets: item sprites (pixel art, tilted like a held tool), item models, magazine icons.

Usage: python tools/gen_guns.py <project_root> [--force]   (--force also regenerates existing PNGs)
Each gun is drawn horizontally (barrel to the right) then sheared up half a pixel per column so it sits diagonally in
the hand like a sword/bow ("item/handheld"). Repaint any PNG by hand (kept unless --force).
"""
import json
import os
import sys

from PIL import Image

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
A = os.path.join(ROOT, "src/main/resources/assets/academycraft")
TEX = os.path.join(A, "textures/item")
IM = os.path.join(A, "models/item")

P = {"S": (54, 56, 62), "s": (112, 118, 128), "B": (18, 18, 20), "G": (42, 37, 34), "T": (78, 80, 86), "M": (62, 64, 70),
     "a": (160, 160, 160), "W": (122, 82, 46), "w": (150, 104, 60), "Y": (232, 200, 40), "O": (90, 175, 255), "K": (34, 34, 38)}

GUNS = {
    "pistol": [
        "..ssssssssss..",
        ".SSSSSSSSSSSBB",
        ".SSSSSSSSSSS..",
        "..GGG.T.......",
        "..GGG..T......",
        "..GGGTT.......",
        "..GGG.........",
        "...GG.........",
    ],
    "assault_rifle": [
        ".....aa..ss.....",
        "SSSSSSSSSSSSSSBB",
        "SSSSSSSSSSSSSs..",
        "SS..GG.MM.......",
        "S...GG.MM.......",
        "....GGTMM.......",
        ".....G.MM.......",
    ],
    "shotgun": [
        "........sssssssB",
        "SSSSSSSSSSSSSSSB",
        "SW..GGwWWWWW....",
        "W...GG.T........",
        "....GGT.........",
    ],
    "stun_gun": [
        "..YYYYYYYYYO..",
        ".YYYYYYYYYYOO.",
        ".KKKKKKKKKK...",
        "..KKK.T.......",
        "..KKK..T......",
        "..KKKTT.......",
        "..KKK.........",
    ],
}

MAGS = {
    "pistol_magazine": ["..SS..", "..SS..", ".SSSS.", ".SYYS.", ".SSSS.", ".SSSS.", ".SSSS.", "..SS.."],
    "rifle_magazine": ["..SSS...", "..SSSS..", "..SYYS..", "...SSSS.", "...SSSS.", "....SSSS", "....SSSS"],
    "shotgun_shells": ["........", ".OO.OO.O", ".OO.OO.O", ".OO.OO.O", ".YY.YY.Y", ".YY.YY.Y"],
}


def put(img, art, x0, y0, shear):
    for r, row in enumerate(art):
        for c, ch in enumerate(row):
            if ch == ".":
                continue
            x, y = x0 + c, y0 + r - (c // 2 if shear else 0)
            if 0 <= x < 16 and 0 <= y < 16:
                img.putpixel((x, y), P[ch] + (255,))


def outline(img):
    src = img.copy()
    for y in range(16):
        for x in range(16):
            if src.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and src.getpixel((nx, ny))[3] > 0 and src.getpixel((nx, ny))[:3] != (18, 18, 20):
                        img.putpixel((x, y), (12, 12, 14, 255))
                        break


os.makedirs(TEX, exist_ok=True)
for name, art in GUNS.items():
    path = os.path.join(TEX, name + ".png")
    if FORCE or not os.path.exists(path):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        w = max(len(r) for r in art)
        put(img, art, (16 - w) // 2, 16 - len(art) - 1, True)
        outline(img)
        img.save(path)
    with open(os.path.join(IM, name + ".json"), "w") as f:
        json.dump({"parent": "minecraft:item/handheld", "textures": {"layer0": "academycraft:item/" + name}}, f, indent=2)
for name, art in MAGS.items():
    path = os.path.join(TEX, name + ".png")
    if FORCE or not os.path.exists(path):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        w = max(len(r) for r in art)
        put(img, art, (16 - w) // 2, (16 - len(art)) // 2, False)
        outline(img)
        img.save(path)
    with open(os.path.join(IM, name + ".json"), "w") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "academycraft:item/" + name}}, f, indent=2)
print("gun assets OK")
