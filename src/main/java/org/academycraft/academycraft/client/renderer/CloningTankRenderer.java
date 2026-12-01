package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.entity.CloningTankBlockEntity;
import org.joml.Matrix4f;

import java.util.UUID;

/**
 * What's inside the vertical Cloning Tank while it incubates: a column of green growth medium and,
 * floating in it, the clone itself (its owner's real skin when known), growing from a small curled
 * shape to full size as incubation progresses, gently bobbing and turning.
 */
public final class CloningTankRenderer implements BlockEntityRenderer<CloningTankBlockEntity> {

    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/block/cloning_tank_model.png");
    // White region of the atlas (u 0.75-1, v 0-0.5), tinted for the fluid.
    private static final float WU0 = 0.78f, WU1 = 0.97f, WV0 = 0.05f, WV1 = 0.45f;
    private static final float R = 0.40f, BOTTOM = 0.31f, TOP = 2.69f;

    private final PlayerModel<Player> wide;
    private final PlayerModel<Player> slim;

    public CloningTankRenderer(BlockEntityRendererProvider.Context context) {
        this.wide = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false);
        this.slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(CloningTankBlockEntity tank, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        UUID owner = tank.getIncubatingFor();
        if (owner == null) {
            return;
        }
        float growth = tank.getGrowth();
        float time = (tank.getLevel() == null ? 0 : tank.getLevel().getGameTime()) + partialTick;

        // The clone.
        PlayerSkin skin = skinOf(owner);
        PlayerModel<Player> model = skin.model() == PlayerSkin.Model.SLIM ? slim : wide;
        // Capped so the full-grown body (16px wide at scale 1) stays inside the 0.43-radius glass.
        float scale = 0.25f + 0.5f * growth;
        pose.pushPose();
        pose.translate(0.5, BOTTOM + 0.15 + Mth.sin(time * 0.05f) * 0.04, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(time * 0.6f));
        pose.scale(scale, scale, scale);
        // PlayerModel space: y down, feet at +24px; flip and lift so feet sit at the origin.
        pose.translate(0, 1.5, 0);
        pose.scale(-1, -1, 1);
        // Resting pose (no setupAnim: it needs a real entity). Arms drift slightly in the medium.
        model.young = false;
        // Arms hang close to the body (spreading them pushed the hands through the glass).
        model.leftArm.zRot = -0.03f - Mth.sin(time * 0.04f) * 0.02f;
        model.rightArm.zRot = 0.03f + Mth.sin(time * 0.04f) * 0.02f;
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(skin.texture())), light,
                OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        pose.popPose();

        // Growth medium column (fills up early, then stays).
        float fill = Math.min(1f, 0.35f + growth * 1.5f);
        float top = BOTTOM + (TOP - BOTTOM) * fill;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(ATLAS));
        Matrix4f m = pose.last().pose();
        int segs = 12;
        int a = 110, r = 70, g = 210, b = 120;
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2 * i / segs, a1 = Math.PI * 2 * (i + 1) / segs;
            float x0 = 0.5f + (float) Math.cos(a0) * R, z0 = 0.5f + (float) Math.sin(a0) * R;
            float x1 = 0.5f + (float) Math.cos(a1) * R, z1 = 0.5f + (float) Math.sin(a1) * R;
            float nx = (float) Math.cos((a0 + a1) / 2), nz = (float) Math.sin((a0 + a1) / 2);
            vertex(vc, m, x0, BOTTOM, z0, WU0, WV1, r, g, b, a, light, nx, 0, nz);
            vertex(vc, m, x1, BOTTOM, z1, WU1, WV1, r, g, b, a, light, nx, 0, nz);
            vertex(vc, m, x1, top, z1, WU1, WV0, r, g, b, a, light, nx, 0, nz);
            vertex(vc, m, x0, top, z0, WU0, WV0, r, g, b, a, light, nx, 0, nz);
            // Surface
            vertex(vc, m, 0.5f, top, 0.5f, WU0, WV0, r, g, b, a, light, 0, 1, 0);
            vertex(vc, m, x1, top, z1, WU1, WV0, r, g, b, a, light, 0, 1, 0);
            vertex(vc, m, x0, top, z0, WU1, WV1, r, g, b, a, light, 0, 1, 0);
            vertex(vc, m, 0.5f, top, 0.5f, WU0, WV1, r, g, b, a, light, 0, 1, 0);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float v,
                               int r, int g, int b, int a, int light, float nx, float ny, float nz) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(nx, ny, nz);
    }

    private static PlayerSkin skinOf(UUID owner) {
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(owner);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(owner);
    }

    @Override
    public AABB getRenderBoundingBox(CloningTankBlockEntity tank) {
        return new AABB(tank.getBlockPos()).expandTowards(0, 2, 0);
    }
}
