package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * The real {@code guis/histogram.png} sprite (210x210, has "100"/"50"/"0" axis labels and both axis
 * lines baked into its own art) used by {@code TechUI.scala}'s {@code InfoArea.histogram(...)} for
 * every machine's energy/capacity graph -- {@code histEnergy}/{@code histCapacity} in the original.
 * Replaces this project's earlier hand-drawn axis lines + text labels, which only approximated the
 * real look.
 * <p>
 * Bar geometry is taken directly from the source, not re-measured by eye: {@code TechUI.scala}'s
 * {@code histogram()} renders the sprite widget at {@code size(210, 210).scale(0.4f)} (so 84x84 on
 * screen) and positions each bar at {@code pos(56 + idx * 40, 78)} with {@code size(16, 120)} in
 * that same pre-scale 210-space, filling upward from the bottom of its own box
 * ({@code progress.dir = Direction.UP}) -- all scaled by the same 0.4 here.
 */
public final class HistogramGraph {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/histogram.png");
    private static final int TEX_SIZE = 210;

    // Slightly smaller than the source's literal 0.4 scale (which read as a bit too big/loose
    // against this project's own top/bottom panel bars, per user feedback) -- same proportions,
    // just an extra ~0.9x on top, so all the derived measurements below carry that same factor.
    public static final int RENDER_SIZE = 76;    // 210 * 0.4 * 0.9
    private static final int BAR_WIDTH = 5;      // 16 * 0.4 * 0.9, rounded
    private static final int BAR_BOX_TOP = 28;   // 78 * 0.4 * 0.9
    private static final int BAR_BOX_HEIGHT = 43; // 120 * 0.4 * 0.9
    private static final int BAR_SPACING = 14;    // 40 * 0.4 * 0.9
    private static final int BAR_START_X = 20;    // 56 * 0.4 * 0.9

    private HistogramGraph() {
    }

    public record Bar(double fraction, int color) {}

    /** Draws the sprite plus up to a few bars; returns {@link #RENDER_SIZE} so callers know where to put a legend below it. */
    public static int render(GuiGraphics graphics, int x, int y, Bar... bars) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(TEXTURE, x, y, RENDER_SIZE, RENDER_SIZE, 0, 0, TEX_SIZE, TEX_SIZE, TEX_SIZE, TEX_SIZE);

        int boxBottom = y + BAR_BOX_TOP + BAR_BOX_HEIGHT;
        for (int i = 0; i < bars.length; i++) {
            Bar bar = bars[i];
            int barX = x + BAR_START_X + i * BAR_SPACING;
            double frac = Math.max(0, Math.min(1, bar.fraction()));
            int barHeight = (int) (BAR_BOX_HEIGHT * frac);
            if (barHeight > 0) {
                graphics.fill(barX, boxBottom - barHeight, barX + BAR_WIDTH, boxBottom, bar.color());
            }
        }
        return RENDER_SIZE;
    }
}
