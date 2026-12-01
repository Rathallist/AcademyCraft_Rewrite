package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Shared "TechUI wireless page" content -- the real layout AND interaction model from the
 * original's {@code TechUI.scala} {@code WirelessPage} object (read directly, not guessed): a
 * "Connected" status row plus a fully dynamic "Available" candidate list (one row widget per
 * candidate, {@code avail.foreach(target => ...)}), used identically by both
 * {@code GuiNode.scala}'s {@code nodePage()} (listing Matrices, password-protected) and
 * {@code GuiMetalFormer.scala}'s {@code userPage()} (listing Nodes, no password -- receivers link
 * directly, mirroring the existing Cat Engine/Ability Developer auto-link precedent).
 * <p>
 * No selection step, no separate Connect/Back/Disconnect buttons: every row's own trailing
 * connected/unconnected icon IS the connect button, the "Connected" row's icon is the disconnect
 * button (no-op if nothing's linked), and rows needing a password get their own always-visible
 * inline field.
 * <p>
 * <b>Icon assignment, corrected after misreading it the first time</b>: the per-row icon (inside
 * {@code zone_elementlist/element/icon_logo} AND {@code elem_connected/icon_logo}) is <i>always</i>
 * {@code icon_matrix.png} in the original -- {@code rebuildPage} never reassigns it per row, even
 * for a receiver's Node-listing page. What actually varies per screen is a separate, single
 * <b>panel-level logo</b> (top-left corner, {@code main/icon_logo} in {@code page_wireless.xml}):
 * {@code icon_tonode.png} by default ({@code WirelessPage.apply()}), overridden to
 * {@code icon_tomatrix.png} specifically by {@code nodePage()}. Constructor's {@code panelLogo}
 * param is that single top-corner icon, not a per-row one.
 * <p>
 * Implements the original's scroll-arrow pagination ({@code btn_arrowup}/{@code btn_arrowdown} ->
 * {@code ElementList.progressLast()}/{@code progressNext()}) as a simple clamped one-row-at-a-time
 * scroll offset, not a faithful reproduction of {@code ElementList}'s own paging semantics.
 * <p>
 * Per-row password entry is a real {@link net.minecraft.client.gui.components.EditBox} -- only the
 * owning {@link net.minecraft.client.gui.screens.Screen} can add/remove renderable widgets, so
 * callers use {@link #layoutRows} to know where to place one per encrypted VISIBLE row, keyed by
 * {@link Row#pos()}.
 */
public class WirelessPageWidget {

    public record Row(BlockPos pos, Component label, boolean full, boolean locked) {}

    public record Rect(int x, int y, int width, int height) {
        public boolean contains(double mx, double my) {
            return mx >= x && mx <= x + width && my >= y && my <= y + height;
        }
    }

    /** One available row's computed position -- {@code passwordBox} is {@code null} unless that row needs one. */
    public record RowLayout(Row row, Rect connectIcon, Rect passwordBox) {}

    private static final ResourceLocation ELEMENT_BG =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/element/element_background300x32.png");
    private static final ResourceLocation ICON_KEY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_key.png");
    private static final ResourceLocation ICON_CONNECTED =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_connected.png");
    private static final ResourceLocation ICON_UNCONNECTED =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_unconnected.png");
    private static final ResourceLocation ICON_MATRIX =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_matrix.png");
    private static final ResourceLocation ARROW_UP =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/button/button_arrowupb.png");
    private static final ResourceLocation ARROW_DOWN =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/button/button_arrowdownb.png");

    private static final int ELEM_TEX_WIDTH = 300, ELEM_TEX_HEIGHT = 32;
    private static final int ICON_TEX_SIZE = 24;
    private static final int LOGO_TEX_SIZE = 32;
    private static final int ARROW_TEX_SIZE = 32;
    private static final int ROW_HEIGHT = 16;
    private static final int ROW_GAP = 2;
    private static final int ICON_SIZE = 12;
    // Same 24x24 source and blit technique as ICON_SIZE (icon_matrix.png), just rendered less
    // downscaled (24->16 instead of 24->12) since the connect/disconnect icon's own soft circular
    // art shows the 2x minification more than icon_matrix's blockier shape does.
    private static final int CONNECT_ICON_SIZE = 16;
    private static final int LOGO_SIZE = 16;
    private static final int ARROW_SIZE = 14;

    private static final int DIM = 0xCCFFFFFF;
    // Subtle -- just dark enough to read as a field against ELEMENT_BG's own translucent grey, not
    // a solid box. Raise the alpha (first byte) for more contrast if it's still too subtle.
    private static final int PASSWORD_FIELD_BG = 0x66000000;
    // Shared by both the EditBox's real bounds (layoutRows) and its background fill (drawRow) so
    // they can't drift apart -- Y_INSET is how far down from the row's own top the field starts
    // (raise it for more breathing room above), HEIGHT is the field's own height (lower it for more
    // room below too, since the row is a fixed ROW_HEIGHT=16 regardless of this).
    private static final int PASSWORD_FIELD_Y_INSET = 4;
    private static final int PASSWORD_FIELD_HEIGHT = 8;

    // Row layout for a locked row, left to right: [matrix icon][label] ... [key icon][password
    // field, fills the rest of the grey bar][connect icon]. Key icon anchored from the row's own
    // left edge (not the connect icon's), so the password field's width is whatever's left between
    // it and the connect icon -- previously the field was positioned BEFORE the key icon, squeezed
    // into the same span the key icon then overlapped.
    //
    // PASSWORD_BOX_GAP only moves the field's LEFT edge (distance from the key icon) -- raise it to
    // push the field away from the icon, lower it to pull the field closer to the icon. It used to
    // also get subtracted a second time on the RIGHT edge, so changing it shrank the box from both
    // ends at once instead of just sliding it -- that's fixed now via the separate FIELD_RIGHT_GAP,
    // which only controls the fixed margin before the connect icon and normally doesn't need touching.
    private static final int KEY_ICON_X_OFFSET = 56;
    private static final int PASSWORD_BOX_GAP = 5;
    private static final int FIELD_RIGHT_GAP = 4;

    private final ResourceLocation panelLogo;
    private final boolean passwordSupported;

    private List<Row> available = List.of();
    private boolean connected;
    private Component connectedLabel = Component.empty();
    private BlockPos currentConnectedPos;
    private int scrollOffset;

    private Rect connectedIconBounds;
    private Rect arrowUpBounds, arrowDownBounds;
    private int lastVisibleCount = 1;

    public WirelessPageWidget(ResourceLocation panelLogo, boolean passwordSupported) {
        this.panelLogo = panelLogo;
        this.passwordSupported = passwordSupported;
    }

    public void updateData(List<Row> available, boolean connected, BlockPos connectedPos, Component connectedLabel) {
        this.available = available;
        this.connected = connected;
        this.currentConnectedPos = connectedPos;
        this.connectedLabel = connectedLabel;
        int maxOffset = Math.max(0, available.size() - lastVisibleCount);
        if (scrollOffset > maxOffset) {
            scrollOffset = maxOffset;
        }
    }

    /** Rows currently scrolled into view -- what {@link #layoutRows} and {@link #render} both use. */
    private List<Row> visibleRows() {
        if (available.isEmpty()) {
            return List.of();
        }
        int from = Math.min(scrollOffset, available.size());
        int to = Math.min(from + lastVisibleCount, available.size());
        return available.subList(from, to);
    }

    /**
     * Row positions computed WITHOUT drawing, so callers can position per-row password
     * {@code EditBox}es before the next render happens (e.g. from a widget-sync pass right after
     * new data arrives). Must stay in lockstep with {@link #render}'s own layout math.
     */
    public List<RowLayout> layoutRows(int x, int y, int width, int height) {
        recomputeVisibleCount(height);
        int rowX = x + 4;
        int rowWidth = width - 8;
        int cy = availableListTop(y);
        List<RowLayout> layouts = new ArrayList<>();
        for (Row row : visibleRows()) {
            Rect connectIcon = new Rect(rowX + rowWidth - 2 - CONNECT_ICON_SIZE, cy, CONNECT_ICON_SIZE, CONNECT_ICON_SIZE);
            Rect passwordBox;
            if (passwordSupported && row.locked()) {
                int boxLeft = rowX + KEY_ICON_X_OFFSET + ICON_SIZE + PASSWORD_BOX_GAP;
                int boxRight = connectIcon.x() - FIELD_RIGHT_GAP;
                passwordBox = new Rect(boxLeft, cy + PASSWORD_FIELD_Y_INSET, boxRight - boxLeft, PASSWORD_FIELD_HEIGHT);
            } else {
                passwordBox = null;
            }
            layouts.add(new RowLayout(row, connectIcon, passwordBox));
            cy += ROW_HEIGHT + ROW_GAP;
        }
        return layouts;
    }

    private int availableListTop(int y) {
        // logo (16 + 4 gap) + "Connected" label (10) + connected row (ROW_HEIGHT+ROW_GAP) + "Available" label (12)
        return y + 4 + LOGO_SIZE + 4 + 10 + ROW_HEIGHT + ROW_GAP + 12;
    }

    private void recomputeVisibleCount(int height) {
        int bottomLimit = height - 4;
        int top = availableListTop(0);
        lastVisibleCount = Math.max(1, (bottomLimit - top) / (ROW_HEIGHT + ROW_GAP));
    }

    public void render(GuiGraphics graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
        // NOT a full rectangular border -- parent_background.png (drawn underneath by both screens'
        // renderBg, kept on the Wireless page specifically for this reason) already has its own two
        // bright horizontal bars baked in near its top and bottom edges (confirmed by pixel-sampling:
        // alpha spikes to 255 at y=4 and y=369 out of 374, everything else a steady ~128). Drawing a
        // full 4-sided outline on top of that was adding an unwanted box the original never has --
        // every reference screenshot shows just the two bars, no visible left/right sides at all.
        recomputeVisibleCount(height);

        blitIcon(graphics, panelLogo, x + 4, y + 4, LOGO_SIZE, LOGO_TEX_SIZE);

        int rowX = x + 4;
        int rowWidth = width - 8;
        int cy = y + 4 + LOGO_SIZE + 4;

        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.wireless.connected")), rowX, cy, DIM, false);
        cy += 10;
        drawRow(graphics, font, rowX, cy, rowWidth, connectedLabel, connected, false, 255);
        connectedIconBounds = new Rect(rowX + rowWidth - 2 - CONNECT_ICON_SIZE, cy, CONNECT_ICON_SIZE, CONNECT_ICON_SIZE);
        cy += ROW_HEIGHT + ROW_GAP;

        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.wireless.available")), rowX, cy, DIM, false);
        cy += 12;
        if (available.isEmpty()) {
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.wireless.none_nearby")), rowX, cy, 0x66FFFFFF, false);
            arrowUpBounds = null;
            arrowDownBounds = null;
            return;
        }
        for (Row row : visibleRows()) {
            boolean isConnectedRow = connected && row.pos().equals(currentConnectedPos);
            drawRow(graphics, font, rowX, cy, rowWidth, row.label(), isConnectedRow, passwordSupported && row.locked(), row.full() ? 120 : 255);
            cy += ROW_HEIGHT + ROW_GAP;
        }

        if (available.size() > lastVisibleCount) {
            arrowUpBounds = new Rect(x + width - 4 - ARROW_SIZE, availableListTop(y), ARROW_SIZE, ARROW_SIZE);
            arrowDownBounds = new Rect(x + width - 4 - ARROW_SIZE, y + height - 4 - ARROW_SIZE, ARROW_SIZE, ARROW_SIZE);
            drawArrow(graphics, ARROW_UP, arrowUpBounds, scrollOffset > 0);
            drawArrow(graphics, ARROW_DOWN, arrowDownBounds, scrollOffset + lastVisibleCount < available.size());
        } else {
            arrowUpBounds = null;
            arrowDownBounds = null;
        }
    }

    private void drawArrow(GuiGraphics graphics, ResourceLocation arrow, Rect bounds, boolean enabled) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // blit()'s vertex format carries no per-vertex color, so tinting goes through the shader's
        // global color uniform instead -- the positiontex shader multiplies sampled texture color by it.
        RenderSystem.setShaderColor(1f, 1f, 1f, enabled ? 1f : 0.4f);
        graphics.blit(arrow, bounds.x(), bounds.y(), bounds.width(), bounds.height(), 0, 0, ARROW_TEX_SIZE, ARROW_TEX_SIZE, ARROW_TEX_SIZE, ARROW_TEX_SIZE);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private void drawRow(GuiGraphics graphics, Font font, int x, int y, int width, Component label, boolean rowConnected, boolean locked, int alpha) {
        // Called after this class's own renderOutline() (the panel border) and after drawString()
        // calls for the section labels -- both have turned out able to flush and reset blend state
        // (same mechanism as renderTransparentBackground, see NodeScreen.renderBg's comment for the
        // full story), which silently turns this translucent white row background into a fully
        // opaque block. Re-enabled defensively on every single row draw rather than trying to track
        // exactly which prior call is the culprit this time.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(ELEMENT_BG, x, y, width, ROW_HEIGHT, 0, 0, ELEM_TEX_WIDTH, ELEM_TEX_HEIGHT, ELEM_TEX_WIDTH, ELEM_TEX_HEIGHT);
        int color = (alpha << 24) | 0xFFFFFF;
        blitIcon(graphics, ICON_MATRIX, x + 4, y + 2, ICON_SIZE, ICON_TEX_SIZE);
        graphics.drawString(font, AcademyFont.of(label), x + 20, y + 4, color, false);
        if (locked) {
            // Same blend-state reset as the comment below describes, just one blit earlier: this
            // icon sat between the drawString() above (which resets blend) and the recovery call
            // that was only guarding the connect/disconnect icon further down -- rendering the key
            // icon blend-disabled (opaque/blurry) the whole time.
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            blitIcon(graphics, ICON_KEY, x + KEY_ICON_X_OFFSET, y + 2, ICON_SIZE, ICON_TEX_SIZE);

            // The password EditBox itself is bordered(false) -- deliberately, to match this
            // project's borderless-field look elsewhere -- but that also means it draws NO
            // background at all, not just no border, so an empty field was genuinely invisible
            // against ELEMENT_BG (not just similarly colored). This darkens just its footprint so
            // the field reads as a field even with nothing typed into it yet. Bounds duplicated
            // from layoutRows()' own formula rather than shared, since drawRow() already computes
            // the key icon position independently the same way.
            int boxLeft = x + KEY_ICON_X_OFFSET + ICON_SIZE + PASSWORD_BOX_GAP;
            int boxRight = (x + width - 2 - CONNECT_ICON_SIZE) - FIELD_RIGHT_GAP;
            graphics.fill(boxLeft, y + PASSWORD_FIELD_Y_INSET, boxRight, y + PASSWORD_FIELD_Y_INSET + PASSWORD_FIELD_HEIGHT, PASSWORD_FIELD_BG);
        }
        // Re-enabled AGAIN right here: the drawString() call for the row label just above is another
        // GuiGraphics call that can flush and reset blend state (same mechanism noted at the top of
        // this method) -- this specific icon sits right after it, so it was rendering blend-disabled
        // even though the rest of the row wasn't. Disabled blend doesn't make a translucent icon
        // "soft", it makes it fully opaque regardless of alpha, which is what was actually being
        // seen as a blurry/blobby white icon here -- same underlying bug as the tab-icon "cube" bug,
        // not the source art's fault.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Doubles as the connect/disconnect button (see class doc) -- not just a status indicator.
        // Rendered less downscaled than the other row icons (see CONNECT_ICON_SIZE's own comment).
        blitIcon(graphics, rowConnected ? ICON_CONNECTED : ICON_UNCONNECTED, x + width - 2 - CONNECT_ICON_SIZE, y, CONNECT_ICON_SIZE, ICON_TEX_SIZE);
    }

    private static void blitIcon(GuiGraphics graphics, ResourceLocation icon, int x, int y, int size, int texSize) {
        graphics.blit(icon, x, y, size, size, 0, 0, texSize, texSize, texSize, texSize);
    }

    /**
     * @param passwordFor supplies the current password box contents for a given row (Node only --
     *                    Metal Former's rows are never locked so this is never consulted there).
     */
    public boolean mouseClicked(double mouseX, double mouseY, int x, int y, int width, int height,
                                 BiConsumer<Row, String> onConnect, Runnable onDisconnect,
                                 Function<Row, String> passwordFor) {
        if (connectedIconBounds != null && connectedIconBounds.contains(mouseX, mouseY)) {
            if (connected) {
                onDisconnect.run();
            }
            return true;
        }
        if (arrowUpBounds != null && arrowUpBounds.contains(mouseX, mouseY) && scrollOffset > 0) {
            scrollOffset--;
            return true;
        }
        if (arrowDownBounds != null && arrowDownBounds.contains(mouseX, mouseY) && scrollOffset + lastVisibleCount < available.size()) {
            scrollOffset++;
            return true;
        }
        for (RowLayout layout : layoutRows(x, y, width, height)) {
            if (layout.connectIcon().contains(mouseX, mouseY)) {
                onConnect.accept(layout.row(), passwordSupported && layout.row().locked() ? passwordFor.apply(layout.row()) : "");
                return true;
            }
        }
        return false;
    }
}
