package org.academycraft.academycraft.client.screen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.contract.ContractData;
import org.academycraft.academycraft.contract.Rank;
import org.academycraft.academycraft.contract.ShopCatalog;
import org.academycraft.academycraft.contract.ShopService;
import org.academycraft.academycraft.network.ClientboundShopOpenPayload;
import org.academycraft.academycraft.network.ServerboundShopActionPayload;

/**
 * Shop UI shared by clerk counters, vending machines and the Shop app (feedback pass 2026-11-15):
 * <ul>
 *   <li>Category strip (only categories this shop has for you) + search box (name or item id).</li>
 *   <li>Click a row to select it; the bottom bar picks HOW MANY (-/+, typed amount, x16/x64/Max) and buys / orders /
 *   sells that amount in one transaction. Max = what you can afford (buy) or what you have (sell).</li>
 *   <li>Items above your rank / of other affiliations are hidden; the footer only counts them.</li>
 * </ul>
 * Everything shown is read from the synced attachments; the server re-validates every action.
 */
public class ShopScreen extends Screen {

    private static final int PAD = 8, ROW_H = 18, BAR_H = 46;
    private static final int BG = 0xE0101820, BORDER = 0xFF4FA3C7, TITLE = 0xFF8FD8F0, TEXT = 0xFFE6EEF2, DIM = 0xFF8A9AA4,
            OK = 0xFF7CE08A, BAD = 0xFFFF7070, ROW_HOVER = 0x304FA3C7, ROW_SEL = 0x604FA3C7;
    /** Lower-case display names by entry index (search), built once per language. */
    private static final Map<ShopCatalog.Entry, String> NAMES = new java.util.IdentityHashMap<>();
    private static String namesLang;

    private final ShopCatalog.Shop shop;
    private final int source, entityId;
    private final BlockPos pos;
    @Nullable
    private final Screen parent;
    private boolean selling;
    @Nullable
    private ShopCatalog.Category category;
    private int scroll;
    private int left, top, w, h;
    private EditBox search, qtyBox;
    private Button actionButton;
    // selection
    private int selEntry = -1;
    @Nullable
    private Item selItem;
    private int qty = 1;
    // cached filtered view
    private List<ShopCatalog.Entry> view = List.of();
    private List<ShopCatalog.Category> cats = List.of();
    private int hiddenRank, hiddenMembers;
    private Object viewKey;

    private ShopScreen(ShopCatalog.Shop shop, int source, int entityId, BlockPos pos, @Nullable Screen parent) {
        super(Component.translatable(shop.langKey()));
        this.shop = shop;
        this.source = source;
        this.entityId = entityId;
        this.pos = pos;
        this.parent = parent;
    }

    public static void open(ClientboundShopOpenPayload p) {
        Minecraft.getInstance().setScreen(new ShopScreen(ShopCatalog.Shop.byId(p.shop()), p.source(), p.entityId(), p.pos(), null));
    }

    /** The Shop app's catalog (general stock + your affiliation's specials, delivered by drone). */
    public static ShopScreen app(Screen parent) {
        return new ShopScreen(ShopCatalog.Shop.MARKET, ShopService.SOURCE_APP, -1, BlockPos.ZERO, parent);
    }

    // ---- state -------------------------------------------------------------------------------------------------

    private boolean canSell() {
        return source == ShopService.SOURCE_CLERK;
    }

    private boolean isApp() {
        return source == ShopService.SOURCE_APP;
    }

    private long credits() {
        return minecraft.player.getData(ModAttachments.CONTRACT_DATA).credits();
    }

    private Rank rank() {
        return Rank.of(minecraft.player.getData(ModAttachments.CITY_REPUTATION).bestGood());
    }

