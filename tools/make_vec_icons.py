"""Procedural 32x32 pixel icons for the Vector Manipulation skills that have no original art.
Palette sampled from the original vecmanip icons (no black outlines; edges = darker shade of the fill)."""
import math, sys
from PIL import Image, ImageDraw

OUT = sys.argv[1]
N = 32

BLUE = [(0x5b, 0x84, 0xd2), (0x72, 0xac, 0xe7), (0x8e, 0xbb, 0xea), (0xc4, 0xe1, 0xff)]
DIRT = [(0x6e, 0x4e, 0x00), (0x96, 0x6b, 0x00), (0xae, 0x83, 0x14)]
GRASS = [(0x2a, 0x8c, 0x0f), (0x36, 0xb1, 0x14), (0x4c, 0xd0, 0x2a)]
STONE = [(0x6a, 0x6a, 0x6a), (0x8c, 0x8c, 0x8c), (0xb4, 0xb4, 0xb4), (0xd2, 0xd2, 0xd2)]
SKIN = [(0xc9, 0xa2, 0x6c), (0xf0, 0xcf, 0x97), (0xff, 0xe6, 0xbd)]
FIRE = [(0xc0, 0x30, 0x10), (0xe8, 0x6a, 0x10), (0xff, 0xae, 0x20), (0xff, 0xe8, 0x80)]
SUN = [(0xd8, 0xa0, 0x10), (0xff, 0xd0, 0x30), (0xff, 0xf0, 0x90)]
VOID = [(0x14, 0x10, 0x24), (0x2a, 0x22, 0x44), (0x48, 0x3c, 0x70)]
WHITE = [(0xb4, 0xb4, 0xb4), (0xe7, 0xe7, 0xe7), (0xf6, 0xf8, 0xf9)]


def new():
    return Image.new("RGBA", (N, N), (0, 0, 0, 0))


def mask_from(fn):
    m = Image.new("L", (N, N), 0)
    fn(ImageDraw.Draw(m))
    return m


def shade(img, m, ramp, light=(-1, -1)):
    """Fill mask with ramp[1], edges with ramp[0], a 1px highlight on the lit side with ramp[2], (ramp[3] spec)."""
    px, mp = img.load(), m.load()
    inside = lambda x, y: 0 <= x < N and 0 <= y < N and mp[x, y] > 0
    for y in range(N):
        for x in range(N):
            if not inside(x, y):
                continue
            edge = not all(inside(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            lit = not edge and not inside(x + light[0] * 2, y + light[1] * 2) and inside(x - light[0], y - light[1])
            c = ramp[0] if edge else (ramp[2] if lit and len(ramp) > 2 else ramp[1])
            px[x, y] = c + (255,)


def put(img, x, y, c, a=255):
    if 0 <= x < N and 0 <= y < N:
        img.load()[x, y] = tuple(c[:3]) + (a,)


def line(img, pts, c, a=255, w=1):
    layer = new()
    ImageDraw.Draw(layer).line(pts, fill=tuple(c) + (a,), width=w)
    img.alpha_composite(layer)


def arrow_head(img, tip, direction, c, size=3):
    dx, dy = direction
    l = math.hypot(dx, dy); dx, dy = dx / l, dy / l
    px, py = -dy, dx
    bx, by = tip[0] - dx * size, tip[1] - dy * size
    layer = new()
    ImageDraw.Draw(layer).polygon([tip, (bx + px * size, by + py * size), (bx - px * size, by - py * size)],
                                  fill=tuple(c) + (255,))
    img.alpha_composite(layer)


def arc_arrow(img, cx, cy, r, a0, a1, ramp, head=True):
    """Curved vector arrow (degrees, screen space), body 2px: dark outer + light inner."""
    steps = max(8, int(abs(a1 - a0) / 4))
    pts = [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / steps)),
            cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / steps))) for i in range(steps + 1)]
    line(img, pts, ramp[0], w=3)
    line(img, pts, ramp[2], w=1)
    if head:
        e = math.radians(a1); s = 1 if a1 > a0 else -1
        tangent = (-math.sin(e) * s, math.cos(e) * s)
        tip = (pts[-1][0] + tangent[0] * 3, pts[-1][1] + tangent[1] * 3)
        arrow_head(img, tip, tangent, ramp[0], 3)
        arrow_head(img, (tip[0] - tangent[0], tip[1] - tangent[1]), tangent, ramp[2], 1.6)


def streaks(img, segs, a=110):
    for (x0, y0, x1, y1) in segs:
        line(img, [(x0, y0), (x1, y1)], BLUE[1], a)


def ground(img, top, grass=True):
    m = mask_from(lambda d: d.rectangle([0, top, N - 1, N - 1], fill=255))
    shade(img, m, DIRT)
    if grass:
        for x in range(N):
            put(img, x, top, GRASS[1]); put(img, x, top + 1, GRASS[0])
            if x % 5 == 2: put(img, x, top - 1, GRASS[2])
    for (x, y) in ((4, top + 5), (11, top + 8), (20, top + 4), (27, top + 7), (15, top + 3)):
        put(img, x, y, DIRT[2]); put(img, x + 1, y, DIRT[0])


