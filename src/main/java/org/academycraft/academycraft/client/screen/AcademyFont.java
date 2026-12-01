package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.academycraft.academycraft.Academycraft;

/**
 * The original mod's UI text isn't drawn with vanilla's built-in pixel font -- {@code
 * ClientResources.checkFontInit()} rasterizes a system font ("Microsoft YaHei", configurable, with
 * an AWT-fallback chain) at runtime via LambdaLib2's {@code TrueTypeFont}. That system-font
 * approach doesn't exist in modern Minecraft's font pipeline, and the exact font is a Microsoft
 * license we can't bundle -- Noto Sans (SIL Open Font License, see {@code font/notosans_ofl.txt})
 * is Google's own recommended open substitute for the same "clean CJK-friendly UI sans" style
 * Microsoft YaHei covers, so it's used here for every custom TechUI-style screen instead.
 */
public final class AcademyFont {

    public static final ResourceLocation FONT = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "noto_sans");
    public static final ResourceLocation FONT_BOLD = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "noto_sans_bold");
    private static final Style STYLE = Style.EMPTY.withFont(FONT);
    private static final Style STYLE_BOLD = Style.EMPTY.withFont(FONT_BOLD);

    private AcademyFont() {
    }

    public static MutableComponent text(String literal) {
        return Component.literal(literal).setStyle(STYLE);
    }

    public static MutableComponent of(Component component) {
        return component.copy().setStyle(STYLE);
    }

    /**
     * A genuinely separate bold-weight font file (matching how the original's {@code
     * Resources.fontBold()} is its own {@code IFont}, not a synthesized weight) -- {@code
     * ChatFormatting.BOLD} on an antialiased TTF triggers vanilla's "faux bold" (draw the glyph
     * twice, offset ~1px), which looks smeared rather than bold on a font like this instead of the
     * crisp doubling it was designed for on the pixel font. Use this instead of {@code
     * .withStyle(ChatFormatting.BOLD)} anywhere text needs emphasis.
     */
    public static MutableComponent bold(Component component) {
        return component.copy().setStyle(STYLE_BOLD);
    }

    /**
     * {@code drawString(font, AcademyFont.of(...))} only styles text WE draw -- an {@link EditBox}
     * renders its own live value internally via a separate {@code formatter} hook (defaulting to
     * {@code Style.EMPTY}), so the text a player actually types never picked up the custom font
     * until this is applied to it.
     */
    public static void applyTo(EditBox box) {
        box.setFormatter((text, firstCharIndex) -> FormattedCharSequence.forward(text, STYLE));
    }

    /**
     * TechUI.scala's {@code property(..., password = true)} sets {@code textBox.doesEcho = true},
     * masking the live-typed value with asterisks -- this is the same one-formatter hook as {@link
     * #applyTo}, just rendering {@code "*".repeat(text.length())} instead of the real text, so it
     * replaces (not stacks with) {@code applyTo} on the same box. {@link EditBox#getValue()} is
     * unaffected -- the formatter is display-only.
     */
    public static void applyMaskedTo(EditBox box) {
        box.setFormatter((text, firstCharIndex) -> FormattedCharSequence.forward("*".repeat(text.length()), STYLE));
    }

    /**
     * {@code centerX}-centered, no drop shadow. {@code GuiGraphics#drawCenteredString} always draws
     * with a shadow with no way to disable it -- fine for vanilla's pixel font, but on this
     * antialiased TTF the shadow's offset copy visually merges into the main glyph and reads as a
     * smeared/bolded mess (this is the same root cause {@link #bold} avoids for actual bold text,
     * just triggered by the automatic shadow instead of {@code ChatFormatting.BOLD}). Always use
     * this (or {@link GuiGraphics#drawString} with an explicit {@code false}) for any text styled
     * with this font, never the shadowed {@code drawCenteredString}.
     */
    public static void drawCentered(GuiGraphics graphics, Font font, Component component, int centerX, int y, int color) {
        int width = font.width(of(component));
        graphics.drawString(font, of(component), centerX - width / 2, y, color, false);
    }

    /** Draws a section header (e.g. "Information") smaller than body text -- drawString has no size parameter, so this scales the pose instead. */
    public static void drawScaled(GuiGraphics graphics, Font font, Component component, int x, int y, int color, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.drawString(font, of(component), 0, 0, color, false);
        graphics.pose().popPose();
    }

    /** Same as {@link #drawScaled}, but {@code centerX} is the unscaled screen x the text should be centered on -- used for large wordmark-style headings (e.g. MisakaCloud's "Academy Tech."). */
    public static void drawScaledCentered(GuiGraphics graphics, Font font, Component component, int centerX, int y, int color, float scale) {
        int width = font.width(of(component));
        graphics.pose().pushPose();
        graphics.pose().translate(centerX, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.drawString(font, of(component), -width / 2, 0, color, false);
        graphics.pose().popPose();
    }
}
