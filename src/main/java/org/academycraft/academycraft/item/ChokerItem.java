package org.academycraft.academycraft.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import org.academycraft.academycraft.armor.ModArmorMaterials;
import org.academycraft.academycraft.block.entity.SupercomputerBlockEntity;

/**
 * Vector Choker (user design 2026-11-17): the Vector Manipulation L5 assist device, an Accelerator-style neck electrode
 * worn in the HELMET slot. Right-click a Supercomputer Core to bind it (component LINKED_CORE). Worn + bound + core
 * online + in range = linked. Worn model = geo/armor/vector_choker (client.ArmorClient): thin band + electrode on the
 * side of the neck (user reference: Accelerator_movie.webp); NO cables (user: they can't look good in GeckoLib).
 * Linked (ability.vanilla.vecmanip.VecLink): L5 skills usable + CP bonus. No protection at all.
 */
public class ChokerItem extends ArmorItem implements software.bernie.geckolib.animatable.GeoItem {

    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache cache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    public ChokerItem(Properties properties) {
        super(ModArmorMaterials.VECTOR_CHOKER, ArmorItem.Type.HELMET, properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof SupercomputerBlockEntity)) {
            return super.useOn(ctx);
        }
        if (!ctx.getLevel().isClientSide) {
            ctx.getItemInHand().set(ModDataComponents.LINKED_CORE.get(), GlobalPos.of(ctx.getLevel().dimension(), ctx.getClickedPos()));
            if (ctx.getPlayer() != null) {
                ctx.getPlayer().displayClientMessage(Component.translatable("item.academycraft.vector_choker.bound",
                        ctx.getClickedPos().toShortString()).withStyle(ChatFormatting.AQUA), true);
            }
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        GlobalPos core = stack.get(ModDataComponents.LINKED_CORE.get());
        if (core == null) {
            tooltip.add(Component.translatable("item.academycraft.vector_choker.unbound").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.academycraft.vector_choker.core", core.pos().toShortString(),
                    core.dimension().location().toString()).withStyle(ChatFormatting.DARK_AQUA));
        }
        tooltip.add(Component.translatable("item.academycraft.vector_choker.desc").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
