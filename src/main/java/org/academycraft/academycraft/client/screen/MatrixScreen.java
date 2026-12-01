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
import org.academycraft.academycraft.block.menu.MatrixMenu;
import org.academycraft.academycraft.network.ClientboundMatrixInfoPayload;
import org.academycraft.academycraft.network.ServerboundMatrixInitPayload;
import org.academycraft.academycraft.network.ServerboundRequestMatrixInfoPayload;

/**
 * Mirrors {@code cn.academy.energy.client.ui.GuiMatrix2}: a real two-panel TechUI layout — a
 * 176x187 "InventoryPage" (left, real {@code ui_inventory.png}/{@code ui_matrix.png} textures,
 * exact slot positions measured from the texture's own opaque pixels) holding the plate/core
 * upgrade slots (a real {@link MatrixMenu} now, not decoration), plus a separate "InfoPage" panel
 * (right) with a live capacity bar graph and the SSID/password network-init flow — fetched via its
 * own request/reply payloads since none of this is baked into client-side block-entity NBT (see
 * {@link ClientboundMatrixInfoPayload}).
 */
public class MatrixScreen extends AbstractContainerScreen<MatrixMenu> {

    private static final ResourceLocation PARENT_BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/parent/parent_background.png");
    private static final ResourceLocation UI_INVENTORY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_inventory.png");
    private static final ResourceLocation UI_MATRIX =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_matrix.png");
    private static final int TEX_WIDTH = 352, TEX_HEIGHT = 374;

    private static final int LINE = 0xFFFFFFFF;
    private static final int DIM = 0xCCFFFFFF;
    // Real color from TechUI.scala's histCapacity (Colors.fromHexColor(0xffff6c00)).
    private static final int CAPACITY_COLOR = 0xFFFF6C00;
    // TechUI.scala's InfoArea.BlendQuad fill color -- Colors.monoBlend(0.0f, 0.5f) = black @ 50%
    // alpha. The real InfoPage is never bare text on the dirt background; this + the two hLine bars
    // (BlendQuad's own top/bottom "line" texture rects) is its actual look.
    private static final int PANEL_FILL = 0x80000000;

    private static final int INFO_PANEL_WIDTH = 140;
    private static final int INFO_PANEL_GAP = 8;

    // Layout order matches GuiMatrix2.apply's real InfoPage build order: histogram, then a legend
    // line, then seplineInfo()'s "Information" header, then owner/range/bandwidth property rows,
    // then a divider, then the wireless section. The header was missing entirely until now.
    private static final int GRAPH_Y = -18;
    private static final int LEGEND_Y = GRAPH_Y + HistogramGraph.RENDER_SIZE + 3;
    private static final int HEADER_Y = LEGEND_Y + 12;
    private static final int STATS_Y = HEADER_Y + 10;
    private static final int DIVIDER_Y = STATS_Y + 3 * 9 + 5;
    private static final int FIELDS_Y = DIVIDER_Y + 6;
    private static final int FIELD_HEIGHT = 14;
    private static final int FIELD_GAP = 2;
    private static final int FIELD_LABEL_WIDTH = 52;
    // TechUI.scala's property()'s "[" / "]" box(ch) widgets flanking an editable value -- the real
    // ssid/password fields are plain text brackets, not a boxed sprite (there isn't one).
    private static final int BRACKET_GAP = 6;

    private final BlockPos pos;
    private boolean hasNetwork;
    private boolean canEdit;
    private String initialSsid = "";
    private String initialPassword = "";
    private String owner = "";
    private int load;

    private EditBox ssidBox;
    private EditBox passwordBox;
    private Button saveButton;

    public MatrixScreen(MatrixMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.pos = menu.getBlockEntity().getBlockPos();
        imageWidth = 176;
        imageHeight = 187;
        inventoryLabelY = 105;
    }

    @Override
    protected void init() {
        super.init();

        PacketDistributor.sendToServer(new ServerboundRequestMatrixInfoPayload(pos));
        rebuildInfoWidgets();
    }

