package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * Mirrors {@code FreqTransmitterUI.StateAuthorize}/{@code StateAuthorizeNode}'s password-capture
 * step. The original captured raw keyboard events on top of the world with the mouse still grabbed
 * (1.12 had no better option for that); this port uses a real, transparent, non-pausing
 * {@link Screen} instead — releasing the mouse to type is an acceptable trade since no crosshair
 * targeting happens during password entry anyway (see {@code client.FreqTransmitterController}'s
 * class doc for how the two are split).
 */
public class FreqTransmitterPasswordScreen extends Screen {

    private static final int LINE = 0xFFFFFFFF;
    private static final int DIM = 0xAAFFFFFF;
    private static final int PANEL_FILL = 0x80000000;
    private static final int BOX_WIDTH = 140;
    private static final int BOX_HEIGHT = 14;

    private final Component subtitle;
    private final Consumer<String> onSubmit;
    private final Runnable onCancel;
    private EditBox passwordBox;
    private boolean submitted;

    public FreqTransmitterPasswordScreen(Component title, Component subtitle, Consumer<String> onSubmit, Runnable onCancel) {
        super(title);
        this.subtitle = subtitle;
        this.onSubmit = onSubmit;
        this.onCancel = onCancel;
    }

    @Override
    protected void init() {
        int boxX = width / 2 - BOX_WIDTH / 2;
        int boxY = height / 2;
        passwordBox = new EditBox(font, boxX, boxY, BOX_WIDTH, BOX_HEIGHT,
                Component.translatable("gui.academycraft.terminal.freq_transmitter.password"));
        passwordBox.setMaxLength(32);
        passwordBox.setBordered(false);
        AcademyFont.applyMaskedTo(passwordBox);
        addRenderableWidget(passwordBox);
        setInitialFocus(passwordBox);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (!submitted) {
            onCancel.run();
        }
    }

    /** Skips the real blur post-process -- see {@code TerminalScreen}'s override for why. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int boxX = width / 2 - BOX_WIDTH / 2;
        int boxY = height / 2;
        int panelX = boxX - 6, panelY = boxY - 22, panelW = BOX_WIDTH + 12, panelH = 44;

        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, PANEL_FILL);
        graphics.renderOutline(panelX, panelY, panelW, panelH, DIM);
        graphics.drawString(font, AcademyFont.bold(title), panelX + 6, panelY + 4, LINE, false);
        graphics.drawString(font, AcademyFont.of(subtitle), panelX + 6, panelY + 14, DIM, false);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // GLFW_KEY_ENTER / GLFW_KEY_KP_ENTER
        if (keyCode == 257 || keyCode == 335) {
            submitted = true;
            onSubmit.accept(passwordBox.getValue());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
