"""Generates robot entity models (Java LayerDefinition code) + matching textures from one spec.

Usage: python tools/gen_models.py <project_root>
Each cube gets its own packed UV island; the texture fills each island with its material
(metal / dark / light / glow) + noise, panel edges and rivets. Glow material is also written to
<name>_glow.png (used by an EyesLayer, fullbright).
"""
import os
import random
import sys

from PIL import Image

ROOT = sys.argv[1]
TEX_DIR = os.path.join(ROOT, "src/main/resources/assets/academycraft/textures/entity/robot")
JAVA_DIR = os.path.join(ROOT, "src/main/java/org/academycraft/academycraft/client/model")
os.makedirs(TEX_DIR, exist_ok=True)
os.makedirs(JAVA_DIR, exist_ok=True)

MATERIALS = {
    "metal": ((150, 156, 164), 14),
    "dark": ((62, 66, 74), 10),
    "light": ((205, 210, 214), 10),
    "accent": ((196, 122, 40), 12),   # hazard orange
    "glow": ((90, 230, 255), 0),
    "red": ((255, 70, 60), 0),         # hostile eye
    "green": ((120, 235, 170), 0),     # city security robot camera lens
    "grey": ((172, 176, 182), 8),      # city security robot shell (canon: smooth light grey)
    "cream": ((228, 222, 186), 6),     # cleaning robot bin
    "white": ((242, 241, 234), 5),     # cleaning robot rims
    "mop": ((214, 190, 118), 22),      # cleaning robot mop fringe
}
GLOWING = {"glow", "red", "green"}

