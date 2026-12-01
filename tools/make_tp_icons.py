"""Procedural 32x32 icons for the Teleporter rework skills that have no original art (kill_point, asport).
Palette sampled from the original teleporter icons (figure grey-blue 20617e/829ba5/a8bcc4, blood ff0801/df1701,
space violet 774981/936a9c/aa01ff, pale pink c9b2b2).
Usage: python make_tp_icons.py <out_dir> [icon names...]   (reuses make_vec_icons.py helpers from this folder)"""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_vec_icons import N, new, mask_from, shade, put, line  # noqa: E402

FIG = [(0x20, 0x61, 0x7e), (0x82, 0x9b, 0xa5), (0xa8, 0xbc, 0xc4)]
RED = [(0xdf, 0x17, 0x01), (0xff, 0x08, 0x01), (0xff, 0x6e, 0x6a)]
VIO = [(0x77, 0x49, 0x81), (0x93, 0x6a, 0x9c), (0xaa, 0x01, 0xff), (0xe0, 0xc8, 0xf0)]


def figure(dx=0, dy=0):
    return lambda d: (d.ellipse([12 + dx, 3 + dy, 19 + dx, 10 + dy], fill=255),
                      d.rounded_rectangle([10 + dx, 10 + dy, 21 + dx, 21 + dy], radius=2, fill=255),
                      d.rectangle([11 + dx, 21 + dy, 14 + dx, 29 + dy], fill=255),
                      d.rectangle([17 + dx, 21 + dy, 20 + dx, 29 + dy], fill=255))


def kill_point():
    img = new()
    # faint "after-image" where the teleporter was (left), dashed trail to the target's back
    ghost = new()
    shade(ghost, mask_from(figure(-9, 1)), VIO)
    gp = ghost.load()
    for y in range(N):
        for x in range(N):
            r, g, b, a = gp[x, y]
            if a and (x + y) % 2 == 0:
                put(img, x, y, (r, g, b), 120)
    # target, seen from behind
    shade(img, mask_from(figure(3, 0)), FIG)
    # teleport flash at the target's back
    for k in range(0, 360, 45):
        a = math.radians(k)
        line(img, [(24 + math.cos(a) * 2, 15 + math.sin(a) * 2), (24 + math.cos(a) * 5, 15 + math.sin(a) * 5)], VIO[3], 200)
    # blade / wound mark in the back
    line(img, [(26, 9), (19, 18)], RED[1], 255, w=2)
    put(img, 19, 18, RED[2])
    put(img, 20, 17, RED[2])
    for (x, y) in ((18, 20), (17, 22), (19, 21)):
        put(img, x, y, RED[0])
    return img


def asport():
    img = new()
    # eye: almond outline
    cx, cy = 16, 16
    for t in range(0, 360, 3):
        a = math.radians(t)
        x = cx + math.cos(a) * 14
        y = cy + math.sin(a) * 8 * (1 - 0.25 * abs(math.cos(a)))
        put(img, round(x), round(y), FIG[2])
    # iris (space violet) + pupil = a tiny figure
    for y in range(N):
        for x in range(N):
            d = math.hypot(x - cx, y - cy)
            if d <= 6.5:
                put(img, x, y, VIO[2] if d > 4.5 else (VIO[1] if d > 3 else VIO[0]))
    for (x, y) in ((16, 13), (15, 14), (16, 14), (17, 14), (16, 15), (15, 16), (17, 16), (15, 18), (17, 18), (16, 16), (16, 17)):
        put(img, x, y, VIO[3])
    # far sight: dashed rays out of the eye (no range limit)
    for k in (-35, -15, 15, 35):
        a = math.radians(k)
        line(img, [(29, cy + math.tan(a) * 2), (31, cy + math.tan(a) * 6)], VIO[3], 180)
    # camera / map corner marks
    line(img, [(1, 2), (5, 2)], FIG[1]); line(img, [(1, 2), (1, 6)], FIG[1])
    line(img, [(26, 29), (30, 29)], FIG[1]); line(img, [(30, 25), (30, 29)], FIG[1])
    return img


if __name__ == "__main__":
    out = sys.argv[1]
    names = sys.argv[2:] or ["kill_point", "asport"]
    for n in names:
        globals()[n]().save(os.path.join(out, n + ".png"))
        print("wrote", n)
