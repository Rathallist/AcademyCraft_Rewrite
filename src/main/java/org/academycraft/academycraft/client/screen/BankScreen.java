package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.contract.ContractData;

/**
 * Bank app (user request): the player's Academy City credit balance and transaction history (newest first, last
 * {@link ContractData#MAX_HISTORY}), in the shared terminal-app style. Installed together with Contract when a
 * city network is linked. Credits are a virtual balance (user decision); Phase 5 shops will spend them.
 */
public class BankScreen extends TerminalAppScreen {

    private int lastHash;

    public BankScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.app_bank"), parent);
    }

    private ContractData data() {
        return minecraft.player.getData(ModAttachments.CONTRACT_DATA);
    }

    @Override
    protected void buildRows() {
        ContractData data = data();
        lastHash = java.util.Objects.hash(data.credits(), data.history());
        rows.add(Row.text(Component.translatable("bank.academycraft.balance"), HEADER));
        rows.add(Row.text(Component.translatable("bank.academycraft.credits", data.credits()), data.credits() < 0 ? 0xFFFF7070 : LINE));
        if (data.credits() < 0) {
            addWrapped(Component.translatable("bank.academycraft.debt", -data.credits()), 0xFFFFC040);
        }
        rows.add(Row.text(Component.empty(), DIM));
        rows.add(Row.text(Component.translatable("bank.academycraft.history"), HEADER));
        if (data.history().isEmpty()) {
            rows.add(Row.text(Component.translatable("bank.academycraft.no_history"), DIM));
        }
        long now = minecraft.level.getGameTime();
        for (ContractData.Transaction t : data.history()) {
            String amount = (t.amount() >= 0 ? "+" : "") + t.amount() + " cr  ";
            Component line = Component.literal(amount).append(Component.translatable(t.key(), Component.translatable(t.arg())));
            rows.add(new Row(line, t.amount() >= 0 ? 0xFF80FF80 : 0xFFFF7070, Component.literal(ago(now - t.time())), DIM, null));
        }
    }

    /** Compact in-game time since (20 ticks = 1 s). */
    private static String ago(long ticks) {
        long s = Math.max(0, ticks / 20);
        if (s < 60) {
            return s + "s";
        }
        if (s < 3600) {
            return s / 60 + "m";
        }
        if (s < 86400) {
            return s / 3600 + "h";
        }
        return s / 86400 + "d";
    }

    @Override
    public void tick() {
        super.tick();
        if (java.util.Objects.hash(data().credits(), data().history()) != lastHash) {
            refresh();
        }
    }
}
