package org.academycraft.academycraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.contract.Rank;
import org.academycraft.academycraft.implant.Implant;
import org.academycraft.academycraft.implant.ImplantData;
import org.academycraft.academycraft.implant.ImplantSlot;
import org.academycraft.academycraft.implant.SurgeryService;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.network.ClientboundSurgeryOpenPayload;
import org.academycraft.academycraft.network.ServerboundSurgeryActionPayload;

/**
 * Surgery screen (user request 2026-11-15: a body diagram "a bit like" a cyberware menu): your own player model in the
 * middle, the seven body slots around it linked to their body part, and the selected slot's options in the panel
 * below -- each implant with its rank, whether this surgeon does it, and the price. An implant you CARRY shows the
 * lower install-only price and how much that saves. Everything is computed with {@link SurgeryService}'s shared
 * rules from synced data; the server re-checks every click.
 */
public class SurgeryScreen extends Screen {

    private static final int BG = 0xE00A1218, FRAME = 0xFF2FB8D8, ACCENT = 0xFF8FE8FF, TEXT = 0xFFE6EEF2, DIM = 0xFF7A8C96,
            OK = 0xFF7CE08A, BAD = 0xFFFF6060, WARN = 0xFFFFC060, SEL = 0xFFFFE070, LINE = 0x802FB8D8;
    private static final int BOX = 22, DETAIL_H = 96, HEADER_H = 22;

    /** Slot layout: column (-1 left / +1 right), height fraction of the body box, body anchor (x offset fraction, y fraction). */
    private record Layout(ImplantSlot slot, int side, float row, float ax, float ay) {
    }

    private static final Layout[] LAYOUT = {
            new Layout(ImplantSlot.BRAIN, -1, 0.02f, -0.02f, 0.06f),
            new Layout(ImplantSlot.SPINE, -1, 0.27f, 0.0f, 0.34f),
            new Layout(ImplantSlot.ARMS, -1, 0.52f, -0.36f, 0.42f),
            new Layout(ImplantSlot.SKIN, -1, 0.77f, -0.12f, 0.55f),
            new Layout(ImplantSlot.EYES, 1, 0.02f, 0.05f, 0.09f),
            new Layout(ImplantSlot.TORSO, 1, 0.30f, 0.08f, 0.32f),
            new Layout(ImplantSlot.LEGS, 1, 0.62f, 0.10f, 0.78f)};

    private final int entityId;
    @Nullable
    private final Affiliation institute;
    private ImplantSlot selected = ImplantSlot.BRAIN;
    private int left, top, w, h;
    private int lastHash;
    private final List<Row> rows = new ArrayList<>();

    /** One option row in the detail panel (for tooltips/clicks). */
    private record Row(int y, @Nullable Implant implant, @Nullable Component info, int infoColor) {
    }

    private SurgeryScreen(ClientboundSurgeryOpenPayload p) {
        super(Component.translatable("surgery.academycraft.screen"));
        this.entityId = p.entityId();
        this.institute = p.institute() >= 0 && p.institute() < Affiliation.values().length ? Affiliation.values()[p.institute()] : null;
    }

    public static void open(ClientboundSurgeryOpenPayload payload) {
        Minecraft.getInstance().setScreen(new SurgeryScreen(payload));
    }

    private ImplantData data() {
        return minecraft.player.getData(ModAttachments.IMPLANT_DATA);
    }

    private long credits() {
        return minecraft.player.getData(ModAttachments.CONTRACT_DATA).credits();
    }

