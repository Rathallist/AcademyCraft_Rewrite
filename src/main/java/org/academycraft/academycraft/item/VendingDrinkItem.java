package org.academycraft.academycraft.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.ability.ModAttachments;

/**
 * Academy City vending-machine drink (Phase 5b): drunk like a potion, food + effects from its FoodProperties, and
 * optionally a share of the drinker's max CP back ({@code cpFraction}, e.g. Black Bean Cider).
 */
public class VendingDrinkItem extends Item {

    private final float cpFraction;

    public VendingDrinkItem(Properties properties, float cpFraction) {
        super(properties);
        this.cpFraction = cpFraction;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 24;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (cpFraction > 0 && entity instanceof ServerPlayer player) {
            var cp = player.getData(ModAttachments.CP_DATA);
            cp.restoreFraction(player, cpFraction);
        }
        return super.finishUsingItem(stack, level, entity);
    }
}
