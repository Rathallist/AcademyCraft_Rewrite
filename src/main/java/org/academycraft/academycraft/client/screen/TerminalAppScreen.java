package org.academycraft.academycraft.client.screen;

import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * Shared frame for the Data Terminal's apps (Settings, Contract, Bank -- user request): an app opens as a new
 * "page" of the launcher's phone screen -- exactly the launcher's last panel rect, the same 3D tilt following the
 * cursor (continuing smoothly from the launcher's), no darkening of the rest of the screen, and the launcher's
 * header look (logo, app name, BACK). Content is a scrolling list of small rows: text (long text rows word-wrap
 * via {@link #addWrapped}) plus an optional right-aligned clickable action label or icon.
 * <p>
 * Hit-testing ignores the small tilt (same approximation as the launcher's tiles).
 */
public abstract class TerminalAppScreen extends Screen {

    protected static final int LINE = 0xFFFFFFFF;
    protected static final int DIM = 0xAAFFFFFF;
    protected static final int HEADER = 0xFFFFFF80;
    private static final int PANEL_FILL = 0x80000000;
    protected static final float TEXT_SCALE = 0.6f;
    private static final float TITLE_SCALE = 0.7f;
    private static final int PADDING = 8, HEADER_H = 28, ROW_H = 9;

    /**
     * One list row. {@code action}/{@code onAction} may be null (plain text); {@code icon} (optional) is drawn
     * right-aligned instead of the action label (e.g. Settings' checkboxes).
     */
    protected record Row(Component text, int color, Component action, int actionColor, Runnable onAction, ResourceLocation icon, int iconNative,
                         ResourceLocation leftIcon, int leftIconNative, int indent) {
        public Row(Component text, int color, Component action, int actionColor, Runnable onAction) {
            this(text, color, action, actionColor, onAction, null, 0, null, 0, 0);
        }

        public Row(Component text, int color, Component action, int actionColor, Runnable onAction, ResourceLocation icon, int iconNative) {
            this(text, color, action, actionColor, onAction, icon, iconNative, null, 0, 0);
        }

        static Row text(Component text, int color) {
            return new Row(text, color, null, 0, null);
        }
    }

    private final Screen parent;
    protected final List<Row> rows = new ArrayList<>();
    private int scroll;
    protected int panelX, panelY, panelWidth, panelHeight;
    private int listTop, listHeight;
    private float rotX, rotY;
    private long lastFrameNanos;

    protected TerminalAppScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    /** Fill {@link #rows} from the current state. Called on init and on {@link #refresh()}. */
    protected abstract void buildRows();

    protected void refresh() {
        rows.clear();
        wrapped.clear();
        buildRows();
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    /** Adds plain text, word-wrapped to the panel width (several rows if needed). */
    protected void addWrapped(Component text, int color) {
        addWrapped(text, color, 0);
    }

    /** Same, every line shifted right by {@code indent} px (card bodies). */
    protected void addWrapped(Component text, int color, int indent) {
        int width = (int) ((panelWidth - 2 * PADDING - indent) / TEXT_SCALE);
        List<FormattedCharSequence> lines = font.split(text, Math.max(20, width));
        for (FormattedCharSequence line : lines) {
            rows.add(new Row(Component.empty(), color, null, 0, null, null, 0, null, 0, indent));
            wrapped.put(rows.size() - 1, line);
        }
    }

    /** Icon size and text indent of {@link #addCard} entries. */
    protected static final int CARD_ICON = 16, CARD_INDENT = 20;

    /**
     * A card: icon on the left (spanning the first two lines), the name, a status line under it, then a short
     * word-wrapped description -- nothing truncated, no right-aligned label fighting the name for room.
     */
    protected void addCard(ResourceLocation icon, int iconNative, Component name, int nameColor, Component status, int statusColor,
                           Component description, int descriptionColor) {
        rows.add(new Row(name, nameColor, null, 0, null, null, 0, icon, iconNative, CARD_INDENT));
        int width = panelWidth - 2 * PADDING - CARD_INDENT;
        if (font.width(name) * TEXT_SCALE > width) {
            rows.remove(rows.size() - 1);
            List<FormattedCharSequence> lines = font.split(name, Math.max(20, (int) (width / TEXT_SCALE)));
            for (int k = 0; k < lines.size(); k++) {
                rows.add(new Row(Component.empty(), nameColor, null, 0, null, null, 0, k == 0 ? icon : null, iconNative, CARD_INDENT));
                wrapped.put(rows.size() - 1, lines.get(k));
            }
        }
        addWrapped(status, statusColor, CARD_INDENT);
        if (description != null) {
            addWrapped(description, descriptionColor, CARD_INDENT);
        }
        rows.add(Row.text(Component.empty(), DIM));
    }

    /** Pre-split lines for wrapped rows (row index -> visual line). */
    private final java.util.Map<Integer, FormattedCharSequence> wrapped = new java.util.HashMap<>();

    @Override
    protected void init() {
        panelX = TerminalScreen.lastPanelX;
        panelY = TerminalScreen.lastPanelY;
        panelWidth = TerminalScreen.lastPanelWidth;
        panelHeight = TerminalScreen.lastPanelHeight;
        panelX = Math.min(panelX, Math.max(0, width - panelWidth - 4));
        panelHeight = Math.min(panelHeight, height - panelY - 8);
        listTop = PADDING + HEADER_H + 4;
        listHeight = panelHeight - listTop - PADDING;
        rotX = TerminalScreen.lastRotX;
        rotY = TerminalScreen.lastRotY;
        lastFrameNanos = System.nanoTime();
        wrapped.clear();
        refresh();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** No darkening/blur: the app is just another page of the corner panel (same as the launcher). */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    protected void drawScaled(GuiGraphics g, Component c, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(TEXT_SCALE, TEXT_SCALE, 1f);
        g.drawString(font, c, 0, 0, color, false);
        g.pose().popPose();
    }

    private void drawSeq(GuiGraphics g, FormattedCharSequence seq, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(TEXT_SCALE, TEXT_SCALE, 1f);
        g.drawString(font, seq, 0, 0, color, false);
        g.pose().popPose();
    }

    private FormattedCharSequence clip(Component c, int maxWidth) {
        int unscaled = (int) (maxWidth / TEXT_SCALE);
        if (font.width(c) <= unscaled) {
            return c.getVisualOrderText();
        }
        return FormattedCharSequence.composite(
                net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(c, unscaled - font.width(".."))),
                FormattedCharSequence.forward("..", net.minecraft.network.chat.Style.EMPTY));
    }

    private int actionWidth(Row row) {
        if (row.icon() != null) {
            return 8;
        }
        return row.action() == null ? 0 : (int) Math.ceil(font.width(row.action()) * TEXT_SCALE);
    }

    private int backX() {
        return panelWidth - PADDING - (int) Math.ceil(font.width(Component.translatable("gui.academycraft.terminal.back")) * TEXT_SCALE);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        // Same tilt as TerminalScreen (cursor-following + idle wiggle), continuing from the launcher's angle.
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrameNanos) / 1_000_000_000f);
        lastFrameNanos = now;
        float mx = Mth.clamp(mouseX / (float) width, 0f, 1f), my = Mth.clamp(mouseY / (float) height, 0f, 1f);
        float idle = (float) Math.sin(now / 1.0e9) * TerminalScreen.IDLE_WIGGLE;
        rotY = TerminalScreen.balance(dt, rotY, TerminalScreen.BASE_YAW + TerminalScreen.DYNAMIC_YAW * (mx - 0.5f) * 2f + idle);
        rotX = TerminalScreen.balance(dt, rotX, TerminalScreen.BASE_PITCH + TerminalScreen.DYNAMIC_PITCH * (my - 0.5f) * 2f);
        TerminalScreen.lastRotX = rotX;
        TerminalScreen.lastRotY = rotY;

        g.pose().pushPose();
        g.pose().translate(panelX + panelWidth / 2f, panelY + panelHeight / 2f, 100f);
        g.pose().mulPose(Axis.YP.rotationDegrees(rotY));
        g.pose().mulPose(Axis.XP.rotationDegrees(rotX));
        g.pose().translate(-panelWidth / 2f, -panelHeight / 2f, 0f);

        g.fill(0, 0, panelWidth, panelHeight, PANEL_FILL);
        g.pose().pushPose();
        g.pose().translate(0, 0, 2); // off the fill's plane (see TerminalScreen#drawPanel's z-fight note)
        g.renderOutline(0, 0, panelWidth, panelHeight, DIM);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        g.blit(TerminalScreen.LOGO, PADDING, PADDING + (HEADER_H - 16) / 2, 16, 16, 0, 0, 50, 50, 50, 50);
        AcademyFont.drawScaled(g, font, title, PADDING + 20, PADDING + 1, LINE, TITLE_SCALE);
        renderSubtitle(g, PADDING + 20, PADDING + 12);
        int lx = mouseX - panelX, ly = mouseY - panelY;
        Component back = Component.translatable("gui.academycraft.terminal.back");
        boolean backHover = lx >= backX() - 1 && lx <= panelWidth - PADDING + 1 && ly >= PADDING && ly <= PADDING + 9;
        drawScaled(g, back, backX(), PADDING + 2, backHover ? LINE : DIM);
        g.hLine(PADDING, panelWidth - PADDING, PADDING + HEADER_H, LINE);

        int contentWidth = panelWidth - 2 * PADDING;
        int y = listTop - scroll;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            // Rotated panel: no scissor (screen-space) -> draw only rows fully inside the list area.
            if (y >= listTop && y + ROW_H <= listTop + listHeight) {
                int aw = actionWidth(row);
                int tx = PADDING + row.indent();
                FormattedCharSequence wrappedLine = wrapped.get(i);
                if (wrappedLine != null) {
                    drawSeq(g, wrappedLine, tx, y + 2, row.color());
                } else {
                    drawSeq(g, clip(row.text(), contentWidth - row.indent() - (aw > 0 ? aw + 3 : 0)), tx, y + 2, row.color());
                }
                if (row.leftIcon() != null && y + CARD_ICON <= listTop + listHeight) {
                    com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                    com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                    int n = row.leftIconNative();
                    g.blit(row.leftIcon(), PADDING, y + 1, CARD_ICON, CARD_ICON, 0, 0, n, n, n, n);
                }
                int ax = PADDING + contentWidth - aw;
                boolean hover = row.onAction() != null && lx >= ax - 1 && lx <= ax + aw + 1 && ly >= y && ly < y + ROW_H;
                if (row.icon() != null) {
                    g.blit(row.icon(), ax, y + 1, 7, 7, 0, 0, row.iconNative(), row.iconNative(), row.iconNative(), row.iconNative());
                } else if (row.action() != null) {
                    drawScaled(g, row.action(), ax, y + 2, hover ? LINE : row.actionColor());
                    if (hover) {
                        g.hLine(ax, ax + aw, y + ROW_H - 1, LINE);
                    }
                }
            }
            y += ROW_H;
        }
        if (maxScroll() > 0) {
            // Thin scroll indicator on the right edge.
            int barH = Math.max(6, listHeight * listHeight / (rows.size() * ROW_H));
            int barY = listTop + (listHeight - barH) * scroll / maxScroll();
            g.fill(panelWidth - 3, barY, panelWidth - 2, barY + barH, DIM);
        }
        renderOverlay(g, lx, ly);
        g.pose().popPose();
        g.pose().popPose();
    }

    /** Optional second header line under the app name (e.g. a status). */
    protected void renderSubtitle(GuiGraphics g, int x, int y) {
    }

    /** Optional extra drawing in panel-local coordinates (after the list). */
    protected void renderOverlay(GuiGraphics g, int localMouseX, int localMouseY) {
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double lx = mouseX - panelX, ly = mouseY - panelY;
        if (button == 0 && lx >= backX() - 1 && lx <= panelWidth - PADDING + 1 && ly >= PADDING && ly <= PADDING + 9) {
            click();
            onClose();
            return true;
        }
        if (button == 0 && ly >= listTop && ly < listTop + listHeight) {
            int index = (int) ((ly - (listTop - scroll)) / ROW_H);
            if (index >= 0 && index < rows.size()) {
                Row row = rows.get(index);
                int aw = actionWidth(row);
                int ax = PADDING + panelWidth - 2 * PADDING - aw;
                if (row.onAction() != null && lx >= ax - 2 && lx <= ax + aw + 2) {
                    row.onAction().run();
                    click();
                    return true;
                }
                if (onRowClicked(index, lx, ly)) {
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Clicks on a row outside its action (Settings uses this for whole-row toggles). */
    protected boolean onRowClicked(int index, double localX, double localY) {
        return false;
    }

    private void click() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    private int maxScroll() {
        return Math.max(0, rows.size() * ROW_H - listHeight);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) (scrollY * ROW_H), 0, maxScroll());
        return true;
    }
}
