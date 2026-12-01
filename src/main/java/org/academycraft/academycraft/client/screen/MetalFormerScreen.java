package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.menu.MetalFormerMenu;
import org.academycraft.academycraft.network.ClientboundNearbyNodesPayload;
import org.academycraft.academycraft.network.ServerboundCycleMetalFormerModePayload;
import org.academycraft.academycraft.network.ServerboundReceiverConnectPayload;
import org.academycraft.academycraft.network.ServerboundReceiverDisconnectPayload;
import org.academycraft.academycraft.network.ServerboundRequestNearbyNodesPayload;

import java.util.List;

/**
 * Mirrors {@code cn.academy.block.container} client-side GUI for the Metal Former using the
 * original's REAL layout, read straight from {@code guis/rework/page_metalformer.xml} (not
 * guessed): a 176x187 panel drawn from two real textures — {@code ui/ui_inventory.png} (the
 * shared base: player-inventory grid + "Academy tech." logo, reused across every TechUI machine
 * screen) and {@code ui/ui_metalformer.png} (this machine's IN/OUT/battery-slot overlay) — both of
 * which looked like blank white rectangles when viewed normally because they're line-art drawn in
 * fully-opaque white on a fully-transparent background, meant to be composited over the dark game
 * world (confirmed by re-rendering them against a dark backdrop). A single mode icon (real
 * {@code icon_former_*.png} art) sits between two real arrow-button textures
 * ({@code button_arrowlefta/righta.png}) that cycle it, exactly matching {@code btn_left}/
 * {@code btn_right} in the XML (a mode-select ROW of 4 separate icons was an earlier
 * misreading of the reference screenshot). Slot positions (13,49)/(143,49) are the original's
 * real {@code ContainerMetalFormer} coordinates.
 * <p>
 * Now has a second, Wireless page (same {@code icon_inv}/{@code icon_wireless} tab pattern as
 * {@link NodeScreen}, sharing its {@link WirelessPageWidget}) listing nearby Nodes to link to --
 * unlike Node/Matrix this needs no password, receivers link straight to a Node (mirrors the
 * existing Cat Engine/Ability Developer auto-link precedent). The battery slot drawn in
 * {@code ui_metalformer.png} still isn't wired up (its own separate item-charging mechanic, not
 * part of this wireless pass).
 */
public class MetalFormerScreen extends AbstractContainerScreen<MetalFormerMenu> {

    private enum Page { MACHINE, WIRELESS }

