"""Generates the Phase 5c implant assets: 16x16 item textures + item models, and the Implants terminal app icon.

Usage: python tools/gen_implants.py <project_root> [--force]   (--force also regenerates existing PNGs)
Procedural placeholder pixel art -- repaint any PNG by hand; existing PNGs are kept unless --force.
Shapes by body slot, colours by kind (ability violet, cybernetic steel, senses cyan, bio red).
"""
import json
import os
import sys

from PIL import Image, ImageDraw

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
RES = os.path.join(ROOT, "src/main/resources/assets/academycraft")
TEX = os.path.join(RES, "textures/item")
IM = os.path.join(RES, "models/item")
APP = os.path.join(RES, "textures/gui/apps/implants")
for d in (TEX, IM, APP):
    os.makedirs(d, exist_ok=True)

KIND = {  # (main, light, dark)
    "ability": ((150, 90, 220), (210, 170, 255), (70, 35, 120)),
    "cyber": ((150, 160, 172), (215, 222, 230), (60, 66, 76)),
    "senses": ((40, 190, 210), (160, 240, 250), (15, 80, 95)),
    "bio": ((205, 60, 70), (250, 150, 150), (100, 20, 30)),
}
IMPLANTS = {  # id: (slot, kind, accent)
    "cp_booster": ("brain", "ability", (255, 230, 90)),
    "calc_coprocessor": ("brain", "ability", (120, 255, 160)),
    "night_optics": ("eyes", "senses", (120, 255, 120)),
    "threat_scanner": ("eyes", "senses", (255, 80, 60)),
    "reinforced_skeleton": ("spine", "cyber", (235, 235, 220)),
    "neural_accelerator": ("spine", "ability", (120, 220, 255)),
    "overload_buffer": ("torso", "ability", (255, 150, 60)),
    "regen_cells": ("torso", "bio", (120, 255, 140)),
    "toxin_filter": ("torso", "bio", (180, 230, 60)),
    "adrenal_gland": ("torso", "bio", (255, 210, 60)),
    "grip_servos": ("arms", "cyber", (90, 200, 255)),
    "field_coil_arms": ("arms", "ability", (255, 120, 60)),
    "servo_legs": ("legs", "cyber", (90, 200, 255)),
    "subdermal_plating": ("skin", "cyber", (200, 210, 255)),
}


def px(d, pts, c):
    for p in pts:
        d.point(p, fill=c + (255,))


def rect(d, x0, y0, x1, y1, c):
    d.rectangle([x0, y0, x1, y1], fill=c + (255,))


def outline(img, dark):
    """1px dark outline around opaque pixels (classic item look)."""
    src = img.copy()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            if src.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < w and 0 <= ny < h and src.getpixel((nx, ny))[3] > 0:
                        img.putpixel((x, y), dark + (255,))
                        break


def draw(slot, main, light, dark, acc):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if slot == "brain":  # chip with pins + brain-ish lobes
        rect(d, 3, 3, 12, 12, main)
        for i in range(4, 12, 2):
            px(d, [(i, 1), (i, 2), (i, 13), (i, 14), (1, i), (2, i), (13, i), (14, i)], dark)
        rect(d, 5, 5, 10, 10, light)
        px(d, [(6, 6), (7, 7), (8, 6), (9, 7), (6, 9), (7, 8), (8, 9), (9, 8)], acc)
    elif slot == "eyes":  # lens with iris
        d.ellipse([1, 4, 14, 11], fill=main + (255,))
        d.ellipse([4, 4, 11, 11], fill=light + (255,))
        d.ellipse([6, 6, 9, 9], fill=acc + (255,))
        px(d, [(7, 7)], (20, 20, 20))
    elif slot == "spine":  # vertebrae column
        for i, y in enumerate(range(1, 15, 3)):
            rect(d, 5, y, 10, y + 1, light if i % 2 == 0 else main)
            px(d, [(4, y), (11, y)], main)
        rect(d, 7, 1, 8, 14, acc)
    elif slot == "torso":  # organ capsule
        d.ellipse([3, 2, 12, 13], fill=main + (255,))
        d.ellipse([5, 4, 10, 11], fill=light + (255,))
        rect(d, 7, 5, 8, 10, acc)
        px(d, [(6, 7), (9, 7), (6, 8), (9, 8)], acc)
    elif slot == "arms":  # forearm servo
        rect(d, 2, 6, 13, 9, main)
        rect(d, 3, 7, 12, 8, light)
        d.ellipse([10, 4, 14, 11], fill=dark + (255,))
        d.ellipse([11, 5, 13, 10], fill=acc + (255,))
        px(d, [(5, 7), (8, 8)], acc)
    elif slot == "legs":  # leg strut with knee joint
        rect(d, 6, 1, 9, 6, main)
        d.ellipse([5, 6, 10, 10], fill=acc + (255,))
        rect(d, 6, 10, 9, 13, main)
        rect(d, 5, 13, 11, 14, light)
        px(d, [(7, 2), (7, 3), (7, 11)], light)
    else:  # skin: hex plate
        rect(d, 2, 3, 13, 12, main)
        for y in range(4, 12, 3):
            for x in range(3 + (y // 3) % 2, 13, 3):
                px(d, [(x, y), (x + 1, y)], light)
        px(d, [(2, 3), (13, 3), (2, 12), (13, 12)], (0, 0, 0))
        img.putpixel((2, 3), (0, 0, 0, 0))
        img.putpixel((13, 3), (0, 0, 0, 0))
        img.putpixel((2, 12), (0, 0, 0, 0))
        img.putpixel((13, 12), (0, 0, 0, 0))
        rect(d, 7, 6, 8, 9, acc)
    outline(img, dark)
    return img


for name, (slot, kind, acc) in IMPLANTS.items():
    item = "implant_" + name
    main, light, dark = KIND[kind]
    path = os.path.join(TEX, item + ".png")
    if FORCE or not os.path.exists(path):
        draw(slot, main, light, dark, acc).save(path)
    with open(os.path.join(IM, item + ".json"), "w") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "academycraft:item/" + item}}, f, indent=2)

# App icon: white silhouette (like the other city apps) -- a head with a chip inside.
icon = os.path.join(APP, "icon.png")
if FORCE or not os.path.exists(icon):
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    W = (255, 255, 255, 255)
    d.ellipse([30, 10, 98, 86], fill=W)          # head
    d.rectangle([50, 80, 78, 100], fill=W)       # neck
    d.pieslice([14, 96, 114, 176], 180, 360, fill=W)  # shoulders
    d.rectangle([46, 30, 82, 66], fill=(0, 0, 0, 0))  # chip window
    d.rectangle([52, 36, 76, 60], fill=W)
    for i in range(54, 76, 6):
        d.rectangle([i, 30, i + 2, 34], fill=W)
        d.rectangle([i, 62, i + 2, 66], fill=W)
    img.save(icon)
print("implant assets OK")
