package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.menu.NodeMenu;
import org.academycraft.academycraft.network.ClientboundNearbyMatricesPayload;
import org.academycraft.academycraft.network.LinkedUserSummary;
import org.academycraft.academycraft.network.NodeIdentity;
import org.academycraft.academycraft.network.NodeStats;
import org.academycraft.academycraft.network.ServerboundNodeConnectPayload;
import org.academycraft.academycraft.network.ServerboundNodeDisconnectPayload;
import org.academycraft.academycraft.network.ServerboundNodeInitPayload;
import org.academycraft.academycraft.network.ServerboundRequestNearbyMatricesPayload;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mirrors {@code cn.academy.energy.client.ui.GuiNode}: a real two-page "TechUI" layout, toggled by
 * the original's own {@code icon_inv}/{@code icon_wireless} tab buttons (top-left) — Inventory
 * (the 2 real charge-item slots from {@code ContainerNode}, positions (42,10)/(42,80)) and Wireless
 * (the Connected/Available Matrix-network list, using {@link WirelessPageWidget} -- shared with
 * {@link MetalFormerScreen} and laid out from the real {@code guis/rework/page_wireless.xml}), plus
 * a persistent right-side panel with a live Energy/Capacity graph and the linked generators/
 * receivers (this project's own addition — the original has no GUI for that at all, only each
 * device's own right-click). The graph/list refresh every 2 seconds while open, matching the
 * original's own {@code GuiNode.scala} poll cadence, not a true per-tick push.
 * <p>
 * Simplification: switching to the Wireless page draws a full opaque overlay over the item-slot
 * area rather than truly hiding the vanilla slots (which render in a later pass of
 * {@code AbstractContainerScreen}'s pipeline that runs after this screen's own background draw) —
 * the 2 charge slots stay technically present/clickable under the overlay, just visually covered.
 */
public class NodeScreen extends AbstractContainerScreen<NodeMenu> {

    private enum Page { INVENTORY, WIRELESS }

    private static final ResourceLocation PARENT_BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/parent/parent_background.png");
    private static final ResourceLocation UI_INVENTORY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_inventory.png");
    private static final ResourceLocation UI_NODE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_node.png");
    // Raw blit(), not blitSprite(): a direct (non-ImageButton) blitSprite call on these rendered
    // them at roughly their native 48x48/24x24 size regardless of the requested width/height --
    // ImageButton's OWN internal blitSprite call is unaffected (the arrows render correctly), so
    // this is specific to calling blitSprite directly ourselves; raw blit() with the real source
    // dimensions is the technique already proven correct for every other texture in this project.
    private static final ResourceLocation ICON_INV =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_inv.png");
    private static final ResourceLocation ICON_WIRELESS =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_wireless.png");
    // The panel-level logo (top-left corner of the wireless panel) -- NOT the per-row icon, which
    // WirelessPageWidget hardcodes to icon_matrix.png always (see its class doc for why that was a
    // real mix-up the first time around). nodePage() in the original overrides this specific logo to
    // icon_tomatrix.png since Node connects TO a matrix.
    private static final ResourceLocation ICON_TOMATRIX =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_tomatrix.png");
    // GuiNode.scala's animArea: a 10-frame vertical strip (186x75 per frame, 186x750 total) drawn
    // over the Inventory page at pos(42, 35.5) size(186,75) scale(0.5) -- was never carried over
    // when this screen was first built. Two playback states selected by link status: LINKED uses
    // frames 0-7 at 800ms/frame, UNLINKED uses frames 8-9 at 3000ms/frame (State(begin, frames,
    // frameTime) in the original).
    private static final ResourceLocation EFFECT_NODE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/effect/effect_node.png");
    private static final int EFFECT_FRAME_WIDTH = 186, EFFECT_FRAME_HEIGHT = 75, EFFECT_ALL_FRAMES = 10;
    private static final int EFFECT_X = 42, EFFECT_Y = 36, EFFECT_WIDTH = 93, EFFECT_HEIGHT = 38;
    private static final int EFFECT_LINKED_BEGIN = 0, EFFECT_LINKED_FRAMES = 8, EFFECT_LINKED_FRAME_TIME_MS = 800;
    private static final int EFFECT_UNLINKED_BEGIN = 8, EFFECT_UNLINKED_FRAMES = 2, EFFECT_UNLINKED_FRAME_TIME_MS = 3000;
    private static final int TEX_WIDTH = 352, TEX_HEIGHT = 374;
    private static final int TAB_ICON_TEX_SIZE = 48;

    private static final int LINE = 0xFFFFFFFF;
    private static final int DIM = 0xCCFFFFFF;
    // Real colors from TechUI.scala's histEnergy/histCapacity (Colors.fromHexColor).
    private static final int ENERGY_COLOR = 0xFF25C4FF;
    private static final int CAPACITY_COLOR = 0xFFFF6C00;

    // Measured directly off the original's screenshot: the tab buttons sit entirely OUTSIDE the
    // panel's own left border (roughly -24..-8 relative to leftPos), not inside its corner -- a
    // previous fix here only nudged this by 1px (TAB_X 1), which is imperceptible at normal GUI
    // scale and was the real reason that "fix" looked like it did nothing.
    private static final int TAB_X = -24, TAB_Y = 2, TAB_SIZE = 16;
    // The XML's own panel_wireless y=17.4/height=132.6 assumes the original's full-page-swap system,
    // where the player-inventory grid AND the other page's own header content are both hidden
    // entirely while on the Wireless page. This port always renders vanilla slots underneath
    // (documented simplification above) and never hides the Inventory page's own top content either,
    // so a shorter overlay leaves both the top charge-slot area and the bottom inventory rows peeking
    // out from beneath the panel. Covers the full panel top-to-bottom instead, matching what "hidden
    // while wireless is open" actually needs to mean here.
    private static final int OVERLAY_X = 4, OVERLAY_Y = 2, OVERLAY_WIDTH = 168, OVERLAY_HEIGHT = 185;

    private static final int INFO_PANEL_WIDTH = 110;
    private static final int INFO_PANEL_GAP = 8;
    private static final int POLL_INTERVAL_TICKS = 40;

    // Layout order matches GuiNode.scala's real InfoPage build order: histogram (energy+capacity),
    // 2 legend lines, then seplineInfo()'s "Information" header, then range/owner property rows,
    // then node_name/password (editable bracket-style fields for the placer, matching MatrixScreen's
    // treatment -- see its own class doc for why: there's no boxed sprite, TechUI.scala's property()
    // flanks the value with "[" "]" text glyphs).
    private static final int GRAPH_Y = -18;
    private static final int LEGEND1_Y = GRAPH_Y + HistogramGraph.RENDER_SIZE + 4;
    private static final int LEGEND2_Y = LEGEND1_Y + 11;
    private static final int HEADER_Y = LEGEND2_Y + 11;
    private static final int STATS_Y = HEADER_Y + 10;
    private static final int FIELDS_Y = STATS_Y + 9 + 9 + 5;
    private static final int FIELD_HEIGHT = 13;
    private static final int FIELD_GAP = 2;
    private static final int FIELD_LABEL_WIDTH = 36;
    private static final int BRACKET_GAP = 5;

    private final BlockPos pos;
    private Page page = Page.INVENTORY;

    private boolean linked;
    private BlockPos linkedMatrixPos;
    private List<LinkedUserSummary> linkedUsers = List.of();
    private NodeStats stats = new NodeStats(0, 0, 0, 0, 0);
    private NodeIdentity identity = new NodeIdentity("", "Unnamed", "", false);
    private final WirelessPageWidget wireless = new WirelessPageWidget(ICON_TOMATRIX, true);
    // Keyed by matrix pos, not a single shared box -- the original gives every encrypted row its
    // own always-visible password field (see WirelessPageWidget's class doc). Kept across
    // syncWidgets() calls (not recreated each poll) so mid-typing text survives the 2-second refresh.
    private final Map<BlockPos, EditBox> passwordBoxes = new HashMap<>();
    private int pollTicker;

    // The Node's own name/password fields -- unlike the per-row wireless password boxes above,
    // these live in the persistent right-side panel (visible on both pages), so they're managed
    // independently of syncWidgets()/page switching.
    private EditBox nameBox;
    private EditBox nodePasswordBox;
    private Button saveButton;

    // GuiNode.scala's StateContext: current frame within whichever state is active, plus when that
    // frame started -- reset to frame 0 whenever the link state itself changes (matches the
    // original's `if (stateContext.state != state) stateContext = StateContext(state, 0)`).
    private boolean effectWasLinked;
    private int effectFrame;
    private long effectFrameStartMillis = System.currentTimeMillis();

    public NodeScreen(NodeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.pos = menu.getBlockEntity().getBlockPos();
        imageWidth = 176;
        imageHeight = 187;
        inventoryLabelY = 105;
    }

    @Override
    protected void init() {
        super.init();
        PacketDistributor.sendToServer(new ServerboundRequestNearbyMatricesPayload(pos));
        syncWidgets();
    }

    public static void handleNearby(ClientboundNearbyMatricesPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof NodeScreen screen && screen.pos.equals(payload.nodePos())) {
            screen.linked = payload.linked();
            screen.linkedMatrixPos = payload.linkedMatrixPos();
            screen.linkedUsers = payload.linkedUsers();
            screen.stats = payload.stats();
            screen.identity = payload.identity();
            screen.rebuildInfoWidgets();
            List<WirelessPageWidget.Row> rows = payload.matrices().stream()
                    .map(m -> new WirelessPageWidget.Row(m.pos(), Component.literal(m.ssid()), false, m.encrypted()))
                    .toList();
            // The connected row shows the network's name, not its coordinates -- look it up from
            // the nearby-matrices list rather than falling back to raw BlockPos text (that fallback
            // is only for the edge case where the linked matrix isn't in range/in this list at all).
            Component connectedLabel;
            if (screen.linked) {
                String ssid = payload.matrices().stream()
                        .filter(m -> m.pos().equals(screen.linkedMatrixPos))
                        .findFirst()
                        .map(org.academycraft.academycraft.network.MatrixSummary::ssid)
                        .orElse(null);
                connectedLabel = Component.literal(ssid != null ? ssid : screen.linkedMatrixPos.toShortString());
            } else {
                connectedLabel = Component.translatable("gui.academycraft.wireless.unconnected");
            }
            screen.wireless.updateData(rows, screen.linked, screen.linkedMatrixPos, connectedLabel);
            screen.syncWidgets();
        }
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (++pollTicker >= POLL_INTERVAL_TICKS) {
            pollTicker = 0;
            PacketDistributor.sendToServer(new ServerboundRequestNearbyMatricesPayload(pos));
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
            if (isOverTab(mouseX, mouseY, 0) && page != Page.INVENTORY) {
                page = Page.INVENTORY;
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
                        (row, password) -> PacketDistributor.sendToServer(new ServerboundNodeConnectPayload(pos, row.pos(), password)),
                        () -> PacketDistributor.sendToServer(new ServerboundNodeDisconnectPayload(pos)),
                        row -> {
                            EditBox box = passwordBoxes.get(row.pos());
                            return box == null ? "" : box.getValue();
                        });
                if (handled) {
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * Keeps {@link #passwordBoxes} in lockstep with wherever {@link #wireless} wants a password
     * field this frame -- adds/removes per-row boxes as the candidate list changes, but leaves
     * existing ones alone (not recreated) so text mid-typing survives the periodic poll refresh.
     */
    private void syncWidgets() {
        if (page != Page.WIRELESS) {
            passwordBoxes.values().forEach(this::removeWidget);
            passwordBoxes.clear();
            return;
        }

        List<WirelessPageWidget.RowLayout> layouts = wireless.layoutRows(leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT);
        java.util.Set<BlockPos> wanted = new java.util.HashSet<>();
        for (WirelessPageWidget.RowLayout layout : layouts) {
            if (layout.passwordBox() == null) {
                continue;
            }
            BlockPos rowPos = layout.row().pos();
            wanted.add(rowPos);
            WirelessPageWidget.Rect box = layout.passwordBox();
            // box.x()/box.y() are already absolute screen coordinates -- layoutRows() was called
            // with leftPos+OVERLAY_X/topPos+OVERLAY_Y as ITS x/y, so adding leftPos/topPos again
            // here double-counted them, landing the field leftPos pixels further right than
            // intended (far enough to land near the right-hand info panel).
            EditBox existing = passwordBoxes.get(rowPos);
            if (existing == null) {
                EditBox created = new EditBox(font, box.x(), box.y(), box.width(), box.height(),
                        Component.translatable("gui.academycraft.matrix.password"));
                created.setMaxLength(32);
                created.setBordered(false);
                AcademyFont.applyTo(created);
                addRenderableWidget(created);
                passwordBoxes.put(rowPos, created);
            } else {
                existing.setX(box.x());
                existing.setY(box.y());
            }
        }
        passwordBoxes.keySet().removeIf(rowPos -> {
            if (!wanted.contains(rowPos)) {
                removeWidget(passwordBoxes.get(rowPos));
                return true;
            }
            return false;
        });
    }

    private int infoPanelX() {
        return leftPos + imageWidth + INFO_PANEL_GAP;
    }

    /**
     * Builds (once) or refreshes the Node's own name/password fields -- unlike {@link
     * #syncWidgets()}, this is driven by the 2-second poll ({@link #handleNearby}) rather than page
     * switching, so existing boxes are only ever created once and otherwise just get their value
     * refreshed (and only while NOT focused) so mid-typing text survives the periodic poll.
     */
    private void rebuildInfoWidgets() {
        if (!identity.canEdit()) {
            if (nameBox != null) {
                removeWidget(nameBox);
                removeWidget(nodePasswordBox);
                removeWidget(saveButton);
                nameBox = null;
                nodePasswordBox = null;
                saveButton = null;
            }
            return;
        }

        int fieldX = infoPanelX() + 4 + FIELD_LABEL_WIDTH + BRACKET_GAP;
        int fieldWidth = INFO_PANEL_WIDTH - 8 - FIELD_LABEL_WIDTH - 2 * BRACKET_GAP;
        int top = topPos + FIELDS_Y;
        int passwordTop = top + FIELD_HEIGHT + FIELD_GAP;

        if (nameBox == null) {
            nameBox = new EditBox(font, fieldX, top, fieldWidth, FIELD_HEIGHT, Component.translatable("gui.academycraft.node.node_name"));
            nameBox.setMaxLength(32);
            nameBox.setBordered(false);
            AcademyFont.applyTo(nameBox);
            addRenderableWidget(nameBox);

            nodePasswordBox = new EditBox(font, fieldX, passwordTop, fieldWidth, FIELD_HEIGHT, Component.translatable("gui.academycraft.node.password"));
            nodePasswordBox.setMaxLength(32);
            nodePasswordBox.setBordered(false);
            AcademyFont.applyMaskedTo(nodePasswordBox);
            addRenderableWidget(nodePasswordBox);

            saveButton = textButton(infoPanelX() + 4, passwordTop + FIELD_HEIGHT + FIELD_GAP, INFO_PANEL_WIDTH - 8, FIELD_HEIGHT,
                    AcademyFont.of(Component.translatable("gui.academycraft.node.save")),
                    b -> PacketDistributor.sendToServer(new ServerboundNodeInitPayload(pos, nameBox.getValue(), nodePasswordBox.getValue())));
            addRenderableWidget(saveButton);
        }
        if (!nameBox.isFocused()) {
            nameBox.setValue(identity.nodeName());
        }
        if (!nodePasswordBox.isFocused()) {
            nodePasswordBox.setValue(identity.password());
        }
    }

    /**
     * TechUI's own buttons are plain clickable text, not vanilla's 9-slice sprite -- see {@code
     * MatrixScreen}'s identical helper for the full explanation.
     */
    private Button textButton(int x, int y, int width, int height, Component message, Button.OnPress onPress) {
        return new Button(x, y, width, height, message, onPress, supplier -> supplier.get()) {
            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                int color = isHovered() ? 0xFFFFFF80 : LINE;
                graphics.drawCenteredString(font, getMessage(), getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, color);
            }
        };
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // renderTransparentBackground (called just before this) leaves blending disabled after its
        // own teardown -- without re-enabling it here, every nonzero-alpha pixel in these translucent
        // masks draws fully opaque instead of blending, turning parent_background's ~49%-alpha black
        // into a solid opaque panel and fattening the white line art's anti-aliased edges into blobs.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // parent_background stays on both pages -- it's the shared translucent base the original's
        // own page_wireless.xml ALSO draws for itself, so the Wireless page keeps the same look
        // instead of needing its own separate opaque fill (which is what made it look wrong before:
        // an opaque mask painted over content that's still there, rather than that content genuinely
        // not being drawn).
        graphics.blit(PARENT_BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        if (page != Page.WIRELESS) {
            graphics.blit(UI_INVENTORY, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
            graphics.blit(UI_NODE, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
            drawNodeEffect(graphics);
        }
    }

    /** GuiNode.scala's animArea -- see the EFFECT_* constants' own comment for the source math. */
    private void drawNodeEffect(GuiGraphics graphics) {
        if (linked != effectWasLinked) {
            effectWasLinked = linked;
            effectFrame = 0;
            effectFrameStartMillis = System.currentTimeMillis();
        }
        int begin = linked ? EFFECT_LINKED_BEGIN : EFFECT_UNLINKED_BEGIN;
        int frameCount = linked ? EFFECT_LINKED_FRAMES : EFFECT_UNLINKED_FRAMES;
        int frameTimeMs = linked ? EFFECT_LINKED_FRAME_TIME_MS : EFFECT_UNLINKED_FRAME_TIME_MS;

        long now = System.currentTimeMillis();
        if (now - effectFrameStartMillis >= frameTimeMs) {
            effectFrameStartMillis = now;
            effectFrame = (effectFrame + 1) % frameCount;
        }

        int texFrame = begin + effectFrame;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(EFFECT_NODE, leftPos + EFFECT_X, topPos + EFFECT_Y, EFFECT_WIDTH, EFFECT_HEIGHT,
                0, texFrame * EFFECT_FRAME_HEIGHT, EFFECT_FRAME_WIDTH, EFFECT_FRAME_HEIGHT, EFFECT_FRAME_WIDTH, EFFECT_ALL_FRAMES * EFFECT_FRAME_HEIGHT);
    }

    /** Skips both {@code title} and {@code playerInventoryTitle} — see {@code MatrixScreen}'s
     *  override for why; the real UI never draws an "Inventory" label over its own slots either. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    /**
     * Genuinely skips drawing every slot (the 2 charge slots AND the whole player inventory) while
     * the Wireless page is open, instead of the previous approach of painting an opaque mask over
     * slots that were still actually being rendered underneath -- that's what let them show through
     * whenever the mask didn't perfectly cover their bounds.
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

    /**
     * Same vanilla quirk as {@code MatrixScreen.keyPressed} -- see its own comment for the full
     * mechanism and why the key is unconditionally reported as handled (not relaying {@code
     * EditBox}'s own return value) whenever a box is focused. Node's per-row password fields hit
     * the same bug: typing "e" into one closes the Wireless page instead of entering the letter.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode != InputConstants.KEY_ESCAPE) {
            for (EditBox box : passwordBoxes.values()) {
                if (box.isFocused()) {
                    box.keyPressed(keyCode, scanCode, modifiers);
                    return true;
                }
            }
            if (nameBox != null && nameBox.isFocused()) {
                nameBox.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }
            if (nodePasswordBox != null && nodePasswordBox.isFocused()) {
                nodePasswordBox.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        // Same blend-state issue as renderBg -- state left behind by super.render()'s slot/item
        // pass isn't guaranteed to still have blending enabled, and everything drawn below (the
        // wireless overlay's ELEMENT_BG row background in particular) is another translucent-mask
        // texture that needs it. Must run before renderWirelessOverlay, not just before the tab icons.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Drawn after super.render() so it sits on top of the vanilla slot-render pass (which runs
        // inside super.render()) and actually hides the item slots underneath.
        if (page == Page.WIRELESS) {
            wireless.render(graphics, font, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT, mouseX, mouseY);
        }

        // Re-enabled again right here, not just once above: wireless.render()'s own GuiGraphics
        // calls (fill/renderOutline in particular) can flush and reset blend state the same way
        // renderTransparentBackground does -- caught via the identical bug surfacing in
        // MetalFormerScreen, whose tab icons rendered as flat white blocks (icon_inv.png/
        // icon_wireless.png are white-on-transparent art) because of this exact ordering.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(ICON_INV, leftPos + TAB_X, topPos + TAB_Y, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);
        graphics.blit(ICON_WIRELESS, leftPos + TAB_X, topPos + TAB_Y + TAB_SIZE + 2, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);

        // Two bars, not a full box -- same fix as WirelessPageWidget's border (see its own comment):
        // the original never draws a 4-sided outline here either, just top/bottom lines.
        int infoX = leftPos + imageWidth + INFO_PANEL_GAP;
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos, LINE);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos + imageHeight - 1, LINE);
        drawGraph(graphics, infoX, topPos);
        drawInformation(graphics, infoX, topPos);

        // isHovering()/hoveredSlot tracking happen inside super.render()'s own loop regardless of
        // renderSlot being skipped above (isHovering is private, can't be overridden to suppress it
        // there instead), so gate the tooltip itself here to avoid a stray tooltip for whatever
        // invisible slot the cursor happens to be over.
        if (page != Page.WIRELESS) {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private void drawGraph(GuiGraphics graphics, int x, int y) {
        double energyPct = stats.maxEnergy() <= 0 ? 0 : stats.energy() / stats.maxEnergy();
        double capacityPct = stats.userCapacity() <= 0 ? 0 : stats.linkedUserCount() / (double) stats.userCapacity();
        int graphBottom = HistogramGraph.render(graphics, x + 3, y + GRAPH_Y,
                new HistogramGraph.Bar(energyPct, ENERGY_COLOR),
                new HistogramGraph.Bar(capacityPct, CAPACITY_COLOR));

        int legendY = y + LEGEND1_Y;
        graphics.fill(x + 2, legendY, x + 8, legendY + 6, ENERGY_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.node.energy", (int) stats.energy())), x + 12, legendY - 1, LINE, false);
        int legendY2 = y + LEGEND2_Y;
        graphics.fill(x + 2, legendY2, x + 8, legendY2 + 6, CAPACITY_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.node.capacity", stats.linkedUserCount(), stats.userCapacity())), x + 12, legendY2 - 1, LINE, false);
    }

    /**
     * Matches GuiNode.scala's real InfoPage build order: seplineInfo() draws an "Information"
     * header, then .property("range", tile.getRange).property("owner", tile.getPlacerName) -- both
     * always shown, read-only -- then node_name (+password, placer only) as bracket-style fields
     * (built in {@link #rebuildInfoWidgets()}). Range is per-{@code NodeTier} in this port, so
     * unlike a compile-time constant it has to travel over the network same as energy/capacity --
     * see {@code NodeStats.range}.
     */
    private void drawInformation(GuiGraphics graphics, int x, int y) {
        // x+2, not x+4: level with the colored legend swatches (graphics.fill(x+2, ...)) above, not
        // the row text next to them -- and drawn smaller, since a section header isn't a body row.
        AcademyFont.drawScaled(graphics, font, Component.translatable("gui.academycraft.node.information"), x + 2, y + HEADER_Y, DIM, 0.75f);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.node.trans_range", stats.range())), x + 4, y + STATS_Y, LINE, false);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.node.owner", identity.owner())), x + 4, y + STATS_Y + 9, LINE, false);

        int textY = y + FIELDS_Y;
        if (identity.canEdit()) {
            // EditBox never draws a label itself -- its constructor Component is narration-only --
            // so the field's purpose is drawn here, aligned with rebuildInfoWidgets()' fieldX.
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.node.node_name_short")), x + 4, textY + 2, DIM, false);
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.node.password_short")), x + 4, textY + FIELD_HEIGHT + FIELD_GAP + 2, DIM, false);

            int bracketLeft = x + 4 + FIELD_LABEL_WIDTH;
            int bracketRight = x + INFO_PANEL_WIDTH - 4 - BRACKET_GAP;
            graphics.drawString(font, AcademyFont.text("["), bracketLeft, textY + 2, LINE, false);
            graphics.drawString(font, AcademyFont.text("]"), bracketRight, textY + 2, LINE, false);
            graphics.drawString(font, AcademyFont.text("["), bracketLeft, textY + FIELD_HEIGHT + FIELD_GAP + 2, LINE, false);
            graphics.drawString(font, AcademyFont.text("]"), bracketRight, textY + FIELD_HEIGHT + FIELD_GAP + 2, LINE, false);
        } else {
            // Non-placer: node_name only, read-only, no password shown at all -- matches GuiNode
            // .scala's else branch exactly (it doesn't add a password property row in this case).
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.node.node_name_short")), x + 4, textY, DIM, false);
            graphics.drawString(font, AcademyFont.text(identity.nodeName()), x + 4 + FIELD_LABEL_WIDTH, textY, LINE, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
