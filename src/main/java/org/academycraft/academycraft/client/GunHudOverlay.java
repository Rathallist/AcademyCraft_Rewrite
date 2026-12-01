package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.weapon.GunItem;

/**
 * Ammo counter while a gun is in the main hand (bottom-right, above the hotbar's right end): loaded rounds / magazine
 * size and spare magazines, or the stun gun's shots left and charge. Red when empty.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class GunHudOverlay {

    private GunHudOverlay() {
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem gun)) {
            return;
        }
        int ammo = gun.ammo(stack);
        Component text;
        if (gun.type().energy()) {
            text = Component.translatable("gun.academycraft.hud.energy", ammo, Math.round(100f * gun.energy(stack) / gun.type().capacity));
        } else {
            int spare = mc.player.getInventory().countItem(gun.type().magazine().get());
            text = Component.translatable("gun.academycraft.hud.rounds", ammo, gun.type().capacity, spare);
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.font.width(text);
        int x = g.guiWidth() / 2 + 96, y = g.guiHeight() - 20;
        g.fill(x - 3, y - 3, x + w + 3, y + 10, 0x90000000);
        g.drawString(mc.font, text, x, y, ammo > 0 ? 0xFFFFE080 : 0xFFFF6060, true);
        if (mc.player.getCooldowns().isOnCooldown(gun) && !gun.type().energy() && ammo == gun.type().capacity) {
            g.drawString(mc.font, Component.translatable("gun.academycraft.hud.reloading"), x, y - 11, 0xFFAAAAAA, true);
        }
    }
}
