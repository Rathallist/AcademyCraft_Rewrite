package org.academycraft.academycraft.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.entity.IronSandJarEntity;

/**
 * Throwable jar of iron powder -- right-click throws it exactly like a vanilla snowball (same
 * {@code shootFromRotation} speed/inaccuracy, same throw sound, same short use cooldown); it shatters
 * on impact and lays iron sand ({@link IronSandJarEntity}).
 */
public final class IronSandJarItem extends Item {

    private static final float THROW_SPEED = 1.0f;
    private static final int USE_COOLDOWN_TICKS = 10;

    public IronSandJarItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW,
                SoundSource.PLAYERS, 0.5f, 0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f));
        if (!level.isClientSide) {
            IronSandJarEntity jar = new IronSandJarEntity(level, player);
            jar.setItem(stack);
            jar.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, THROW_SPEED, 1.0f);
            level.addFreshEntity(jar);
        }
        player.getCooldowns().addCooldown(this, USE_COOLDOWN_TICKS);
        stack.consume(1, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
