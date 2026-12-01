package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Port of {@code cn.academy.client.render.util.ACRenderingHelper.drawGlow} -- a soft glow border
 * drawn from 8 small directional gradient textures (4 edges + 4 corners) around a rect, instead of
 * a shader. Used by {@code client.AbilityModeOverlay} (ability icon glow, mirrors
 * {@code KeyHintUI.drawSingle}) and {@code client.screen.PresetEditScreen} (active-preset
 * highlight, mirrors {@code PresetEditUI.drawPresetHint}).
 */
public final class GlowRenderer {

    private static ResourceLocation glowTex(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/glow_" + path + ".png");
    }

    private static final ResourceLocation GLOW_L = glowTex("left");
    private static final ResourceLocation GLOW_R = glowTex("right");
    private static final ResourceLocation GLOW_U = glowTex("up");
    private static final ResourceLocation GLOW_D = glowTex("down");
    private static final ResourceLocation GLOW_LU = glowTex("lu");
    private static final ResourceLocation GLOW_RU = glowTex("ru");
    private static final ResourceLocation GLOW_LD = glowTex("ld");
    private static final ResourceLocation GLOW_RD = glowTex("rd");

    private static final int EDGE_TEX_SHORT = 32, EDGE_TEX_LONG = 166, CORNER_TEX = 32;

    private GlowRenderer() {
    }

    /** Soft glow border around (x, y, w, h), edge thickness {@code size}, tinted {@code argb}. */
    public static void draw(GuiGraphics graphics, int x, int y, int w, int h, int size, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255f;
        float r = ((argb >>> 16) & 0xFF) / 255f;
        float g = ((argb >>> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(r, g, b, a);

        blit(graphics, GLOW_L, x - size, y, size, h, EDGE_TEX_SHORT, EDGE_TEX_LONG);
        blit(graphics, GLOW_R, x + w, y, size, h, EDGE_TEX_SHORT, EDGE_TEX_LONG);
        blit(graphics, GLOW_U, x, y - size, w, size, EDGE_TEX_LONG, EDGE_TEX_SHORT);
        blit(graphics, GLOW_D, x, y + h, w, size, EDGE_TEX_LONG, EDGE_TEX_SHORT);
        blit(graphics, GLOW_LU, x - size, y - size, size, size, CORNER_TEX, CORNER_TEX);
        blit(graphics, GLOW_RU, x + w, y - size, size, size, CORNER_TEX, CORNER_TEX);
        blit(graphics, GLOW_LD, x - size, y + h, size, size, CORNER_TEX, CORNER_TEX);
        blit(graphics, GLOW_RD, x + w, y + h, size, size, CORNER_TEX, CORNER_TEX);

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int w, int h, int texW, int texH) {
        if (w <= 0 || h <= 0) {
            return;
        }
        graphics.blit(texture, x, y, w, h, 0, 0, texW, texH, texW, texH);
    }
}
