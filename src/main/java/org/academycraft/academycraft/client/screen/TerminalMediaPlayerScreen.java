package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.MediaPlayerState;
import org.academycraft.academycraft.terminal.TerminalAttachments;
import org.academycraft.academycraft.terminal.TerminalData;

import java.util.ArrayList;
import java.util.List;

/**
 * Mirrors {@code cn.academy.misc.media.MediaApp}/{@code MediaGui} — real assets this time
 * ({@code guis/apps/media_player/back.png}, {@code play.png}/{@code pause.png}/{@code stop.png},
 * {@code guis/icons/volume_overlay.png}), laid out from {@code media_player.xml}'s own widget
 * coordinates (a 650x504 canvas, scaled to fit like {@link TerminalAboutScreen}'s {@code bg.png}).
 * {@code back.png} turns out to be the same flat-grey translucent-mask family as
 * {@code TerminalScreen}'s {@code back.png}/{@code app_back*.png} (confirmed by inspecting the
 * pixels — a monochrome panel with the header art baked in, not full-color like the About
 * screen's), so it's blitted as-is rather than redrawn, same treatment as those.
 * <p>
 * Adds a real transport bar (play/pause toggle, stop, elapsed time) and a draggable volume slider
 * over {@code volume_overlay.png} — {@code MediaGui.scala}'s own {@code volume_bar} widget has no
 * visible texture of its own (just an invisible drag region over the static overlay art), so this
 * draws a small handle mark at the current volume position for it to actually be usable without
 * the original's CGUI hover-tint feedback.
 */
public class TerminalMediaPlayerScreen extends Screen {

    private static final ResourceLocation BACK = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/apps/media_player/back.png");
    private static final ResourceLocation PLAY = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/apps/media_player/play.png");
    private static final ResourceLocation PAUSE = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/apps/media_player/pause.png");
    private static final ResourceLocation STOP = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/apps/media_player/stop.png");
    private static final ResourceLocation VOLUME_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/icons/volume_overlay.png");

    private static final int ART_W = 650, ART_H = 504;
    private static final int BUTTON_NATIVE_W = 50, BUTTON_NATIVE_H = 42;
    private static final int VOLUME_OVERLAY_NATIVE_W = 128, VOLUME_OVERLAY_NATIVE_H = 32;

    // media_player.xml canvas-space coordinates (650x504), scaled at render time -- see sx()/sy().
    private static final double POP_X = 51.85, POP_Y = 71.79;
    private static final double STOP_X = 114.8, STOP_Y = 71.79;
    private static final double BUTTON_W = 50, BUTTON_H = 42;
    private static final double VOLUME_X = 179.7, VOLUME_Y = 77, VOLUME_W = 128, VOLUME_H = 32;
    private static final double VOLUME_TRACK_X0 = 186, VOLUME_TRACK_X1 = 298, VOLUME_TRACK_Y = 78, VOLUME_TRACK_H = 30;
    private static final double PROGRESS_X = 52, PROGRESS_Y = 120, PROGRESS_W = 554, PROGRESS_H = 6;
    private static final double TITLE_RIGHT = 600, TITLE_Y = 80, TITLE_W = 260;
    private static final double AREA_X = 51, AREA_Y = 169, AREA_W = 552, AREA_H = 302;
    private static final double ROW_H = 60, ICON_SIZE = 40;

    private static final int LINE = 0xFFFFFFFF;
    private static final int DIM = 0xAAFFFFFF;
    private static final int ICON_ITEM_NATIVE = 32;

    private final Screen parent;
    private final List<String> trackIds = new ArrayList<>();
    private int scroll;
    private boolean draggingVolume;

    private int panelX, panelY, panelWidth, panelHeight;
    private double scale;

