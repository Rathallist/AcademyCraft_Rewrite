package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.block.entity.FabricatorBlockEntity;
import org.academycraft.academycraft.block.menu.FabricatorMenu;
import org.academycraft.academycraft.network.ClientboundNearbyNodesPayload;
import org.academycraft.academycraft.network.ServerboundFabricatePayload;
import org.academycraft.academycraft.network.ServerboundReceiverConnectPayload;
import org.academycraft.academycraft.network.ServerboundReceiverDisconnectPayload;
import org.academycraft.academycraft.network.ServerboundRequestNearbyNodesPayload;
import org.academycraft.academycraft.recipe.FabricatorRecipe;
import org.academycraft.academycraft.recipe.ModRecipes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fabricator screen, in the mod's TechUI style (same frame, Wireless tab and side energy graph as the
 * other machines). Top: your learned schematics as a grid of result icons -- click one to select it;
 * below it, what it needs (have/need, counting the machine's storage + your inventory), its energy
 * cost and the Manufacture button. Bottom: the machine's 18 storage slots and the battery slot.
 */
public class FabricatorScreen extends AbstractContainerScreen<FabricatorMenu> {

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

    // Layout (new machine -- tune freely).
    private static final int LIST_X = 8, LIST_Y = 8, LIST_COLS = 6, LIST_ROWS = 1;
    private static final int NEEDS_X = 8, NEEDS_Y = 42;
    private static final int BUTTON_X = 116, BUTTON_Y = 28, BUTTON_W = 30, BUTTON_H = 12;
    private static final int BAR_X = 116, BAR_Y = 48, BAR_W = 30, BAR_H = 6;

    private static final int TAB_X = -24, TAB_Y = 2, TAB_SIZE = 16;
    private static final int OVERLAY_X = 4, OVERLAY_Y = 2, OVERLAY_WIDTH = 168, OVERLAY_HEIGHT = 185;
    private static final int POLL_INTERVAL_TICKS = 40;
    private static final int LINE = 0xFFFFFFFF;
    private static final int ENERGY_COLOR = 0xFF25C4FF;
    private static final int SLOT_BORDER = 0xAAFFFFFF, SLOT_FILL = 0x66000000;
    private static final int INFO_PANEL_WIDTH = 90, INFO_PANEL_GAP = 8, INFO_PANEL_HEIGHT = 104;
    private static final int GRAPH_Y = -18;

    private final BlockPos pos;
    private Page page = Page.MACHINE;
    private final WirelessPageWidget wireless = new WirelessPageWidget(ICON_TONODE, false);
    private boolean linked;
    private BlockPos linkedNodePos;
    private int pollTicker;
    private ResourceLocation selectedId;

    public FabricatorScreen(FabricatorMenu menu, Inventory playerInventory, Component title) {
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
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof FabricatorScreen screen && screen.pos.equals(payload.userPos())) {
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

    // ---- recipes ----

    private List<RecipeHolder<FabricatorRecipe>> learned() {
        if (minecraft == null || minecraft.level == null || minecraft.player == null) {
            return List.of();
        }
        var data = minecraft.player.getData(ModAttachments.SCHEMATIC_DATA);
        return minecraft.level.getRecipeManager().getAllRecipesFor(ModRecipes.FABRICATOR_TYPE.get()).stream()
                .filter(h -> data.isUnlocked(h.value().schematic()))
                .sorted(Comparator.comparing(h -> h.id().toString()))
                .toList();
    }

    private RecipeHolder<FabricatorRecipe> selected(List<RecipeHolder<FabricatorRecipe>> recipes) {
        return recipes.stream().filter(h -> h.id().equals(selectedId)).findFirst().orElse(null);
    }

    /** Per distinct ingredient: [shown item, have, need] -- "have" simulated exactly like the server. */
    private record Need(ItemStack shown, int have, int need) {
    }

    private List<Need> needs(FabricatorRecipe recipe) {
        List<ItemStack> sources = new ArrayList<>();
        for (int i = 0; i < FabricatorBlockEntity.STORAGE_SLOTS; i++) {
            sources.add(menu.getBlockEntity().getInventory().getStackInSlot(i));
        }
        sources.addAll(minecraft.player.getInventory().items);
        int[] taken = new int[sources.size()];
        Map<Ingredient, int[]> counts = new LinkedHashMap<>(); // ingredient -> [have, need]
        for (Ingredient ingredient : FabricatorBlockEntity.ingredientsOf(recipe)) {
            Ingredient key = counts.keySet().stream().filter(k -> sameIngredient(k, ingredient)).findFirst().orElse(ingredient);
            int[] c = counts.computeIfAbsent(key, k -> new int[2]);
            c[1]++;
            for (int i = 0; i < sources.size(); i++) {
                if (sources.get(i).getCount() - taken[i] > 0 && ingredient.test(sources.get(i))) {
                    taken[i]++;
                    c[0]++;
                    break;
                }
            }
        }
        List<Need> result = new ArrayList<>();
        counts.forEach((ingredient, c) -> {
            ItemStack[] items = ingredient.getItems();
            result.add(new Need(items.length > 0 ? items[0] : ItemStack.EMPTY, c[0], c[1]));
        });
        return result;
    }

    private static boolean sameIngredient(Ingredient a, Ingredient b) {
        ItemStack[] ia = a.getItems(), ib = b.getItems();
        return ia.length > 0 && ib.length > 0 && ItemStack.isSameItem(ia[0], ib[0]);
    }

    // ---- input ----

    private boolean isOverTab(double mouseX, double mouseY, int index) {
        int x = leftPos + TAB_X;
        int y = topPos + TAB_Y + index * (TAB_SIZE + 2);
        return mouseX >= x && mouseX <= x + TAB_SIZE && mouseY >= y && mouseY <= y + TAB_SIZE;
    }

    private boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= leftPos + x && mx < leftPos + x + w && my >= topPos + y && my < topPos + y + h;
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
                if (wireless.mouseClicked(mouseX, mouseY, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT,
                        (row, password) -> PacketDistributor.sendToServer(new ServerboundReceiverConnectPayload(pos, row.pos())),
                        () -> PacketDistributor.sendToServer(new ServerboundReceiverDisconnectPayload(pos)),
                        row -> "")) {
                    return true;
                }
            } else {
                List<RecipeHolder<FabricatorRecipe>> recipes = learned();
                for (int i = 0; i < Math.min(recipes.size(), LIST_COLS * LIST_ROWS); i++) {
                    if (over(mouseX, mouseY, LIST_X + (i % LIST_COLS) * 18, LIST_Y + (i / LIST_COLS) * 18, 16, 16)) {
                        selectedId = recipes.get(i).id();
                        return true;
                    }
                }
                RecipeHolder<FabricatorRecipe> sel = selected(recipes);
                if (sel != null && over(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)) {
                    PacketDistributor.sendToServer(new ServerboundFabricatePayload(pos, sel.id()));
                    minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    // ---- rendering ----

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

    private void frame(GuiGraphics graphics, int x, int y, int border) {
        graphics.fill(leftPos + x - 1, topPos + y - 1, leftPos + x + 17, topPos + y + 17, SLOT_FILL);
        graphics.renderOutline(leftPos + x - 1, topPos + y - 1, 18, 18, border);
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
        for (int i = 0; i < FabricatorBlockEntity.STORAGE_SLOTS; i++) {
            frame(graphics, FabricatorMenu.STORAGE_X + (i % 9) * 18, FabricatorMenu.STORAGE_Y + (i / 9) * 18, SLOT_BORDER);
        }
        frame(graphics, FabricatorMenu.ENERGY_X, FabricatorMenu.ENERGY_Y, 0xAA25C4FF);
        frame(graphics, FabricatorMenu.OUTPUT_X, FabricatorMenu.OUTPUT_Y, 0xAAFFE070);
        // Job progress bar (+ what is being made, over the bar).
        int bx0 = leftPos + BAR_X, by0 = topPos + BAR_Y;
        graphics.fill(bx0, by0, bx0 + BAR_W, by0 + BAR_H, 0x88000000);
        if (menu.getTotal() > 0) {
            int filled = (int) (BAR_W * Math.min(1f, (float) menu.getProgress() / menu.getTotal()));
            graphics.fill(bx0, by0, bx0 + filled, by0 + BAR_H, 0xFF3FBF7A);
            ItemStack making = menu.getBlockEntity().getJobResult();
            if (!making.isEmpty()) {
                graphics.renderFakeItem(making, bx0 + 7, by0 - 17);
            }
        }
        graphics.renderOutline(bx0, by0, BAR_W, BAR_H, 0xAAFFFFFF);

        List<RecipeHolder<FabricatorRecipe>> recipes = learned();
        if (recipes.isEmpty()) {
            graphics.drawWordWrap(font, AcademyFont.of(Component.translatable("gui.academycraft.fabricator.none")),
                    leftPos + LIST_X, topPos + LIST_Y + 4, 100, 0xFF909090);
            return;
        }
        for (int i = 0; i < Math.min(recipes.size(), LIST_COLS * LIST_ROWS); i++) {
            int x = LIST_X + (i % LIST_COLS) * 18, y = LIST_Y + (i / LIST_COLS) * 18;
            boolean isSelected = recipes.get(i).id().equals(selectedId);
            frame(graphics, x, y, isSelected ? 0xFFFFE070 : SLOT_BORDER);
            graphics.renderItem(recipes.get(i).value().getResultItem(minecraft.level.registryAccess()), leftPos + x, topPos + y);
        }

        RecipeHolder<FabricatorRecipe> sel = selected(recipes);
        if (sel == null) {
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.fabricator.pick")),
                    leftPos + NEEDS_X, topPos + NEEDS_Y + 4, 0xFF909090, false);
            return;
        }
        List<Need> needs = needs(sel.value());
        boolean haveAll = needs.stream().allMatch(n -> n.have() >= n.need());
        int cost = FabricatorBlockEntity.energyCost(sel.value());
        boolean powered = menu.getEnergy() >= cost;
        for (int i = 0; i < needs.size(); i++) {
            Need n = needs.get(i);
            int x = leftPos + NEEDS_X + i * 18, y = topPos + NEEDS_Y;
            graphics.renderFakeItem(n.shown(), x, y);
            String count = n.have() + "/" + n.need();
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            graphics.pose().scale(0.5f, 0.5f, 1f);
            graphics.drawString(font, count, (x + 17 - font.width(count) / 2) * 2, (y + 12) * 2,
                    n.have() >= n.need() ? 0xFF80FF80 : 0xFFFF7070, true);
            graphics.pose().popPose();
        }
        boolean busy = menu.getTotal() > 0;
        boolean ready = haveAll && !busy;
        boolean hover = over(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
        int bx = leftPos + BUTTON_X, by = topPos + BUTTON_Y;
        graphics.fill(bx, by, bx + BUTTON_W, by + BUTTON_H, ready ? (hover ? 0xCC2A8FBF : 0xAA1E6E96) : 0x88404040);
        graphics.renderOutline(bx, by, BUTTON_W, BUTTON_H, ready ? 0xFF8FE0FF : 0xFF707070);
        Component label = AcademyFont.of(Component.translatable(busy ? "gui.academycraft.fabricator.working" : "gui.academycraft.fabricator.manufacture"));
        graphics.drawString(font, label, bx + (BUTTON_W - font.width(label)) / 2, by + 3, ready ? LINE : 0xFF9A9A9A, false);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.fabricator.cost", cost,
                sel.value().time() / 20)), leftPos + NEEDS_X, topPos + 29, powered ? 0xCCFFFFFF : 0xFFFF9050, false);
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
        int graphBottom = HistogramGraph.render(graphics, infoX + 3, topPos + GRAPH_Y,
                new HistogramGraph.Bar(menu.getEnergy() / FabricatorBlockEntity.MAX_ENERGY, ENERGY_COLOR));
        int legendY = topPos + GRAPH_Y + graphBottom + 6;
        graphics.fill(infoX + 2, legendY, infoX + 8, legendY + 6, ENERGY_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.imag_fusor.energy", (int) menu.getEnergy())),
                infoX + 12, legendY - 1, LINE, false);

        if (page == Page.MACHINE) {
            List<RecipeHolder<FabricatorRecipe>> recipes = learned();
            for (int i = 0; i < Math.min(recipes.size(), LIST_COLS * LIST_ROWS); i++) {
                if (over(mouseX, mouseY, LIST_X + (i % LIST_COLS) * 18, LIST_Y + (i / LIST_COLS) * 18, 16, 16)) {
                    graphics.renderComponentTooltip(font, List.of(
                            recipes.get(i).value().getResultItem(minecraft.level.registryAccess()).getHoverName(),
                            Component.translatable("gui.academycraft.fabricator.click_select").withStyle(ChatFormatting.GRAY)),
                            mouseX, mouseY);
                    return;
                }
            }
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
