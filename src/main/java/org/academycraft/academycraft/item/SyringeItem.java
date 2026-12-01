package org.academycraft.academycraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Radio Noise chain (user design 2026-11-11): use on yourself to draw blood -- costs
 * {@link #BLOOD_COST} health (2 hearts) and turns one syringe into a {@link BloodSampleItem} tagged
 * with you, which a Cloning Tank needs to grow a clone of you.
 */
public class SyringeItem extends Item {

    private static final float BLOOD_COST = 4f;
    private static final int COOLDOWN_TICKS = 40;

    public SyringeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            if (!player.isCreative() && player.getHealth() <= BLOOD_COST) {
                player.displayClientMessage(Component.translatable("item.academycraft.syringe.too_weak"), true);
                return InteractionResultHolder.fail(stack);
            }
            player.hurt(player.damageSources().generic(), BLOOD_COST);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 0.6f, 1.6f);
            ItemStack sample = BloodSampleItem.of(player);
            stack.consume(1, player);
            if (!player.getInventory().add(sample)) {
                player.drop(sample, false);
            }
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
