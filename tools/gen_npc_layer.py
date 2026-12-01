"""Generates the Academy City NPC 3D uniform layer: NpcUniformModel.java (shared pieces) + its texture.

Usage: python tools/gen_npc_layer.py <project_root> [--force]
Approach ported from the Fate addon's ServantHairLayer (pieces hung on the player model's bones). The bow is Oryou's
(geometry AND texture islands copied from Fate_tensura_addon's oryou_hair.png). Texture drawn at 2x the model's UV
resolution (UV space 64x64 -> PNG 128x128). HAIR pieces are painted near-white with strands and tinted per NPC at
render time (tools/gen_npc_skins.py paints the skin's hair with the same strand pattern + exact color, so they match).
--force also regenerates an existing PNG (keep hand edits otherwise).

Cube: (x, y, z, w, h, d, material, inflate[, copy_src_uv]).
"""
import os
import random
import sys

from PIL import Image

ROOT = sys.argv[1]
FORCE = "--force" in sys.argv
TEX = os.path.join(ROOT, "src/main/resources/assets/academycraft/textures/entity/npc/uniform_layer.png")
JAVA = os.path.join(ROOT, "src/main/java/org/academycraft/academycraft/client/model/NpcUniformModel.java")
ORYOU = os.path.join(os.path.dirname(ROOT.rstrip("/\\")) if os.path.basename(ROOT.rstrip("/\\")) else ROOT,
                     "Fate_tensura_addon/src/main/resources/assets/fate_tensura_addon/textures/entity/servant/oryou_hair.png")
S = 2
UV = 64

PIECES = {
    # -- hair (tinted) --
    "shell": ("head", [(-4.0, -8.0, -4.0, 8, 3, 8, "hair", 0.45), (-4.0, -5.0, 3.0, 8, 3, 1, "hair", 0.45)]),
    "long_hair": ("head", [(-5.0, -7.0, -4.4, 1, 9, 2, "hair", 0.0), (4.0, -7.0, -4.4, 1, 9, 2, "hair", 0.0),
                           (-4.5, -8.0, 3.0, 9, 10, 2, "hair", 0.0)]),
    "long_hair_back": ("body", [(-4.5, 0.0, 2.4, 9, 6, 1, "hair", 0.0)]),
    "bob": ("head", [(-5.0, -7.0, -4.4, 1, 6, 2, "hair", 0.0), (4.0, -7.0, -4.4, 1, 6, 2, "hair", 0.0),
                     (-4.5, -8.0, 3.0, 9, 7, 2, "hair", 0.0)]),
    "ponytail": ("head", [(-1.0, -6.5, 4.0, 2, 2, 1, "tie", 0.0), (-1.5, -6.0, 4.4, 3, 9, 2, "hair", 0.0)]),
    "twintails": ("head", [(-5.6, -7.5, 1.0, 1, 1, 2, "tie", 0.2), (4.6, -7.5, 1.0, 1, 1, 2, "tie", 0.2),
                           (-6.5, -7.0, 1.0, 2, 11, 2, "hair", 0.0), (4.5, -7.0, 1.0, 2, 11, 2, "hair", 0.0)]),
    "spiky": ("head", [(-3.5, -9.6, -2.5, 2, 1, 2, "hair", 0.0), (0.0, -9.8, -3.5, 2, 1, 2, "hair", 0.0),
                       (1.0, -9.4, 0.5, 2, 1, 2, "hair", 0.0), (-2.0, -9.2, 1.5, 2, 1, 2, "hair", 0.0)]),
    # -- cloth --
    # Oryou's red bow (Fate addon): knot, two loops, two hanging tails -- texture islands copied from oryou_hair.png.
    "bow": ("body", [(-1.0, 0.8, -3.4, 2, 2, 1, "copy", 0.0, (8, 34)),
                     (-4.0, 0.2, -3.1, 3, 3, 1, "copy", 0.0, (0, 34)),
                     (1.0, 0.2, -3.1, 3, 3, 1, "copy", 0.0, (0, 34)),
                     (-1.9, 2.6, -3.2, 1, 5, 1, "copy", 0.0, (60, 23)),
                     (0.9, 2.6, -3.2, 1, 5, 1, "copy", 0.0, (60, 23))]),
    # Slim pleated tube hugging the hips (hinged panels opened gaps at the sides when walking).
    "skirt": ("body", [(-4.0, 8.0, -2.0, 8, 6, 4, "plaid", 0.35)]),
    "armband": ("right_arm", [(-3.0, 2.5, -2.0, 4, 4, 4, "armband", 0.3)]),
    "helmet": ("head", [(-4.0, -8.0, -4.0, 8, 3, 8, "helmet", 0.6), (-4.5, -5.4, -5.3, 9, 1, 1, "helmet_rim", 0.0),
                        (-4.0, -5.0, -4.0, 1, 3, 8, "helmet", 0.6), (3.0, -5.0, -4.0, 1, 3, 8, "helmet", 0.6)]),
}

MAT = {"hair": (250, 250, 250), "tie": (40, 40, 48), "plaid": (112, 116, 130), "armband": (34, 112, 88),
       "helmet": (44, 52, 44), "helmet_rim": (30, 34, 30)}
BONES = ["head", "body", "right_arm", "left_arm", "right_leg", "left_leg"]


def island(c):
    return 2 * c[5] + 2 * c[3], c[5] + c[4]


def pack(cubes):
    order = sorted(range(len(cubes)), key=lambda i: -island(cubes[i])[1])
    pos = [None] * len(cubes)
    u = v = shelf = 0
    for i in order:
        w, h = island(cubes[i])
        if u + w > UV:
            u, v, shelf = 0, v + shelf, 0
        pos[i] = (u, v)
        u += w
        shelf = max(shelf, h)
    if v + shelf > UV:
        raise SystemExit("uniform layer texture full")
    return pos


