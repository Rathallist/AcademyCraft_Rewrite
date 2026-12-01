package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.vanilla.teleporter.CameraLinkData;
import org.academycraft.academycraft.network.ServerboundCameraAppPayload;
import org.lwjgl.glfw.GLFW;

/**
 * Small "Rename camera" box opened from the Cameras app: a name field (24 chars, empty = the default name) and
 * Done / Cancel; Enter confirms. Goes back to the app, which refreshes from the server's answer.
 */
public class CameraRenameScreen extends Screen {

    private static final int W = 200, H = 70;
    private final Screen parent;
    private final int index;
    private final String current;
    private EditBox box;

    public CameraRenameScreen(Screen parent, int index, String current) {
        super(Component.translatable("camera.academycraft.rename.title"));
        this.parent = parent;
        this.index = index;
        this.current = current;
    }

    @Override
    protected void init() {
        int left = (width - W) / 2, top = (height - H) / 2;
        box = new EditBox(font, left + 8, top + 22, W - 16, 16, Component.translatable("camera.academycraft.rename.hint"));
        box.setMaxLength(CameraLinkData.MAX_NAME);
        box.setValue(current);
        box.setHint(Component.translatable("camera.academycraft.rename.hint"));
        AcademyFont.applyTo(box);
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> confirm())
                .bounds(left + 8, top + H - 24, (W - 20) / 2, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(left + 12 + (W - 20) / 2, top + H - 24, (W - 20) / 2, 16).build());
    }

    private void confirm() {
        PacketDistributor.sendToServer(new ServerboundCameraAppPayload(ServerboundCameraAppPayload.RENAME, index, box.getValue()));
        onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int left = (width - W) / 2, top = (height - H) / 2;
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, 0xFF7A929C);
        g.fill(left, top, left + W, top + H, 0xE0101820);
        g.drawString(font, AcademyFont.of(title), left + 8, top + 8, 0xFFE6EEF2, false);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