    /** Called by the network handler when a {@link ClientboundMatrixInfoPayload} arrives. */
    public static void handleInfo(ClientboundMatrixInfoPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof MatrixScreen screen && screen.pos.equals(payload.pos())) {
            screen.hasNetwork = payload.hasNetwork();
            screen.canEdit = payload.canEdit();
            screen.initialSsid = payload.ssid();
            screen.initialPassword = payload.password();
            screen.owner = payload.owner();
            screen.load = payload.load();
            screen.rebuildInfoWidgets();
        }
    }

    private int infoPanelX() {
        return leftPos + imageWidth + INFO_PANEL_GAP;
    }

    private void rebuildInfoWidgets() {
        if (ssidBox != null) {
            removeWidget(ssidBox);
            removeWidget(passwordBox);
            removeWidget(saveButton);
            ssidBox = passwordBox = null;
            saveButton = null;
        }

        // Matches GuiMatrix2.apply's real branching: only the placer ever sees editable fields --
        // prefilled + "Save" once a network exists (data.init && isPlacer, editCallback path),
        // blank + "Init" before one does (!data.init && isPlacer, the ssidCell/passwordCell +
        // INIT-button path). A non-placer never sees editable fields in either state.
        if (!canEdit) {
            return;
        }

        // Fields sit to the right of a drawn label (see renderBg's canEdit branch) instead of
        // spanning the full panel width, so there's room for "SSID"/"Password" to actually be
        // visible -- an EditBox's constructor Component is narration-only, never drawn on screen.
        // Bordered(false) + the BRACKET_GAP margin on both sides matches the real look: TechUI.scala
        // flanks the editable value with "[" and "]" text glyphs, not a boxed sprite -- there isn't
        // one to use.
        int fieldX = infoPanelX() + 4 + FIELD_LABEL_WIDTH + BRACKET_GAP;
        int fieldWidth = INFO_PANEL_WIDTH - 8 - FIELD_LABEL_WIDTH - 2 * BRACKET_GAP;
        int top = topPos + FIELDS_Y;
        ssidBox = new EditBox(font, fieldX, top, fieldWidth, FIELD_HEIGHT, Component.translatable("gui.academycraft.matrix.ssid"));
        ssidBox.setMaxLength(32);
        ssidBox.setBordered(false);
        ssidBox.setValue(hasNetwork ? initialSsid : "");
        AcademyFont.applyTo(ssidBox);
        addRenderableWidget(ssidBox);

        int passwordTop = top + FIELD_HEIGHT + FIELD_GAP;
        passwordBox = new EditBox(font, fieldX, passwordTop, fieldWidth, FIELD_HEIGHT, Component.translatable("gui.academycraft.matrix.password"));
        passwordBox.setMaxLength(32);
        passwordBox.setBordered(false);
        passwordBox.setValue(hasNetwork ? initialPassword : "");
        AcademyFont.applyMaskedTo(passwordBox);
        addRenderableWidget(passwordBox);

        Component label = AcademyFont.of(Component.translatable(hasNetwork ? "gui.academycraft.matrix.save" : "gui.academycraft.matrix.init"));
        saveButton = textButton(infoPanelX() + 4, passwordTop + FIELD_HEIGHT + FIELD_GAP, INFO_PANEL_WIDTH - 8, FIELD_HEIGHT, label,
                b -> PacketDistributor.sendToServer(new ServerboundMatrixInitPayload(pos, ssidBox.getValue(), passwordBox.getValue())));
        addRenderableWidget(saveButton);
    }

    /**
     * TechUI's own buttons are plain clickable text (see {@code TechUI.scala}'s widget-based
     * buttons), not vanilla's 9-slice sprite -- {@link Button}'s default {@code renderWidget} always
     * draws that sprite, so this overrides it to draw only the centered label.
     */
    private Button textButton(int x, int y, int width, int height, Component message, Button.OnPress onPress) {
        // Button.DEFAULT_NARRATION is protected -- qualified access to it from outside Button's own
        // package isn't allowed even from a subclass, so this just inlines its own behavior instead.
        return new Button(x, y, width, height, message, onPress, supplier -> supplier.get()) {
            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                int color = isHovered() ? 0xFFFFFF80 : LINE;
                graphics.drawCenteredString(font, getMessage(), getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, color);
            }
        };
    }

    /**
     * Skips {@code title} — the real texture already carries the "Academy tech." branding, and
     * drawing vanilla's own title text on top of it produced an illegible double-exposure. Also
     * skips {@code playerInventoryTitle} ("Inventory") -- the real UI never labels its own slots.
     */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // renderTransparentBackground (called just before this) leaves blending disabled after its
        // own teardown -- see NodeScreen.renderBg for the full explanation of why that flattens these
        // translucent-mask textures into solid opaque blocks instead of blending them properly.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(PARENT_BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        graphics.blit(UI_INVENTORY, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        graphics.blit(UI_MATRIX, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);

        // The real InfoArea (TechUI.scala's BlendQuad) is a translucent black fill plus top/bottom
        // bars, not bare text floating on the dirt background -- unlike the plain two-hLine
        // treatment used elsewhere in this project, Matrix's InfoPage keeps the fill too.
        int infoX = infoPanelX();
        graphics.fill(infoX, topPos, infoX + INFO_PANEL_WIDTH, topPos + imageHeight, PANEL_FILL);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos, LINE);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos + imageHeight - 1, LINE);
        drawCapacityGraph(graphics, infoX, topPos);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos + DIVIDER_Y, LINE);
        drawWirelessSection(graphics, infoX, topPos);
    }

    /** Matches GuiMatrix2.apply: histogram(load/capacity), then owner/range/bandwidth property rows. */
    private void drawCapacityGraph(GuiGraphics graphics, int x, int y) {
        // The panel fill + hLine calls just before this can flush and reset GL blend state (the
        // same recurring bug documented across every other screen in this project) -- HistogramGraph
        // .render() re-enables it right before its own blit, but that blit is a translucent-alpha
        // sprite, so belt-and-suspenders here too rather than trusting the callee alone.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        var entity = menu.getBlockEntity();
        int capacity = entity.getCapacity();
        double frac = capacity <= 0 ? 0 : Math.min(1, load / (double) capacity);
        int graphBottom = HistogramGraph.render(graphics, x + 3, y + GRAPH_Y, new HistogramGraph.Bar(frac, CAPACITY_COLOR));

        int legendY = y + GRAPH_Y + graphBottom + 3;
        graphics.fill(x + 2, legendY, x + 8, legendY + 6, CAPACITY_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.capacity", load, capacity)), x + 12, legendY - 1, LINE, false);

        // x+2, not x+4: level with the legend swatch above, not the row text next to it -- and
        // drawn smaller, since a section header isn't a body row. This was missing entirely before.
        AcademyFont.drawScaled(graphics, font, Component.translatable("gui.academycraft.matrix.information"), x + 2, y + HEADER_Y, DIM, 0.75f);

        int textY = y + STATS_Y;
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.owner", owner)), x + 4, textY, DIM, false);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.range", (int) entity.getRange())), x + 4, textY + 9, DIM, false);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.bandwidth", (int) entity.getBandwidth())), x + 4, textY + 18, DIM, false);
    }

    /**
     * Matches GuiMatrix2.apply's wireless-section branching: editable fields (built in
     * {@link #rebuildInfoWidgets()}) cover both placer states, so this only needs to draw the two
     * non-placer states as plain text -- read-only ssid/password once initialized, or a
     * "not yet initialized" message before the placer sets one up.
     */
    private void drawWirelessSection(GuiGraphics graphics, int x, int y) {
        int textY = y + FIELDS_Y;
        if (canEdit) {
            // EditBox itself never draws a label -- the Component passed to its constructor is
            // narration-only -- so the field's purpose has to be drawn here, aligned with the boxes
            // rebuildInfoWidgets() positions at fieldX = x + 4 + FIELD_LABEL_WIDTH + BRACKET_GAP.
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.ssid_short")), x + 4, textY + 3, DIM, false);
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.password_short")), x + 4, textY + FIELD_HEIGHT + FIELD_GAP + 3, DIM, false);

            int bracketLeft = x + 4 + FIELD_LABEL_WIDTH;
            int bracketRight = x + INFO_PANEL_WIDTH - 4 - BRACKET_GAP;
            graphics.drawString(font, AcademyFont.text("["), bracketLeft, textY + 3, LINE, false);
            graphics.drawString(font, AcademyFont.text("]"), bracketRight, textY + 3, LINE, false);
            graphics.drawString(font, AcademyFont.text("["), bracketLeft, textY + FIELD_HEIGHT + FIELD_GAP + 3, LINE, false);
            graphics.drawString(font, AcademyFont.text("]"), bracketRight, textY + FIELD_HEIGHT + FIELD_GAP + 3, LINE, false);
            return;
        }
        if (hasNetwork) {
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.ssid_label", initialSsid)), x + 4, textY, LINE, false);
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.password_label", "*".repeat(initialPassword.length()))), x + 4, textY + FIELD_HEIGHT + FIELD_GAP, LINE, false);
        } else {
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.matrix.uninitialized")), x + 4, textY, DIM, false);
        }
    }

    /**
     * Vanilla quirk, not specific to this screen: {@code EditBox.keyPressed} only recognizes
     * control keys (backspace, arrows, copy/paste, ...) and returns {@code false} for anything
     * else -- plain letters are entered via {@code charTyped} instead. That false return propagates
     * up to {@code AbstractContainerScreen.keyPressed}, which then matches it against the
     * inventory keybind and closes the screen -- so typing "e" into ssid/password closes the menu
     * the same as pressing Escape would. Fixed by unconditionally reporting the key as handled
     * whenever a field is focused (for anything but Escape) -- relaying the {@code EditBox}'s own
     * {@code false} return for an unrecognized key (as an earlier version of this fix did) still
     * lets that {@code false} reach {@code AbstractContainerScreen.keyPressed} territory, which is
     * exactly the method containing the inventory-key check being worked around here.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode != InputConstants.KEY_ESCAPE) {
            if (ssidBox != null && ssidBox.isFocused()) {
                ssidBox.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }
            if (passwordBox != null && passwordBox.isFocused()) {
                passwordBox.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
