package org.academycraft.academycraft.client;

import com.mojang.math.Axis;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.academycraft.academycraft.network.ClientboundImpactFramePayload;

/**
 * Anime "impact frame" for Kinetic Earth's first strike (user 2026-11-17), drawn over the whole screen for
 * {@link #TOTAL_MS} ms (real time, so it is the same at any FPS):
 * <ol>
 *   <li>white flash;</li>
 *   <li>black frame with white radial speed lines bursting from the screen centre (re-randomised every 40 ms);</li>
 *   <li>inverted: white frame with black lines;</li>
 *   <li>white fading out.</li>
 * </ol>
 * Only for players within {@link #RANGE} blocks of the strike.
 */
@EventBusSubscriber(modid = org.academycraft.academycraft.Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ImpactFrameClient {

    public static final double RANGE = 64;
    public static final long FLASH_MS = 50, DARK_MS = 220, INVERT_MS = 300, TOTAL_MS = 400;
    private static long startNanos = -1;

    private ImpactFrameClient() {
    }

    public static void trigger(ClientboundImpactFramePayload p) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.distanceToSqr(p.x(), p.y(), p.z()) <= RANGE * RANGE) {
            startNanos = System.nanoTime();
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (startNanos < 0) {
            return;
        }
        long ms = (System.nanoTime() - startNanos) / 1_000_000L;
        if (ms >= TOTAL_MS) {
            startNanos = -1;
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400); // above every other HUD element
        if (ms < FLASH_MS) {
            g.fill(0, 0, w, h, 0xF2FFFFFF);
        } else if (ms < DARK_MS) {
            g.fill(0, 0, w, h, 0xEB000000);
            lines(g, w, h, ms / 40, 0xFFFFFFFF);
        } else if (ms < INVERT_MS) {
            g.fill(0, 0, w, h, 0xE6FFFFFF);
            lines(g, w, h, ms / 40, 0xFF000000);
        } else {
            int a = (int) (0xC0 * (1 - (ms - INVERT_MS) / (double) (TOTAL_MS - INVERT_MS)));
            g.fill(0, 0, w, h, (a << 24) | 0xFFFFFF);
        }
        g.pose().popPose();
    }

    /** Radial speed lines from the centre; {@code frame} re-seeds them so they flicker like hand-drawn frames. */
    private static void lines(GuiGraphics g, int w, int h, long frame, int color) {
        Random r = new Random(frame * 9176L + 3);
        float cx = w / 2f, cy = h / 2f;
        float reach = (float) Math.hypot(w, h);
        int n = 56;
        for (int i = 0; i < n; i++) {
            float angle = (float) (i * Math.PI * 2 / n + r.nextGaussian() * 0.05);
            float inner = 20 + r.nextFloat() * Math.min(w, h) * 0.3f;
            float half = 0.4f + r.nextFloat() * 1.6f;
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().mulPose(Axis.ZP.rotation(angle));
            g.fill((int) inner, (int) -half - 1, (int) reach, (int) half + 1, color);
            g.pose().popPose();
        }
    }
}