    private static final ResourceLocation PARENT_BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/parent/parent_background.png");
    private static final ResourceLocation UI_INVENTORY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_inventory.png");
    private static final ResourceLocation UI_METALFORMER =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_metalformer.png");
    // blitSprite looks these up in the gui_sprites atlas, which only auto-includes files under
    // textures/gui/sprites/ -- these were originally copied to textures/gui/button/ instead,
    // which silently renders as the missing-texture checker (no warning logged either).
    private static final ResourceLocation ARROW_LEFT =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "button/button_arrowlefta");
    private static final ResourceLocation ARROW_RIGHT =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "button/button_arrowrighta");
    private static final ResourceLocation PROGRESS_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/container/metal_former/progress.png");
    private static final ResourceLocation ICON_INV =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_inv.png");
    private static final ResourceLocation ICON_WIRELESS =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_wireless.png");
    private static final ResourceLocation ICON_TONODE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_tonode.png");
    private static final int TEX_WIDTH = 352, TEX_HEIGHT = 374;
    private static final int PROGRESS_TEX_WIDTH = 114, PROGRESS_TEX_HEIGHT = 30;
    private static final int MODE_ICON_TEX_SIZE = 48;
    private static final int TAB_ICON_TEX_SIZE = 48;

    // All from page_metalformer.xml (icon_mode/btn_left/btn_right/progress widgets), resolved
    // from their CENTER-anchored transform offsets into absolute 176-wide screen coordinates.
    private static final int ICON_MODE_X = 76, ICON_MODE_Y = 5, ICON_MODE_SIZE = 24;
    private static final int ARROW_LEFT_X = 60, ARROW_Y = 9, ARROW_SIZE = 16;
    private static final int ARROW_RIGHT_X = 100;
    private static final int BAR_X = 60, BAR_Y = 47, BAR_WIDTH = 57, BAR_HEIGHT = 15;

    // Same tab-strip position/sizing as NodeScreen -- see its own comment for why raw blit() is
    // used instead of blitSprite here.
    private static final int TAB_X = -24, TAB_Y = 2, TAB_SIZE = 16;
    // Covers the FULL panel top-to-bottom -- see NodeScreen's own comment for why: a shorter overlay
    // (matching the original's XML panel_wireless bounds) leaves the mode-select row (icon_mode/
    // btn_left/btn_right, drawn unconditionally by renderBg regardless of page) peeking out above the
    // panel, and the player-inventory grid/hotbar peeking out below it -- neither makes sense to show
    // on a page with nothing to click or move.
    private static final int OVERLAY_X = 4, OVERLAY_Y = 2, OVERLAY_WIDTH = 168, OVERLAY_HEIGHT = 185;
    private static final int POLL_INTERVAL_TICKS = 40;
    private static final int LINE = 0xFFFFFFFF;
    // Real color from TechUI.scala's histEnergy (Colors.fromHexColor(0xff25c4ff)).
    private static final int ENERGY_COLOR = 0xFF25C4FF;
    private static final int INFO_PANEL_WIDTH = 90;
    private static final int INFO_PANEL_GAP = 8;
    // Same knob as MatrixScreen/NodeScreen's own GRAPH_Y -- histogram.png has ~56px of transparent
    // padding baked into the top of the source image itself (out of 210px total), so the sprite's
    // visible axis sits well below this offset regardless; a negative value (around -18, matching
    // what worked for the other two screens) is what actually closes that gap.
    private static final int GRAPH_Y = -18;
    // metal_former(good).png's info panel is much shorter than the main 187px panel -- unlike
    // Matrix/Node it has no property rows below the graph (no per-machine "owner"/etc. info in the
    // original), so its own bottom bar sits right under the legend line instead of spanning the
    // full height. Measured off that reference screenshot (~47% of the main panel's height).
    private static final int INFO_PANEL_HEIGHT = 90;

    private final BlockPos pos;
    private Page page = Page.MACHINE;
    private final WirelessPageWidget wireless = new WirelessPageWidget(ICON_TONODE, false);
    private boolean linked;
    private BlockPos linkedNodePos;
    private int pollTicker;

    public MetalFormerScreen(MetalFormerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.pos = menu.getBlockEntityPos();
        imageWidth = 176;
        imageHeight = 187;
        // Matches vanilla's own furnace inventory-area spacing, shifted down by this screen's
        // extra 21px-tall custom header (see MetalFormerMenu for the same derivation).
        inventoryLabelY = 105;
    }

    @Override
    protected void init() {
        super.init();
        PacketDistributor.sendToServer(new ServerboundRequestNearbyNodesPayload(pos));
        syncWidgets();
    }

    public static void handleNearby(ClientboundNearbyNodesPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof MetalFormerScreen screen && screen.pos.equals(payload.userPos())) {
            screen.linked = payload.linked();
            screen.linkedNodePos = payload.linkedNodePos();
            List<WirelessPageWidget.Row> rows = payload.nodes().stream()
                    .map(n -> new WirelessPageWidget.Row(n.pos(), Component.literal(n.name()), n.full(), false))
                    .toList();
            // The linked Node's name if it's still in range (the common case -- it's the row list
            // above's own source), else fall back to raw coordinates (it moved out of range but is
            // still linked, so there's no name to show for it anymore).
            Component connectedLabel = screen.linked
                    ? payload.nodes().stream().filter(n -> n.pos().equals(screen.linkedNodePos)).findFirst()
                            .map(n -> (Component) Component.literal(n.name()))
                            .orElseGet(() -> Component.literal(screen.linkedNodePos.toShortString()))
                    : Component.translatable("gui.academycraft.wireless.unconnected");
            screen.wireless.updateData(rows, screen.linked, screen.linkedNodePos, connectedLabel);
            screen.syncWidgets();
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
                syncWidgets();
                return true;
            }
            if (isOverTab(mouseX, mouseY, 1) && page != Page.WIRELESS) {
                page = Page.WIRELESS;
                syncWidgets();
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

    /** The mode-cycle arrows only make sense on the Machine page -- hidden (not just covered) on Wireless. */
    private void syncWidgets() {
        clearWidgets();
        if (page != Page.MACHINE) {
            return;
        }
        addRenderableWidget(new ImageButton(leftPos + ARROW_LEFT_X, topPos + ARROW_Y, ARROW_SIZE, ARROW_SIZE,
                new WidgetSprites(ARROW_LEFT, ARROW_LEFT),
                b -> PacketDistributor.sendToServer(new ServerboundCycleMetalFormerModePayload(pos, -1)),
                Component.translatable("gui.academycraft.metal_former.previous")));
        addRenderableWidget(new ImageButton(leftPos + ARROW_RIGHT_X, topPos + ARROW_Y, ARROW_SIZE, ARROW_SIZE,
                new WidgetSprites(ARROW_RIGHT, ARROW_RIGHT),
                b -> PacketDistributor.sendToServer(new ServerboundCycleMetalFormerModePayload(pos, 1)),
                Component.translatable("gui.academycraft.metal_former.next")));
    }

    /**
     * Skips {@code title} — the real texture already carries the "Academy tech." branding, and
     * drawing vanilla's own title text on top of it produced an illegible double-exposure. Also
     * skips {@code playerInventoryTitle} entirely -- the real UI never draws an "Inventory" label
     * over its own slots either.
     */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    /**
     * Genuinely skips drawing every slot (the IN/OUT/battery slots AND the whole player inventory)
     * while the Wireless page is open, instead of painting an opaque mask over slots that were still
     * actually being rendered underneath -- that's what let them show through whenever the mask
     * didn't perfectly cover their bounds.
     */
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
        // renderTransparentBackground (called just before this) leaves blending disabled after its
        // own teardown -- see NodeScreen.renderBg for the full explanation of why that flattens these
        // translucent-mask textures into solid opaque blocks instead of blending them properly.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // parent_background stays on both pages -- see NodeScreen.renderBg's comment for why (the
        // original's own page_wireless.xml draws it too, and it's what makes the Wireless page's
        // background properly semi-transparent instead of needing its own opaque fill).
        graphics.blit(PARENT_BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        if (page == Page.WIRELESS) {
            return;
        }
        graphics.blit(UI_INVENTORY, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        graphics.blit(UI_METALFORMER, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);

        // Raw blit(), not blitSprite(): calling blitSprite directly (not through ImageButton,
        // which the arrow buttons above go through and render fine) rendered this at roughly its
        // native 48x48 size regardless of the requested 24x24 -- switched to the same raw-blit
        // technique already proven correct for every other texture on this screen.
        ResourceLocation icon = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID,
                "textures/gui/sprites/container/metal_former/icon_" + menu.getMode().name().toLowerCase() + ".png");
        graphics.blit(icon, leftPos + ICON_MODE_X, topPos + ICON_MODE_Y, ICON_MODE_SIZE, ICON_MODE_SIZE,
                0, 0, MODE_ICON_TEX_SIZE, MODE_ICON_TEX_SIZE, MODE_ICON_TEX_SIZE, MODE_ICON_TEX_SIZE);

        // Partial-fill progress needs real UV cropping, which blitSprite's atlas lookup doesn't
        // support cleanly -- raw blit() against the source file directly, like the ui_*.png
        // backgrounds, which are already confirmed rendering at the correct size.
        float progress = menu.getProgress();
        if (progress > 0) {
            int filledWidth = Math.max(1, (int) (BAR_WIDTH * progress));
            int texFilledWidth = Math.max(1, (int) (PROGRESS_TEX_WIDTH * progress));
            graphics.blit(PROGRESS_TEXTURE, leftPos + BAR_X, topPos + BAR_Y, filledWidth, BAR_HEIGHT,
                    0, 0, texFilledWidth, PROGRESS_TEX_HEIGHT, PROGRESS_TEX_WIDTH, PROGRESS_TEX_HEIGHT);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        // Same blend-state issue as renderBg -- see NodeScreen.render for the full explanation.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (page == Page.WIRELESS) {
            wireless.render(graphics, font, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT, mouseX, mouseY);
        }

        // Re-enabled again right here, not just once at the top of this method: the wireless-widget
        // drawing above runs first and its own GuiGraphics calls can flush and reset blend state same
        // as renderTransparentBackground does -- exactly the "tab icons render as flat white blocks"
        // bug (icon_inv.png/icon_wireless.png are white-on-transparent art, so a blend-disabled draw
        // shows solid opaque white squares instead of the actual icon shapes).
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(ICON_INV, leftPos + TAB_X, topPos + TAB_Y, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);
        graphics.blit(ICON_WIRELESS, leftPos + TAB_X, topPos + TAB_Y + TAB_SIZE + 2, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);

        // Persistent side panel, both pages, matching NodeScreen's own persistent energy/capacity
        // panel -- replaces the earlier inline "ENERGY X IF" text-only readout with a real graph,
        // matching metal_former(good).png's reference (a single blue ENERGY bar; no second CAPACITY
        // bar like Node's, since Metal Former isn't itself a Node other things link to).
        // Two bars, not a full box -- same fix as WirelessPageWidget's border (see its own comment):
        // the original never draws a 4-sided outline here either, just top/bottom lines.
        int infoX = leftPos + imageWidth + INFO_PANEL_GAP;
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos, LINE);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos + INFO_PANEL_HEIGHT - 1, LINE);
        drawEnergyGraph(graphics, infoX, topPos);

        if (page != Page.WIRELESS) {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private void drawEnergyGraph(GuiGraphics graphics, int x, int y) {
        double maxEnergy = menu.getMaxEnergy();
        double energyPct = maxEnergy <= 0 ? 0 : menu.getEnergy() / maxEnergy;
        int graphBottom = HistogramGraph.render(graphics, x + 3, y + GRAPH_Y, new HistogramGraph.Bar(energyPct, ENERGY_COLOR));

        int legendY = y + GRAPH_Y + graphBottom + 6;
        graphics.fill(x + 2, legendY, x + 8, legendY + 6, ENERGY_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.metal_former.energy", (int) menu.getEnergy())), x + 12, legendY - 1, LINE, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