# part: (name, parent, pivot(x,y,z[,rx,ry,rz degrees]), [cubes]); cube: (x,y,z,w,h,d, material[, front decals])
MODELS = {
    "security_bot": {
        "class": "SecurityBotModel", "entity": "SecurityBotEntity", "tex": 128,
        # Held items (the gunner's rifle): ArmedModel hand = the right arm (child of body).
        "armed": "right_arm",
        "parts": [
            ("body", "root", (0, 0, 0), [(-4.5, 0, -2.5, 9, 12, 5, "metal"),
                                         (-3.5, 1, -3.5, 7, 6, 1, "dark", [(3, 2, 1, 1, "red")]),
                                         (-4, 11, -3, 8, 2, 6, "accent")]),
            ("head", "body", (0, 0, 0), [(-3.5, -7, -3.5, 7, 7, 7, "light", [(1, 2, 5, 1, "red"), (0, 1, 7, 1, "dark"), (0, 3, 7, 1, "dark")]),
                                         (2.5, -10, 0, 1, 3, 1, "dark")]),
            ("right_arm", "body", (-6.5, 2, 0), [(-3, -2.5, -2.5, 5, 4, 5, "dark"), (-2.5, 1.5, -2, 4, 10, 4, "metal")]),
            ("baton", "right_arm", (0, 0, 0), [(-1.5, 9, -7, 2, 2, 6, "dark"), (-1.5, 9, -8, 2, 2, 1, "glow")]),
            ("gun", "right_arm", (0, 0, 0), [(-2, 8, -6, 3, 3, 6, "dark", [(1, 1, 1, 1, "glow")]), (-1.5, 8.5, -9, 2, 2, 3, "metal"),
                                            (-1.5, 11, -2, 2, 3, 2, "dark"), (-2, 7, -3, 3, 1, 2, "accent")]),
            ("left_arm", "body", (6.5, 2, 0), [(-2, -2.5, -2.5, 5, 4, 5, "dark"), (-1.5, 1.5, -2, 4, 10, 4, "metal")]),
            ("right_leg", "root", (-2.3, 12, 0), [(-2.5, 0, -2.5, 5, 12, 5, "metal"), (-2.5, 4, -3, 5, 3, 1, "dark")]),
            ("left_leg", "root", (2.3, 12, 0), [(-2.5, 0, -2.5, 5, 12, 5, "metal"), (-2.5, 4, -3, 5, 3, 1, "dark")]),
        ],
        "anim": """
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
        float swing = Mth.cos(limbSwing * 0.6662f) * 1.2f * limbSwingAmount;
        this.rightLeg.xRot = swing;
        this.leftLeg.xRot = -swing;
        this.leftArm.xRot = swing * 0.8f;
        float attack = entity.getAttackAnim(ageInTicks - entity.tickCount);
        this.rightArm.xRot = -swing * 0.8f - Mth.sin(attack * Mth.PI) * 1.6f;
        boolean gunner = entity.isGunner();
        this.baton.visible = !gunner;
        // The built-in gun part is kept (texture layout) but never shown: gunners hold the REAL assault rifle item,
        // drawn by the renderer's ItemInHandLayer through translateToHand (2026-11-15).
        this.gun.visible = false;
        if (entity.isAggressive()) {
            if (gunner) {
                // Shooting position (2026-11-15): rifle shouldered, right arm out toward the target, left arm up and
                // across to support the barrel (crossbow-hold style).
                this.rightArm.xRot = -Mth.HALF_PI + headPitch * Mth.DEG_TO_RAD;
                this.rightArm.yRot = netHeadYaw * Mth.DEG_TO_RAD - 0.1f;
                this.leftArm.xRot = -Mth.HALF_PI + headPitch * Mth.DEG_TO_RAD + 0.1f;
                this.leftArm.yRot = netHeadYaw * Mth.DEG_TO_RAD + 0.6f;
            } else {
                this.rightArm.xRot -= 0.6f;
            }
        }
""",
    },
    "patrol_drone": {
        "class": "PatrolDroneModel", "entity": "PatrolDroneEntity", "tex": 64,
        "parts": [
            ("core", "root", (0, 17, 0), [(-4, -3, -4, 8, 6, 8, "metal", [(2, 2, 4, 2, "red")]),
                                         (-1, 3, -3, 2, 2, 5, "dark"), (-3, -4, -3, 6, 1, 6, "accent")]),
            ("frame", "core", (0, 0, 0), [(-10, -4, -1, 20, 1, 2, "dark"), (-1, -4, -10, 2, 1, 20, "dark")]),
            ("rotor_ne", "core", (9, -5, 0), [(-3, 0, -0.5, 6, 1, 1, "light")]),
            ("rotor_nw", "core", (-9, -5, 0), [(-3, 0, -0.5, 6, 1, 1, "light")]),
            ("rotor_se", "core", (0, -5, 9), [(-3, 0, -0.5, 6, 1, 1, "light")]),
            ("rotor_sw", "core", (0, -5, -9), [(-3, 0, -0.5, 6, 1, 1, "light")]),
        ],
        "anim": """
        this.core.y = 17f + Mth.sin(ageInTicks * 0.15f) * 1.0f;
        this.core.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.5f;
        this.core.xRot = headPitch * Mth.DEG_TO_RAD * 0.5f;
        float spin = ageInTicks * 1.7f;
        this.rotorNe.yRot = spin;
        this.rotorNw.yRot = -spin;
        this.rotorSe.yRot = spin + 0.8f;
        this.rotorSw.yRot = -spin - 0.8f;
""",
    },
    "sentry_turret": {
        "class": "SentryTurretModel", "entity": "SentryTurretEntity", "tex": 128,
        "parts": [
            ("base", "root", (0, 24, 0), [(-6, -3, -6, 12, 3, 12, "dark"), (-6.5, -2, -6.5, 13, 1, 13, "accent"),
                                         (-2, -10, -2, 4, 7, 4, "metal")]),
            ("head", "root", (0, 12, 0), [(-4, -4, -4, 8, 7, 8, "metal", [(5, 1, 2, 2, "red")]),
                                         (-1.5, -2.5, -12, 3, 3, 8, "dark", [(1, 1, 1, 1, "glow")]),
                                         (-4.5, -5, -2, 9, 1, 6, "dark")]),
        ],
        "anim": """
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
""",
    },
    "heavy_mech": {
        "class": "HeavyMechModel", "entity": "HeavyMechEntity", "tex": 128,
        "parts": [
            ("body", "root", (0, 0, 0), [(-7, -1, -4, 14, 13, 8, "metal"), (-5, 1, -5, 10, 7, 1, "dark"),
                                         (-6, 10, -4.5, 12, 2, 9, "accent"), (-4, -2, 4, 8, 9, 3, "dark")]),
            ("head", "body", (0, -1, -1), [(-3, -5, -3, 6, 5, 6, "dark", [(1, 1, 4, 1, "red")])]),
            ("right_arm", "body", (-10, 1, 0), [(-3, -3, -3, 6, 6, 6, "dark"), (-2.5, 3, -2.5, 5, 10, 5, "metal"),
                                                (-3, 12, -3, 6, 3, 6, "dark")]),
            ("left_arm", "body", (10, 1, 0), [(-3, -3, -3, 6, 6, 6, "dark"), (-2.5, 3, -2.5, 5, 10, 5, "metal"),
                                              (-3, 12, -3, 6, 3, 6, "dark")]),
            ("right_leg", "root", (-3.5, 12, 0), [(-3, 0, -3, 6, 12, 6, "metal"), (-3.5, 3, -3.5, 7, 3, 1, "dark"),
                                                  (-3.5, 10, -4.5, 7, 2, 8, "dark")]),
            ("left_leg", "root", (3.5, 12, 0), [(-3, 0, -3, 6, 12, 6, "metal"), (-3.5, 3, -3.5, 7, 3, 1, "dark"),
                                                (-3.5, 10, -4.5, 7, 2, 8, "dark")]),
        ],
        "anim": """
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.6f;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD * 0.5f;
        float swing = Mth.cos(limbSwing * 0.45f) * 0.9f * limbSwingAmount;
        this.rightLeg.xRot = swing;
        this.leftLeg.xRot = -swing;
        this.body.y = Mth.abs(Mth.cos(limbSwing * 0.45f)) * limbSwingAmount * 1.0f;
        float attack = entity.getAttackAnim(ageInTicks - entity.tickCount);
        float slam = entity.getSlamProgress(ageInTicks - entity.tickCount);
        this.rightArm.xRot = -swing * 0.5f - Mth.sin(attack * Mth.PI) * 1.8f - slam * 2.6f;
        this.leftArm.xRot = swing * 0.5f - slam * 2.6f;
        if (entity.isAggressive()) {
            this.leftArm.xRot -= 1.2f;
        }
""",
    },
    # ---- Working-city robots (canon look, refs Desktop/toaru/Security_robots.webp, Cleaning_robots.webp) ----
    # Cylinders = union of two crossed boxes (octagonal footprint).
    "city_security_robot": {
        "class": "CitySecurityRobotModel", "entity": "CitySecurityRobotEntity", "tex": 128,
        "parts": [
            ("body", "root", (0, 24, 0), [(-5, -15, -4, 10, 13, 8, "grey"), (-4, -15, -5, 8, 13, 10, "grey"),
                                          (-3, -13, -6, 6, 8, 1, "light")]),
            ("head", "body", (0, -15, 0), [(-4, -5, -3.5, 8, 5, 7, "grey"),
                                           (-3.5, -5, -4, 7, 5, 8, "grey", [(1, 0, 5, 4, "dark"), (2, 1, 3, 2, "green")]),
                                           (-3, -6, -3, 6, 1, 6, "light")]),
            ("leg_front_right", "root", (0, 24, 0, 0, 40, 0), [(-2, -7, -7.5, 4, 6, 3, "light"), (-1, -2, -7, 2, 2, 2, "dark")]),
            ("leg_front_left", "root", (0, 24, 0, 0, -40, 0), [(-2, -7, -7.5, 4, 6, 3, "light"), (-1, -2, -7, 2, 2, 2, "dark")]),
            ("leg_back", "root", (0, 24, 0, 0, 180, 0), [(-2, -7, -7.5, 4, 6, 3, "light"), (-1, -2, -7, 2, 2, 2, "dark")]),
        ],
        "anim": """
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        // Rolls on wheels: no stride, just a slight wobble while moving.
        this.body.zRot = Mth.sin(limbSwing * 0.9f) * 0.03f * limbSwingAmount;
        this.body.y = 24f - Mth.abs(Mth.sin(ageInTicks * 0.3f)) * 0.3f * limbSwingAmount;
        float attack = entity.getAttackAnim(ageInTicks - entity.tickCount);
        this.body.xRot = Mth.sin(attack * Mth.PI) * 0.35f;
""",
    },
    "cleaning_robot": {
        "class": "CleaningRobotModel", "entity": "CleaningRobotEntity", "tex": 128,
        "parts": [
            ("body", "root", (0, 24, 0), [(-5.5, -3, -4.5, 11, 2, 9, "white"), (-4.5, -3, -5.5, 9, 2, 11, "white"),
                                          (-4.5, -14, -4, 9, 11, 8, "cream"), (-4, -14, -4.5, 8, 11, 9, "cream", [(3, 1, 1, 3, "dark")]),
                                          (-5, -16, -4.5, 10, 2, 9, "white"), (-4.5, -16, -5, 9, 2, 10, "white")]),
            ("mop", "root", (0, 24, 0), [(-6.5, -1, -5.5, 13, 1, 11, "mop"), (-5.5, -1, -6.5, 11, 1, 13, "mop")]),
        ],
        "anim": """
        this.mop.yRot = ageInTicks * (0.15f + limbSwingAmount * 0.6f);
        this.body.y = 24f - Mth.abs(Mth.sin(ageInTicks * 0.25f)) * 0.25f * limbSwingAmount;
""",
    },
    # Wall-mounted security camera. Entity feet sit ~0.45 block above the cell floor; the wall face is 8 px
    # behind the entity center (+Z = behind, the entity faces away from its wall). Body = mount, head = camera.
    "security_camera": {
        "class": "SecurityCameraModel", "entity": "SecurityCameraEntity", "tex": 64,
        "parts": [
            ("mount", "root", (0, 24, 0), [(-2, -8, 6, 4, 4, 2, "dark"), (-0.5, -6.5, 2, 1, 1, 4, "metal")]),
            ("head", "mount", (0, -6, 2), [(-1.5, -1.5, -6, 3, 3, 7, "light", [(1, 1, 1, 1, "red")]),
                                           (-2, -2.5, -7, 4, 1, 8, "dark")]),
        ],
        "anim": """
        // Smooth sweep straight from world time + partial tick (not the synced/lerped head rotation).
        float partial = ageInTicks - entity.tickCount;
        this.head.yRot = entity.getSweepOffset(partial) * Mth.DEG_TO_RAD; // same sign as vanilla netHeadYaw -> matches the witness cone
        this.head.xRot = entity.getCameraPitch() * Mth.DEG_TO_RAD;
""",
    },
}