    /** Client copy of {@link ShopService#distanceToLinkedCity}. */
    public static int clientDistance() {
        var p = Minecraft.getInstance().player;
        if (p == null || p.level().dimension() != Level.OVERWORLD) {
            return -1;
        }
        int best = -1;
        for (ContractData.LinkedCity c : p.getData(ModAttachments.CONTRACT_DATA).cities()) {
            double dx = c.x() - p.getX(), dz = c.z() - p.getZ();
            int d = (int) Math.sqrt(dx * dx + dz * dz);
            if (d <= ShopService.APP_RANGE && (best < 0 || d < best)) {
                best = d;
            }
        }
        return best;
    }

    private int fee() {
        if (!isApp()) {
            return 0;
        }
        int d = clientDistance();
        return d < 0 ? -1 : ShopService.deliveryFee(d);
    }

    private Component title0() {
        if (shop.affiliation != null) {
            return Component.translatable("shop.academycraft.members_shop", Component.translatable(shop.affiliation.langKey()));
        }
        return Component.translatable(shop.langKey());
    }

    private static String name(ShopCatalog.Entry e) {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        if (!lang.equals(namesLang)) {
            NAMES.clear();
            namesLang = lang;
        }
        return NAMES.computeIfAbsent(e, k ->
                e.stack().getHoverName().getString().toLowerCase(Locale.ROOT) + " "
                        + BuiltInRegistries.ITEM.getKey(e.stack().getItem()).getPath());
    }

