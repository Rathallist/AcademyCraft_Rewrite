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
import org.academycraft.academycraft.block.entity.SolarGenBlockEntity;
import org.academycraft.academycraft.block.menu.SolarGenMenu;
import org.academycraft.academycraft.network.ClientboundNearbyNodesPayload;
import org.academycraft.academycraft.network.ServerboundReceiverConnectPayload;
import org.academycraft.academycraft.network.ServerboundReceiverDisconnectPayload;
import org.academycraft.academycraft.network.ServerboundRequestNearbyNodesPayload;

import java.util.List;

/**
 * Mirrors {@code cn.academy.energy.client.ui.GuiSolarGen} using the real {@code page_solar.xml}
 * layout: 176x187 base panel + {@code ui_windbase.png} overlay (shared with the wind generator's
 * own screen), plus the real {@code anim_frame} widget ((56,23), 104x70 at 0.6 scale = 62x42 on
 * screen) showing one of {@code effect_solar.png}'s 3 vertical frames (104x210 total, 70px tall
 * each) keyed by {@link SolarGenBlockEntity.SolarStatus} -- frame indices confirmed by reading
 * {@code GuiSolarGen.scala}'s own {@code rawRect} call directly: STRONG=0 (v=0), STOPPED=1
 * (v=1/3), WEAK=2 (v=2/3).
 * <p>
 * Info panel: one buffer histogram bar (real {@code histBuffer} cyan, {@code 0xff25f7ff} --
 * distinct from every other machine's {@code histEnergy} blue, confirmed by reading
 * {@code TechUI.scala}'s two separate color constants) plus the {@code gen_speed} property text
 * ({@code "%.2f IF/T"}).
 */
public class SolarGenScreen extends AbstractContainerScreen<SolarGenMenu> {

    private enum Page { MACHINE, WIRELESS }

    private static final ResourceLocation PARENT_BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/parent/parent_background.png");
    private static final ResourceLocation UI_INVENTORY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_inventory.png");
    private static final ResourceLocation UI_WINDBASE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_windbase.png");
    private static final ResourceLocation EFFECT_SOLAR =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/effect/effect_solar.png");
    private static final ResourceLocation ICON_INV =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_inv.png");
    private static final ResourceLocation ICON_WIRELESS =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_wireless.png");
    private static final ResourceLocation ICON_TONODE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_tonode.png");
    private static final int TEX_WIDTH = 352, TEX_HEIGHT = 374;
    private static final int TAB_ICON_TEX_SIZE = 48;

    // page_solar.xml's real anim_frame transform: (56,23), 104x70, scale 0.6.
    private static final int ANIM_X = 56, ANIM_Y = 23;
    private static final int ANIM_TEX_WIDTH = 104, ANIM_FRAME_HEIGHT = 70;
    private static final int ANIM_WIDTH = 62, ANIM_HEIGHT = 42; // 104*0.6, 70*0.6

    private static final int TAB_X = -24, TAB_Y = 2, TAB_SIZE = 16;
    private static final int OVERLAY_X = 4, OVERLAY_Y = 2, OVERLAY_WIDTH = 168, OVERLAY_HEIGHT = 185;
    private static final int POLL_INTERVAL_TICKS = 40;
    private static final int LINE = 0xFFFFFFFF;
    private static final int BUFFER_COLOR = 0xFF25F7FF;
    private static final int INFO_PANEL_WIDTH = 90;
    private static final int INFO_PANEL_GAP = 8;
    private static final int GRAPH_Y = -18;
    private static final int INFO_PANEL_HEIGHT = 100;

    private final BlockPos pos;
    private Page page = Page.MACHINE;
    private final WirelessPageWidget wireless = new WirelessPageWidget(ICON_TONODE, false);
    private boolean linked;
    private BlockPos linkedNodePos;
    private int pollTicker;

    public SolarGenScreen(SolarGenMenu menu, Inventory playerInventory, Component title) {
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
    }

    public static void handleNearby(ClientboundNearbyNodesPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof SolarGenScreen screen && screen.pos.equals(payload.userPos())) {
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
            if (page == Page.WIRELESS) {
                boolean handled = wireless.mouseClicked(mouseX, mouseY, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT,
                        (row, password) -> PacketDistributor.sendToServer(new ServerboundReceiverConnectPayload(pos, row.pos())),
                        () -> PacketDistributor.sendToServer(new ServerboundReceiverDisconnectPayload(pos)),
                        row -> "");
                if (handled) {
                    return true;
                }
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

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(PARENT_BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        if (page == Page.WIRELESS) {
            return;
        }
        graphics.blit(UI_INVENTORY, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        graphics.blit(UI_WINDBASE, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);

        // frame index: STRONG=0, STOPPED=1, WEAK=2 -- real order from GuiSolarGen.scala's rawRect.
        int statusOrdinal = menu.getStatusOrdinal(); // SolarStatus: STOPPED=0, WEAK=1, STRONG=2
        int frame = switch (SolarGenBlockEntity.SolarStatus.values()[statusOrdinal]) {
            case STRONG -> 0;
            case STOPPED -> 1;
            case WEAK -> 2;
        };
        graphics.blit(EFFECT_SOLAR, leftPos + ANIM_X, topPos + ANIM_Y, ANIM_WIDTH, ANIM_HEIGHT,
                0, frame * ANIM_FRAME_HEIGHT, ANIM_TEX_WIDTH, ANIM_FRAME_HEIGHT, ANIM_TEX_WIDTH, ANIM_FRAME_HEIGHT * 3);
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
        drawInfoGraph(graphics, infoX, topPos);

        if (page != Page.WIRELESS) {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private void drawInfoGraph(GuiGraphics graphics, int x, int y) {
        double bufferPct = menu.getBufferSize() <= 0 ? 0 : menu.getEnergy() / menu.getBufferSize();
        int graphBottom = HistogramGraph.render(graphics, x + 3, y + GRAPH_Y, new HistogramGraph.Bar(bufferPct, BUFFER_COLOR));

        int legendY = y + GRAPH_Y + graphBottom + 6;
        graphics.fill(x + 2, legendY, x + 8, legendY + 6, BUFFER_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.solar_gen.energy", (int) menu.getEnergy())), x + 12, legendY - 1, LINE, false);

        int legendY2 = legendY + 12;
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.solar_gen.speed", String.format("%.2f", menu.getRate()))), x + 2, legendY2, LINE, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
