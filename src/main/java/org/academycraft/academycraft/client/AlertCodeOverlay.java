package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.city.AlertCode;
import org.academycraft.academycraft.city.CityReputation;

/**
 * Top-left alert badge while the player's {@link AlertCode} is above NONE: "CODE YELLOW/ORANGE/RED" in the code
 * color (RED pulses) and the bad-reputation value under it. Hidden with F1.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class AlertCodeOverlay {

    private AlertCodeOverlay() {
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        CityReputation rep = mc.player.getData(ModAttachments.CITY_REPUTATION);
        var prison = mc.player.getData(ModAttachments.PRISON_DATA);
        if (prison.imprisoned()) {
            int s = Math.max(0, prison.remaining() / 20);
            Component title = Component.translatable("prison.academycraft.hud").withStyle(net.minecraft.ChatFormatting.BOLD);
            Component sub = Component.translatable("prison.academycraft.hud_time", s / 60, String.format("%02d", s % 60));
            GuiGraphics g = event.getGuiGraphics();
            int w = Math.max(mc.font.width(title), mc.font.width(sub)) + 10;
            g.fill(6, 6, 6 + w, 30, 0x90000000);
            g.fill(6, 6, 8, 30, 0xFFB0B0B0);
            g.drawString(mc.font, title, 12, 9, 0xFFDDDDDD, true);
            g.drawString(mc.font, sub, 12, 20, 0xFFBBBBBB, false);
            return;
        }
        AlertCode code = AlertCode.effective(mc.player);
        if (code == AlertCode.NONE) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        Component title = Component.translatable(code.langKey()).withStyle(net.minecraft.ChatFormatting.BOLD);
        Component sub = Component.translatable("city.academycraft.bad_reputation", rep.bad());
        // Top-LEFT: the right side already holds vanilla's effect icons and the ability CP bar/rows.
        int pad = 6;
        int tw = font.width(title), sw = font.width(sub);
        int boxW = Math.max(tw, sw) + 10;
        int x0 = pad, y0 = pad;
        int color = code.rgb;
        if (code == AlertCode.RED) {
            float pulse = 0.55f + 0.45f * (float) Math.sin((mc.player.tickCount + event.getPartialTick().getGameTimeDeltaPartialTick(true)) * 0.35);
            color = blend(0x601010, code.rgb, pulse);
        }
        g.fill(x0, y0, x0 + boxW, y0 + 24, 0x90000000);
        g.fill(x0, y0, x0 + 2, y0 + 24, 0xFF000000 | color);
        g.drawString(font, title, x0 + 6, y0 + 3, 0xFF000000 | color, true);
        g.drawString(font, sub, x0 + 6, y0 + 14, 0xFFBBBBBB, false);
    }

    private static int blend(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bb = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (gg << 8) | bb;
    }
}