def camel(name):
    parts = name.split("_")
    return parts[0] + "".join(p.capitalize() for p in parts[1:])


def island(cube):
    x, y, z, w, h, d = cube[:6]
    return int(round(2 * d + 2 * w)), int(round(d + h))


def pack(cubes, size):
    """Shelf packer: returns [(u, v)] per cube."""
    order = sorted(range(len(cubes)), key=lambda i: -island(cubes[i])[1])
    pos = [None] * len(cubes)
    u = v = shelf = 0
    for i in order:
        w, h = island(cubes[i])
        if u + w > size:
            u, v, shelf = 0, v + shelf, 0
        pos[i] = (u, v)
        u += w
        shelf = max(shelf, h)
    if v + shelf > size:
        raise SystemExit("texture too small")
    return pos


def paint(img, glow, u, v, cube, rng):
    x, y, z, w, h, d, mat = cube[:7]
    decals = cube[7] if len(cube) > 7 else []
    w, h, d = int(round(w)), int(round(h)), int(round(d))
    base, noise = MATERIALS[mat]
    faces = [  # (fx, fy, fw, fh, shade)
        (u + d, v, w, d, 1.12),            # top
        (u + d + w, v, w, d, 0.75),        # bottom
        (u, v + d, d, h, 0.9),             # right
        (u + d, v + d, w, h, 1.0),         # front
        (u + d + w, v + d, d, h, 0.9),     # left
        (u + 2 * d + w, v + d, w, h, 0.85),  # back
    ]
    for fx, fy, fw, fh, shade in faces:
        for px in range(fw):
            for py in range(fh):
                n = rng.randint(-noise, noise)
                edge = px == 0 or py == 0 or px == fw - 1 or py == fh - 1
                f = shade * (0.82 if edge and mat not in GLOWING and fw > 2 and fh > 2 else 1.0)
                if mat in GLOWING:
                    core = 0 < px < fw - 1 and 0 < py < fh - 1 or fw <= 2 or fh <= 2
                    c = tuple(min(255, int(ch * (1.0 if core else 0.8))) for ch in base)
                    img.putpixel((fx + px, fy + py), c + (255,))
                    glow.putpixel((fx + px, fy + py), c + (255,))
                    continue
                c = tuple(max(0, min(255, int(ch * f) + n)) for ch in base)
                img.putpixel((fx + px, fy + py), c + (255,))
            # rivets on bigger faces
        if mat in ("metal", "light") and fw >= 5 and fh >= 5:
            for rx, ry in ((1, 1), (fw - 2, 1), (1, fh - 2), (fw - 2, fh - 2)):
                c = tuple(max(0, int(ch * 0.6)) for ch in base)
                img.putpixel((fx + rx, fy + ry), c + (255,))
        if fx == u + d and fy == v + d:
            # Front (north) face decals: painted INTO the surface (eyes/sensors), glow ones also to the glow map.
            for dx, dy, dw, dh, dmat in decals:
                dc = MATERIALS[dmat][0]
                for ax in range(dw):
                    for ay in range(dh):
                        img.putpixel((fx + dx + ax, fy + dy + ay), dc + (255,))
                        if dmat in GLOWING:
                            glow.putpixel((fx + dx + ax, fy + dy + ay), dc + (255,))
        if mat == "mop":
            for px in range(fw):
                if px % 2 == 0:
                    for py in range(fh):
                        img.putpixel((fx + px, fy + py), (150, 128, 70, 255))
        if mat == "accent" and fw >= 3:
            for px in range(fw):
                for py in range(fh):
                    if (px + py) % 4 < 2:
                        img.putpixel((fx + px, fy + py), (40, 40, 44, 255))


