package org.academycraft.academycraft.item;

import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.entity.CoinThrowEntity;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Mirrors {@code cn.academy.item.ItemCoin} — right-clicking tosses a {@link CoinThrowEntity} into
 * the air (consuming 1 Coin, refunded automatically once it lands) instead of any direct GUI/menu
 * interaction. The original also blocked a second toss while one was still in the air
 * ({@code getPlayerCoin(player) != null}); this port skips that guard since a stray extra toss has
 * no real downside now that the entity is a normal server-authoritative one (no risk of the
 * duplicate-client-side-copy issues the original's own map-based tracking was guarding against).
 */
public class CoinItem extends Item {

    public CoinItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.FLIPCOIN.get(), SoundSource.PLAYERS, 0.5f, 1.0f);
            level.addFreshEntity(CoinThrowEntity.throwFrom(level, player));
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
