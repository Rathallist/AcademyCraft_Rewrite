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
 * Mirrors {@code cn.academy.item.ItemTerminalInstaller} — a consumable, one-time-use item.
 * Right-clicking it permanently installs the Data Terminal capability on the player (a
 * {@link TerminalData} attachment flag), then consumes itself (unless in creative). The terminal's
 * actual UI is reached afterward via a keybind, not by using the item again — see
 * {@code client.KeyBindings} / {@code client.screen.TerminalScreen}.
 */
public class DataTerminalItem extends Item {

    public DataTerminalItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            // Original TerminalInstallEffect: "Installing..." bar, then the open/close key hint.
            if (!player.getData(TerminalAttachments.TERMINAL_DATA).isInstalled()) {
                org.academycraft.academycraft.client.TerminalInstallEffect.start();
            }
            return InteractionResultHolder.success(stack);
        }

        TerminalData data = player.getData(TerminalAttachments.TERMINAL_DATA);
        if (data.isInstalled()) {
            player.sendSystemMessage(Component.translatable("item.academycraft.terminal_installer.already_installed"));
        } else {
            player.setData(TerminalAttachments.TERMINAL_DATA, data.installed());
            player.syncData(TerminalAttachments.TERMINAL_DATA);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            // The "installed + key hint" message is printed client-side when the install animation ends.
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