# ---------------------------------------------------------------- icons

def heat_mastery():
    img = new()
    # flame
    m = mask_from(lambda d: d.polygon([(16, 3), (19, 9), (23, 12), (24, 18), (22, 24), (16, 27), (10, 24),
                                        (8, 18), (10, 13), (12, 15), (13, 9)], fill=255))
    shade(img, m, FIRE[:3])
    inner = mask_from(lambda d: d.polygon([(16, 11), (19, 16), (20, 21), (16, 25), (12, 21), (13, 17)], fill=255))
    shade(img, inner, FIRE[2:] + [FIRE[3]])
    core = mask_from(lambda d: d.ellipse([14, 19, 18, 24], fill=255))
    shade(img, core, [FIRE[3], (255, 255, 230), (255, 255, 255)])
    # the vector ring holding it: two curved arrows circling the flame
    arc_arrow(img, 16, 16, 13, 200, 320, BLUE)
    arc_arrow(img, 16, 16, 13, 20, 140, BLUE)
    # a frost crystal shattering off at bottom-left (cold turned away)
    for (x, y) in ((3, 27), (5, 29), (2, 30), (6, 26)):
        put(img, x, y, BLUE[3])
    line(img, [(1, 25), (5, 29)], BLUE[2], 200)
    return img


def light_block():
    img = new()
    # sun top-left
    for t in range(0, 360, 45):
        c, sn = math.cos(math.radians(t)), math.sin(math.radians(t))
        line(img, [(6 + 6.5 * c, 6 + 6.5 * sn), (6 + 9 * c, 6 + 9 * sn)], SUN[1], 230)
    m = mask_from(lambda d: d.ellipse([1, 1, 11, 11], fill=255))
    shade(img, m, SUN)
    # rays toward the dark sphere, bending away around it
    for (sx, sy, mx, my, ex, ey) in ((10, 6, 17, 6, 30, 3), (8, 10, 12, 16, 9, 30), (12, 9, 15, 13, 13, 14)):
        pass
    line(img, [(12, 5), (18, 7), (24, 4), (31, 2)], SUN[1], 230)
    line(img, [(5, 12), (7, 18), (4, 24), (2, 31)], SUN[1], 230)
    line(img, [(11, 11), (14, 14)], SUN[2], 255)
    # darkness zone
    dz = mask_from(lambda d: d.ellipse([12, 12, 30, 30], fill=255))
    shade(img, dz, VOID, light=(1, 1))
    # faint inner swirl
    for t in range(0, 300, 12):
        r = 2 + t / 60
        x = 21 + r * math.cos(math.radians(t)); y = 21 + r * math.sin(math.radians(t))
        put(img, int(x), int(y), VOID[2])
    # vector deflection arrow on the sphere rim
    arc_arrow(img, 21, 21, 11, 250, 175, BLUE)
    return img


def sound_block():
    img = new()
    # sound waves coming from the left
    for i, r in enumerate((5, 9, 13)):
        a = 255 - i * 50
        pts = [(1 + r * math.cos(math.radians(t)), 16 + r * math.sin(math.radians(t))) for t in range(-50, 51, 10)]
        line(img, pts, WHITE[1], a, w=2)
        line(img, pts, WHITE[2], a, w=1)
    put(img, 1, 15, WHITE[2]); put(img, 1, 16, WHITE[2]); put(img, 2, 16, WHITE[1])
    # vector barrier
    bar = mask_from(lambda d: d.polygon([(17, 2), (21, 4), (21, 28), (17, 30)], fill=255))
    shade(img, bar, BLUE)
    for y in range(6, 27, 4):
        put(img, 19, y, BLUE[3])
    # reflected arrows bouncing back left
    for y in (8, 24):
        line(img, [(16, y), (11, y + (3 if y < 16 else -3))], BLUE[2], 230, w=1)
        arrow_head(img, (10, y + (3 if y < 16 else -3) + (1 if y < 16 else -1)), (-1.6, 0.6 if y < 16 else -0.6), BLUE[0], 2.5)
    # silence on the right: muted dashes fading out
    for x, a in ((24, 120), (27, 70), (30, 35)):
        line(img, [(x, 13), (x, 19)], WHITE[0], a)
    return img


