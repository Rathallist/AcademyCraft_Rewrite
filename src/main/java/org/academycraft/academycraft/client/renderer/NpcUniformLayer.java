package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.model.NpcUniformModel;
import org.academycraft.academycraft.entity.npc.CityNpcEntity;

/**
 * 3D uniform pieces on top of the NPC skin (approach ported from the Fate addon's ServantHairLayer): pieces hang on
 * the player model's bones; HAIR pieces are tinted with the NPC's hair color, the rest render as painted. The bow is
 * Oryou's from the addon. (The addon's hinged-panel skirt opened gaps at the sides here, so the skirt is a slim tube.)
 */
public final class NpcUniformLayer<T extends CityNpcEntity> extends RenderLayer<T, PlayerModel<T>> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/npc/uniform_layer.png");

    /** Skin name -> pieces worn (hair style variety + uniform pieces). */
    private static final Map<String, String[]> STYLES = Map.of(
            "student_f_0", new String[]{"shell", "long_hair", "long_hair_back", "bow", "skirt"},
            "student_f_1", new String[]{"shell", "bob", "bow", "skirt"},
            "student_f_2", new String[]{"shell", "ponytail", "bow", "skirt"},
            "judgment_0", new String[]{"shell", "twintails", "bow", "skirt", "armband"},
            "judgment_1", new String[]{"shell", "long_hair", "long_hair_back", "bow", "skirt", "armband"},
            "student_m_0", new String[]{"shell"},
            "student_m_1", new String[]{"shell"},
            "student_m_2", new String[]{"shell", "spiky"},
            "researcher_0", new String[]{"shell"},
            "anti_skill_0", new String[]{"helmet"});
    private static final java.util.Set<String> HAIR = java.util.Set.of("shell", "long_hair", "long_hair_back", "bob", "ponytail", "twintails", "spiky");

    /** Skin name -> hair color (matches the hair painted on the skin by tools/gen_npc_skins.py). */
    private static final Map<String, Integer> HAIR_COLOR = new HashMap<>();

    static {
        HAIR_COLOR.put("student_f_0", 0x6E4628);
        HAIR_COLOR.put("student_f_1", 0x221E20);
        HAIR_COLOR.put("student_f_2", 0xE2C478);
        HAIR_COLOR.put("student_m_0", 0x221E20);
        HAIR_COLOR.put("student_m_1", 0x6E4628);
        HAIR_COLOR.put("student_m_2", 0x3C7882);
        HAIR_COLOR.put("judgment_0", 0xDC8296);
        HAIR_COLOR.put("judgment_1", 0x221E20);
        HAIR_COLOR.put("researcher_0", 0x96969B);
    }

    private final Map<String, ModelPart> pieces = new HashMap<>();

    public NpcUniformLayer(RenderLayerParent<T, PlayerModel<T>> parent, ModelPart root) {
        super(parent);
        for (String name : NpcUniformModel.PIECE_BONES.keySet()) {
            pieces.put(name, root.getChild(name));
        }
    }

    private ModelPart bone(int i) {
        PlayerModel<T> model = getParentModel();
        return switch (i) {
            case 0 -> model.head;
            case 1 -> model.body;
            case 2 -> model.rightArm;
            case 3 -> model.leftArm;
            case 4 -> model.rightLeg;
            default -> model.leftLeg;
        };
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T npc, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (npc.isInvisible()) {
            return;
        }
        String skin = npc.skinName();
        String[] worn = STYLES.get(skin);
        if (worn == null) {
            return;
        }
        var buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = LivingEntityRenderer.getOverlayCoords(npc, 0.0F);
        int hair = 0xFF000000 | HAIR_COLOR.getOrDefault(skin, 0x221E20);
        for (String name : worn) {
            ModelPart part = pieces.get(name);
            if (part == null || name.equals("helmet") && !npc.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
                continue; // a worn helmet (Anti-Skill riot helmet) replaces the painted-on one
            }
            pose.pushPose();
            bone(NpcUniformModel.PIECE_BONES.get(name)).translateAndRotate(pose);
            part.render(pose, buffer, light, overlay, HAIR.contains(name) ? hair : -1);
            pose.popPose();
        }
    }
}
