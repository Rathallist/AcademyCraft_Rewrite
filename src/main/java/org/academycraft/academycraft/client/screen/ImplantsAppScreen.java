package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.implant.Implant;
import org.academycraft.academycraft.implant.ImplantData;
import org.academycraft.academycraft.implant.ImplantSlot;

/**
 * Implants app (Phase 5c, installed with the first surgery): every body slot with its implant and what it does, the
 * electric weakness, and whether the implants are disrupted right now.
 */
public class ImplantsAppScreen extends TerminalAppScreen {

    private static final int OK = 0xFF80FF80, BAD = 0xFFFF7070, WARN = 0xFFFFC060;
    private int lastHash;

    public ImplantsAppScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.app_implants"), parent);
    }

    private ImplantData data() {
        return minecraft.player.getData(ModAttachments.IMPLANT_DATA);
    }

    private int stateHash() {
        ImplantData d = data();
        return java.util.Objects.hash(d.installed(), d.disrupted(minecraft.level.getGameTime()));
    }

    @Override
    protected void buildRows() {
        lastHash = stateHash();
        ImplantData d = data();
        long now = minecraft.level.getGameTime();
        if (d.disrupted(now)) {
            rows.add(Row.text(Component.translatable("implant.academycraft.disrupted"), BAD));
        }
        for (ImplantSlot s : ImplantSlot.values()) {
            Implant i = d.get(s);
            rows.add(new Row(Component.translatable(s.langKey()), HEADER,
                    i == null ? Component.translatable("surgery.academycraft.empty") : Component.translatable(i.langKey()),
                    i == null ? DIM : d.active(i, now) ? OK : BAD, null));
            if (i != null) {
                addWrapped(Component.translatable(i.descKey()), DIM);
            }
        }
        int n = d.electronicCount();
        rows.add(Row.text(Component.empty(), DIM));
        if (n > 0) {
            addWrapped(Component.translatable("implant.academycraft.app.weakness",
                    Math.round(100 * Math.min(Implant.ELECTRIC_MAX, n * Implant.ELECTRIC_PER_IMPLANT))), WARN);
        }
        addWrapped(Component.translatable("implant.academycraft.app.hint"), DIM);
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft.player.tickCount % 10 == 0 && stateHash() != lastHash) {
            refresh();
        }
    }
}