    /** Rebuilds the filtered buy list when shop/rank/affiliation/query/category changed. */
    private void refreshView() {
        var aff = minecraft.player.getData(ModAttachments.AFFILIATION_DATA);
        Rank rank = rank();
        String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        Object key = List.of(rank, String.valueOf(aff.primary()), String.valueOf(aff.law()), q, String.valueOf(category));
        if (key.equals(viewKey)) {
            return;
        }
        viewKey = key;
        List<ShopCatalog.Entry> out = new ArrayList<>();
        java.util.EnumSet<ShopCatalog.Category> present = java.util.EnumSet.noneOf(ShopCatalog.Category.class);
        hiddenRank = 0;
        hiddenMembers = 0;
        for (ShopCatalog.Entry e : shop.entries()) {
            if (!ShopCatalog.accepts(shop, e, aff)) {
                if (shop == ShopCatalog.Shop.MARKET) {
                    hiddenMembers++;
                }
                continue;
            }
            if (!ShopCatalog.rankOk(e, rank)) {
                hiddenRank++;
                continue;
            }
            present.add(e.category());
            if (category != null && e.category() != category) {
                continue;
            }
            if (!q.isEmpty() && !name(e).contains(q)) {
                continue;
            }
            out.add(e);
        }
        view = out;
        cats = new ArrayList<>(present);
        if (category != null && !present.contains(category)) {
            category = null;
            viewKey = null;
            refreshView();
            return;
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    /** Sellable items in the inventory: item -> total count (inventory order). */
    private Map<Item, Integer> sellable() {
        Map<Item, Integer> m = new LinkedHashMap<>();
        var inv = minecraft.player.getInventory();
        for (int k = 0; k < inv.getContainerSize(); k++) {
            ItemStack s = inv.getItem(k);
            if (!s.isEmpty() && ShopCatalog.sellPrice(shop, s) > 0) {
                m.merge(s.getItem(), s.getCount(), Integer::sum);
            }
        }
        return m;
    }

    @Nullable
    private ShopCatalog.Entry selected() {
        return selEntry >= 0 ? ShopCatalog.entry(shop, selEntry) : null;
    }

    /** Most the current selection allows: affordable (buy) or owned (sell); at least 1. */
    private int maxQty() {
        if (selling) {
            return selItem == null ? 1 : Math.max(1, sellable().getOrDefault(selItem, 0));
        }
        ShopCatalog.Entry e = selected();
        if (e == null) {
            return 1;
        }
        long budget = credits() - Math.max(0, fee());
        long afford = e.price() <= 0 ? e.maxPerPurchase() : budget / e.price();
        return (int) Math.max(1, Math.min(e.maxPerPurchase(), afford));
    }

    private void setQty(int q) {
        qty = Mth.clamp(q, 1, Math.max(1, selling ? maxQty() : selected() == null ? 1 : selected().maxPerPurchase()));
        if (qtyBox != null && !qtyBox.getValue().equals(String.valueOf(qty))) {
            qtyBox.setValue(String.valueOf(qty));
        }
    }

    // ---- layout ------------------------------------------------------------------------------------------------

    private int listTop() {
        return top + PAD + 12 + 16 + 4 + 18 + 4;
    }

    private int listBottom() {
        return top + h - BAR_H - 12;
    }

    private int listH() {
        return listBottom() - listTop();
    }

    private int rowCount() {
        return selling ? sellable().size() : view.size();
    }

    private int maxScroll() {
        return Math.max(0, rowCount() * ROW_H - listH());
    }

    @Override
    protected void init() {
        w = Math.min(360, width - 16);
        h = Math.min(260, height - 8);
        left = (width - w) / 2;
        top = (height - h) / 2;
        String oldQuery = search == null ? "" : search.getValue();
        int tabsY = top + PAD + 12;
        search = new EditBox(font, left + w - PAD - 130, tabsY + 1, 130, 14, Component.translatable("shop.academycraft.search"));
        search.setHint(Component.translatable("shop.academycraft.search").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        search.setValue(oldQuery);
        search.setResponder(s -> scroll = 0);
        search.visible = !selling;
        addRenderableWidget(search);
        int by = top + h - BAR_H + 18;
        int x = left + PAD;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> setQty(qty - (hasShiftDown() ? 10 : 1)))
                .bounds(x, by, 16, 16).build());
        qtyBox = new EditBox(font, x + 18, by + 1, 36, 14, Component.translatable("shop.academycraft.qty"));
        qtyBox.setFilter(s -> s.isEmpty() || s.matches("\\d{1,4}"));
        qtyBox.setValue(String.valueOf(qty));
        qtyBox.setResponder(s -> {
            if (!s.isEmpty()) {
                ShopCatalog.Entry e = selected();
                int cap = selling ? maxQty() : e == null ? 1 : e.maxPerPurchase();
                qty = Mth.clamp(Integer.parseInt(s), 1, Math.max(1, cap));
            }
        });
        addRenderableWidget(qtyBox);
        addRenderableWidget(Button.builder(Component.literal("+"), b -> setQty(qty + (hasShiftDown() ? 10 : 1)))
                .bounds(x + 56, by, 16, 16).build());
        addRenderableWidget(Button.builder(Component.literal("16"), b -> setQty(16)).bounds(x + 76, by, 22, 16).build());
        addRenderableWidget(Button.builder(Component.literal("64"), b -> setQty(64)).bounds(x + 100, by, 22, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("shop.academycraft.max"), b -> setQty(maxQty()))
                .bounds(x + 124, by, 30, 16).build());
        actionButton = addRenderableWidget(Button.builder(Component.empty(), b -> act()).bounds(left + w - PAD - 70, by, 70, 16).build());
        viewKey = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    // ---- rendering ---------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!selling) {
            refreshView();
        }
        long cr = credits();
        int fee = fee();
        updateActionButton(cr, fee);
        super.render(g, mouseX, mouseY, partialTick);
        g.drawString(font, title0(), left + PAD, top + PAD, TITLE, false);
        Component bal = Component.translatable("shop.academycraft.balance", cr);
        g.drawString(font, bal, left + w - PAD - font.width(bal), top + PAD, cr < 0 ? BAD : TEXT, false);
        // Tabs (clerks): Buy / Sell.
        int ty = top + PAD + 12;
        if (canSell()) {
            drawTab(g, Component.translatable("shop.academycraft.tab_buy"), left + PAD, ty, !selling, mouseX, mouseY);
            drawTab(g, Component.translatable("shop.academycraft.tab_sell"), left + PAD + 52, ty, selling, mouseX, mouseY);
        } else if (isApp()) {
            Component f = fee < 0 ? Component.translatable("shop.academycraft.app.no_range") : Component.translatable(
                    "shop.academycraft.app.fee_short", fee, ShopService.deliveryDelay(Math.max(0, clientDistance())) / 20);
            g.drawString(font, f, left + PAD, ty + 4, fee < 0 ? BAD : DIM, false);
        }
        // Category strip.
        int cy = ty + 18;
        ItemStack hovered = ItemStack.EMPTY;
        Component hoveredText = null;
        if (!selling) {
            int cx = left + PAD;
            boolean hAll = inside(mouseX, mouseY, cx, cy, 18, 18);
            g.fill(cx, cy, cx + 18, cy + 18, category == null ? ROW_SEL : hAll ? ROW_HOVER : 0x20000000);
            g.drawCenteredString(font, "*", cx + 9, cy + 5, category == null ? TITLE : TEXT);
            if (hAll) {
                hoveredText = Component.translatable("shop.academycraft.cat.all");
            }
            cx += 20;
            for (ShopCatalog.Category c : cats) {
                boolean hv = inside(mouseX, mouseY, cx, cy, 18, 18);
                g.fill(cx, cy, cx + 18, cy + 18, category == c ? ROW_SEL : hv ? ROW_HOVER : 0x20000000);
                g.renderItem(c.icon(), cx + 1, cy + 1);
                if (hv) {
                    hoveredText = Component.translatable(c.langKey());
                }
                cx += 20;
            }
        }
        g.hLine(left + PAD, left + w - PAD, listTop() - 3, BORDER);
        // Rows.
        int lx0 = left + PAD, lx1 = left + w - PAD, ly0 = listTop(), ly1 = listBottom();
        g.enableScissor(lx0, ly0, lx1, ly1);
        int y = ly0 - scroll;
        if (!selling) {
            if (view.isEmpty()) {
                g.drawString(font, Component.translatable("shop.academycraft.no_results"), lx0 + 4, y + 5, DIM, false);
            }
            for (ShopCatalog.Entry e : view) {
                if (y + ROW_H >= ly0 && y <= ly1) {
                    boolean hover = inside(mouseX, mouseY, lx0, Math.max(y, ly0), lx1 - lx0, Math.min(y + ROW_H, ly1) - Math.max(y, ly0));
                    if (e.index() == selEntry) {
                        g.fill(lx0, y, lx1, y + ROW_H, ROW_SEL);
                    } else if (hover) {
                        g.fill(lx0, y, lx1, y + ROW_H, ROW_HOVER);
                    }
                    if (hover) {
                        hovered = e.stack();
                    }
                    g.renderItem(e.stack(), lx0 + 2, y + 1);
                    g.drawString(font, e.stack().getHoverName(), lx0 + 22, y + 5, TEXT, false);
                    int rx = lx1 - 4;
                    Component price = Component.translatable("shop.academycraft.price", e.price());
                    g.drawString(font, price, rx - font.width(price), y + 5, cr >= e.price() ? OK : BAD, false);
                    rx -= font.width(price) + 6;
                    if (!e.general()) {
                        Component tag = Component.translatable("shop.academycraft.members_tag");
                        g.drawString(font, tag, rx - font.width(tag), y + 5, TITLE, false);
                        rx -= font.width(tag) + 6;
                    }
                    if (e.minRank() != Rank.D) {
                        Component rk = Component.translatable("shop.academycraft.rank_tag", e.minRank().name());
                        g.drawString(font, rk, rx - font.width(rk), y + 5, DIM, false);
                    }
                }
                y += ROW_H;
            }
        } else {
            Map<Item, Integer> items = sellable();
            if (items.isEmpty()) {
                g.drawString(font, Component.translatable("shop.academycraft.nothing_to_sell"), lx0 + 4, y + 5, DIM, false);
            }
            for (var en : items.entrySet()) {
                ItemStack s = new ItemStack(en.getKey());
                boolean hover = inside(mouseX, mouseY, lx0, Math.max(y, ly0), lx1 - lx0, Math.min(y + ROW_H, ly1) - Math.max(y, ly0));
                if (en.getKey() == selItem) {
                    g.fill(lx0, y, lx1, y + ROW_H, ROW_SEL);
                } else if (hover) {
                    g.fill(lx0, y, lx1, y + ROW_H, ROW_HOVER);
                }
                if (hover) {
                    hovered = s;
                }
                g.renderItem(s, lx0 + 2, y + 1);
                g.drawString(font, Component.translatable("shop.academycraft.have", s.getHoverName(), en.getValue()), lx0 + 22, y + 5, TEXT, false);
                int unit = ShopCatalog.sellPrice(shop, s);
                Component right = Component.translatable(shop.isSpecialty(en.getKey()) ? "shop.academycraft.pays_specialty" : "shop.academycraft.pays", unit);
                g.drawString(font, right, lx1 - 4 - font.width(right), y + 5, OK, false);
                y += ROW_H;
            }
        }
        g.disableScissor();
        if (maxScroll() > 0) {
            int barH = Math.max(8, listH() * listH() / (rowCount() * ROW_H));
            int barY = ly0 + (listH() - barH) * scroll / maxScroll();
            g.fill(lx1 + 2, barY, lx1 + 3, barY + barH, BORDER);
        }
        // Hidden-items footer.
        int fy = ly1 + 2;
        if (!selling && (hiddenRank > 0 || hiddenMembers > 0)) {
            Component foot = hiddenMembers > 0
                    ? Component.translatable("shop.academycraft.hidden_both", hiddenRank, rank().next().name(), hiddenMembers)
                    : Component.translatable("shop.academycraft.hidden_rank", hiddenRank, rank().next().name());
            g.drawString(font, foot, left + PAD, fy, DIM, false);
        }
        // Bottom bar: selection + total.
        g.hLine(left + PAD, left + w - PAD, top + h - BAR_H - 1, BORDER);
        int sy = top + h - BAR_H + 4;
        Component selName = null;
        long total = 0;
        if (selling && selItem != null) {
            ItemStack s = new ItemStack(selItem);
            selName = s.getHoverName();
            total = (long) ShopCatalog.sellPrice(shop, s) * Math.min(qty, maxQty());
        } else if (!selling && selected() != null) {
            selName = selected().stack().getHoverName();
            total = (long) selected().price() * qty + Math.max(0, fee);
        }
        if (selName == null) {
            g.drawString(font, Component.translatable("shop.academycraft.select_hint"), left + PAD, sy, DIM, false);
        } else {
            g.drawString(font, selName, left + PAD, sy, TEXT, false);
            Component tot = Component.translatable(selling ? "shop.academycraft.total_get" : isApp() ? "shop.academycraft.total_fee"
                    : "shop.academycraft.total", total, Math.max(0, fee));
            g.drawString(font, tot, left + w - PAD - font.width(tot), sy, selling || cr >= total ? OK : BAD, false);
        }
        if (!hovered.isEmpty()) {
            g.renderTooltip(font, hovered, mouseX, mouseY);
        } else if (hoveredText != null) {
            g.renderTooltip(font, hoveredText, mouseX, mouseY);
        }
    }

