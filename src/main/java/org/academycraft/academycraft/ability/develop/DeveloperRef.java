package org.academycraft.academycraft.ability.develop;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.academycraft.academycraft.block.entity.AbilityDeveloperBlockEntity;
import org.academycraft.academycraft.item.DeveloperPortableItem;

import javax.annotation.Nullable;

/**
 * A locator for an {@link IDeveloper}, re-resolved every tick by {@link DevelopData#tick} instead
 * of holding a live reference the way the original's {@code DevelopData.developer} field did. The
 * original could get away with a raw object reference because its {@code IDeveloper} instances
 * were {@code SerializeDynamic}-serialized right alongside the rest of the develop state; this port
 * has no such mechanism, and more importantly a raw {@code AbilityDeveloperBlockEntity} reference
 * would go stale the moment its chunk unloads or the block is broken mid-develop, and a raw
 * {@code ItemStack} reference would silently keep draining a stack that's no longer actually in the
 * player's hand. Re-resolving from a stable locator (block position / hand) every tick means a
 * vanished developer is detected immediately as a normal {@code resolve() == null} failure instead
 * of an NPE or a silently-detached drain.
 */
public sealed interface DeveloperRef {

    @Nullable
    IDeveloper resolve(ServerPlayer player);

    record OfBlock(BlockPos pos) implements DeveloperRef {
        @Override
        @Nullable
        public IDeveloper resolve(ServerPlayer player) {
            return player.level().getBlockEntity(pos) instanceof AbilityDeveloperBlockEntity be ? be : null;
        }
    }

    record OfPortable(InteractionHand hand) implements DeveloperRef {
        @Override
        @Nullable
        public IDeveloper resolve(ServerPlayer player) {
            ItemStack stack = player.getItemInHand(hand);
            return stack.getItem() instanceof DeveloperPortableItem item ? new PortableDeveloper(stack, item) : null;
        }
    }
}
