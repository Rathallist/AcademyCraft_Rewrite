package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.entity.CloningTankBlockEntity;
import org.academycraft.academycraft.block.menu.CloningTankMenu;
import org.academycraft.academycraft.network.ClientboundNearbyNodesPayload;
import org.academycraft.academycraft.network.ServerboundReceiverConnectPayload;
import org.academycraft.academycraft.network.ServerboundReceiverDisconnectPayload;
import org.academycraft.academycraft.network.ServerboundRequestNearbyNodesPayload;

import java.util.List;

/**
 * Cloning Tank screen -- same TechUI frame (parent background + inventory overlay), Wireless tab
 * ({@link WirelessPageWidget}) and side energy graph as {@link ImagFusorScreen}; the machine page has
 * no original artwork (new machine), so its slots, tank gauge and status text are drawn here.
 */
public class CloningTankScreen extends AbstractContainerScreen<CloningTankMenu> {

    private enum Page { MACHINE, WIRELESS }

    private static final ResourceLocation PARENT_BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/parent/parent_background.png");
    private static final ResourceLocation UI_INVENTORY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_inventory.png");
    private static final ResourceLocation ICON_INV =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_inv.png");
    private static final ResourceLocation ICON_WIRELESS =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_wireless.png");
    private static final ResourceLocation ICON_TONODE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_tonode.png");
    private static final int TEX_WIDTH = 352, TEX_HEIGHT = 374;
    private static final int TAB_ICON_TEX_SIZE = 48;

    // Machine page layout (new machine, tune freely).
    private static final int TANK_X = 70, TANK_Y = 12, TANK_W = 36, TANK_H = 84;
    private static final int TEXT_X = 112, TEXT_Y = 16;

    private static final int TAB_X = -24, TAB_Y = 2, TAB_SIZE = 16;
    private static final int OVERLAY_X = 4, OVERLAY_Y = 2, OVERLAY_WIDTH = 168, OVERLAY_HEIGHT = 185;
    private static final int POLL_INTERVAL_TICKS = 40;
    private static final int LINE = 0xFFFFFFFF;
    private static final int ENERGY_COLOR = 0xFF25C4FF;
    private static final int FLUID_COLOR = 0xCC3FBF7A;
    private static final int SLOT_BORDER = 0xAAFFFFFF, SLOT_FILL = 0x66000000;
    private static final int INFO_PANEL_WIDTH = 90, INFO_PANEL_GAP = 8, INFO_PANEL_HEIGHT = 104;
    private static final int GRAPH_Y = -18;

    private final BlockPos pos;
    private Page page = Page.MACHINE;
    private final WirelessPageWidget wireless = new WirelessPageWidget(ICON_TONODE, false);
    private boolean linked;
    private BlockPos linkedNodePos;
    private int pollTicker;

    public CloningTankScreen(CloningTankMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.pos = menu.getBlockEntityPos();
        imageWidth = 176;
        imageHeight = 187;
        inventoryLabelY = 105;
    }

    @Override
    protected void init() {
        super.init();
        PacketDistributor.sendToServer(new ServerboundRequestNearbyNodesPayload(pos));
        clearWidgets();
    }

