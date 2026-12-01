package org.academycraft.academycraft.implant;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

/** An uninstalled implant: does nothing by itself -- a surgeon in a research institute installs it (Phase 5c). */
public class ImplantItem extends Item {

    private final Implant implant;

    public ImplantItem(Implant implant) {
        super(new Properties().stacksTo(1).rarity(switch (implant.rank) {
            case D, C -> Rarity.UNCOMMON;
            case B -> Rarity.RARE;
            default -> Rarity.EPIC;
        }));
        this.implant = implant;
    }

    public Implant implant() {
        return implant;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("implant.academycraft.tooltip.slot", Component.translatable(implant.slot.langKey()))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(implant.descKey()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("implant.academycraft.tooltip.rank", implant.rank.name()).withStyle(ChatFormatting.GRAY));
        if (implant.electronic) {
            lines.add(Component.translatable("implant.academycraft.tooltip.electronic").withStyle(ChatFormatting.GOLD));
        }
        lines.add(Component.translatable("implant.academycraft.tooltip.surgeon",
                Component.translatable(implant.kind.institute().langKey())).withStyle(ChatFormatting.DARK_GRAY));
    }
}