def pillar_from_under():
    img = new()
    ground(img, 22)
    # spike bursting out of the ground: tapered stone with a twist
    m = mask_from(lambda d: d.polygon([(17, 2), (21, 12), (23, 22), (25, 27), (9, 27), (11, 22), (14, 12)], fill=255))
    shade(img, m, STONE)
    for y in range(6, 26, 4):  # twist bands
        w = (y - 2) // 4
        line(img, [(17 - w, y + 2), (17 + w, y)], STONE[0], 255)
    # smaller side spikes
    for poly in ([(5, 13), (8, 22), (3, 22)], [(28, 15), (30, 22), (25, 22)]):
        sm = mask_from(lambda d, p=poly: d.polygon(p, fill=255))
        shade(img, sm, STONE[:3])
    # debris + broken ground lip
    for (x, y) in ((6, 9), (27, 8), (24, 4), (9, 5)):
        put(img, x, y, DIRT[1]); put(img, x + 1, y, DIRT[0])
    # upward vector streaks
    streaks(img, [(2, 8, 2, 2), (30, 10, 30, 3), (12, 8, 12, 3), (22, 6, 22, 1)])
    arrow_head(img, (30, 1), (0, -1), BLUE[1], 2)
    arrow_head(img, (2, 0), (0, -1), BLUE[1], 2)
    return img


def ravine():
    img = new()
    ground(img, 12)
    # V trench splitting the ground
    trench = mask_from(lambda d: d.polygon([(9, 12), (23, 12), (18, 31), (14, 31)], fill=255))
    shade(img, trench, VOID, light=(1, -1))
    # walls: darker dirt strip along the cut
    line(img, [(9, 12), (14, 31)], DIRT[0], 255, w=2)
    line(img, [(23, 12), (18, 31)], DIRT[0], 255, w=2)
    # cracks spreading
    for pts in ([(9, 14), (5, 17), (6, 21), (2, 24)], [(23, 14), (27, 18), (26, 22), (30, 26)]):
        line(img, pts, VOID[1], 255)
    # vector arrows tearing the ground apart
    line(img, [(12, 7), (3, 7)], BLUE[0], 255, w=3); line(img, [(12, 7), (4, 7)], BLUE[2], 255)
    arrow_head(img, (1, 7), (-1, 0), BLUE[0], 3)
    line(img, [(20, 7), (29, 7)], BLUE[0], 255, w=3); line(img, [(20, 7), (28, 7)], BLUE[2], 255)
    arrow_head(img, (31, 7), (1, 0), BLUE[0], 3)
    # falling debris
    for (x, y) in ((15, 3), (17, 1), (16, 9)):
        put(img, x, y, DIRT[1])
    return img


def kinetic_earth():
    """The Earth's own rotation is the attack's energy: a globe inside a rotation arrow."""
    img = new()
    OCEAN = [(0x2a, 0x5a, 0xa8), (0x3c, 0x7c, 0xd0), (0x6a, 0xa4, 0xe8)]
    globe = mask_from(lambda d: d.ellipse([7, 7, 25, 25], fill=255))
    shade(img, globe, OCEAN)
    land = mask_from(lambda d: (d.polygon([(9, 11), (13, 9), (15, 12), (13, 16), (14, 20), (11, 21), (9, 17)], fill=255),
                                 d.polygon([(17, 13), (22, 12), (24, 16), (21, 21), (18, 19)], fill=255),
                                 d.polygon([(14, 22), (19, 22), (17, 25)], fill=255)))
    gm, lm = globe.load(), land.load()
    for y in range(N):
        for x in range(N):
            if lm[x, y] and gm[x, y] == 0: lm[x, y] = 0
    shade(img, land, GRASS)
    put(img, 11, 9, BLUE[3]); put(img, 10, 10, BLUE[3])  # sheen
    # thick rotation arrow: 280 deg arc around the globe, clockwise, head at the top
    r, steps = 13.2, 40
    pts = [(16 + r * math.cos(math.radians(-60 + 280 * i / steps)), 16 + r * math.sin(math.radians(-60 + 280 * i / steps)))
           for i in range(steps + 1)]
    line(img, pts, BLUE[0], 255, w=4)
    line(img, pts, BLUE[1], 255, w=2)
    line(img, pts[steps // 3:], BLUE[3], 255, w=1)
    # head at angle 220 deg pointing along the clockwise tangent
    e = math.radians(220)
    tangent = (-math.sin(e), math.cos(e))
    base = (16 + r * math.cos(e), 16 + r * math.sin(e))
    tip = (base[0] + tangent[0] * 5, base[1] + tangent[1] * 5)
    arrow_head(img, tip, tangent, BLUE[0], 5)
    arrow_head(img, (tip[0] - tangent[0] * 1.5, tip[1] - tangent[1] * 1.5), tangent, BLUE[2], 2.5)
    return img


ICONS = dict(heat_mastery=heat_mastery, light_block=light_block, sound_block=sound_block,
             pillar_from_under=pillar_from_under, ravine=ravine, kinetic_earth=kinetic_earth)

if __name__ == "__main__":
    import os
    names = sys.argv[2:] or list(ICONS)
    sc = 8
    sheet = Image.new("RGBA", (len(names) * (N * sc + 8), N * sc), (40, 40, 40, 255))
    for i, n in enumerate(names):
        im = ICONS[n]()
        im.save(os.path.join(OUT, n + ".png"))
        sheet.alpha_composite(im.resize((N * sc, N * sc), Image.NEAREST), (i * (N * sc + 8), 0))
    sheet.save(os.path.join(OUT, "_preview.png"))
