package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ServerboundMarkTutorialOpenedPayload;
import org.academycraft.academycraft.terminal.TerminalAttachments;
import org.academycraft.academycraft.terminal.TerminalData;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Mirrors {@code cn.academy.client.gui.GuiTutorial} -- the MisakaCloud research browser opened
 * from the Data Terminal's third tile. Reads {@code TutorialInit.java}'s real tutorial
 * registrations (id, unlock condition, sidebar order) and the real English tutorial bodies under
 * {@code tutorials/en_us/*.md} (copied verbatim from the original's resources), so the sidebar
 * list, learned/unlearned split, and article text all match the source instead of being invented.
 *
 * <p><b>Deliberately not ported</b> (see the porting plan's Terminal UI-scope note for the same
 * kind of call on the launcher itself): the original's right-hand 3D item/recipe preview panes
 * ({@code showWindow}/{@code ViewGroup}) and inline markdown image embeds ({@code
 * ![Skill Tree](academy:...)}) -- most of the machines those previews would show
 * (Phase/Solar/Wind Generator, Imag Fusor, Ability Developer) aren't ported yet, so a preview pane
 * would have nothing real to draw for the entries that need it most. Selecting a tutorial instead
 * shows its title, brief, and (for unlocked entries) the full body as wrapped plain text. Per-item
 * unlock tracking ({@code Conditions.itemObtained}) also isn't ported -- this port has no
 * "has the player ever picked up this item" stat yet, so the eight item-gated tutorials always
 * render locked (dim, brief-only) rather than silently faking an unlock.
 *
 * <p><b>Update 2026-11-11 (user feedback):</b> unlocks are now real -- see
 * {@code terminal.CloudUnlocks} (server-tracked, synced), the sidebar scrolls with the mouse wheel,
 * and a {@code ![craft](namespace:item)} line in a page renders that item's recipe (crafting table,
 * Fabricator, Metal Former or Imag Fusor) inline.
 */
public class TerminalCloudScreen extends Screen {

    private static final ResourceLocation CUBE = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/data_terminal/cloud/cube.png");
    private static final ResourceLocation RING = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/data_terminal/cloud/ring.png");

    // Real proportions of cube.png's circular cutout, re-measured 2026-11-14 by scanning the hole's transparent
    // run row by row (899x548): widest run 171 px at y~258, centered on x=447.5 -> center (49.78%, 47.1%),
    // diameter 19.0% of width. (The old 17.1% guess + a x1.3 ring made the ring bigger than the hole.)
    private static final float CUBE_HOLE_CX_FRAC = 0.4978f;
    private static final float CUBE_HOLE_CY_FRAC = 0.471f;
    private static final float CUBE_HOLE_DIAM_FRAC = 0.190f;
    /** ring.png (149 px): opaque ring spans x 8..139, y 10..141 -> outer diameter 133 px, visual center (73.5, 75.5). */
    private static final float RING_OUTER_FRAC = 133f / 149f, RING_CX_FRAC = 73.5f / 149f, RING_CY_FRAC = 75.5f / 149f;
    /** Ring outer edge as a fraction of the hole: leaves the thin dark gap of the real logo. */
    private static final float RING_IN_HOLE = 0.84f;

    private static final int LINE = 0xFFFFFFFF;
    private static final int DIM = 0x88FFFFFF;

    // TutorialInit.java's real registration order, split the same way TutorialRegistry.groupByLearned
    // + GuiTutorial._build does: unconditional ("always learned") entries first, then item-gated
    // ("unlearned" until obtained) entries -- both in their original registration order.
    private static final String[] LEARNED_IDS = {"welcome", "ability_basis", "misc", "develop_ability", "wireless_network"};
    // Gated pages: the ids (and order) of CloudUnlocks.CONDITIONS -- unlocked ones listed first.

    private static final int CRAFT_ROW_HEIGHT = 66;
    private static final Pattern CRAFT_DIRECTIVE = Pattern.compile("^!\\[craft]\\(([a-z0-9_.-]+:[a-z0-9_/.-]+)\\)$");

    private static final float RING_FADE_START = 0.1f, RING_FADE_DUR = 0.3f;
    private static final float RING_SLIDE_START = 0.7f, RING_SLIDE_DUR = 0.4f;
    private static final float TAGLINE_FADE_START = 0.65f, TAGLINE_FADE_DUR = 0.3f;
    private static final float TITLE_FADE_START = 1.3f, TITLE_FADE_DUR = 0.3f;
    private static final float CUBE_FADE_START = 1.75f, CUBE_FADE_DUR = 0.3f;
    private static final float LIST_APPEAR_AT = 2.4f;

    private static final Pattern INLINE_DIRECTIVE = Pattern.compile("!\\[[^\\]]*](\\([^)]*\\))?");

    private record TutorialEntry(String id, Component title, boolean learned) {
    }

    private record ParsedContent(String title, String brief, List<ContentLine> content) {
    }

    private record ContentLine(String text, boolean header, ResourceLocation craft) {
    }

    /** One rendered content row: a text line (10px) or an inline recipe (CRAFT_ROW_HEIGHT). */
    private record Row(FormattedCharSequence text, ResourceLocation craft) {
        int height() {
            return craft != null ? CRAFT_ROW_HEIGHT : 10;
        }
    }

    private final List<TutorialEntry> entries = new ArrayList<>();
    private final Map<String, ParsedContent> contentCache = new HashMap<>();
    private final Screen parent;
    private final boolean firstOpen;
    private final long openTimeNanos;

    private String selectedId;
    private List<Row> wrappedContent = List.of();
    private int contentScroll;
    private int sidebarScroll;
    private int sidebarX, sidebarY, sidebarWidth, sidebarHeight;
    private int rightAreaX, rightAreaWidth;
    private int contentViewportHeight = 1;

    public TerminalCloudScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.cloud.title"));
        this.parent = parent;
        // Screen.minecraft is null until init(Minecraft, w, h) runs -- this constructor executes
        // before that, so it must go through Minecraft.getInstance() instead of the inherited field.
        TerminalData data = net.minecraft.client.Minecraft.getInstance().player.getData(TerminalAttachments.TERMINAL_DATA);
        this.firstOpen = !data.isTutorialOpened();
        if (firstOpen) {
            PacketDistributor.sendToServer(new ServerboundMarkTutorialOpenedPayload());
        }
        this.openTimeNanos = System.nanoTime();
    }

    @Override
    protected void init() {
        entries.clear();
        for (String id : LEARNED_IDS) {
            entries.add(new TutorialEntry(id, AcademyFont.of(Component.translatable("gui.academycraft.terminal.cloud.tutorial." + id)), true));
        }
        var unlocks = minecraft.player.getData(TerminalAttachments.CLOUD_UNLOCKS);
        for (boolean wantUnlocked : new boolean[]{true, false}) {
            for (String id : org.academycraft.academycraft.terminal.CloudUnlocks.CONDITIONS.keySet()) {
                if (unlocks.isUnlocked(id) == wantUnlocked) {
                    entries.add(new TutorialEntry(id, AcademyFont.of(Component.translatable("gui.academycraft.terminal.cloud.tutorial." + id)), wantUnlocked));
                }
            }
        }

        sidebarX = 20;
        sidebarY = 20;
        sidebarWidth = 150;
        // Fit the screen; the rows scroll with the mouse wheel when they don't fit.
        sidebarHeight = Math.min(entries.size() * 16 + 12, height - 40);
        sidebarScroll = Mth.clamp(sidebarScroll, 0, maxSidebarScroll());

        rightAreaX = sidebarX + sidebarWidth + 30;
        rightAreaWidth = width - rightAreaX - 20;

        if (selectedId != null) {
            rewrapContent();
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Skips the real blur post-process -- see {@code TerminalScreen}'s override for why. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
    }

    private float elapsed() {
        return (System.nanoTime() - openTimeNanos) / 1_000_000_000f;
    }

    private static float fadeAlpha(float t, float start, float dur) {
        return Mth.clamp((t - start) / dur, 0f, 1f);
    }

    private boolean listInteractive() {
        return !firstOpen || elapsed() > LIST_APPEAR_AT;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        float t = elapsed();
        float ringA = firstOpen ? fadeAlpha(t, RING_FADE_START, RING_FADE_DUR) : 1f;
        float taglineA = firstOpen ? fadeAlpha(t, TAGLINE_FADE_START, TAGLINE_FADE_DUR) : 1f;
        float titleA = firstOpen ? fadeAlpha(t, TITLE_FADE_START, TITLE_FADE_DUR) : 1f;
        float cubeA = firstOpen ? fadeAlpha(t, CUBE_FADE_START, CUBE_FADE_DUR) : 1f;
        float ringSlide = firstOpen ? fadeAlpha(t, RING_SLIDE_START, RING_SLIDE_DUR) : 1f;
        int ringYOffset = (int) Mth.lerp(ringSlide, 24f, 0f);

        drawSidebarPanel(graphics, cubeA);
        if (listInteractive()) {
            drawSidebarRows(graphics, mouseX, mouseY);
        }

        int centerX = rightAreaX + rightAreaWidth / 2;
        if (selectedId == null) {
            drawLanding(graphics, centerX, cubeA, ringA, ringYOffset, titleA, taglineA);
        } else {
            drawTutorial(graphics, centerX);
        }
    }

    private void drawSidebarPanel(GuiGraphics graphics, float alpha) {
        int fillAlpha = (int) (0x80 * alpha);
        int lineAlpha = (int) (0xFF * alpha);
        graphics.fill(sidebarX, sidebarY, sidebarX + sidebarWidth, sidebarY + sidebarHeight, (fillAlpha << 24) | 0x000000);
        graphics.renderOutline(sidebarX, sidebarY, sidebarWidth, sidebarHeight, (lineAlpha << 24) | 0xFFFFFF);
    }

    private int maxSidebarScroll() {
        return Math.max(0, entries.size() * 16 + 12 - sidebarHeight);
    }

    private void drawSidebarRows(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.enableScissor(sidebarX + 1, sidebarY + 1, sidebarX + sidebarWidth - 1, sidebarY + sidebarHeight - 1);
        int y = sidebarY + 6 - sidebarScroll;
        for (TutorialEntry entry : entries) {
            boolean hovered = mouseX >= sidebarX && mouseX <= sidebarX + sidebarWidth && mouseY >= y && mouseY < y + 16
                    && mouseY >= sidebarY && mouseY < sidebarY + sidebarHeight;
            boolean selected = entry.id().equals(selectedId);
            if (selected) {
                graphics.fill(sidebarX + 2, y, sidebarX + sidebarWidth - 2, y + 15, 0x40FFFFFF);
            }
            int color = entry.learned() ? LINE : (hovered ? 0xCCFFFFFF : DIM);
            graphics.drawString(font, entry.title(), sidebarX + 8, y + 4, color, false);
            y += 16;
        }
        graphics.disableScissor();
        if (maxSidebarScroll() > 0) {
            // Thin scroll indicator on the panel's right edge.
            int track = sidebarHeight - 4;
            int thumb = Math.max(10, track * sidebarHeight / (entries.size() * 16 + 12));
            int ty = sidebarY + 2 + (track - thumb) * sidebarScroll / maxSidebarScroll();
            graphics.fill(sidebarX + sidebarWidth - 3, ty, sidebarX + sidebarWidth - 1, ty + thumb, 0x88FFFFFF);
        }
    }

    private void drawLanding(GuiGraphics graphics, int centerX, float cubeA, float ringA, int ringYOffset, float titleA, float taglineA) {
        int cubeWidth = Math.min(rightAreaWidth - 20, 210);
        int cubeHeight = (int) (cubeWidth * 548f / 899f);
        int cubeX = centerX - cubeWidth / 2;
        int cubeY = sidebarY + 10;

        if (cubeA > 0f) {
            drawBlitAlpha(graphics, CUBE, cubeX, cubeY, cubeWidth, cubeHeight, 899, 548, cubeA);
        }

        if (ringA > 0f) {
            int ringSize = Math.round(cubeWidth * CUBE_HOLE_DIAM_FRAC * RING_IN_HOLE / RING_OUTER_FRAC);
            float ringCx = cubeX + cubeWidth * CUBE_HOLE_CX_FRAC;
            float ringCy = cubeY + cubeHeight * CUBE_HOLE_CY_FRAC + ringYOffset;
            drawBlitAlpha(graphics, RING, Math.round(ringCx - ringSize * RING_CX_FRAC), Math.round(ringCy - ringSize * RING_CY_FRAC),
                    ringSize, ringSize, 149, 149, ringA);
        }

        int wordmarkY = cubeY + cubeHeight + 14;
        if (titleA > 0f) {
            AcademyFont.drawScaledCentered(graphics, font, Component.translatable("gui.academycraft.terminal.cloud.wordmark"),
                    centerX, wordmarkY, withAlpha(LINE, titleA), 2.2f);
        }

        int dividerY = wordmarkY + 26;
        if (taglineA > 0f) {
            Component tagline = AcademyFont.of(Component.translatable("gui.academycraft.terminal.cloud.tagline"));
            // The divider stops just short of the tagline's real width (was a fixed +-40 px, narrower than the text).
            int gap = font.width(tagline) / 2 + 6;
            int dividerHalf = (int) (rightAreaWidth * 0.32f * taglineA);
            if (dividerHalf > gap) {
                int lineColor = withAlpha(LINE, taglineA);
                graphics.hLine(centerX - dividerHalf, centerX - gap, dividerY, lineColor);
                graphics.hLine(centerX + gap, centerX + dividerHalf, dividerY, lineColor);
            }
            graphics.drawCenteredString(font, tagline, centerX, dividerY - 4, withAlpha(DIM, taglineA));
        }

        if (titleA > 0f) {
            AcademyFont.drawScaledCentered(graphics, font, Component.translatable("gui.academycraft.terminal.cloud.subtitle"),
                    centerX, dividerY + 14, withAlpha(LINE, titleA), 1.6f);
        }
    }

    private void drawTutorial(GuiGraphics graphics, int centerX) {
        TutorialEntry entry = entries.stream().filter(e -> e.id().equals(selectedId)).findFirst().orElse(null);
        if (entry == null) {
            return;
        }
        ParsedContent parsed = contentCache.get(selectedId);
        if (parsed == null) {
            return;
        }

        int x = rightAreaX;
        int y = sidebarY + 6;
        AcademyFont.drawScaled(graphics, font, Component.literal(parsed.title()), x, y, LINE, 1.4f);
        y += 20;

        if (!parsed.brief().isBlank()) {
            List<FormattedCharSequence> briefLines = font.split(AcademyFont.of(Component.literal(parsed.brief())), rightAreaWidth);
            for (FormattedCharSequence line : briefLines) {
                graphics.drawString(font, line, x, y, DIM, false);
                y += 10;
            }
            y += 4;
        }

        if (!entry.learned()) {
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.terminal.cloud.locked")), x, y, 0xFF808080, false);
            return;
        }

        graphics.hLine(x, x + rightAreaWidth, y, DIM);
        y += 6;

        int viewportTop = y;
        int viewportBottom = height - 20;
        contentViewportHeight = Math.max(1, viewportBottom - viewportTop);
        graphics.enableScissor(x, viewportTop, x + rightAreaWidth, viewportBottom);
        int cy = viewportTop - contentScroll;
        for (Row row : wrappedContent) {
            if (cy + row.height() >= viewportTop && cy <= viewportBottom) {
                if (row.craft() != null) {
                    drawCraft(graphics, row.craft(), x, cy);
                } else {
                    graphics.drawString(font, row.text(), x, cy, 0xCCFFFFFF, false);
                }
            }
            cy += row.height();
        }
        graphics.disableScissor();
    }

    private void rewrapContent() {
        ParsedContent parsed = contentCache.computeIfAbsent(selectedId, this::loadTutorial);
        wrappedContent = new ArrayList<>();
        for (ContentLine line : parsed.content()) {
            if (line.craft() != null) {
                wrappedContent.add(new Row(null, line.craft()));
                continue;
            }
            if (line.text().isBlank()) {
                wrappedContent.add(new Row(FormattedCharSequence.EMPTY, null));
                continue;
            }
            Component styled = line.header()
                    ? AcademyFont.bold(Component.literal(line.text()))
                    : AcademyFont.of(Component.literal(line.text()));
            for (FormattedCharSequence seq : font.split(styled, rightAreaWidth)) {
                wrappedContent.add(new Row(seq, null));
            }
        }
        contentScroll = 0;
    }

    private ParsedContent loadTutorial(String id) {
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tutorials/en_us/" + id + ".md");
        String raw;
        try (InputStream stream = minecraft.getResourceManager().getResourceOrThrow(location).open()) {
            raw = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new ParsedContent("Unknown", "", List.of());
        }

        int i1 = raw.indexOf("![title]");
        int i2 = raw.indexOf("![brief]");
        int i3 = raw.indexOf("![content]");
        if (i1 < 0 || i2 < 0 || i3 < 0 || !(i1 < i2 && i2 < i3)) {
            return new ParsedContent("Unknown", "", List.of());
        }

        String title = raw.substring(i1 + 8, i2).trim();
        String brief = clean(raw.substring(i2 + 8, i3).trim());
        String contentRaw = raw.substring(i3 + 10).trim();

        List<ContentLine> lines = new ArrayList<>();
        for (String rawLine : contentRaw.split("\n")) {
            String trimmed = rawLine.trim();
            var craft = CRAFT_DIRECTIVE.matcher(trimmed);
            if (craft.matches()) {
                lines.add(new ContentLine("", false, ResourceLocation.parse(craft.group(1))));
                continue;
            }
            boolean header = trimmed.startsWith("#");
            String cleaned = clean(header ? trimmed.replaceFirst("^#+\\s*", "") : trimmed);
            lines.add(new ContentLine(cleaned, header, null));
        }
        return new ParsedContent(title, brief, lines);
    }

    /** Strips the original's inline directive syntax (image embeds, key-hint chips) and bold markers -- see the class doc for what's deferred and why. */
    private static String clean(String text) {
        return INLINE_DIRECTIVE.matcher(text).replaceAll("").replace("__", "").trim();
    }

    // ---- inline recipes ----

    /** Draws how {@code itemId} is made: the station's name, the ingredient layout and the result. */
    private void drawCraft(GuiGraphics graphics, ResourceLocation itemId, int x, int y) {
        net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(itemId);
        var registries = minecraft.level.registryAccess();
        net.minecraft.world.item.crafting.RecipeHolder<?> found = null;
        for (var holder : minecraft.level.getRecipeManager().getRecipes()) {
            ItemStack out = holder.value().getResultItem(registries);
            if (!out.isEmpty() && out.is(item)) {
                found = holder;
                break;
            }
        }
        if (found == null) {
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.terminal.cloud.no_recipe",
                    item.getDescription())), x, y + 4, DIM, false);
            return;
        }
        var recipe = found.value();
        var type = recipe.getType();
        String station = type == net.minecraft.world.item.crafting.RecipeType.CRAFTING ? "crafting"
                : type == org.academycraft.academycraft.recipe.ModRecipes.FABRICATOR_TYPE.get() ? "fabricator"
                : type == org.academycraft.academycraft.recipe.ModRecipes.METAL_FORMER_TYPE.get() ? "metal_former"
                : type == org.academycraft.academycraft.recipe.ModRecipes.IMAG_FUSOR_TYPE.get() ? "imag_fusor" : "other";
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.terminal.cloud.station." + station,
                item.getDescription())), x, y, 0xFFE0C060, false);
        int gy = y + 10;

        int w, h;
        net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> ingredients = recipe.getIngredients();
        if (recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped) {
            w = shaped.getWidth();
            h = shaped.getHeight();
        } else if (recipe instanceof org.academycraft.academycraft.recipe.FabricatorRecipe fab) {
            w = fab.pattern().width();
            h = fab.pattern().height();
        } else {
            w = Math.min(3, ingredients.size());
            h = (ingredients.size() + 2) / 3;
        }
        long tick = System.currentTimeMillis() / 1000;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int cx = x + col * 18, cy = gy + row * 18;
                graphics.fill(cx, cy, cx + 17, cy + 17, 0x66000000);
                graphics.renderOutline(cx, cy, 17, 17, 0x44FFFFFF);
                int index = col + row * w;
                if (col < w && row < h && index < ingredients.size()) {
                    ItemStack[] options = ingredients.get(index).getItems();
                    if (options.length > 0) {
                        graphics.renderFakeItem(options[(int) (tick % options.length)], cx, cy);
                    }
                }
            }
        }
        int rx = x + 3 * 18 + 16;
        graphics.drawString(font, "\u2192", rx - 12, gy + 22, LINE, false);
        ItemStack result = recipe.getResultItem(registries);
        graphics.renderFakeItem(result, rx, gy + 18);
        graphics.renderItemDecorations(font, result, rx, gy + 18);
    }

    private void selectTutorial(String id) {
        if (id.equals(selectedId)) {
            return;
        }
        selectedId = id;
        rewrapContent();
    }

    private static int withAlpha(int color, float alpha) {
        int a = (int) (((color >>> 24) & 0xFF) * alpha);
        return (a << 24) | (color & 0xFFFFFF);
    }

    /** Same blend-state-before-every-blit lesson as the other three screens' translucent icons -- one shared enableBlend() at the top of render() isn't enough since intervening drawString/fill calls reset it. */
    private static void drawBlitAlpha(GuiGraphics graphics, ResourceLocation texture, int x, int y, int w, int h, int nativeW, int nativeH, float alpha) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        graphics.setColor(1f, 1f, 1f, alpha);
        graphics.blit(texture, x, y, w, h, 0, 0, nativeW, nativeH, nativeW, nativeH);
        graphics.setColor(1f, 1f, 1f, 1f);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && listInteractive() && mouseX >= sidebarX && mouseX <= sidebarX + sidebarWidth
                && mouseY >= sidebarY && mouseY < sidebarY + sidebarHeight) {
            int index = (int) ((mouseY + sidebarScroll - (sidebarY + 6)) / 16);
            if (index >= 0 && index < entries.size()) {
                selectTutorial(entries.get(index).id());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= sidebarX && mouseX <= sidebarX + sidebarWidth && mouseY >= sidebarY && mouseY <= sidebarY + sidebarHeight) {
            sidebarScroll = Mth.clamp(sidebarScroll - (int) (scrollY * 16), 0, maxSidebarScroll());
            return true;
        }
        if (selectedId != null) {
            int contentHeight = wrappedContent.stream().mapToInt(Row::height).sum();
            int maxScroll = Math.max(0, contentHeight - contentViewportHeight);
            contentScroll = Mth.clamp(contentScroll - (int) (scrollY * 12), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
