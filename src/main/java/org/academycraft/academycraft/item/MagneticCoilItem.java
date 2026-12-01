package org.academycraft.academycraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Mirrors {@code cn.academy.item.ItemMagneticCoil} — a High Voltage Magnetic Coil, plain default
 * stack size (the original set none either), no behavior of its own beyond a tooltip. Held in the
 * main hand at an ADVANCED-tier developer, it lets the Reset develop action switch the player's
 * category (see {@code DevelopActionReset}'s port) — that gating lives on the develop action, not
 * here. Consumed one-at-a-time on a successful reset (this port's deliberate fix of the original's
 * whole-held-stack-consumed bug, see the Reset action's class doc).
 */
public class MagneticCoilItem extends Item {

    public MagneticCoilItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.academycraft.magnetic_coil.desc_line1"));
        tooltip.add(Component.translatable("item.academycraft.magnetic_coil.desc_line2"));
    }
}