rng = random.Random(7)
img = Image.new("RGBA", (UV * S, UV * S), (0, 0, 0, 0))
oryou = Image.open(ORYOU).convert("RGBA") if os.path.exists(ORYOU) else None


def put(x, y, c, a=255):
    img.putpixel((x, y), tuple(max(0, min(255, int(ch))) for ch in c[:3]) + (a,))


def face_rects(c, u, v):
    x, y, z, w, h, d = c[:6]
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


SHIELD = [".######.",  # white outline shield with a green inner + small white inner shield (Judgment emblem)
          "#GGGGGG#",
          "#GWWWWG#",
          "#GWWWWG#",
          ".#GWWG#.",
          "..#GG#..",
          "...##..."]


def paint(c, u, v):
    mat = c[6]
    if mat == "copy":
        su, sv = c[8]
        w, h = island(c)
        if oryou is not None:
            for px in range(w):
                for py in range(h):
                    col = oryou.getpixel((su + px, sv + py))
                    for ax in range(S):
                        for ay in range(S):
                            img.putpixel(((u + px) * S + ax, (v + py) * S + ay), col)
        return
    base = MAT[mat]
    for name, (fx, fy, fw, fh) in face_rects(c, u, v).items():
        W, H = fw * S, fh * S
        for px in range(W):
            for py in range(H):
                n = rng.randint(-4, 4)
                if mat == "hair":
                    strand = (((px * 7 + (fx * 3)) % 5) - 2) * 7
                    shade = 1.0 if name == "top" else 1.0 - 0.18 * (py / max(1, H - 1))
                    col = [ch * shade + strand + n for ch in base]
                elif mat == "plaid":
                    # The old skin look: fine 2-tone check (1 skin px = 2x2 here), a slightly darker hem.
                    k = 1.0 if ((px // 2) + (py // 2)) % 2 else 0.84
                    if (px // 2) % 4 == 0:
                        k *= 0.92  # pleat lines
                    col = [ch * k + n for ch in base]
                    if name not in ("top", "bottom") and py >= H - 2:
                        col = [ch * 0.75 for ch in col]
                elif mat == "armband":
                    col = [ch + n for ch in base]
                    if name not in ("top", "bottom") and py in (1, H - 2):
                        col = (240, 240, 236)  # the two white stripes running along the band
                else:
                    col = [ch + n * 0.6 for ch in base]
                put(fx * S + px, fy * S + py, col)
        if mat == "armband" and name == "right":
            # Emblem on the OUTER face of the right arm ("right" = -X = the arm's outside), between the stripes.
            ox, oy = fx * S + (W - 8) // 2, fy * S + 1
            for sy, row in enumerate(SHIELD[:H - 2]):
                for sx, ch in enumerate(row):
                    if ch == "#" or ch == "W":
                        put(ox + sx, oy + sy, (245, 245, 240))
                    elif ch == "G":
                        put(ox + sx, oy + sy, (30, 100, 78))


entries = [(name, cubes) for name, (bone, cubes) in PIECES.items()]
all_cubes = [c for _, cubes in entries for c in cubes]
uvs = pack(all_cubes)
for c, (u, v) in zip(all_cubes, uvs):
    paint(c, u, v)
if FORCE or not os.path.exists(TEX):
    os.makedirs(os.path.dirname(TEX), exist_ok=True)
    img.save(TEX)
if oryou is None:
    print("WARNING: Oryou texture not found at", ORYOU, "- bow left blank")


def f(v):
    return f"{float(v)}F"


lines, idx = [], 0
for name, cubes in entries:
    b = "CubeListBuilder.create()"
    for c in cubes:
        u, v = uvs[idx]
        idx += 1
        x, y, z, w, h, d, mat, infl = c[:8]
        deform = f", new CubeDeformation({f(infl)})" if infl else ""
        b += f"\n                .texOffs({u}, {v}).addBox({f(x)}, {f(y)}, {f(z)}, {f(w)}, {f(h)}, {f(d)}{deform})"
    lines.append(f"        root.addOrReplaceChild(\"{name}\", {b},\n                PartPose.ZERO);")

bones = ", ".join(f'"{k}", {BONES.index(v[0])}' for k, v in PIECES.items())
java = f"""package org.academycraft.academycraft.client.model;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * GENERATED by tools/gen_npc_layer.py -- edit the spec there. 3D uniform pieces for Academy City NPCs (hair styles,
 * Oryou's red bow from the Fate addon, the Tokiwadai skirt, the Judgment armband, the Anti-Skill helmet), shared pieces
 * composed per NPC by {{@code client.renderer.NpcUniformLayer}}. Texture is 2x the UV space.
 */
public final class NpcUniformModel {{

    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "npc_uniform"), "main");
    /** piece name -> bone (0 head, 1 body, 2 right arm, 3 left arm, 4 right leg, 5 left leg). */
    public static final java.util.Map<String, Integer> PIECE_BONES = java.util.Map.ofEntries({", ".join(f'java.util.Map.entry("{k}", {BONES.index(v[0])})' for k, v in PIECES.items())});

    private NpcUniformModel() {{
    }}

    public static LayerDefinition createLayer() {{
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
{chr(10).join(lines)}
        return LayerDefinition.create(mesh, {UV}, {UV});
    }}
}}
"""
open(JAVA, "w", encoding="utf-8").write(java)
print("ok", len(all_cubes), "cubes")