    public TerminalMediaPlayerScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.media_player.title"));
        this.parent = parent;
    }

    private int sx(double canvasX) {
        return panelX + (int) Math.round(canvasX * scale);
    }

    private int sy(double canvasY) {
        return panelY + (int) Math.round(canvasY * scale);
    }

    private int slen(double v) {
        return Math.max(1, (int) Math.round(v * scale));
    }

    private static Component trackName(String trackId) {
        return Component.translatable("item.academycraft.media_" + trackId);
    }

    /**
     * Vanilla-disc tracks (see {@code item.ModItems#MEDIA_DISCS}) reuse the disc's own vanilla
     * texture directly -- their item model parents straight to {@code minecraft:item/music_disc_*}
     * rather than defining a texture of its own, so there's no {@code academycraft:} copy of that
     * file to blit.
     */
    private static ResourceLocation trackIcon(String trackId) {
        if (trackId.startsWith("disc_")) {
            return ResourceLocation.withDefaultNamespace("textures/item/music_disc_" + trackId.substring("disc_".length()) + ".png");
        }
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/item/media_" + trackId + ".png");
    }

    @Override
    protected void init() {
        TerminalData data = minecraft.player.getData(TerminalAttachments.TERMINAL_DATA);
        trackIds.clear();
        trackIds.addAll(data.getUnlockedTracks());
        trackIds.sort(String::compareTo);

        // Same footprint convention as TerminalAboutScreen's bg.png -- fit within the screen,
        // aspect-locked to the art's own 650x504 canvas.
        panelWidth = Math.min(width - 40, (int) (height * 0.7f * ART_W / ART_H));
        panelHeight = (int) (panelWidth * (float) ART_H / ART_W);
        panelX = (width - panelWidth) / 2;
        panelY = Math.max(10, (height - panelHeight) / 2);
        scale = panelWidth / (double) ART_W;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    /**
     * Screen's own default is {@code true} in singleplayer -- which sets {@code Minecraft.pause},
     * which makes {@code SoundEngine.tick(true)} skip its whole per-tick update loop, which is
     * exactly the loop that applies live volume changes to a playing {@link MediaTrackSoundInstance}
     * (see {@code client.MediaPlayerState}'s class doc). Without this override, dragging the volume
     * slider while this screen is open in singleplayer silently did nothing.
     */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Skips the real blur post-process -- see {@code TerminalScreen}'s override for why. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        graphics.blit(BACK, panelX, panelY, panelWidth, panelHeight, 0, 0, ART_W, ART_H, ART_W, ART_H);

        String playingTrack = MediaPlayerState.currentTrackId();
        boolean playing = playingTrack != null;
        boolean paused = MediaPlayerState.isPaused();

        // Transport row: play/pause, stop, volume slider, current track title. The icon shows what
        // clicking it will DO, matching MediaGui.scala's own popTexture logic: playing -> pause icon
        // (click pauses), stopped/paused -> play icon (click plays/resumes).
        graphics.blit(playing && !paused ? PAUSE : PLAY, sx(POP_X), sy(POP_Y), slen(BUTTON_W), slen(BUTTON_H),
                0, 0, BUTTON_NATIVE_W, BUTTON_NATIVE_H, BUTTON_NATIVE_W, BUTTON_NATIVE_H);
        graphics.blit(STOP, sx(STOP_X), sy(STOP_Y), slen(BUTTON_W), slen(BUTTON_H),
                0, 0, BUTTON_NATIVE_W, BUTTON_NATIVE_H, BUTTON_NATIVE_W, BUTTON_NATIVE_H);

        graphics.blit(VOLUME_OVERLAY, sx(VOLUME_X), sy(VOLUME_Y), slen(VOLUME_W), slen(VOLUME_H),
                0, 0, VOLUME_OVERLAY_NATIVE_W, VOLUME_OVERLAY_NATIVE_H, VOLUME_OVERLAY_NATIVE_W, VOLUME_OVERLAY_NATIVE_H);
        int handleX = volumeHandleX();
        graphics.fill(handleX - 1, sy(VOLUME_TRACK_Y), handleX + 1, sy(VOLUME_TRACK_Y + VOLUME_TRACK_H), LINE);

        Component titleText;
        if (!playing) {
            titleText = Component.translatable("gui.academycraft.terminal.media_player.nothing_playing");
        } else if (paused) {
            titleText = trackName(playingTrack).copy().append(Component.translatable("gui.academycraft.terminal.media_player.paused_suffix"));
        } else {
            titleText = trackName(playingTrack);
        }
        AcademyFont.drawScaledCentered(graphics, font, titleText, sx(TITLE_RIGHT - TITLE_W / 2), sy(TITLE_Y), LINE, 0.9f);

        // Progress row: a plain outline (no fill -- track length isn't known, see MediaPlayerState's
        // class doc) plus the elapsed mm:ss counter.
        graphics.renderOutline(sx(PROGRESS_X), sy(PROGRESS_Y), slen(PROGRESS_W), slen(PROGRESS_H), DIM);
        int elapsed = MediaPlayerState.elapsedSeconds();
        Component timeText = Component.literal(String.format("%02d:%02d", elapsed / 60, elapsed % 60));
        AcademyFont.drawScaledCentered(graphics, font, timeText, sx(PROGRESS_X + PROGRESS_W) - slen(20), sy(PROGRESS_Y + 10), DIM, 0.8f);

        // Track list.
        if (trackIds.isEmpty()) {
            AcademyFont.drawScaledCentered(graphics, font, Component.translatable("gui.academycraft.terminal.media_player.no_media"),
                    sx(AREA_X + AREA_W / 2), sy(AREA_Y + AREA_H / 2), DIM, 0.9f);
            return;
        }

        int areaX = sx(AREA_X), areaY = sy(AREA_Y), areaW = slen(AREA_W), areaH = slen(AREA_H);
        graphics.enableScissor(areaX, areaY, areaX + areaW, areaY + areaH);
        int rowH = slen(ROW_H);
        int y = areaY - scroll;
        for (String trackId : trackIds) {
            if (y + rowH >= areaY && y <= areaY + areaH) {
                boolean rowPlaying = trackId.equals(playingTrack);
                boolean hovered = mouseX >= areaX && mouseX <= areaX + areaW && mouseY >= y && mouseY < y + rowH;
                if (hovered || rowPlaying) {
                    graphics.fill(areaX, y, areaX + areaW, y + rowH, rowPlaying ? 0x40FFFFFF : 0x20FFFFFF);
                }
                int iconSize = slen(ICON_SIZE);
                graphics.blit(trackIcon(trackId), areaX + 4, y + (rowH - iconSize) / 2, iconSize, iconSize,
                        0, 0, ICON_ITEM_NATIVE, ICON_ITEM_NATIVE, ICON_ITEM_NATIVE, ICON_ITEM_NATIVE);
                AcademyFont.drawScaled(graphics, font, trackName(trackId), areaX + iconSize + 10, y + rowH / 2 - 5,
                        rowPlaying ? LINE : DIM, 0.9f);
            }
            y += rowH;
        }
        graphics.disableScissor();
    }

    private int volumeHandleX() {
        double frac = MediaPlayerState.getVolume();
        return sx(VOLUME_TRACK_X0 + frac * (VOLUME_TRACK_X1 - VOLUME_TRACK_X0));
    }

    private boolean isOverVolumeSlider(double mouseX, double mouseY) {
        return mouseX >= sx(VOLUME_TRACK_X0) - 4 && mouseX <= sx(VOLUME_TRACK_X1) + 4
                && mouseY >= sy(VOLUME_TRACK_Y) - 2 && mouseY <= sy(VOLUME_TRACK_Y + VOLUME_TRACK_H) + 2;
    }

    private void updateVolumeFromMouse(double mouseX) {
        double frac = (mouseX - sx(VOLUME_TRACK_X0)) / (double) (sx(VOLUME_TRACK_X1) - sx(VOLUME_TRACK_X0));
        MediaPlayerState.setVolume((float) Mth.clamp(frac, 0.0, 1.0));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (isOverRect(mouseX, mouseY, POP_X, POP_Y, BUTTON_W, BUTTON_H)) {
            String current = MediaPlayerState.currentTrackId();
            if (current != null && MediaPlayerState.isPaused()) {
                MediaPlayerState.resume();
            } else if (current != null) {
                MediaPlayerState.pause();
            } else if (!trackIds.isEmpty()) {
                MediaPlayerState.play(trackIds.get(0));
            }
            return true;
        }
        if (isOverRect(mouseX, mouseY, STOP_X, STOP_Y, BUTTON_W, BUTTON_H)) {
            MediaPlayerState.stop();
            return true;
        }
        if (isOverVolumeSlider(mouseX, mouseY)) {
            draggingVolume = true;
            updateVolumeFromMouse(mouseX);
            return true;
        }

        int areaX = sx(AREA_X), areaY = sy(AREA_Y), areaW = slen(AREA_W), areaH = slen(AREA_H);
        if (mouseX >= areaX && mouseX <= areaX + areaW && mouseY >= areaY && mouseY < areaY + areaH) {
            int rowH = slen(ROW_H);
            int index = (int) ((mouseY - (areaY - scroll)) / rowH);
            if (index >= 0 && index < trackIds.size()) {
                // Matches MediaGui.scala's own row click -- always (re)starts that track from the
                // beginning, it's not a toggle. Pause/stop live on the transport buttons instead.
                MediaPlayerState.play(trackIds.get(index));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isOverRect(double mouseX, double mouseY, double x, double y, double w, double h) {
        return mouseX >= sx(x) && mouseX <= sx(x) + slen(w) && mouseY >= sy(y) && mouseY <= sy(y) + slen(h);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingVolume) {
            updateVolumeFromMouse(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingVolume = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int contentHeight = trackIds.size() * slen(ROW_H);
        int maxScroll = Math.max(0, contentHeight - slen(AREA_H));
        scroll = Mth.clamp(scroll - (int) (scrollY * slen(ROW_H)), 0, maxScroll);
        return true;
    }
}
