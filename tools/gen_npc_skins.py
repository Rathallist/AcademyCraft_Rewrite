"""Generates Academy City NPC skins (vanilla 64x64 player skin layout, classic/wide arms).

Usage: python tools/gen_npc_skins.py <project_root> [--force]
Writes src/main/resources/assets/academycraft/textures/entity/npc/<name>.png. Existing PNGs are kept (hand-repainted
art survives) unless --force. Procedural placeholder art: each body part gets a vertical color profile (rows from
the top of the part) + noise, then details (faces, hair, armbands, visors...).
"""
import os
import random
import sys

from PIL import Image

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
OUT = os.path.join(ROOT, "src/main/resources/assets/academycraft/textures/entity/npc")
os.makedirs(OUT, exist_ok=True)

# (u, v, w, h, d) box origins of the 64x64 layout: faces = top, bottom, right, front, left, back.
PARTS = {
    "head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8),
    "body": (16, 16, 8, 12, 4), "jacket": (16, 32, 8, 12, 4),
    "rarm": (40, 16, 4, 12, 4), "rsleeve": (40, 32, 4, 12, 4),
    "larm": (32, 48, 4, 12, 4), "lsleeve": (48, 48, 4, 12, 4),
    "rleg": (0, 16, 4, 12, 4), "rpants": (0, 32, 4, 12, 4),
    "lleg": (16, 48, 4, 12, 4), "lpants": (0, 48, 4, 12, 4),
}


def faces(part):
    u, v, w, h, d = PARTS[part]
    return {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }


class Skin:
    def __init__(self, seed):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.rng = random.Random(seed)

    def px(self, x, y, c, noise=6):
        n = self.rng.randint(-noise, noise) if noise else 0
        self.img.putpixel((x, y), tuple(max(0, min(255, ch + n)) for ch in c[:3]) + ((c[3] if len(c) > 3 else 255),))

    def part(self, part, profile, noise=6, sides=("top", "bottom", "right", "front", "left", "back")):
        """profile(row, col, face_name, face_w) -> color or None; row is 0..h-1 down the part (top/bottom faces use -1/h)."""
        f = faces(part)
        h = PARTS[part][3]
        for name in sides:
            fx, fy, fw, fh = f[name]
            for x in range(fw):
                for y in range(fh):
                    row = -1 if name == "top" else (h if name == "bottom" else y)
                    c = profile(row, x, name, fw)
                    if c is not None:
                        self.px(fx + x, fy + y, c, noise)

    def face_px(self, part, face, x, y, c, noise=0):
        fx, fy, _, _ = faces(part)[face]
        self.px(fx + x, fy + y, c, noise)

    def save(self, name):
        path = os.path.join(OUT, name + ".png")
        if FORCE or not os.path.exists(path):
            self.img.save(path)


SKIN = [(236, 196, 164), (224, 180, 146), (246, 210, 180)]
HAIR = {"black": (34, 30, 32), "brown": (110, 70, 40), "blonde": (226, 196, 120), "teal": (60, 120, 130),
        "grey": (150, 150, 155), "pink": (220, 130, 150)}


