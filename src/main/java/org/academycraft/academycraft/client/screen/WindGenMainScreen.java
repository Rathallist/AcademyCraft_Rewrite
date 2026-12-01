package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.menu.WindGenMainMenu;

/**
 * Mirrors {@code cn.academy.energy.client.ui.GuiWindGenMain} -- the original uses the generic
 * {@code InventoryPage("windmain")} template (176x187, {@code ui_windmain.png} overlay) with no
 * Wireless tab (the rotor is neither a receiver nor a generator itself) and no histogram, just the
 * one {@code altitude} property line.
 */
public class WindGenMainScreen extends AbstractContainerScreen<WindGenMainMenu> {

    private static final ResourceLocation PARENT_BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/parent/parent_background.png");
    private static final ResourceLocation UI_INVENTORY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_inventory.png");
    private static final ResourceLocation UI_WINDMAIN =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_windmain.png");
    private static final int TEX_WIDTH = 352, TEX_HEIGHT = 374;

    private static final int LINE = 0xFFFFFFFF;
    private static final int INFO_PANEL_WIDTH = 90;
    private static final int INFO_PANEL_GAP = 8;
    private static final int INFO_PANEL_HEIGHT = 24;

    private final int altitude;

    public WindGenMainScreen(WindGenMainMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.altitude = menu.getBlockEntityPos().getY();
        imageWidth = 176;
        imageHeight = 187;
        inventoryLabelY = 105;
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(PARENT_BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        graphics.blit(UI_INVENTORY, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        graphics.blit(UI_WINDMAIN, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        int infoX = leftPos + imageWidth + INFO_PANEL_GAP;
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos, LINE);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos + INFO_PANEL_HEIGHT - 1, LINE);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.windgen_main.altitude", altitude)), infoX + 2, topPos + 8, LINE, false);

        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
