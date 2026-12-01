package org.academycraft.academycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.data.PresetData;
import org.academycraft.academycraft.client.screen.AcademyFont;
import org.academycraft.academycraft.client.screen.GlowRenderer;
import org.lwjgl.glfw.GLFW;

/**
 * The "active ability mode" HUD readout — mirrors {@code cn.academy.client.auxgui.KeyHintUI} (the
 * 4 ability-key rows) and {@code cn.academy.client.auxgui.CPBar} (the resource bar above them),
 * gated the same way the original gates both ({@code CPData.isActivated()}, here
 * {@link PresetData#isActivated()} — see that field's class doc for why activation lives on
 * {@code PresetData} in this port).
 * <p>
 * <b>CP bar scope cut</b>: the original's bar is a genuinely shader-driven widget (a custom GLSL
 * fragment shader masks an angled-cut fill proportional to live CP/overload, with interference
 * jitter, a temporary numeric readout, and a consumption-hint preview overlay). This port draws a
 * real CP fill fraction plus a right-anchored, cropped {@code cpbar/front_overload.png} overlay to
 * show partial overload buildup (added 2026-08-14 — real testing found overload had zero visible
 * feedback short of the full-cap swap, so a player had no way to tell it was building at all), then
 * swaps to the real overload-capped layering (full-width {@code back_overload.png} +
 * {@code front_overload.png} + a pulsing {@code highlight_overload.png}) once
 * {@link CpData#isOverloaded()} — sourced straight from {@link ModAttachments#CP_DATA} each frame,
 * checked directly against the original's own {@code CPBar.drawNormal}/{@code drawOverload} for which
 * texture and which edge to grow from rather than guessed (see {@link #drawCpBar}'s own comments for
 * specifics, including why {@code mask.png}/{@code overloaded.png} are deliberately NOT used). Both
 * fills are plain rectangular crops (no angled cut), snap to the live value instead of the original's
 * rate-limited {@code balance()} lerp, and skip interference jitter / the numeric readout / the
 * consumption-hint preview entirely, since none of those exist in this port yet. The joined category's
 * {@link Category#getOverlayIconTexture()} still docks at the bar's right end regardless of state.
 * <p>
 * <b>Per-key cooldown wipe</b>: each row's own bound-skill icon (not the CP bar's category icon)
 * draws a translucent gray mask over its remaining-cooldown fraction, matching
 * {@code KeyHintUI.drawSingle}'s own {@code HudUtils.colorRect} approach. Since
 * {@code ability.CooldownTracker} is server-only in-memory state, the client mirrors it locally via
 * {@link ClientSkillCooldowns}, populated by a one-shot {@code ClientboundSkillCooldownPayload}
 * sent whenever a skill's cooldown starts (see {@code ArcGenSkill.activate}).
 * <p>
 * Each ability-key icon gets the original's soft glow border ({@link GlowRenderer}, ported from
 * {@code ACRenderingHelper.drawGlow}) instead of being a flat icon — that glow was the single
 * biggest visual difference from the original in the first pass.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class AbilityModeOverlay {

    private static ResourceLocation tex(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/" + path);
    }

    private static final ResourceLocation BACK = tex("gui/key_hint/back.png");
    private static final ResourceLocation ICON_BACK = tex("gui/key_hint/icon_back.png");
    private static final ResourceLocation KEY_LONG = tex("gui/key_hint/key_long.png");
    private static final ResourceLocation KEY_SHORT = tex("gui/key_hint/key_short.png");
    private static final ResourceLocation MOUSE_LEFT = tex("gui/key_hint/mouse_left.png");
    private static final ResourceLocation MOUSE_RIGHT = tex("gui/key_hint/mouse_right.png");
    private static final ResourceLocation MOUSE_GENERIC = tex("gui/key_hint/mouse_generic.png");

    private static final ResourceLocation CP_BACK_NORMAL = tex("gui/cpbar/back_normal.png");
    private static final ResourceLocation CP_FILL = tex("gui/cpbar/cp.png");
    private static final ResourceLocation CP_BACK_OVERLOAD = tex("gui/cpbar/back_overload.png");
    private static final ResourceLocation CP_FRONT_OVERLOAD = tex("gui/cpbar/front_overload.png");
    private static final ResourceLocation CP_OVERLOAD_HIGHLIGHT = tex("gui/cpbar/highlight_overload.png");
    // mask.png and overloaded.png (the other 2 files in this texture set) are deliberately unused:
    // mask.png is a blank white shape the original only ever draws through a color-gradient tint
    // this port doesn't have (see drawCpBar's own comment on the partial-overload indicator, which
    // uses front_overload.png's own real art instead); overloaded.png (256x64, confirmed by direct
    // pixel measurement) isn't even a full-bar texture like its other 5 cpbar siblings (all ~964x147)
    // -- it's a small badge, and the original CPBar.java's own drawOverload/drawNormal never actually
    // blit it into the bar at all (grepped the original source directly, not guessed from filenames).
    private static final int CP_TEX_W = 964, CP_TEX_H = 147;

    private static final ResourceLocation SCREEN_MASK = tex("effects/screen_mask.png");
    private static final int SCREEN_MASK_TEX_W = 512, SCREEN_MASK_TEX_H = 288;
    // Real per-second color-approach rate, matching the original BackgroundMask's own
    // CHANGE_PER_SEC=1 -- each RGBA component moves at most this much (as a 0-1 fraction) per real
    // second toward whatever the current target is, which is what makes the vignette smoothly fade
    // in when ability mode activates and back out when it deactivates, instead of popping.
    private static final double VIGNETTE_CHANGE_PER_SEC = 1.0;

    private static final int BACK_TEX_W = 256, BACK_TEX_H = 83;
    private static final int KEY_TEX_W = 50, KEY_TEX_H = 48;
    private static final int MOUSE_TEX = 48;
    private static final int ICON_BACK_TEX = 72;

    private static final int ROW_W = 72, ROW_H = 24, ROW_GAP = 5;
    private static final int KEY_X = 5, KEY_Y = 4, KEY_W = 14, KEY_H = 14;
    private static final int ICON_SIZE = 20, ICON_X = ROW_W - ICON_SIZE - 4, ICON_Y = (ROW_H - ICON_SIZE) / 2;
    private static final int ICON_GLOW_SIZE = 3;
    private static final int ICON_GLOW_COLOR = 0x552FA4FF;

    private static final int MARGIN_RIGHT = 6, MARGIN_TOP = 6;
    private static final int CP_BAR_W = 150, CP_BAR_H = 23;
    private static final int CP_ICON_SIZE = 10;
    // cp.png's rounded end-pip (the bar's real visual "cap") is centered at native x=~885 of 964
    // (measured directly from the texture's alpha/height profile: the pip ramps up from x=825,
    // holds full height 865-905, tapers to a point by x=929) -- not flush against the raw right
    // edge, so the icon anchors to this fraction of CP_BAR_W rather than an edge-relative inset.
    private static final float CP_ICON_CENTER_FRAC = 885f / 964f;
    // Same cap-taper measurement as CP_ICON_CENTER_FRAC's own comment, but the point where cp.png's
    // pip finishes tapering to fully transparent (x=929/964) rather than its center -- the partial
    // overload overlay below (front_overload.png, a solid rectangle with no transparent tail of its
    // own, unlike cp.png) is clamped to this fraction instead of the bar's literal right edge, so it
    // doesn't visibly poke out past where cp.png's own cap makes the bar read as "ending" (real user
    // feedback, 2026-08-14: "the overload red bar is a bit too long to the right").
    private static final float CP_VISUAL_RIGHT_FRAC = 945f / 964f;
    private static final int CP_TO_ROWS_GAP = 8;

    private static final KeyMapping[] KEY_SLOTS = {
            KeyBindings.ABILITY_SLOT_0, KeyBindings.ABILITY_SLOT_1, KeyBindings.ABILITY_SLOT_2, KeyBindings.ABILITY_SLOT_3
    };

    // Current (not target) vignette color, smoothly chased toward whatever drawVignette computes
    // as the target each frame -- see that method's own doc for why this can't just live as a
    // local variable inside it.
    private static double vignetteR, vignetteG, vignetteB, vignetteA;
    private static long vignetteLastFrameMillis;

    private AbilityModeOverlay() {
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();

        // Drawn (and faded) unconditionally, NOT gated by isActivated() like everything below --
        // the original's own BackgroundMask keeps smoothly animating its color toward fully
        // transparent for a beat after deactivation instead of popping off instantly, and gating
        // this whole method on isActivated() would cut that fade-out dead on the very next frame.
        drawVignette(graphics, mc);

        PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
        if (!data.isActivated()) {
            return;
        }

        int rowsX = graphics.guiWidth() - ROW_W - MARGIN_RIGHT;

        int cpBarBottom = drawCpBar(graphics, mc, rowsX + ROW_W - CP_BAR_W);

        int totalH = ROW_H * PresetData.MAX_KEYS + ROW_GAP * (PresetData.MAX_KEYS - 1);
        int rowsY = Math.max(cpBarBottom + CP_TO_ROWS_GAP, (graphics.guiHeight() - totalH) / 2);

        long gameTime = mc.level != null ? mc.level.getGameTime() : 0L;
        for (int slot = 0; slot < PresetData.MAX_KEYS; slot++) {
            drawRow(graphics, data, slot, rowsX, rowsY + slot * (ROW_H + ROW_GAP), gameTime);
        }
    }

    /**
     * The "you're in ability mode" full-screen tint every category gets (real user feedback: the
     * base mod has "a little colored blur in the corner of the screen" for every skill type while
     * active, which this port was missing entirely) -- ports {@code BackgroundMask} from
     * {@code cn.academy.client.auxgui}: a screen-space blit of {@code effects/screen_mask.png}
     * (a real copied asset, a corner-weighted gradient, not a flat rect) tinted by the joined
     * category's own {@link Category#getColorR}/{@code G}/{@code B}/{@code A} (real per-category
     * values, see {@code VanillaCategories}' static initializer), smoothly chased toward that
     * target color every frame via {@link #vignetteR}/{@code G}/{@code B}/{@code A} rather than
     * snapping to it -- see {@link #onRenderGui}'s own comment for why this keeps animating even
     * once {@code isActivated()} goes false (fades back out instead of popping off).
     * <p>
     * Skips the original's CP-overload red override entirely (no {@code CPData}/overload concept
     * in this port yet, see this class's own doc) -- the target is simply the category color while
     * active, or fully transparent otherwise.
     */
    private static void drawVignette(GuiGraphics graphics, Minecraft mc) {
        double targetR = vignetteR, targetG = vignetteG, targetB = vignetteB, targetA = 0;

        PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
        AbilityData aData = mc.player.getData(ModAttachments.ABILITY_DATA);
        if (data.isActivated() && aData.hasCategory()) {
            Category category = CategoryManager.INSTANCE.get(aData.getCategory());
            if (category != null) {
                targetR = category.getColorR() / 255.0;
                targetG = category.getColorG() / 255.0;
                targetB = category.getColorB() / 255.0;
                targetA = category.getColorA() / 255.0;
            }
        }

        long now = System.currentTimeMillis();
        long dt = vignetteLastFrameMillis == 0 ? 0 : now - vignetteLastFrameMillis;
        vignetteLastFrameMillis = now;

        if (targetA == 0 && vignetteA == 0) {
            // Nothing visible and nothing to animate toward -- skip the draw call entirely, but
            // keep tracking the (fully transparent) target color so a later activation fades IN
            // from black rather than from whatever stale color was last drawn.
            vignetteR = targetR;
            vignetteG = targetG;
            vignetteB = targetB;
            return;
        }

        vignetteR = approach(vignetteR, targetR, dt);
        vignetteG = approach(vignetteG, targetG, dt);
        vignetteB = approach(vignetteB, targetB, dt);
        vignetteA = approach(vignetteA, targetA, dt);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor((float) vignetteR, (float) vignetteG, (float) vignetteB, (float) vignetteA);
        graphics.blit(SCREEN_MASK, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0, 0,
                SCREEN_MASK_TEX_W, SCREEN_MASK_TEX_H, SCREEN_MASK_TEX_W, SCREEN_MASK_TEX_H);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** Moves {@code from} toward {@code to} by at most {@link #VIGNETTE_CHANGE_PER_SEC} per second
     *  (scaled by {@code dtMillis}) -- matches the original {@code BackgroundMask.balanceTo}. */
    private static double approach(double from, double to, long dtMillis) {
        double delta = to - from;
        double maxStep = dtMillis / 1000.0 * VIGNETTE_CHANGE_PER_SEC;
        delta = Math.signum(delta) * Math.min(Math.abs(delta), maxStep);
        return from + delta;
    }

    /** @return the y coordinate just below the bar (for stacking the key rows under it), or {@code MARGIN_TOP} if no category is joined (nothing to show). */
    private static int drawCpBar(GuiGraphics graphics, Minecraft mc, int x) {
        AbilityData aData = mc.player.getData(ModAttachments.ABILITY_DATA);
        if (!aData.hasCategory()) {
            return MARGIN_TOP;
        }
        Category category = CategoryManager.INSTANCE.get(aData.getCategory());
        if (category == null) {
            return MARGIN_TOP;
        }

        CpData cpData = mc.player.getData(ModAttachments.CP_DATA);
        int y = MARGIN_TOP;
        if (cpData.isOverloaded()) {
            // Matches the original CPBar.drawOverload's real layering (checked directly against
            // reference/AcademyCraft-original/.../auxgui/CPBar.java, not guessed from filenames):
            // back_overload background, front_overload as a near-full-width inset overlay, then
            // highlight_overload pulsing on top via a sine-wave alpha
            // (color4d(1,1,1,0.3+0.35*(sin(t/200)+1)) in the original). overloaded.png is NOT part of
            // this -- see its own doc above.
            // front_overload/highlight_overload are clamped to the same CP_VISUAL_RIGHT_FRAC boundary
            // as the partial-overload overlay below (real user feedback, 2026-08-14: the two used to
            // stop at different right edges -- this one at the raw CP_BAR_W/CP_TEX_W, the partial one
            // already clamped -- so full overload visibly extended further right than partial ever
            // did). Real crop (uOffset/uWidth against the true CP_TEX_W), not a squeeze through the
            // blit(...) helper below -- that helper always sets uWidth==textureWidth, which makes it
            // sample the WHOLE source texture regardless of what "texW" you pass it, so reusing it
            // with a smaller texW doesn't crop, it just squishes the full image into a narrower box.
            int visualRightW = Math.round(CP_BAR_W * CP_VISUAL_RIGHT_FRAC);
            int visualRightTexW = Math.round(CP_TEX_W * CP_VISUAL_RIGHT_FRAC);
            blit(graphics, CP_BACK_OVERLOAD, x, y, CP_BAR_W, CP_BAR_H, CP_TEX_W, CP_TEX_H);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            graphics.blit(CP_FRONT_OVERLOAD, x, y, visualRightW, CP_BAR_H, 0, 0, visualRightTexW, CP_TEX_H, CP_TEX_W, CP_TEX_H);
            double pulse = Math.min(1.0, Math.max(0.0, 0.3 + 0.35 * (Math.sin(System.currentTimeMillis() / 200.0) + 1)));
            RenderSystem.setShaderColor(1f, 1f, 1f, (float) pulse);
            graphics.blit(CP_OVERLOAD_HIGHLIGHT, x, y, visualRightW, CP_BAR_H, 0, 0, visualRightTexW, CP_TEX_H, CP_TEX_W, CP_TEX_H);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        } else {
            blit(graphics, CP_BACK_NORMAL, x, y, CP_BAR_W, CP_BAR_H, CP_TEX_W, CP_TEX_H);
            float fraction = cpData.getMaxCp() > 0 ? cpData.getCp() / cpData.getMaxCp() : 0f;
            int fillW = Math.round(CP_BAR_W * fraction);
            int fillTexW = Math.round(CP_TEX_W * fraction);
            if (fillW > 0 && fillTexW > 0) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                graphics.blit(CP_FILL, x, y, fillW, CP_BAR_H, 0, 0, fillTexW, CP_TEX_H, CP_TEX_W, CP_TEX_H);
            }

            // Partial overload buildup -- before this, overload had NO visible representation at all
            // short of the full-cap swap above, which real testing found reads as "overload does
            // nothing" right up until the instant it locks you out. Grown from the bar's RIGHT edge
            // (opposite the CP fill's left anchor) rather than overlaid in the same direction as the
            // CP fill -- the original's own drawNormal draws its overload progress right-anchored too
            // (`subHud(X0 + WIDTH - len, Y0, len, HEIGHT)`), and doing the same here means the two
            // fills visibly close in on each other as overload approaches its cap instead of one
            // silently tinting the other. Uses front_overload.png's own real diagonal salmon-stripe
            // art (the same texture the capped state above already draws full-width) at its own
            // baked-in color -- NOT mask.png with an invented tint, which an earlier pass used: that
            // technically drew a real file, but a blank white shape painted a made-up orange didn't
            // read as real base-mod art (real user feedback, 2026-08-14: "you do not use the texture
            // from the base mod for the overlay"). The original's own drawNormal tints mask.png
            // through a color-gradient system (autoLerp) this port doesn't have; reusing
            // front_overload's own real pattern here sidesteps needing that system at all.
            float overloadFraction = cpData.getMaxOverload() > 0 ? cpData.getOverload() / cpData.getMaxOverload() : 0f;
            int visualRightW = Math.round(CP_BAR_W * CP_VISUAL_RIGHT_FRAC);
            int visualRightTexW = Math.round(CP_TEX_W * CP_VISUAL_RIGHT_FRAC);
            int overloadW = Math.round(visualRightW * overloadFraction);
            int overloadTexW = Math.round(visualRightTexW * overloadFraction);
            if (overloadW > 0 && overloadTexW > 0) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                graphics.blit(CP_FRONT_OVERLOAD, x + visualRightW - overloadW, y, overloadW, CP_BAR_H,
                        visualRightTexW - overloadTexW, 0, overloadTexW, CP_TEX_H, CP_TEX_W, CP_TEX_H);
            }
        }

        int capCenterX = x + Math.round(CP_BAR_W * CP_ICON_CENTER_FRAC);
        int iconX = capCenterX - CP_ICON_SIZE / 2, iconY = y + (CP_BAR_H - CP_ICON_SIZE) / 2;
        blit(graphics, category.getOverlayIconTexture(), iconX, iconY, CP_ICON_SIZE, CP_ICON_SIZE, 64, 64);

        return y + CP_BAR_H;
    }

    private static void drawRow(GuiGraphics graphics, PresetData data, int slot, int x, int y, long gameTime) {
        blit(graphics, BACK, x, y, ROW_W, ROW_H, BACK_TEX_W, BACK_TEX_H);
        drawKeyIcon(graphics, KEY_SLOTS[slot], x + KEY_X, y + KEY_Y);

        ResourceLocation bound = data.getBound(data.getActivePreset(), slot);
        Skill skill = bound == null ? null : CategoryManager.INSTANCE.findSkill(bound);

        int iconX = x + ICON_X, iconY = y + ICON_Y;
        if (skill != null) {
            GlowRenderer.draw(graphics, iconX, iconY, ICON_SIZE, ICON_SIZE, ICON_GLOW_SIZE, ICON_GLOW_COLOR);
        }
        blit(graphics, ICON_BACK, iconX, iconY, ICON_SIZE, ICON_SIZE, ICON_BACK_TEX, ICON_BACK_TEX);
        if (skill != null) {
            blit(graphics, skill.getIconTexture(), iconX + 2, iconY + 2, ICON_SIZE - 4, ICON_SIZE - 4, 32, 32);

            // Cooldown wipe, matching KeyHintUI.drawSingle's own
            // `HudUtils.colorRect(221, 10 + ICON_SIZE * (1 - prog), ICON_SIZE, ICON_SIZE * prog)`:
            // a translucent gray mask covering the bottom `prog` fraction of the icon (prog = 1
            // right after activation, shrinking to 0 as the skill becomes ready again), always
            // flush with the icon's bottom edge.
            float prog = ClientSkillCooldowns.remainingFraction(skill.getId(), gameTime);
            if (prog > 0f) {
                int maskTop = iconY + 2 + Math.round((ICON_SIZE - 4) * (1 - prog));
                graphics.fill(iconX + 2, maskTop, iconX + ICON_SIZE - 2, iconY + ICON_SIZE - 2, 0x4D999999);
            }
        } else {
            RenderSystem.setShaderColor(1f, 1f, 1f, 0.25f);
            graphics.fill(iconX + 2, iconY + 2, iconX + ICON_SIZE - 2, iconY + ICON_SIZE - 2, 0x60FFFFFF);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    private static void drawKeyIcon(GuiGraphics graphics, KeyMapping key, int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        InputConstants.Key ik = key.getKey();
        String name = key.getTranslatedKeyMessage().getString();
        ResourceLocation backTex;
        boolean showName = true;
        if (ik.getType() == InputConstants.Type.MOUSE) {
            backTex = switch (ik.getValue()) {
                case GLFW.GLFW_MOUSE_BUTTON_LEFT -> MOUSE_LEFT;
                case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> MOUSE_RIGHT;
                default -> MOUSE_GENERIC;
            };
            showName = false;
        } else {
            backTex = name.length() <= 2 ? KEY_SHORT : KEY_LONG;
        }
        boolean mouse = ik.getType() == InputConstants.Type.MOUSE;
        blit(graphics, backTex, x, y, KEY_W, KEY_H, mouse ? MOUSE_TEX : KEY_TEX_W, mouse ? MOUSE_TEX : KEY_TEX_H);
        if (showName) {
            AcademyFont.drawCentered(graphics, mc.font, Component.literal(name), x + KEY_W / 2, y + (KEY_H - 8) / 2, 0xFF194246);
        }
    }

    private static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int w, int h, int texW, int texH) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(texture, x, y, w, h, 0, 0, texW, texH, texW, texH);
    }
}