    public static void handleNearby(ClientboundNearbyNodesPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof CloningTankScreen screen && screen.pos.equals(payload.userPos())) {
            screen.linked = payload.linked();
            screen.linkedNodePos = payload.linkedNodePos();
            List<WirelessPageWidget.Row> rows = payload.nodes().stream()
                    .map(n -> new WirelessPageWidget.Row(n.pos(), Component.literal(n.name()), n.full(), false))
                    .toList();
            Component connectedLabel = screen.linked
                    ? payload.nodes().stream().filter(n -> n.pos().equals(screen.linkedNodePos)).findFirst()
                            .map(n -> (Component) Component.literal(n.name()))
                            .orElseGet(() -> Component.literal(screen.linkedNodePos.toShortString()))
                    : Component.translatable("gui.academycraft.wireless.unconnected");
            screen.wireless.updateData(rows, screen.linked, screen.linkedNodePos, connectedLabel);
        }
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (++pollTicker >= POLL_INTERVAL_TICKS) {
            pollTicker = 0;
            PacketDistributor.sendToServer(new ServerboundRequestNearbyNodesPayload(pos));
        }
    }

    private boolean isOverTab(double mouseX, double mouseY, int index) {
        int x = leftPos + TAB_X;
        int y = topPos + TAB_Y + index * (TAB_SIZE + 2);
        return mouseX >= x && mouseX <= x + TAB_SIZE && mouseY >= y && mouseY <= y + TAB_SIZE;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (isOverTab(mouseX, mouseY, 0) && page != Page.MACHINE) {
                page = Page.MACHINE;
                return true;
            }
            if (isOverTab(mouseX, mouseY, 1) && page != Page.WIRELESS) {
                page = Page.WIRELESS;
                return true;
            }
            if (page == Page.WIRELESS && wireless.mouseClicked(mouseX, mouseY, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT,
                    (row, password) -> PacketDistributor.sendToServer(new ServerboundReceiverConnectPayload(pos, row.pos())),
                    () -> PacketDistributor.sendToServer(new ServerboundReceiverDisconnectPayload(pos)),
                    row -> "")) {
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (page != Page.WIRELESS) {
            super.renderSlot(graphics, slot);
        }
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot, int mouseX, int mouseY, float partialTick) {
        if (page != Page.WIRELESS) {
            super.renderSlotHighlight(graphics, slot, mouseX, mouseY, partialTick);
        }
    }

    private void slotFrame(GuiGraphics graphics, int x, int y) {
        graphics.fill(leftPos + x - 1, topPos + y - 1, leftPos + x + 17, topPos + y + 17, SLOT_FILL);
        graphics.renderOutline(leftPos + x - 1, topPos + y - 1, 18, 18, SLOT_BORDER);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(PARENT_BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        if (page == Page.WIRELESS) {
            return;
        }
        graphics.blit(UI_INVENTORY, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);

        slotFrame(graphics, CloningTankMenu.MEAT_X, CloningTankMenu.MEAT_Y);
        slotFrame(graphics, CloningTankMenu.BLOOD_X, CloningTankMenu.BLOOD_Y);
        slotFrame(graphics, CloningTankMenu.ENERGY_X, CloningTankMenu.ENERGY_Y);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.cloning_tank.meat",
                menu.getMeatCount(), CloningTankBlockEntity.MEAT_COST)), leftPos + 8, topPos + CloningTankMenu.MEAT_Y - 10, LINE, false);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.cloning_tank.blood")),
                leftPos + 8, topPos + CloningTankMenu.BLOOD_Y - 10, LINE, false);

        // The tank: a glass column filling with growth medium as incubation progresses.
        int tx = leftPos + TANK_X, ty = topPos + TANK_Y;
        graphics.fill(tx, ty, tx + TANK_W, ty + TANK_H, 0x55000000);
        float progress = menu.getTotal() <= 0 ? 0 : (float) menu.getProgress() / menu.getTotal();
        if (menu.isIncubating()) {
            int fill = Math.max(2, (int) (TANK_H * Math.max(0.15f, progress)));
            graphics.fill(tx + 1, ty + TANK_H - fill, tx + TANK_W - 1, ty + TANK_H - 1, FLUID_COLOR);
            // A silhouette that grows with progress.
            int h = (int) ((TANK_H - 16) * progress);
            if (h > 4) {
                int cx = tx + TANK_W / 2, base = ty + TANK_H - 4;
                graphics.fill(cx - 3, base - h, cx + 3, base, 0x99203020);
                graphics.fill(cx - 4, base - h - 7, cx + 4, base - h, 0x99203020);
            }
        }
        graphics.renderOutline(tx, ty, TANK_W, TANK_H, LINE);

        int lvl = menu.isAdvanced() ? 2 : 1;
        Component status;
        if (!menu.isIncubating()) {
            status = Component.translatable("gui.academycraft.cloning_tank.idle");
        } else if (menu.getEnergy() < (menu.isAdvanced() ? 16 : 10)) {
            status = Component.translatable("gui.academycraft.cloning_tank.no_power");
        } else {
            status = Component.translatable("gui.academycraft.cloning_tank.incubating", (int) (progress * 100));
        }
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.cloning_tank.level", lvl)),
                leftPos + TEXT_X, topPos + TEXT_Y, LINE, false);
        graphics.drawWordWrap(font, AcademyFont.of(status), leftPos + TEXT_X, topPos + TEXT_Y + 14, 60, 0xCCFFFFFF);
        if (menu.isIncubating()) {
            int left = (menu.getTotal() - menu.getProgress()) / 20;
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.cloning_tank.time_left",
                    left / 60, String.format("%02d", left % 60))), leftPos + TEXT_X, topPos + TEXT_Y + 50, 0xCCFFFFFF, false);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (page == Page.WIRELESS) {
            wireless.render(graphics, font, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT, mouseX, mouseY);
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(ICON_INV, leftPos + TAB_X, topPos + TAB_Y, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);
        graphics.blit(ICON_WIRELESS, leftPos + TAB_X, topPos + TAB_Y + TAB_SIZE + 2, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);

        int infoX = leftPos + imageWidth + INFO_PANEL_GAP;
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos, LINE);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos + INFO_PANEL_HEIGHT - 1, LINE);
        double energyPct = menu.getEnergy() / CloningTankBlockEntity.MAX_ENERGY;
        int graphBottom = HistogramGraph.render(graphics, infoX + 3, topPos + GRAPH_Y, new HistogramGraph.Bar(energyPct, ENERGY_COLOR));
        int legendY = topPos + GRAPH_Y + graphBottom + 6;
        graphics.fill(infoX + 2, legendY, infoX + 8, legendY + 6, ENERGY_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.imag_fusor.energy", (int) menu.getEnergy())),
                infoX + 12, legendY - 1, LINE, false);

        if (page != Page.WIRELESS) {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
