package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.contract.Rank;
import org.academycraft.academycraft.contract.ShopService;

/**
 * Shop app (Phase 5b): status page (balance, rank, deliveries, fee) + BROWSE, which opens the full catalog
 * ({@link ShopScreen#app}: categories, search, quantity) -- general stock plus your affiliation's specials, delivered by
 * drone anywhere near a linked city (one fee per purchase). The server re-checks everything.
 */
public class ShopAppScreen extends TerminalAppScreen {

    private static final int OK = 0xFF80FF80, BAD = 0xFFFF7070;
    private int lastHash;

    public ShopAppScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.app_shop"), parent);
    }

    private int distance() {
        return ShopScreen.clientDistance();
    }

    private int stateHash() {
        var p = minecraft.player;
        return java.util.Objects.hash(p.getData(ModAttachments.CONTRACT_DATA).credits(), p.getData(ModAttachments.SHOP_DATA).pending(),
                p.getData(ModAttachments.AFFILIATION_DATA).primary(), p.getData(ModAttachments.CITY_REPUTATION).bestGood(), distance() < 0);
    }

    @Override
    protected void buildRows() {
        lastHash = stateHash();
        var p = minecraft.player;
        long credits = p.getData(ModAttachments.CONTRACT_DATA).credits();
        rows.add(Row.text(Component.translatable("shop.academycraft.balance", credits), credits < 0 ? BAD : LINE));
        rows.add(Row.text(Component.translatable("shop.academycraft.app.rank",
                Rank.of(p.getData(ModAttachments.CITY_REPUTATION).bestGood()).name()), LINE));
        int pending = p.getData(ModAttachments.SHOP_DATA).pending();
        if (pending > 0) {
            rows.add(Row.text(Component.translatable("shop.academycraft.app.pending", pending), HEADER));
        }
        int dist = distance();
        if (dist < 0) {
            addWrapped(Component.translatable("shop.academycraft.no_network", ShopService.APP_RANGE), BAD);
        } else {
            addWrapped(Component.translatable("shop.academycraft.app.fee", ShopService.deliveryFee(dist), ShopService.deliveryDelay(dist) / 20), DIM);
        }
        rows.add(Row.text(Component.empty(), DIM));
        rows.add(new Row(Component.translatable("shop.academycraft.app.catalog"), HEADER, Component.translatable("shop.academycraft.app.browse"),
                OK, () -> minecraft.setScreen(ShopScreen.app(this))));
        addWrapped(Component.translatable("shop.academycraft.app.catalog_hint"), DIM);
        if (p.getData(ModAttachments.AFFILIATION_DATA).primary() == null) {
            rows.add(Row.text(Component.empty(), DIM));
            addWrapped(Component.translatable("shop.academycraft.app.join_hint"), DIM);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft.player.tickCount % 10 == 0 && stateHash() != lastHash) {
            refresh();
        }
    }
}
