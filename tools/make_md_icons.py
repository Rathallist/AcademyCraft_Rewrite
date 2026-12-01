"""Procedural 32x32 icons for the Meltdowner rework skills that have no original art.
Palette sampled from the original meltdowner icons (greens 00cc02..e5ffe2, white cores, figure grey-blue 829ba5/20617e).
Usage: python make_md_icons.py <out_dir> [icon names...]   (reuses make_vec_icons.py helpers from this folder)"""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_vec_icons import N, new, mask_from, shade, put, line  # noqa: E402
from PIL import Image  # noqa: E402

G = [(0x00, 0xcc, 0x02), (0x2b, 0xed, 0x2d), (0x73, 0xff, 0x74), (0x88, 0xff, 0x8d),
     (0xaf, 0xff, 0xaf), (0xca, 0xff, 0xc4), (0xe5, 0xff, 0xe2), (0xff, 0xff, 0xff)]
FIG = [(0x20, 0x61, 0x7e), (0x82, 0x9b, 0xa5), (0xa8, 0xbc, 0xc4)]


def glow_dot(img, x, y, r, a=255):
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            d = math.hypot(dx, dy)
            if d <= r:
                c = G[7] if d < r * 0.35 else (G[5] if d < r * 0.7 else G[3])
                put(img, x + dx, y + dy, c, a)


def particle_wave_cannon():
    img = new()
    # diagonal beam bottom-left -> top-right, layered outer -> core
    a, b = (5, 27), (31, 1)
    line(img, [a, b], G[1], 140, w=9)
    line(img, [a, b], G[2], 255, w=6)
    line(img, [a, b], G[5], 255, w=4)
    line(img, [a, b], G[7], 255, w=2)
    # wave rings around the beam (ellipses across the axis)
    for t, rr in ((0.35, 6), (0.62, 5), (0.85, 4)):
        cx, cy = a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t
        for k in range(0, 360, 12):
            ang = math.radians(k)
            # ring perpendicular to the beam: major axis along (1,1)/sqrt2, minor along beam
            u = (math.cos(ang) * rr, math.sin(ang) * rr * 0.35)
            x = cx + u[0] * 0.7071 + u[1] * 0.7071
            y = cy + u[0] * 0.7071 - u[1] * 0.7071
            put(img, round(x), round(y), G[4], 230)
    # charged origin
    glow_dot(img, 5, 27, 4)
    for (x, y) in ((1, 21), (10, 30), (2, 31), (12, 24)):
        put(img, x, y, G[3])
    return img


def electron_body_constitution():
    img = new()
    # aura (soft green outline around the body)
    body = lambda d: (d.ellipse([12, 3, 20, 11], fill=255), d.rounded_rectangle([10, 11, 22, 23], radius=3, fill=255),
                      d.rectangle([11, 22, 15, 30], fill=255), d.rectangle([17, 22, 21, 30], fill=255),
                      d.rectangle([7, 12, 10, 21], fill=255), d.rectangle([22, 12, 25, 21], fill=255))
    m = mask_from(body)
    aura = Image.new("L", (N, N), 0)
    mp, ap = m.load(), aura.load()
    for y in range(N):
        for x in range(N):
            if mp[x, y] == 0 and any(0 <= x + dx < N and 0 <= y + dy < N and mp[x + dx, y + dy]
                                     for dx in (-2, -1, 0, 1, 2) for dy in (-2, -1, 0, 1, 2)):
                ap[x, y] = 255
    px = img.load()
    for y in range(N):
        for x in range(N):
            if ap[x, y]:
                near = any(0 <= x + dx < N and 0 <= y + dy < N and mp[x + dx, y + dy] for dx in (-1, 0, 1) for dy in (-1, 0, 1))
                px[x, y] = (G[3] if near else G[1]) + ((255 if near else 150),)
    shade(img, m, FIG)
    # an incoming electron bolt bursting on the aura (top-left)
    line(img, [(0, 4), (4, 7), (2, 9), (7, 12)], G[5], 255)
    for (x, y) in ((8, 10), (6, 14), (9, 15)):
        put(img, x, y, G[7])
    # orbiting electrons
    for (x, y) in ((27, 6), (4, 26), (28, 26)):
        glow_dot(img, x, y, 1)
    return img


def hard_electron_construct():
    img = new()
    # a big particle arm/fist reaching up-right
    arm = lambda d: (d.polygon([(2, 31), (9, 31), (19, 18), (13, 13)], fill=255),
                     d.rounded_rectangle([13, 4, 28, 18], radius=3, fill=255))
    m = mask_from(arm)
    shade(img, m, [G[1], G[3], G[5]])
    # knuckle lines + thumb
    for x in (17, 21, 25):
        line(img, [(x, 6), (x, 12)], G[1], 255)
    thumb = mask_from(lambda d: d.rounded_rectangle([11, 13, 20, 18], radius=2, fill=255))
    shade(img, thumb, [G[1], G[4], G[6]])
    # glowing core seams along the arm
    line(img, [(5, 30), (14, 18)], G[7], 255)
    # particles shedding off
    for (x, y) in ((30, 2), (31, 9), (29, 20), (24, 22), (10, 9), (1, 24), (14, 27)):
        put(img, x, y, G[6])
        put(img, x, y + 1, G[3], 150)
    return img


ICONS = dict(particle_wave_cannon=particle_wave_cannon, electron_body_constitution=electron_body_constitution,
             hard_electron_construct=hard_electron_construct)

if __name__ == "__main__":
    out = sys.argv[1]
    names = sys.argv[2:] or list(ICONS)
    sc = 8
    sheet = Image.new("RGBA", (len(names) * (N * sc + 8), N * sc), (40, 40, 40, 255))
    for i, n in enumerate(names):
        im = ICONS[n]()
        im.save(os.path.join(out, n + ".png"))
        sheet.alpha_composite(im.resize((N * sc, N * sc), Image.NEAREST), (i * (N * sc + 8), 0))
    sheet.save(os.path.join(out, "_preview.png"))
