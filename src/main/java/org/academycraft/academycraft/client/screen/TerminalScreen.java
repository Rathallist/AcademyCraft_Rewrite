package org.academycraft.academycraft.client.screen;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.FreqTransmitterController;
import org.academycraft.academycraft.terminal.TerminalAttachments;
import org.academycraft.academycraft.terminal.TerminalData;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mirrors {@code cn.academy.client.auxgui.TerminalUI} — a floating "phone" launcher showing the
 * installed apps as a tile grid, tilting slightly toward the cursor. Rendered as a translucent
 * card centered in the upper part of the screen (matching {@code data_field(good).png} — a
 * held-up "phone display" reveal, not a small corner popup) using {@link GuiGraphics}'
 * {@link com.mojang.blaze3d.vertex.PoseStack} rotation (an orthographic skew) in place of the
 * original's {@code GL11}/{@code gluPerspective} camera — that pipeline doesn't exist in modern
 * Minecraft (see the porting plan's Terminal UI-scope note). Thin white-outline line-art, same
 * style as Matrix/Node/Metal Former: {@code back.png}/{@code app_back*.png} turned out to be
 * translucent alpha-blend masks like {@code ui_matrix.png} etc (flat grey rectangles at normal
 * opacity, confirmed by inspecting the pixels directly) — not usable as literal drop-in panels,
 * same lesson as the other three screens. {@code logo.png} is a real icon and is used directly.
 * The card's fill is drawn taller than its content (matching the reference's elongated "phone
 * screen" silhouette) rather than shrink-wrapped to the header+tiles.
 */
public class TerminalScreen extends Screen {

    static final ResourceLocation LOGO =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/data_terminal/logo.png");

    private static final int LINE = 0xFFFFFFFF;
    private static final int DIM = 0xAAFFFFFF;
    private static final int PANEL_FILL = 0x80000000;

    // TILE_SIZE is the tile's outlined box; ICON_SIZE is the art drawn inside it -- kept as two
    // separate constants so the icon can be sized independently of the box around it.
    private static final int TILE_SIZE = 18;
    private static final int ICON_SIZE = 18;
    private static final int TILE_GAP = 10;
    // Tiles wrap after this many per row (the app-installer economy can now push the count past
    // the original fixed 3-tile row -- Tutorial/Settings/About plus any installed app_* tiles).
    private static final int TILE_COLS = 3;
    private static final int ROW_GAP = 6;
    // Two text lines ("DATA"/"TERMINAL") plus the username/app-count stat block on the same row --
    // see data_field(good).png: the header isn't the single line it used to be.
    private static final int HEADER_H = 28;
    private static final int LABEL_H = 10;
    private static final int PADDING = 8;
    private static final int STAT_GAP = 24;
    // Scales the header/username/app-count text -- the panel's overall footprint is still driven
    // by TILE_SIZE/TILE_GAP/PADDING/STAT_GAP below, not by this.
    private static final float TEXT_SCALE = 0.7f;
    // Tile name labels get their own (smaller) scale: at TEXT_SCALE (0.7) many app names (e.g.
    // "Freq. Transmitter") render wider than the TILE_SIZE+TILE_GAP column pitch, overlapping the
    // neighboring tile's label since each is centered independently with no collision check.
    private static final float TILE_LABEL_SCALE = 0.45f;
    // The reference card is a tall "phone screen" silhouette that extends below the tiles -- this
    // pads the fill (and the click-through hit box) past the actual content instead of
    // shrink-wrapping the panel to it. Sized as a height fraction (not a fixed pixel count) so it
    // scales with GUI size instead of reaching progressively further down the screen at low scale.
    private static final float EXTRA_BOTTOM_FRACTION = 0.40f;
    private static final float PANEL_TOP_FRACTION = 0.08f;

    // TerminalUI.java's real tilt (GL11.glRotated calls, lines 177-179): a fixed resting angle
    // (-18 deg yaw / +7 deg pitch) plus a small range driven by mouse position across the WHOLE
    // captured mouse space (not gated to hovering a sub-box), plus a slow idle sine wiggle on yaw.
    // Not literally ported (this port doesn't do OS mouse capture, and the PoseStack skew here
    // isn't the original's gluPerspective camera -- see the class doc), but the shape is kept:
    // always-tilted resting pose, continuous whole-screen reactivity, gentle idle motion.
    static final float BASE_YAW = -8f, BASE_PITCH = 4f;
    static final float DYNAMIC_YAW = 6f, DYNAMIC_PITCH = 4f;
    static final float IDLE_WIGGLE = 1.5f;

    /**
     * The launcher's last panel rect + tilt, so app screens (TerminalAppScreen) open as a "page" of the same
     * phone: same place, same size, same tilt continuing smoothly (user request).
     */
    static int lastPanelX = 288, lastPanelY = 55, lastPanelWidth = 100, lastPanelHeight = 160;
    static float lastRotX = BASE_PITCH, lastRotY = BASE_YAW;

    /** {@code badge}: draw a red notification dot on the tile (e.g. Contract: a mission is ready to claim). */
    private record App(Component name, ResourceLocation icon, int iconNativeSize, Runnable open, java.util.function.BooleanSupplier badge) {
        App(Component name, ResourceLocation icon, int iconNativeSize, Runnable open) {
            this(name, icon, iconNativeSize, open, () -> false);
        }
    }

    private final List<App> apps = new ArrayList<>();

    private float rotX, rotY;
    private long lastFrameNanos;
    private int panelX, panelY, panelWidth, panelHeight;
    private int tilesTop;
    private int tilesLeftMargin;

    public TerminalScreen() {
        super(Component.translatable("gui.academycraft.terminal.title"));
    }

    private static ResourceLocation appIcon(String app) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/apps/" + app + "/icon.png");
    }

    /** Mirrors {@code AppTutorial.getIcon()}'s random 20/10/70 split across the three MisakaCloud tile art variants. */
    private static ResourceLocation randomTutorialIcon() {
        float rand = ThreadLocalRandom.current().nextFloat();
        String variant = rand < 0.2f ? "0" : rand < 0.3f ? "1" : "2";
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/apps/tutorial/icon_" + variant + ".png");
    }

    @Override
    protected void init() {
        apps.clear();
        // Native sizes matter here: blit()'s scaling overload needs the SOURCE file's real pixel
        // dimensions, not the draw target's -- passing the wrong one silently crops instead of
        // scaling (a texture-width/height mismatch, same bug class as the mode-icon issue below).
        ResourceLocation tutorialIcon = randomTutorialIcon();
        int tutorialIconNativeSize = tutorialIcon.getPath().endsWith("icon_2.png") ? 100 : 110;
        apps.add(new App(Component.translatable("gui.academycraft.terminal.app_tutorial"), tutorialIcon, tutorialIconNativeSize,
                () -> minecraft.setScreen(new TerminalCloudScreen(this))));
        apps.add(new App(Component.translatable("gui.academycraft.terminal.app_settings"), appIcon("settings"), 110,
                () -> minecraft.setScreen(new TerminalSettingsScreen(this))));
        apps.add(new App(Component.translatable("gui.academycraft.terminal.app_about"), appIcon("about"), 128,
                () -> minecraft.setScreen(new TerminalAboutScreen(this))));

        // App-installer economy tiles (see item.ItemApp/terminal.TerminalData#hasApp) -- unlike
        // Tutorial/Settings/About above, these only show up once the player has crafted and used
        // the matching app_* installer item.
        TerminalData data = minecraft.player.getData(TerminalAttachments.TERMINAL_DATA);
        if (data.hasApp("skill_tree")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_skill_tree"), appIcon("skill_tree"), 110,
                    () -> minecraft.setScreen(new AbilityDeveloperScreen(this))));
        }
        if (data.hasApp("media_player")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_media_player"), appIcon("media_player"), 85,
                    () -> minecraft.setScreen(new TerminalMediaPlayerScreen(this))));
        }
        if (data.hasApp("freq_transmitter")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_freq_transmitter"), appIcon("freq_transmitter"), 128,
                    () -> FreqTransmitterController.open(this)));
        }
        if (data.hasApp("contract")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_contract"), appIcon("contract"), 128,
                    () -> minecraft.setScreen(new ContractScreen(this)), () -> ContractScreen.hasClaimable(minecraft.player)));
        }
        if (data.hasApp("bank")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_bank"), appIcon("bank"), 128,
                    () -> minecraft.setScreen(new BankScreen(this))));
        }
        if (data.hasApp("implants")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_implants"), appIcon("implants"), 128,
                    () -> minecraft.setScreen(new ImplantsAppScreen(this))));
        }
        if (data.hasApp("school")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_school"), appIcon("school"), 32,
                    () -> minecraft.setScreen(new SchoolAppScreen(this))));
        }
        if (data.hasApp("cameras")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_cameras"), appIcon("cameras"), 32,
                    () -> minecraft.setScreen(new CamerasAppScreen(this))));
        }
        if (data.hasApp("shop")) {
            apps.add(new App(Component.translatable("gui.academycraft.terminal.app_shop"), appIcon("shop"), 128,
                    () -> minecraft.setScreen(new ShopAppScreen(this))));
        }
        lastFrameNanos = System.nanoTime();

        // panelWidth isn't a fixed constant -- it's whatever fits the header/stat text and the tile
        // row, both scaled by TEXT_SCALE/TILE_SIZE above. Shrinking those shrinks this
        // automatically; to force an exact width regardless of content, replace the line below
        // (`panelWidth = Math.max(...)`) with a literal, e.g. `panelWidth = 200;`.
        // (Previously hardcoded to a literal 100 -- since the tile row's own real width is 74,
        // that left an 8px left margin but an 18px right margin, i.e. the right-side gutter was
        // visibly longer than the left one. Driving panelWidth from content again fixes that.)
        int headerTextWidth = 20 + (int) (headerLineWidth() * TEXT_SCALE);
        int statWidth = (int) (Math.max(font.width(AcademyFont.of(playerNameComponent())), font.width(AcademyFont.of(statLine()))) * TEXT_SCALE);
        int headerRowWidth = headerTextWidth + STAT_GAP + statWidth;
        int tilesRowWidth = TILE_COLS * TILE_SIZE + (TILE_COLS - 1) * TILE_GAP;
        panelWidth = Math.max(headerRowWidth, tilesRowWidth) + 2 * PADDING;
        // Centers the tile row within panelWidth instead of always hugging the left PADDING -- when
        // the header row (not the tiles) is what's actually driving panelWidth wider, anchoring
        // tiles at a fixed PADDING would leave the same left/right asymmetry this whole fix is for.
        tilesLeftMargin = PADDING + (panelWidth - 2 * PADDING - tilesRowWidth) / 2;
        tilesTop = PADDING + HEADER_H + 6;
        int rows = Math.max(1, (apps.size() + TILE_COLS - 1) / TILE_COLS);
        int tilesBlockHeight = rows * (TILE_SIZE + LABEL_H) + (rows - 1) * ROW_GAP;
        panelHeight = tilesTop + tilesBlockHeight + PADDING + (int) (height * EXTRA_BOTTOM_FRACTION);

        panelX = 288;
        panelY = 55;
        // These are fixed pixel positions (not GUI-scale-relative), so at a narrow window/high GUI
        // scale the panel can end up partially or fully off the right/bottom edge -- clamp back
        // onto screen without touching the two lines above.
        panelX = Math.min(panelX, Math.max(0, width - panelWidth - 4));
        panelHeight = Math.min(panelHeight, height - panelY - 8);
    }

    /** "DATA TERMINAL" split at its first space -- the header renders as two stacked lines (see drawPanel). */
    private String[] headerLines() {
        String header = Component.translatable("gui.academycraft.terminal.header").getString();
        int splitAt = header.indexOf(' ');
        return splitAt < 0
                ? new String[]{header, ""}
                : new String[]{header.substring(0, splitAt), header.substring(splitAt + 1)};
    }

    /** Widest of the two stacked header lines -- using the unsplit string here overestimates panelWidth. */
    private int headerLineWidth() {
        String[] lines = headerLines();
        return Math.max(font.width(AcademyFont.of(Component.literal(lines[0]))), font.width(AcademyFont.of(Component.literal(lines[1]))));
    }

    private Component playerNameComponent() {
        return Component.literal(minecraft.player.getGameProfile().getName());
    }

    private Component statLine() {
        int dayTime = (int) (minecraft.level.getDayTime() % 24000L);
        int hour = dayTime / 1000;
        int minutes = (dayTime % 1000) * 60 / 1000;
        return Component.translatable("gui.academycraft.terminal.app_count", apps.size())
                .append(String.format(", %02d:%02d", hour, minutes));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Only the small corner panel should darken/consume clicks — the rest of the game stays visible. */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOverPanel(mouseX, mouseY)) {
            onClose();
            return true;
        }
        if (button == 0) {
            for (int i = 0; i < apps.size(); i++) {
                if (tileHit(i, mouseX, mouseY)) {
                    apps.get(i).open().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isOverPanel(double mouseX, double mouseY) {
        return mouseX >= panelX && mouseX <= panelX + panelWidth && mouseY >= panelY && mouseY <= panelY + panelHeight;
    }

    private int tileLocalX(int index) {
        return tilesLeftMargin + (index % TILE_COLS) * (TILE_SIZE + TILE_GAP);
    }

    private int tileLocalY(int index) {
        return tilesTop + (index / TILE_COLS) * (TILE_SIZE + LABEL_H + ROW_GAP);
    }

    private boolean tileHit(int index, double mouseX, double mouseY) {
        int x = panelX + tileLocalX(index);
        int y = panelY + tileLocalY(index);
        return mouseX >= x && mouseX <= x + TILE_SIZE && mouseY >= y && mouseY <= y + TILE_SIZE;
    }

    /**
     * Deliberately skips {@code super.renderBackground(...)}: that call is what triggers
     * vanilla's real post-process blur ({@code Screen.renderBlurredBackground} ->
     * {@code GameRenderer.processBlurEffect}), which — since it runs on the framebuffer as it
     * exists at call time — would blur whatever this screen already drew this frame, not just the
     * game world behind it. A small corner popup shouldn't darken or blur the game at all.
     */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Intentionally empty.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrameNanos) / 1_000_000_000f);
        lastFrameNanos = now;

        // Reacts to the cursor across the WHOLE screen (not just while hovering the panel itself)
        // -- see the real TerminalUI.java tilt formula quoted on the constants above; gating this
        // on isOverPanel was the earlier bug (the tilt only ever moved right at the edge where the
        // cursor crosses into the panel, instead of tracking continuously).
        float mouseXFrac = Math.max(0f, Math.min(1f, mouseX / (float) width));
        float mouseYFrac = Math.max(0f, Math.min(1f, mouseY / (float) height));
        float idle = (float) Math.sin(now / 1.0e9) * IDLE_WIGGLE;
        float targetY = BASE_YAW + DYNAMIC_YAW * (mouseXFrac - 0.5f) * 2f + idle;
        float targetX = BASE_PITCH + DYNAMIC_PITCH * (mouseYFrac - 0.5f) * 2f;
        rotY = balance(dt, rotY, targetY);
        rotX = balance(dt, rotX, targetX);
        lastPanelX = panelX;
        lastPanelY = panelY;
        lastPanelWidth = panelWidth;
        lastPanelHeight = panelHeight;
        lastRotX = rotX;
        lastRotY = rotY;

        graphics.pose().pushPose();
        graphics.pose().translate(panelX + panelWidth / 2f, panelY + panelHeight / 2f, 100f);
        graphics.pose().mulPose(Axis.YP.rotationDegrees(rotY));
        graphics.pose().mulPose(Axis.XP.rotationDegrees(rotX));
        graphics.pose().translate(-panelWidth / 2f, -panelHeight / 2f, 0f);

        drawPanel(graphics, mouseX, mouseY);

        graphics.pose().popPose();
    }

    private void drawPanel(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(0, 0, panelWidth, panelHeight, PANEL_FILL);

        // Everything below draws at local z=0, same as the fill above -- flat and unrotated that's
        // fine (LEQUAL depth test, draw order wins, both at bit-identical z). Once the whole panel
        // is rotated in 3D (see render()), the fill's and e.g. the icon's quads have different
        // vertex positions, so their per-pixel interpolated z values differ by ulps depending on
        // the current angle -- wherever content lands infinitesimally behind the fill, LEQUAL drops
        // those pixels. The idle wiggle changes the angle every frame, so the dropped-pixel set
        // changes every frame too: patches of content flashing in and out. Lifting everything
        // after the fill (including the panel's own border outline -- it sits right on the fill's
        // edge pixels and was the next thing to z-fight once the icons/text were moved off z=0)
        // onto its own z-plane keeps them from ever being coplanar with the fill underneath.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 2);

        graphics.renderOutline(0, 0, panelWidth, panelHeight, DIM);

        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        graphics.blit(LOGO, PADDING, PADDING + (HEADER_H - 16) / 2, 16, 16, 0, 0, 50, 50, 50, 50);

        String[] headerLines = headerLines();
        AcademyFont.drawScaled(graphics, font, Component.literal(headerLines[0]), PADDING + 20, PADDING + 1, LINE, TEXT_SCALE);
        AcademyFont.drawScaled(graphics, font, Component.literal(headerLines[1]), PADDING + 20, PADDING + 11, LINE, TEXT_SCALE);

        Component name = playerNameComponent();
        Component stat = statLine();
        int nameWidth = (int) (font.width(AcademyFont.of(name)) * TEXT_SCALE);
        int statWidth = (int) (font.width(AcademyFont.of(stat)) * TEXT_SCALE);
        AcademyFont.drawScaled(graphics, font, name, panelWidth - PADDING - nameWidth, PADDING + 1, LINE, TEXT_SCALE);
        AcademyFont.drawScaled(graphics, font, stat, panelWidth - PADDING - statWidth, PADDING + 12, DIM, TEXT_SCALE);

        graphics.hLine(PADDING, panelWidth - PADDING, PADDING + HEADER_H, LINE);

        for (int i = 0; i < apps.size(); i++) {
            App app = apps.get(i);
            int x = tileLocalX(i);
            int y = tileLocalY(i);
            boolean hovered = tileHit(i, mouseX, mouseY);
            int iconSize = ICON_SIZE;
            int iconInset = (TILE_SIZE - iconSize) / 2;
            int n = app.iconNativeSize();

            // With ICON_SIZE == TILE_SIZE (no inset), the icon's edge and the outline's edge sit on
            // the exact same rectangle -- same z-fight as before, just now between these two
            // instead of between the panel fill and its border. Same fix: pull the outline onto
            // its own z step so it's never coplanar with the icon underneath it.
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 1);
            graphics.renderOutline(x, y, TILE_SIZE, TILE_SIZE, hovered ? LINE : DIM);
            graphics.pose().popPose();

            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
            graphics.blit(app.icon(), x + iconInset, y + iconInset, iconSize, iconSize, 0, 0, n, n, n, n);
            if (app.badge().getAsBoolean()) {
                // Notification dot straddling the tile's top-right corner, on its own z layer ABOVE the tile
                // outline (z+1) -- drawn coplanar/below it, the outline covered most of the dot.
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 3);
                int bx = x + TILE_SIZE - 2, by = y - 2;
                graphics.fill(bx - 1, by, bx + 4, by + 3, 0xFFE02020);
                graphics.fill(bx, by - 1, bx + 3, by + 4, 0xFFE02020);
                graphics.pose().popPose();
            }
            AcademyFont.drawScaledCentered(graphics, font, app.name(), x + TILE_SIZE / 2, y + TILE_SIZE + 1, hovered ? LINE : DIM, TILE_LABEL_SCALE);
        }

        graphics.pose().popPose();
    }

    static float balance(float dt, float from, float to) {
        float maxDelta = 200f * dt;
        float d = to - from;
        return from + Math.max(-maxDelta, Math.min(maxDelta, d));
    }
}
