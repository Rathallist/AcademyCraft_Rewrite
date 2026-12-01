package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Port of {@code cn.academy.client.auxgui.TerminalInstallEffect} + {@code guis/terminal_installing.xml}: the
 * "Installing..." progress bar shown when the Data Terminal is installed. Layout/colors from the XML: a 150x9
 * dark backing (60,60,60,a120), a 147x6 white outline (a150), a 146x5 dark cover (30,30,30,a200), a 145x4 white
 * bar (a200) filling left-to-right over {@link #ANIM_LENGTH} s, and a 40x8 "Installing..." tag above the left
 * edge. Fades in over {@link #BLEND_IN} s, out over {@link #BLEND_OUT} s after the fill, then (after
 * {@link #WAIT} s) prints the key hint, like the original.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class TerminalInstallEffect {

    private static final double ANIM_LENGTH = 4, WAIT = 0.7, BLEND_IN = 0.2, BLEND_OUT = 0.2;
    private static long startNanos = -1;

    private TerminalInstallEffect() {
    }

    public static void start() {
        startNanos = System.nanoTime();
    }

    /** While installing, the terminal can't be opened yet (it opens once the key hint has been shown). */
    public static boolean isInstalling() {
        // Time-based, not "until the HUD clears it": with F1 (HUD hidden) the render event never fires.
        return startNanos >= 0 && (System.nanoTime() - startNanos) / 1e9 < ANIM_LENGTH + WAIT;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (startNanos < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        double t = (System.nanoTime() - startNanos) / 1e9;
        if (t >= ANIM_LENGTH + WAIT) {
            startNanos = -1;
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable("gui.academycraft.terminal.key_hint",
                        KeyBindings.OPEN_TERMINAL.getTranslatedKeyMessage()), false);
            }
            return;
        }
        double alpha = t < BLEND_IN ? t / BLEND_IN : t > ANIM_LENGTH ? Math.max(0, 1 - (t - ANIM_LENGTH) / BLEND_OUT) : 1;
        if (alpha <= 0) {
            return;
        }
        double progress = Math.min(1, t / ANIM_LENGTH);
        GuiGraphics g = event.getGuiGraphics();
        int x = g.guiWidth() / 2 - 75, y = (int) (g.guiHeight() * 0.8f);
        g.fill(x, y, x + 150, y + 9, argb(120, 60, 60, 60, alpha));
        int ox = x + (150 - 147) / 2, oy = y + (9 - 6) / 2;
        g.fill(ox, oy, ox + 147, oy + 6, argb(150, 255, 255, 255, alpha));
        int cx = x + 2, cy = y + 2;
        g.fill(cx, cy, cx + 146, cy + 5, argb(200, 30, 30, 30, alpha));
        int px = x + (150 - 145) / 2, py = y + (9 - 4) / 2 + 1;
        g.fill(px, py, px + (int) (145 * progress), py + 4, argb(200, 255, 255, 255, alpha));
        g.fill(x, y - 9, x + 46, y - 1, argb(120, 60, 60, 60, alpha));
        int textA = (int) (255 * (0.1 + 0.9 * alpha));
        g.drawString(mc.font, Component.translatable("gui.academycraft.terminal.installing"), x + 2, y - 8,
                (textA << 24) | 0xFFFFFF, false);
    }

    private static int argb(int a, int r, int g, int b, double alpha) {
        return ((int) (a * alpha) << 24) | (r << 16) | (g << 8) | b;
    }
}