    private int stateHash() {
        var p = minecraft.player;
        int inv = 0;
        for (Implant i : Implant.values()) {
            inv = inv * 3 + (SurgeryService.findItem(p, i) >= 0 ? 1 : 0);
        }
        return java.util.Objects.hash(data().installed(), credits(), inv, selected,
                p.getData(ModAttachments.CITY_REPUTATION).bestGood(), p.getData(ModAttachments.AFFILIATION_DATA).primary());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- layout ----

    private int bodyTop() {
        return top + HEADER_H + 4;
    }

    private int bodyBottom() {
        return top + h - DETAIL_H - 6;
    }

    private int cx() {
        return left + w / 2;
    }

    private int boxX(Layout l) {
        return l.side() < 0 ? cx() - 58 - BOX : cx() + 58;
    }

    private int boxY(Layout l) {
        int span = bodyBottom() - bodyTop() - BOX - 10;
        return bodyTop() + 10 + (int) (l.row() * span);
    }

    @Override
    protected void init() {
        w = Math.min(width - 12, 400);
        h = Math.min(height - 8, 270);
        left = (width - w) / 2;
        top = (height - h) / 2;
        lastHash = stateHash();
        buildDetail();
    }

    /** Rebuilds the detail panel's rows + buttons for the selected slot. */
    private void buildDetail() {
        clearWidgets();
        rows.clear();
        var p = minecraft.player;
        ImplantData d = data();
        boolean mem = SurgeryService.member(p, institute);
        Implant cur = d.get(selected);
        int y = top + h - DETAIL_H + 14;
        int bx = left + w - 8 - 92;
        if (cur != null && SurgeryService.performs(institute, cur)) {
            int fee = SurgeryService.removeFee(cur, institute, mem);
            Button b = Button.builder(Component.translatable("surgery.academycraft.btn_remove", fee),
                    btn -> send(SurgeryService.REMOVE, selected.ordinal())).bounds(bx, top + h - DETAIL_H + 1, 92, 12).build();
            b.active = credits() >= fee;
            addRenderableWidget(b);
        }
        for (Implant i : Implant.values()) {
            if (i.slot != selected || i == cur) {
                continue;
            }
            boolean own = SurgeryService.findItem(p, i) >= 0;
            boolean buy = !own;
            Component no = SurgeryService.refusal(p, institute, i, buy);
            int total = SurgeryService.installTotal(p, institute, i, buy);
            Component info;
            int color;
            if (no != null) {
                info = no;
                color = BAD;
            } else if (own) {
                // The lower price, and why.
                info = institute == null ? Component.translatable("surgery.academycraft.owned")
                        : Component.translatable("surgery.academycraft.owned_saves", SurgeryService.buyPrice(i, mem));
                color = OK;
            } else {
                info = Component.translatable("surgery.academycraft.buy_note", SurgeryService.buyPrice(i, mem));
                color = DIM;
            }
            rows.add(new Row(y, i, info, color));
            if (no == null) {
                Button b = Button.builder(Component.translatable(own ? "surgery.academycraft.btn_install" : "surgery.academycraft.btn_buy", total),
                        btn -> send(own ? SurgeryService.INSTALL_OWN : SurgeryService.BUY_INSTALL, i.ordinal()))
                        .bounds(bx, y + 2, 92, 16).build();
                b.active = credits() >= total;
                addRenderableWidget(b);
            }
            y += 20;
        }
    }

    private void send(int action, int index) {
        PacketDistributor.sendToServer(new ServerboundSurgeryActionPayload(entityId, action, index));
    }

    // ---- render ----

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(left, top, left + w, top + h, BG);
        g.renderOutline(left, top, w, h, FRAME);
        // corner ticks
        for (int[] c : new int[][]{{left, top}, {left + w - 6, top}, {left, top + h - 2}, {left + w - 6, top + h - 2}}) {
            g.fill(c[0], c[1], c[0] + 6, c[1] + 2, ACCENT);
        }
        // faint scan lines
        for (int y = top + 2; y < top + h; y += 4) {
            g.fill(left + 1, y, left + w - 1, y + 1, 0x0A2FB8D8);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        var p = minecraft.player;
        ImplantData d = data();
        long now = minecraft.level.getGameTime();
        // Header.
        Component title = institute == null ? Component.translatable("surgery.academycraft.hospital_title")
                : Component.translatable("surgery.academycraft.title", Component.translatable(institute.langKey()));
        g.drawString(font, title, left + 8, top + 7, ACCENT, false);
        Component right = Component.translatable("surgery.academycraft.header_right",
                Rank.of(p.getData(ModAttachments.CITY_REPUTATION).bestGood()).name(), credits());
        g.drawString(font, right, left + w - 8 - font.width(right), top + 7, TEXT, false);
        g.fill(left + 6, top + HEADER_H - 2, left + w - 6, top + HEADER_H - 1, FRAME);
        // Body.
        int bt = bodyTop(), bb = bodyBottom(), cx = cx();
        int bodyH = bb - bt;
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx - 40, bt, cx + 40, bb, (int) (bodyH * 0.42f), 0.0625f,
                mouseX, mouseY, p);
        // Slots + leader lines.
        ItemStack hovered = ItemStack.EMPTY;
        Component hoveredText = null;
        for (Layout l : LAYOUT) {
            int x = boxX(l), y = boxY(l);
            Implant imp = d.get(l.slot());
            int ax = cx + (int) (l.ax() * 80), ay = bt + (int) (l.ay() * bodyH);
            int lx = l.side() < 0 ? x + BOX : x;
            int elbow = l.side() < 0 ? lx + 8 : lx - 8;
            g.hLine(Math.min(lx, elbow), Math.max(lx, elbow), y + BOX / 2, LINE);
            drawLine(g, elbow, y + BOX / 2, ax, ay, LINE);
            g.fill(ax - 1, ay - 1, ax + 2, ay + 2, ACCENT);
            boolean sel = l.slot() == selected;
            boolean hov = inside(mouseX, mouseY, x, y, BOX, BOX);
            int border = sel ? SEL : imp == null ? 0xFF35505E : imp.electronic && d.disrupted(now) ? BAD : FRAME;
            g.fill(x, y, x + BOX, y + BOX, hov ? 0x402FB8D8 : 0x60000000);
            g.renderOutline(x, y, BOX, BOX, border);
            if (imp != null) {
                ItemStack st = ModItems.implant(imp);
                g.renderItem(st, x + 3, y + 3);
                if (hov) {
                    hovered = st;
                }
            } else {
                g.hLine(x + 6, x + BOX - 7, y + BOX / 2, 0xFF35505E);
                if (hov) {
                    hoveredText = Component.translatable("surgery.academycraft.empty");
                }
            }
            Component label = Component.translatable(l.slot().langKey());
            int labelX = l.side() < 0 ? x + BOX - font.width(label) : x;
            g.drawString(font, label, labelX, y - 10, sel ? SEL : ACCENT, false);
        }
        // Electric weakness / disruption.
        int n = d.electronicCount();
        if (n > 0) {
            Component wk = Component.translatable("surgery.academycraft.weakness",
                    Math.round(100 * Math.min(Implant.ELECTRIC_MAX, n * Implant.ELECTRIC_PER_IMPLANT)));
            g.drawString(font, wk, left + 8, bb - 2, d.disrupted(now) ? BAD : WARN, false);
        }
        if (institute == null) {
            Component hn = Component.translatable("surgery.academycraft.hospital_note", Math.round(SurgeryService.HOSPITAL_FEE * 100));
            g.drawString(font, hn, left + w - 8 - font.width(hn), bb - 2, DIM, false);
        } else if (SurgeryService.member(p, institute)) {
            Component md = Component.translatable("surgery.academycraft.member_discount");
            g.drawString(font, md, left + w - 8 - font.width(md), bb - 2, OK, false);
        }
        // Detail panel.
        int dy = top + h - DETAIL_H;
        g.fill(left + 6, dy - 2, left + w - 6, dy - 1, FRAME);
        Implant cur = d.get(selected);
        Component head = Component.translatable("surgery.academycraft.slot_header", Component.translatable(selected.langKey()),
                cur == null ? Component.translatable("surgery.academycraft.empty") : Component.translatable(cur.langKey()));
        g.drawString(font, head, left + 8, dy + 3, SEL, false);
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("surgery.academycraft.no_options"), left + 12, dy + 18, DIM, false);
        }
        int textMax = w - 8 - 92 - 30 - 12;
        for (Row r : rows) {
            ItemStack st = ModItems.implant(r.implant());
            g.renderItem(st, left + 10, r.y() + 2);
            Component name = Component.translatable(r.implant().langKey()).append(Component.literal("  "))
                    .append(Component.translatable("shop.academycraft.rank_tag", r.implant().rank.name()));
            g.drawString(font, name, left + 30, r.y() + 1, TEXT, false);
            g.drawString(font, font.plainSubstrByWidth(r.info().getString(), textMax), left + 30, r.y() + 11, r.infoColor(), false);
            if (inside(mouseX, mouseY, left + 8, r.y(), w - 8 - 92 - 20, 20)) {
                hovered = st;
            }
        }
        if (!hovered.isEmpty()) {
            g.renderTooltip(font, hovered, mouseX, mouseY);
        } else if (hoveredText != null) {
            g.renderTooltip(font, hoveredText, mouseX, mouseY);
        }
    }

    /** 1px line (Bresenham with fills). */
    private static void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        for (int guard = 0; guard < 2000; guard++) {
            g.fill(x0, y0, x0 + 1, y0 + 1, color);
            if (x0 == x1 && y0 == y1) {
                break;
            }
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int ww, int hh) {
        return mx >= x && mx < x + ww && my >= y && my < y + hh;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        for (Layout l : LAYOUT) {
            if (inside(mx, my, boxX(l), boxY(l), BOX, BOX)) {
                selected = l.slot();
                buildDetail();
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
                return true;
            }
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        var e = minecraft.level.getEntity(entityId);
        if (e == null || e.distanceToSqr(minecraft.player) > 64) {
            onClose();
            return;
        }
        int hash = stateHash();
        if (hash != lastHash) {
            lastHash = hash;
            buildDetail();
        }
    }
}