def java_float(v):
    return f"{float(v)}f"


for name, spec in MODELS.items():
    size = spec["tex"]
    cubes = [c for _, _, _, cs in spec["parts"] for c in cs]
    uvs = pack(cubes, size)
    rng = random.Random(name)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for cube, (u, v) in zip(cubes, uvs):
        paint(img, glow, u, v, cube, rng)
    img.save(os.path.join(TEX_DIR, name + ".png"))
    glow.save(os.path.join(TEX_DIR, name + "_glow.png"))

    # Java
    cls, ent = spec["class"], spec["entity"]
    fields, ctor, mesh = [], [], []
    idx = 0
    var_of = {"root": "partdefinition"}
    for pname, parent, pivot, cs in spec["parts"]:
        px, py, pz = pivot[:3]
        rot = pivot[3:] if len(pivot) > 3 else None
        var = camel(pname)
        fields.append(f"    private final ModelPart {var};")
        parent_part = "root" if parent == "root" else camel(parent)
        ctor.append(f"        this.{var} = {parent_part}.getChild(\"{pname}\");")
        builder = "CubeListBuilder.create()"
        placed = []
        for c in cs:
            u, v = uvs[idx]
            idx += 1
            x, y, z, w, h, d = c[:6]
            # Anti z-fighting: crossed "cylinder" boxes share their top/bottom planes. Inset this cube's
            # horizontal faces slightly when they're coplanar with an overlapping earlier cube (geometry only,
            # the texture island keeps the rounded size).
            k = sum(1 for (px0, py0, pz0, pw, ph, pd) in placed
                    if x < px0 + pw and px0 < x + w and z < pz0 + pd and pz0 < z + d
                    and (abs(py0 - y) < 1e-6 or abs(py0 + ph - (y + h)) < 1e-6))
            placed.append((x, y, z, w, h, d))
            if k:
                eps = 0.01 * k
                y, h = round(y + eps, 3), round(h - 2 * eps, 3)
            builder += f"\n                        .texOffs({u}, {v}).addBox({java_float(x)}, {java_float(y)}, {java_float(z)}, {java_float(w)}, {java_float(h)}, {java_float(d)})"
        pdef = f"{var}Def"
        mesh.append(f"        PartDefinition {pdef} = {var_of[parent]}.addOrReplaceChild(\"{pname}\", {builder},\n"
                    + (f"                PartPose.offset({java_float(px)}, {java_float(py)}, {java_float(pz)}));" if not rot else
                     f"                PartPose.offsetAndRotation({java_float(px)}, {java_float(py)}, {java_float(pz)}, "
                     + ", ".join(f"{java_float(r)} * Mth.DEG_TO_RAD" for r in rot) + "));"))
        var_of[pname] = pdef
    # Optional ArmedModel: translateToHand walks the hand part's parent chain (spec "armed" = part name).
    armed = spec.get("armed")
    impl, extra, extra_imports = "", "", ""
    if armed:
        chain, cur = [], armed
        parents = {p[0]: p[1] for p in spec["parts"]}
        while cur != "root":
            chain.insert(0, camel(cur))
            cur = parents[cur]
        impl = " implements net.minecraft.client.model.ArmedModel"
        nl = chr(10)
        extra = (nl + "    @Override" + nl
                 + "    public void translateToHand(net.minecraft.world.entity.HumanoidArm arm, com.mojang.blaze3d.vertex.PoseStack pose) {" + nl
                 + "".join(f"        this.{v}.translateAndRotate(pose);" + nl for v in chain) + "    }" + nl)
    # children lookups must come after their parent's field assignment: ctor order follows spec order.
    java = f"""package org.academycraft.academycraft.client.model;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.robot.{ent};

/** GENERATED by tools/gen_models.py (geometry + texture from one spec) -- edit the spec, not this. */
public class {cls}<T extends {ent}> extends HierarchicalModel<T>{impl} {{

    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "{name}"), "main");

    private final ModelPart root;
{chr(10).join(fields)}

    public {cls}(ModelPart root) {{
        this.root = root;
{chr(10).join(ctor)}
    }}

    public static LayerDefinition createBodyLayer() {{
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();
{chr(10).join(mesh)}
        return LayerDefinition.create(meshdefinition, {size}, {size});
    }}

    @Override
    public ModelPart root() {{
        return root;
    }}

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {{
        this.root().getAllParts().forEach(ModelPart::resetPose);
{spec["anim"].rstrip()}
    }}
{extra}}}
"""
    with open(os.path.join(JAVA_DIR, cls + ".java"), "w", encoding="utf-8") as f:
        f.write(java)
    print("wrote", cls, size)