def head(s, skin, hair, long_hair=False, eyes=(60, 90, 160), glasses=False, female=False, shades=False):
    def strands(col, row):
        # Same vertical strand pattern as the 3D hair pieces (tools/gen_npc_layer.py) so skin and pieces match.
        k = 1.0 + ((((col * 7) % 5) - 2) * 7) / 250.0 - 0.1 * max(0, row) / 8.0
        return tuple(int(c * k) for c in hair)

    def prof(row, col, face, fw):
        if face == "top":
            return strands(col, 0)
        if face == "bottom":
            return skin
        if face == "back":
            return strands(col, row) if row < 7 else skin
        if row <= 1:
            return strands(col, row)  # fringe / hairline all around
        if face in ("right", "left"):
            # Short hair: no hair below the temples (the old full-height edge columns looked like sideburns).
            return strands(col, row) if (row <= 3 or long_hair) else skin
        return skin
    s.part("head", prof, noise=2)
    dark = tuple(int(c * 0.45) for c in hair)
    lash = (34, 26, 30)
    hi = tuple(min(255, int(c * 1.6) + 40) for c in eyes)
    # Fringe edge, eyebrows
    for x in (0, 1, 6, 7):
        s.face_px("head", "front", x, 2, hair, 3)
    for x in (1, 2, 5, 6):
        s.face_px("head", "front", x, 2, dark if x in (2, 5) else hair, 0)
    if shades:
        for x in range(1, 7):
            s.face_px("head", "front", x, 3, (20, 20, 24))
            s.face_px("head", "front", x, 4, (20, 20, 24) if x not in (3, 4) else skin)
        s.face_px("head", "front", 2, 3, (90, 90, 100))
        s.face_px("head", "front", 5, 3, (90, 90, 100))
    else:
        # Eyes: lash line on top, iris below with a highlight, white on the outer side.
        for x in (1, 2):
            s.face_px("head", "front", x, 3, lash)
        for x in (5, 6):
            s.face_px("head", "front", x, 3, lash)
        s.face_px("head", "front", 1, 4, (250, 250, 250))
        s.face_px("head", "front", 2, 4, eyes)
        s.face_px("head", "front", 5, 4, eyes)
        s.face_px("head", "front", 6, 4, (250, 250, 250))
        s.face_px("head", "front", 2, 3, hi if female else lash)
        s.face_px("head", "front", 5, 3, hi if female else lash)
    # Mouth, blush
    s.face_px("head", "front", 3, 6, (200, 120, 115))
    s.face_px("head", "front", 4, 6, (186, 108, 104))
    if female:
        s.face_px("head", "front", 1, 5, (240, 170, 160))
        s.face_px("head", "front", 6, 5, (240, 170, 160))
    if glasses:
        for x in (1, 2, 5, 6):
            s.face_px("head", "front", x, 3, (40, 40, 45))
        s.face_px("head", "front", 3, 3, (40, 40, 45))
        s.face_px("head", "front", 4, 3, (40, 40, 45))


def limbs_skin(s, part, top_color, cuff_row, skin, hand=True):
    s.part(part, lambda r, c, f, fw: top_color if r < cuff_row else skin)


def tokiwadai(s, skin, hair, hair_long, eyes, armband=None):
    head(s, skin, hair, hair_long, eyes, female=True)
    shirt, vest, skirt_a, skirt_b = (240, 240, 236), (210, 190, 150), (110, 112, 125), (90, 92, 104)

    def body(row, col, face, fw):
        if face == "top":
            return shirt
        if row <= 0:
            return shirt
        if row < 8:
            if face == "front" and row in (1, 2) and col in (3, 4):
                return (150, 40, 50)  # ribbon
            return vest
        return skirt_a if (row + col) % 2 else skirt_b
    s.part("body", body)
    # Short sleeves (longer for Judgment: the 3D armband sits on the sleeve, rows 3-5).
    for arm in ("rarm", "larm"):
        s.part(arm, lambda r, c, f, fw: shirt if r < (6 if armband else 4) else skin)
    for leg in ("rleg", "lleg"):
        s.part(leg, lambda r, c, f, fw: (skirt_a if (r + c) % 2 else skirt_b) if r < 3 else
               skin if r < 8 else (245, 245, 245) if r < 11 else (90, 55, 35))


def gakuran(s, skin, hair, eyes):
    head(s, skin, hair, False, eyes)
    black, collar, button = (28, 30, 38), (230, 230, 230), (210, 175, 70)

    def body(row, col, face, fw):
        if face == "front" and row == 0 and col in (3, 4):
            return collar
        if face == "front" and col == 3 and row in (2, 4, 6, 8):
            return button
        return black
    s.part("body", body, noise=4)
    for arm in ("rarm", "larm"):
        s.part(arm, lambda r, c, f, fw: skin if r >= 11 else black, noise=4)
    for leg in ("rleg", "lleg"):
        s.part(leg, lambda r, c, f, fw: (20, 20, 24) if r >= 11 else black, noise=4)


