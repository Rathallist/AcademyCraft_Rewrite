package org.academycraft.academycraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.ChatFormatting;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.BrainModData;
import org.academycraft.academycraft.network.ServerboundBrainModConfigPayload;

/**
 * Brain Modding tuning menu (sneak + Brain Modding key): one ON/OFF button per {@link BrainModData.Module}
 * with a one-line description, a live "CP drain x N" readout, Done. Changes are sent immediately
 * ({@link ServerboundBrainModConfigPayload}); the server validates and syncs the attachment back.
 */
public final class BrainModdingScreen extends Screen {

    private static final int BUTTON_W = 200, ROW_H = 34;

    private int mask;

    public BrainModdingScreen() {
        super(Component.translatable("gui.academycraft.brain_modding.title"));
        Minecraft mc = Minecraft.getInstance();
        this.mask = mc.player != null ? mc.player.getData(ModAttachments.BRAIN_MOD_DATA).getMask() : BrainModData.ALL;
    }

    @Override
    protected void init() {
        BrainModData.Module[] modules = BrainModData.Module.values();
        int top = height / 2 - (modules.length * ROW_H) / 2 - 4;
        int x = width / 2 - BUTTON_W / 2;
        for (int i = 0; i < modules.length; i++) {
            BrainModData.Module module = modules[i];
            addRenderableWidget(Button.builder(label(module), b -> {
                mask ^= module.bit();
                b.setMessage(label(module));
                PacketDistributor.sendToServer(new ServerboundBrainModConfigPayload(mask));
            }).bounds(x, top + i * ROW_H, BUTTON_W, 20).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(x, top + modules.length * ROW_H + 8, BUTTON_W, 20).build());
    }

    private Component label(BrainModData.Module module) {
        boolean on = (mask & module.bit()) != 0;
        return Component.translatable(module.langKey()).append(": ")
                .append(on ? CommonComponents.OPTION_ON.copy().withStyle(ChatFormatting.GREEN)
                        : CommonComponents.OPTION_OFF.copy().withStyle(ChatFormatting.RED));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        BrainModData.Module[] modules = BrainModData.Module.values();
        int top = height / 2 - (modules.length * ROW_H) / 2 - 4;
        graphics.drawCenteredString(font, title, width / 2, top - 30, 0xFFFFFF);
        graphics.drawCenteredString(font, Component.translatable("gui.academycraft.brain_modding.drain", Integer.bitCount(mask)),
                width / 2, top - 16, 0xA0C8FF);
        for (int i = 0; i < modules.length; i++) {
            graphics.drawCenteredString(font, Component.translatable(modules[i].langKey() + ".desc"),
                    width / 2, top + i * ROW_H + 22, 0x909090);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
