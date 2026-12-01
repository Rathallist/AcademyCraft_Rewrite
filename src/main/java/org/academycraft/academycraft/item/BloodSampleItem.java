package org.academycraft.academycraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import javax.annotation.Nullable;
import java.util.List;

/** A vial of someone's blood (from a {@link SyringeItem}); the Cloning Tank grows a clone of its owner. */
public class BloodSampleItem extends Item {

    public BloodSampleItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(Player player) {
        ItemStack stack = new ItemStack(ModItems.BLOOD_SAMPLE.get());
        stack.set(ModDataComponents.BLOOD_OWNER.get(),
                new ModDataComponents.BloodOwner(player.getUUID(), player.getGameProfile().getName()));
        return stack;
    }

    @Nullable
    public static ModDataComponents.BloodOwner ownerOf(ItemStack stack) {
        return stack.get(ModDataComponents.BLOOD_OWNER.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ModDataComponents.BloodOwner owner = ownerOf(stack);
        tooltip.add(owner == null
                ? Component.translatable("item.academycraft.blood_sample.unknown").withStyle(ChatFormatting.GRAY)
                : Component.translatable("item.academycraft.blood_sample.owner", owner.name()).withStyle(ChatFormatting.DARK_RED));
    }
}
