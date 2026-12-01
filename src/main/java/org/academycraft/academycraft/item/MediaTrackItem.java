package org.academycraft.academycraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.terminal.TerminalAttachments;
import org.academycraft.academycraft.terminal.TerminalData;

/**
 * Mirrors {@code cn.academy.item.MediaItem} — a consumable, one-time "acquire" item that unlocks
 * one Media Player track (see {@code client.MediaPlayerState}) for the player. The original used
 * one item with damage-value subtypes ({@code hasSubtypes}); this port follows its own established
 * per-variant-item convention (see {@code MatrixBlockEntity}'s tier items) instead, one
 * {@code MediaTrackItem} instance per track id.
 */
public class MediaTrackItem extends Item {

    private final String trackId;

    public MediaTrackItem(String trackId, Properties properties) {
        super(properties.stacksTo(1));
        this.trackId = trackId;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }

        TerminalData data = player.getData(TerminalAttachments.TERMINAL_DATA);
        Component trackName = Component.translatable(stack.getItem().getDescriptionId());
        if (!data.hasApp("media_player")) {
            player.sendSystemMessage(Component.translatable("item.academycraft.media.app_required"));
        } else if (data.hasTrack(trackId)) {
            player.sendSystemMessage(Component.translatable("item.academycraft.media.already_have", trackName));
        } else {
            player.setData(TerminalAttachments.TERMINAL_DATA, data.unlockedTrack(trackId));
            player.syncData(TerminalAttachments.TERMINAL_DATA);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.sendSystemMessage(Component.translatable("item.academycraft.media.acquired", trackName));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