    private void updateActionButton(long cr, int fee) {
        if (actionButton == null) {
            return;
        }
        if (selling) {
            actionButton.setMessage(Component.translatable("shop.academycraft.do_sell"));
            actionButton.active = selItem != null && sellable().containsKey(selItem);
            return;
        }
        actionButton.setMessage(Component.translatable(isApp() ? "shop.academycraft.do_order" : "shop.academycraft.do_buy"));
        ShopCatalog.Entry e = selected();
        actionButton.active = e != null && view.contains(e) && fee >= 0 && cr >= (long) e.price() * qty + Math.max(0, fee);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(left, top, left + w, top + h, BG);
        g.renderOutline(left, top, w, h, BORDER);
    }

    private static boolean inside(double mx, double my, int x, int y, int ww, int hh) {
        return mx >= x && mx < x + ww && my >= y && my < y + hh;
    }

    private void drawTab(GuiGraphics g, Component label, int x, int y, boolean active, int mx, int my) {
        int tw = 48;
        boolean hover = inside(mx, my, x, y, tw, 14);
        g.fill(x, y, x + tw, y + 14, active ? 0x604FA3C7 : hover ? 0x304FA3C7 : 0x20000000);
        g.renderOutline(x, y, tw, 14, active ? BORDER : 0xFF35505E);
        g.drawCenteredString(font, label, x + tw / 2, y + 3, active ? TITLE : TEXT);
    }

