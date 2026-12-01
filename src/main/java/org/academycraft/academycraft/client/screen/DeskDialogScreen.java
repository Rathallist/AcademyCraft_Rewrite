package org.academycraft.academycraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.network.ClientboundDeskDialogPayload;
import org.academycraft.academycraft.network.ServerboundDeskActionPayload;

/**
 * A desk clerk's dialog (school/institute reception, Endymion information desk): the clerk's text and answer
 * buttons. Contents come entirely from the server (DeskService); clicking an answer asks the server, which replies
 * with the refreshed dialog. Not a pause screen.
 */
public class DeskDialogScreen extends Screen {

    private static final int W = 280, PAD = 10, BTN_H = 18, BTN_GAP = 3;
    private static final int BG = 0xE0101820, BORDER = 0xFF4FA3C7, TITLE = 0xFF8FD8F0, TEXT = 0xFFE6EEF2;

    private final ClientboundDeskDialogPayload data;
    private final List<FormattedCharSequence> wrapped = new ArrayList<>();
    private int left, top, height0;

    private DeskDialogScreen(ClientboundDeskDialogPayload data) {
        super(data.title());
        this.data = data;
    }

    public static void show(ClientboundDeskDialogPayload payload) {
        Minecraft.getInstance().setScreen(new DeskDialogScreen(payload));
    }

    @Override
    protected void init() {
        wrapped.clear();
        for (var line : data.lines()) {
            if (line.getString().isEmpty()) {
                wrapped.add(FormattedCharSequence.EMPTY);
            } else {
                wrapped.addAll(font.split(line, W - 2 * PAD));
            }
        }
        int textH = wrapped.size() * (font.lineHeight + 1);
        int btnH = data.options().size() * (BTN_H + BTN_GAP);
        height0 = PAD + font.lineHeight + 8 + textH + 8 + btnH + PAD - BTN_GAP;
        left = (width - W) / 2;
        top = Math.max(4, (height - height0) / 2);
        int by = top + PAD + font.lineHeight + 8 + textH + 8;
        for (int k = 0; k < data.options().size(); k++) {
            int id = k < data.optionIds().size() ? data.optionIds().get(k) : 0;
            addRenderableWidget(Button.builder(data.options().get(k), b -> choose(id))
                    .bounds(left + PAD, by + k * (BTN_H + BTN_GAP), W - 2 * PAD, BTN_H).build());
        }
    }

    private void choose(int id) {
        if (id == 0) {
            onClose();
            return;
        }
        PacketDistributor.sendToServer(new ServerboundDeskActionPayload(data.entityId(), id));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(left - 1, top - 1, left + W + 1, top + height0 + 1, BORDER);
        g.fill(left, top, left + W, top + height0, BG);
        g.drawString(font, title, left + PAD, top + PAD, TITLE, false);
        g.fill(left + PAD, top + PAD + font.lineHeight + 3, left + W - PAD, top + PAD + font.lineHeight + 4, 0x804FA3C7);
        int y = top + PAD + font.lineHeight + 8;
        for (FormattedCharSequence line : wrapped) {
            g.drawString(font, line, left + PAD, y, TEXT, false);
            y += font.lineHeight + 1;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
