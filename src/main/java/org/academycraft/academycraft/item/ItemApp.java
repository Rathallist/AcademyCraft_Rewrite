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
 * Mirrors {@code cn.academy.item.ItemApp} — a consumable installer for one Data Terminal app
 * (Skill Tree, Media Player, Frequency Transmitter). Requires the terminal itself already be
 * installed (see {@link DataTerminalItem}); on success, adds {@code appId} to the player's
 * {@link TerminalData#hasApp(String)} set, which {@code client.screen.TerminalScreen} reads to
 * add the corresponding tile.
 */
public class ItemApp extends Item {

    private final String appId;

    public ItemApp(String appId, Properties properties) {
        super(properties.stacksTo(1));
        this.appId = appId;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }

        TerminalData data = player.getData(TerminalAttachments.TERMINAL_DATA);
        Component appName = Component.translatable(stack.getItem().getDescriptionId());
        if (!data.isInstalled()) {
            player.sendSystemMessage(Component.translatable("item.academycraft.app.terminal_required"));
        } else if (data.hasApp(appId)) {
            player.sendSystemMessage(Component.translatable("item.academycraft.app.already_installed", appName));
        } else {
            player.setData(TerminalAttachments.TERMINAL_DATA, data.installedApp(appId));
            player.syncData(TerminalAttachments.TERMINAL_DATA);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.sendSystemMessage(Component.translatable("item.academycraft.app.installed", appName));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