    // ---- input -------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        int ty = top + PAD + 12;
        if (canSell() && my >= ty && my < ty + 14) {
            if (mx >= left + PAD && mx < left + PAD + 48 && selling) {
                switchTab(false);
                return true;
            }
            if (mx >= left + PAD + 52 && mx < left + PAD + 100 && !selling) {
                switchTab(true);
                return true;
            }
        }
        int cy = ty + 18;
        if (!selling && my >= cy && my < cy + 18) {
            int k = (int) ((mx - (left + PAD)) / 20);
            if (mx >= left + PAD && k >= 0 && k <= cats.size()) {
                category = k == 0 ? null : cats.get(k - 1);
                scroll = 0;
                click();
                return true;
            }
        }
        if (mx >= left + PAD && mx < left + w - PAD && my >= listTop() && my < listBottom()) {
            int index = (int) ((my - listTop() + scroll) / ROW_H);
            if (!selling && index < view.size()) {
                int idx = view.get(index).index();
                if (idx != selEntry) {
                    selEntry = idx;
                    setQty(1);
                }
                click();
                return true;
            }
            if (selling) {
                List<Item> items = new ArrayList<>(sellable().keySet());
                if (index < items.size()) {
                    if (items.get(index) != selItem) {
                        selItem = items.get(index);
                        setQty(1);
                    }
                    click();
                    return true;
                }
            }
        }
        return false;
    }

    private void switchTab(boolean sell) {
        selling = sell;
        scroll = 0;
        selEntry = -1;
        selItem = null;
        search.visible = !sell;
        search.setFocused(false);
        setQty(1);
        click();
    }

    private void act() {
        if (selling) {
            if (selItem != null) {
                send(ServerboundShopActionPayload.SELL, BuiltInRegistries.ITEM.getId(selItem), Math.min(qty, maxQty()));
                setQty(1);
            }
            return;
        }
        ShopCatalog.Entry e = selected();
        if (e != null) {
            send(ServerboundShopActionPayload.BUY, e.index(), qty);
        }
    }

    private void send(int action, int index, int amount) {
        PacketDistributor.sendToServer(new ServerboundShopActionPayload(action, source, entityId, pos, shop.ordinal(), index, amount));
    }

    private void click() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Mth.clamp(scroll - (int) (sy * ROW_H), 0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        // Typing in a box must not trigger other keybinds (e.g. the inventory key closing nothing / the terminal key).
        if ((search.isFocused() || qtyBox.isFocused()) && key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER && qtyBox.isFocused()) {
                act();
                return true;
            }
            return super.keyPressed(key, scan, mods) || true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void tick() {
        super.tick();
        scroll = Mth.clamp(scroll, 0, maxScroll());
        if (selling && selItem != null && !sellable().containsKey(selItem)) {
            selItem = null; // sold out
        }
        // Walked away from the counter / machine: close.
        double maxSq = 8 * 8;
        if (source == ShopService.SOURCE_CLERK) {
            var e = minecraft.level.getEntity(entityId);
            if (e == null || e.distanceToSqr(minecraft.player) > maxSq) {
                minecraft.setScreen(null);
            }
        } else if (source == ShopService.SOURCE_VENDING && minecraft.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > maxSq) {
            minecraft.setScreen(null);
        }
    }
}
