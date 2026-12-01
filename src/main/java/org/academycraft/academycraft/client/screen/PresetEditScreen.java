package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.PresetData;
import org.academycraft.academycraft.network.ServerboundSetPresetSlotPayload;
import org.academycraft.academycraft.network.ServerboundSwitchPresetPayload;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Real GUI over {@link PresetData}, opened by {@link org.academycraft.academycraft.client.KeyBindings#EDIT_PRESET}.
 * Mirrors the original's {@code cn.academy.client.auxgui.PresetEditUI} carousel: every preset is
 * drawn as the same card (icon + skill name per row, no key-name label -- the row's fixed vertical
 * position IS the key identity, matching the original), positioned by a single continuous
 * {@code index - activeRef} offset ({@link #STEP}) so the active card sits centered at full
 * size/alpha and every other card sits smaller/dimmer to the side -- and, when the active preset
 * changes, {@code activeRef} is animated from the old index to the new one over {@link #TRANSIT_MS}
 * (mirrors {@code PresetEditUI.startTransit}/{@code TRANSIT_TIME}), producing the same real sliding
 * transition the original has instead of an instant cut.
 * <p>
 * A slot click on the focused (centered) card opens a grid {@link #selectorTiles selector} of every
 * controllable+learned skill not already bound in this preset, plus a remove tile. Clicking any
 * other (non-focused) card switches to it.
 * <p>
 * Corrected against real reference screenshots, not just the original's XML layout (which showed
 * things -- key-name labels, a numbered tab strip -- that aren't actually part of the real screen):
 * no invented tab buttons, {@code preset_settings/back.png} is NOT used as a panel texture (same
 * "translucent alpha-blend mask, not a real drop-in panel" issue as every other {@code back.png} in
 * this project -- a plain flat fill stands in), and every label uses
 * {@link AcademyFont#drawCentered}/{@code drawString(..., false)}, never the always-shadowed
 * {@code drawCenteredString} (that shadow is what made this screen's text look "bold and ugly" with
 * this antialiased font).
 */
public class PresetEditScreen extends Screen {

    private static ResourceLocation tex(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/" + path);
    }

    private static final ResourceLocation SELECTED = tex("gui/preset_settings/selected.png");
    private static final ResourceLocation CANCEL = tex("gui/preset_settings/cancel.png");
    private static final int SELECTED_TEX_W = 440, SELECTED_TEX_H = 149;

    private static final int PANEL_FILL = 0x60000000;

    // Single card template every preset (active or not) is drawn with -- only position/scale/alpha differ.
    private static final int CARD_W = 140, ROW_H = 36, ROW_GAP = 3, ROW_ICON = 28, TITLE_GAP = 16;
    private static final int CARD_H = TITLE_GAP + PresetData.MAX_KEYS * ROW_H + (PresetData.MAX_KEYS - 1) * ROW_GAP;

    private static final int STEP = CARD_W + 30; // screen-space distance between adjacent card centers
    private static final float MAX_SCALE = 1.0f, MIN_SCALE = 0.72f;
    private static final float MAX_ALPHA = 1.0f, MIN_ALPHA = 0.35f;
    private static final long TRANSIT_MS = 350; // matches the original's PresetEditUI.TRANSIT_TIME (0.35s)

    private static final int SEL_TILE = 24, SEL_GAP = 3, SEL_MARGIN = 5, SEL_COLS = 4;

    private float carouselCenterY;

    private int displayedActive;
    private int animatingFrom;
    private long transitionStartMs;
    private boolean transiting;

    private record SelectorTile(int index, int x, int y, @Nullable Skill skill) {
    }

    private int selectorSlot = -1;
    @Nullable
    private List<SelectorTile> selectorTiles;
    private int selectorPanelX, selectorPanelY, selectorPanelW, selectorPanelH;

    public PresetEditScreen() {
        super(Component.translatable("gui.academycraft.preset_edit.title_bar"));
    }

    @Override
    protected void init() {
        carouselCenterY = height / 2f;
        displayedActive = data().getActivePreset();
        transiting = false;
    }

    private PresetData data() {
        return minecraft.player.getData(ModAttachments.PRESET_DATA);
    }

    private AbilityData abilityData() {
        return minecraft.player.getData(ModAttachments.ABILITY_DATA);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Picks up an active-preset change made elsewhere (server sync after a switch/selector pick) and starts the slide animation toward it. */
    private void syncFromServer() {
        int serverActive = data().getActivePreset();
        if (serverActive != displayedActive) {
            animatingFrom = displayedActive;
            displayedActive = serverActive;
            transitionStartMs = System.currentTimeMillis();
            transiting = true;
        }
    }

    /** The continuous "which preset is centered" value driving every card's position this frame -- {@code displayedActive} itself once the animation finishes. */
    private float currentAnimatedActiveRef() {
        if (!transiting) {
            return displayedActive;
        }
        long elapsed = System.currentTimeMillis() - transitionStartMs;
        float t = Mth.clamp(elapsed / (float) TRANSIT_MS, 0f, 1f);
        if (t >= 1f) {
            transiting = false;
            return displayedActive;
        }
        return Mth.lerp(t, animatingFrom, displayedActive);
    }

    /** Centered bold text, no shadow -- {@link AcademyFont#drawCentered} can't be reused here since
     *  it applies {@link AcademyFont#of} internally, which would silently strip the bold style back
     *  off an already-{@link AcademyFont#bold}-styled component. */
    private void drawBoldCentered(GuiGraphics graphics, Component component, int centerX, int y, int color) {
        Component styled = AcademyFont.bold(component);
        int width = font.width(styled);
        graphics.drawString(font, styled, centerX - width / 2, y, color, false);
    }

    private static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int w, int h, int texW, int texH) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(texture, x, y, w, h, 0, 0, texW, texH, texW, texH);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, width, height, 0x80000000);

        graphics.pose().pushPose();
        graphics.pose().translate(12, 12, 0);
        graphics.pose().scale(1.2f, 1.2f, 1f);
        graphics.drawString(font, AcademyFont.bold(title), 0, 0, 0xFFFFFFFF, false);
        graphics.pose().popPose();

        syncFromServer();
        float activeRef = currentAnimatedActiveRef();
        PresetData data = data();

        for (int i = 0; i < PresetData.MAX_PRESETS; i++) {
            drawCard(graphics, data, i, i - activeRef, mouseX, mouseY);
        }

        if (selectorTiles != null) {
            drawSelector(graphics, mouseX, mouseY);
        }
    }

    private void drawCard(GuiGraphics graphics, PresetData data, int presetIndex, float dist, int mouseX, int mouseY) {
        float absDist = Math.min(1f, Math.abs(dist));
        float scale = Mth.lerp(absDist, MAX_SCALE, MIN_SCALE);
        float alphaF = Mth.lerp(absDist, MAX_ALPHA, MIN_ALPHA);
        if (alphaF <= 0.02f) {
            return;
        }
        boolean focused = absDist < 0.02f && !transiting;

        float centerX = width / 2f + dist * STEP;
        int alphaByte = Mth.clamp(Math.round(alphaF * 255), 0, 255);
        int titleColor = (alphaByte << 24) | 0xFFFFFF;
        int emptyColor = (Math.round(alphaByte * 0.6f) << 24) | 0x888888;

        graphics.pose().pushPose();
        graphics.pose().translate(centerX, carouselCenterY, 0);
        graphics.pose().scale(scale, scale, 1f);

        int localX = -CARD_W / 2, localTop = -CARD_H / 2;
        drawBoldCentered(graphics, Component.translatable("gui.academycraft.preset_edit.title", presetIndex + 1), localX + CARD_W / 2, localTop, titleColor);

        int rowsTop = localTop + TITLE_GAP;
        if (focused) {
            graphics.fill(localX, rowsTop, localX + CARD_W, localTop + CARD_H, PANEL_FILL);
        }

        float localMouseX = mouseX - centerX, localMouseY = mouseY - carouselCenterY;
        for (int slot = 0; slot < PresetData.MAX_KEYS; slot++) {
            int rowY = rowsTop + slot * (ROW_H + ROW_GAP);
            if (focused && localMouseX >= localX && localMouseX <= localX + CARD_W && localMouseY >= rowY && localMouseY <= rowY + ROW_H) {
                blit(graphics, SELECTED, localX, rowY, CARD_W, ROW_H, SELECTED_TEX_W, SELECTED_TEX_H);
            }
            drawRowContent(graphics, data.getBound(presetIndex, slot), localX, rowY, ROW_H, ROW_ICON, titleColor, emptyColor);
        }

        graphics.pose().popPose();
    }

    /** Shared row content (icon + name, no key label) -- used by every card regardless of position/scale. */
    private void drawRowContent(GuiGraphics graphics, @Nullable ResourceLocation bound, int x, int y, int rowH, int iconSize, int textColor, int emptyColor) {
        int pad = Math.max(2, (rowH - iconSize) / 2);
        Skill skill = bound == null ? null : CategoryManager.INSTANCE.findSkill(bound);
        if (skill != null) {
            blit(graphics, skill.getIconTexture(), x + pad, y + pad, iconSize, iconSize, 32, 32);
            graphics.drawString(font, AcademyFont.of(Component.translatable(skill.getTranslationKey())),
                    x + pad + iconSize + pad, y + rowH / 2 - 4, textColor, false);
        } else {
            graphics.fill(x + pad, y + pad, x + pad + iconSize, y + pad + iconSize, 0x30FFFFFF);
            graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.preset_edit.empty")),
                    x + pad + iconSize + pad, y + rowH / 2 - 4, emptyColor, false);
        }
    }

    /** Screen-space bounds of the focused card's row {@code slot} -- only meaningful while that card sits at scale 1 dead-center, i.e. not mid-transition. */
    private int[] focusedRowBounds(int slot) {
        int x = width / 2 - CARD_W / 2;
        int rowsTop = Math.round(carouselCenterY - CARD_H / 2f) + TITLE_GAP;
        return new int[]{x, rowsTop + slot * (ROW_H + ROW_GAP), CARD_W, ROW_H};
    }

    /** Screen-space bounding box of preset {@code presetIndex}'s whole card, given the (settled, non-animating) active reference. */
    private int[] cardScreenBounds(int presetIndex, int activeRef) {
        float dist = presetIndex - activeRef;
        float absDist = Math.min(1f, Math.abs(dist));
        float scale = Mth.lerp(absDist, MAX_SCALE, MIN_SCALE);
        float centerX = width / 2f + dist * STEP;
        int w = Math.round(CARD_W * scale), h = Math.round(CARD_H * scale);
        return new int[]{Math.round(centerX - w / 2f), Math.round(carouselCenterY - h / 2f), w, h};
    }

    private static boolean within(double mouseX, double mouseY, int[] bounds) {
        return mouseX >= bounds[0] && mouseX <= bounds[0] + bounds[2] && mouseY >= bounds[1] && mouseY <= bounds[1] + bounds[3];
    }

    private void openSelector(int slot, int mouseX, int mouseY) {
        PresetData data = data();
        List<Skill> available = abilityData().getControllableSkillList().stream()
                .filter(s -> !data.isBoundInPreset(data.getActivePreset(), s.getId()))
                .toList();

        int count = available.size() + 1; // +1 for the remove/cancel tile
        int cols = Math.min(SEL_COLS, count);
        int rows = (count + SEL_COLS - 1) / SEL_COLS;
        selectorPanelW = SEL_MARGIN * 2 + cols * SEL_TILE + (cols - 1) * SEL_GAP;
        selectorPanelH = SEL_MARGIN * 2 + rows * SEL_TILE + (rows - 1) * SEL_GAP;
        selectorPanelX = Mth.clamp(mouseX, 0, Math.max(0, width - selectorPanelW));
        selectorPanelY = Mth.clamp(mouseY, 0, Math.max(0, height - selectorPanelH));

        List<SelectorTile> tiles = new ArrayList<>();
        tiles.add(new SelectorTile(-1, selectorPanelX + SEL_MARGIN, selectorPanelY + SEL_MARGIN, null));
        for (int i = 0; i < available.size(); i++) {
            int tileIdx = i + 1;
            int col = tileIdx % SEL_COLS, row = tileIdx / SEL_COLS;
            tiles.add(new SelectorTile(i,
                    selectorPanelX + SEL_MARGIN + col * (SEL_TILE + SEL_GAP),
                    selectorPanelY + SEL_MARGIN + row * (SEL_TILE + SEL_GAP),
                    available.get(i)));
        }

        selectorSlot = slot;
        selectorTiles = tiles;
    }

    private void closeSelector() {
        selectorSlot = -1;
        selectorTiles = null;
    }

    private void drawSelector(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(selectorPanelX, selectorPanelY, selectorPanelX + selectorPanelW, selectorPanelY + selectorPanelH, 0xE0202020);
        graphics.renderOutline(selectorPanelX, selectorPanelY, selectorPanelW, selectorPanelH, 0xFFFFFFFF);

        Component hoveredLabel = null;
        for (SelectorTile tile : selectorTiles) {
            boolean hovered = mouseX >= tile.x() && mouseX <= tile.x() + SEL_TILE && mouseY >= tile.y() && mouseY <= tile.y() + SEL_TILE;
            if (hovered) {
                graphics.fill(tile.x(), tile.y(), tile.x() + SEL_TILE, tile.y() + SEL_TILE, 0x60FFFFFF);
                hoveredLabel = tile.skill() == null
                        ? Component.translatable("gui.academycraft.preset_edit.remove")
                        : Component.translatable(tile.skill().getTranslationKey());
            }
            ResourceLocation icon = tile.skill() == null ? CANCEL : tile.skill().getIconTexture();
            int texSize = tile.skill() == null ? 23 : 32;
            blit(graphics, icon, tile.x() + 2, tile.y() + 2, SEL_TILE - 4, SEL_TILE - 4, texSize, texSize);
        }

        if (hoveredLabel != null) {
            graphics.renderTooltip(font, AcademyFont.of(hoveredLabel), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (selectorTiles != null) {
            for (SelectorTile tile : selectorTiles) {
                if (mouseX >= tile.x() && mouseX <= tile.x() + SEL_TILE && mouseY >= tile.y() && mouseY <= tile.y() + SEL_TILE) {
                    Optional<ResourceLocation> skillId = tile.skill() == null ? Optional.empty() : Optional.of(tile.skill().getId());
                    PacketDistributor.sendToServer(new ServerboundSetPresetSlotPayload(data().getActivePreset(), selectorSlot, skillId));
                    closeSelector();
                    return true;
                }
            }
            closeSelector();
            return true;
        }

        syncFromServer();
        if (transiting) {
            return true; // swallow clicks during the brief slide, avoids hit-testing a moving target
        }

        for (int slot = 0; slot < PresetData.MAX_KEYS; slot++) {
            int[] b = focusedRowBounds(slot);
            if (within(mouseX, mouseY, b)) {
                openSelector(slot, (int) mouseX, (int) mouseY);
                return true;
            }
        }

        for (int i = 0; i < PresetData.MAX_PRESETS; i++) {
            if (i == displayedActive) {
                continue;
            }
            int[] b = cardScreenBounds(i, displayedActive);
            if (within(mouseX, mouseY, b)) {
                PacketDistributor.sendToServer(new ServerboundSwitchPresetPayload(i));
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (selectorTiles != null && keyCode == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            closeSelector();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