def anti_skill(s, skin):
    """Per Desktop/toaru/Anti-Skill refs: lavender-slate fatigues, black tactical vest with white chest stripes, black
    gloves, knee pads, brown boots, sunglasses; the open-face dark helmet is a 3D layer piece."""
    fatigue, fatigue_d, vest, stripe, glove, boot, pad = (128, 124, 160), (104, 100, 136), (34, 34, 40), (230, 230, 230), (24, 24, 28), (110, 80, 50), (44, 44, 50)
    head(s, skin, (40, 34, 30), False, shades=True)

    def body(row, col, face, fw):
        if face in ("front", "back", "right", "left") and row <= 8:
            if face == "front" and row in (3, 5) and 1 <= col <= 6:
                return stripe
            if face == "front" and col in (1, 6) and row in (1, 2):
                return (54, 54, 62)  # pouches
            return vest
        if row in (9,):
            return (50, 42, 34)  # belt
        return fatigue
    s.part("body", body, noise=4)
    for arm in ("rarm", "larm"):
        s.part(arm, lambda r, c, f, fw: (60, 60, 70) if r < 2 else glove if r >= 10 else fatigue_d if r in (5, 6) else fatigue, noise=4)
    for leg in ("rleg", "lleg"):
        s.part(leg, lambda r, c, f, fw: boot if r >= 10 else pad if (r in (5, 6) and f in ("front", "right", "left")) else
               fatigue_d if r in (2, 3) else fatigue, noise=4)


def researcher(s, skin, hair):
    head(s, skin, hair, False, (70, 70, 80), glasses=True)
    coat, shirt, tie, pants = (238, 240, 242), (170, 190, 215), (60, 70, 120), (60, 62, 70)

    def body(row, col, face, fw):
        if face == "front" and col in (3, 4) and row < 8:
            return tie if col == 3 and row >= 1 else shirt
        return coat
    s.part("body", body, noise=4)
    for arm in ("rarm", "larm"):
        s.part(arm, lambda r, c, f, fw: skin if r >= 11 else coat, noise=4)
    for leg in ("rleg", "lleg"):
        s.part(leg, lambda r, c, f, fw: coat if r < 3 else (30, 30, 34) if r >= 11 else pants, noise=4)


GREEN = (60, 160, 70)
specs = {
    "student_f_0": lambda s: tokiwadai(s, SKIN[0], HAIR["brown"], True, (120, 80, 50)),
    "student_f_1": lambda s: tokiwadai(s, SKIN[2], HAIR["black"], True, (60, 60, 70)),
    "student_f_2": lambda s: tokiwadai(s, SKIN[1], HAIR["blonde"], True, (60, 110, 180)),
    "student_m_0": lambda s: gakuran(s, SKIN[0], HAIR["black"], (60, 60, 70)),
    "student_m_1": lambda s: gakuran(s, SKIN[1], HAIR["brown"], (100, 70, 50)),
    "student_m_2": lambda s: gakuran(s, SKIN[2], HAIR["teal"], (60, 120, 130)),
    "judgment_0": lambda s: tokiwadai(s, SKIN[2], HAIR["pink"], True, (150, 90, 60), armband=GREEN),
    "judgment_1": lambda s: tokiwadai(s, SKIN[0], HAIR["black"], True, (60, 60, 70), armband=GREEN),
    "anti_skill_0": lambda s: anti_skill(s, SKIN[1]),
    "researcher_0": lambda s: researcher(s, SKIN[0], HAIR["grey"]),
}
for i, (name, fn) in enumerate(specs.items()):
    sk = Skin(1000 + i)
    fn(sk)
    sk.save(name)
print("ok", len(specs))
