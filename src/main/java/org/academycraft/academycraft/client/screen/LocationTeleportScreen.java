package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.vanilla.teleporter.LocTeleportData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.LocationTeleportSkill;
import org.academycraft.academycraft.network.ServerboundLocTeleportPayload;
import org.academycraft.academycraft.sound.ModSounds;
import org.lwjgl.glfw.GLFW;

/**
 * Port of the original's Location Teleport GUI ({@code guis/loctele_new.xml} + {@code LocationTeleport.Gui}), laid
 * out in the original's own units scaled by its root scale 0.24:
 * <ul>
 *   <li>"menu" panel 442 x 530 right of the screen centre (offset 20, -179): fill (53,53,53,128), 2 px outline
 *   (122,146,156,158); it unrolls downwards over 0.4 s.</li>
 *   <li>One 80-tall row per saved spot (spacing 2): name (font 43, #c1cfd5; #a2a2a2 when it can't be used), the
 *   location-pin button (teleport) and the clear button (forget); a white backdrop at alpha 0.1, 0.4 while hovered;
 *   rows, buttons and text blend in one after another (0.06 s apart).</li>
 *   <li>The last row is "Add...": click it to type a name (16 chars max), Enter or the check button saves where you
 *   stand.</li>
 *   <li>"info" box left of the menu, level with the hovered row: dimension, coordinates, CP cost and why the spot
 *   can't be used, right-aligned (font 40).</li>
 * </ul>
 * Rows scroll with the mouse wheel when they don't fit (the original list had no limit; ours stops at 16).
 * With Mass Teleport learned (user 2026-12-01) each row also gets a group-of-pins button (left of the pin): you and
 * every creature within 5 blocks; the info box adds its CP cost and how many would come along.
 */
public class LocationTeleportScreen extends Screen {

    private static final float S = 0.24f;
    private static final ResourceLocation ICON_GO = tex("icon_location_on"), ICON_CLEAR = tex("icon_clear"), ICON_CHECK = tex("check"),
            ICON_MASS = tex("icon_location_group");
    private static final int TEXT_NORMAL = 0xFFC1CFD5, TEXT_DISABLED = 0xFFA2A2A2, ADD_TEXT = 0xA4D4E9;
    private static final double ELEM_STEP = 0.06;

    private static ResourceLocation tex(String n) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/loctele/" + n + ".png");
    }

    /** {@code usable}: Location Teleport can go there; {@code massUsable}: Mass Teleport can (null = not learned). */
    private record Row(LocTeleportData.Spot spot, int index, boolean usable, Boolean massUsable, List<Component> info) {
    }

    private final long openTime = Util.getMillis();
    private long listTime = openTime;
    private List<LocTeleportData.Spot> shown = List.of();
    private final List<Row> rows = new ArrayList<>();
    private EditBox input;
    private boolean editing;
    private float scroll;

    // layout (GUI px)
    private float menuX, menuY, menuW, menuH, rowH, rowGap, listY;

    public LocationTeleportScreen() {
        super(Component.translatable("ability.academycraft.loctp.title"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new LocationTeleportScreen());
    }

    private double seconds(long since) {
        return (Util.getMillis() - since) / 1000.0;
    }

    private static float blend(double t, double offset, double length) {
        return (float) Mth.clamp((t - offset) / length, 0, 1);
    }

    @Override
    protected void init() {
        float cx = width / 2f, cy = height / 2f;
        menuX = cx + 20 * S;
        menuY = cy - 179 * S;
        menuW = 442 * S;
        menuH = 530 * S;
        listY = menuY + 18 * S;
        rowH = 80 * S;
        rowGap = 2 * S;
        input = new EditBox(font, 0, 0, (int) (280 * S), 10, Component.translatable("ability.academycraft.loctp.name"));
        input.setBordered(false);
        input.setMaxLength(LocTeleportData.MAX_NAME);
        input.setTextColor(0xFF000000 | ADD_TEXT);
        input.visible = false;
        AcademyFont.applyTo(input);
        addRenderableWidget(input);
        rebuildRows();
    }

    private void rebuildRows() {
        shown = minecraft.player.getData(ModAttachments.LOC_TELEPORT_DATA).spots();
        rows.clear();
        float exp = minecraft.player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Teleporter.LOCATION_TELEPORT);
        float cp = minecraft.player.getData(ModAttachments.CP_DATA).getCp();
        for (int i = 0; i < shown.size(); i++) {
            LocTeleportData.Spot s = shown.get(i);
            boolean sameDim = s.dimension() == minecraft.player.level().dimension();
            // Other dimensions need String Theory: costed as the longest trip, x2 (LocationTeleportSkill).
            boolean reachable = sameDim || minecraft.player.getData(ModAttachments.ABILITY_DATA).isSkillLearned(Teleporter.STRING_THEORY);
            double dist = sameDim ? minecraft.player.position().distanceTo(s.pos()) : LocationTeleportSkill.CROSS_DIM_DISTANCE;
            float dimMult = sameDim ? 1f : 2f;
            float cost = LocationTeleportSkill.cpCost(exp, dist) * dimMult;
            List<Component> info = new ArrayList<>();
            info.add(Component.literal(s.dimension().location().toString()));
            info.add(Component.literal(String.format("(%.0f, %.0f, %.0f)", s.x(), s.y(), s.z())));
            Component err = null;
            if (!reachable) {
                err = Component.translatable("ability.academycraft.loctp.other_dim");
            } else {
                info.add(Component.literal(String.format("%.0f CP", cost)));
                if (cp < cost) {
                    err = Component.translatable("ability.academycraft.loctp.no_cp");
                }
            }
            if (err != null) {
                info.add(err);
            }
            Boolean massUsable = null;
            if (massLearned()) {
                float mexp = minecraft.player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Teleporter.MASS_TELEPORT);
                int n = LocationTeleportSkill.carried(minecraft.player).size();
                float mcost = LocationTeleportSkill.massCpCost(mexp, dist, n) * dimMult;
                massUsable = reachable && cp >= mcost;
                if (reachable) {
                    info.add(Component.translatable("ability.academycraft.loctp.mass_info", Math.round(mcost), n));
                }
            }
            rows.add(new Row(s, i, err == null, massUsable, info));
        }
    }

    // ---- geometry ----

    private float rowY(int i) {
        return listY + i * (rowH + rowGap) - scroll;
    }

    private int rowCount() {
        return rows.size() + 1; // + Add...
    }

    private float maxScroll() {
        float content = rowCount() * (rowH + rowGap);
        return Math.max(0, content - (menuY + menuH - listY));
    }

    private float[] goBtn(int i) {
        return new float[]{menuX + 335 * S, rowY(i) + 30 * S, 33 * S};
    }

    private float[] massBtn(int i) {
        return new float[]{menuX + 295 * S, rowY(i) + 30 * S, 33 * S};
    }

    private boolean massLearned() {
        var data = minecraft.player.getData(ModAttachments.ABILITY_DATA);
        return data.isSkillLearned(Teleporter.MASS_TELEPORT);
    }

    private float[] clearBtn(int i) {
        return new float[]{menuX + 375 * S, rowY(i) + 30 * S, 33 * S};
    }

    private static boolean in(double mx, double my, float[] b) {
        return mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[2];
    }

    private boolean inRow(double mx, double my, int i) {
        float y = rowY(i);
        return mx >= menuX && mx <= menuX + menuW && my >= y && my <= y + rowH && my >= listY && my <= menuY + menuH;
    }

    // ---- render ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!minecraft.player.getData(ModAttachments.LOC_TELEPORT_DATA).spots().equals(shown)) {
            rebuildRows();
            listTime = Util.getMillis();
        }
        double t = seconds(openTime), tl = seconds(listTime);
        float unroll = blend(t, 0, 0.4);
        int top = Math.round(menuY), left = Math.round(menuX);
        int right = Math.round(menuX + menuW), bottom = Math.round(menuY + menuH * unroll);

        RenderSystem.enableBlend();
        g.fill(left, top, right, bottom, 0x80353535);
        outline(g, left, top, right, bottom, 0x9E7A929C);

        g.enableScissor(left, Math.round(listY), right, bottom);
        Row hovered = null;
        float hoveredY = 0;
        int hoveredAdd = -1;
        for (int i = 0; i < rowCount(); i++) {
            float y = rowY(i);
            if (y + rowH < listY || y > menuY + menuH) {
                continue;
            }
            boolean hover = inRow(mouseX, mouseY, i);
            float a = blend(tl, i * ELEM_STEP, 0.2) * (hover ? 0.4f : 0.1f);
            g.fill(left, Math.round(y), right, Math.round(y + rowH), ((int) (a * 255) << 24) | 0xFFFFFF);
            float textA = blend(tl, i * ELEM_STEP + 0.1, 0.1);
            if (i < rows.size()) {
                Row r = rows.get(i);
                text(g, Component.literal(r.spot().name()), menuX + 45 * S, y + rowH / 2f, 43, withAlpha(r.usable() ? TEXT_NORMAL : TEXT_DISABLED, textA));
                if (r.usable()) {
                    icon(g, ICON_GO, goBtn(i), blend(tl, i * ELEM_STEP + 0.03, 0.1) * (in(mouseX, mouseY, goBtn(i)) ? 1f : 0.7f));
                }
                if (Boolean.TRUE.equals(r.massUsable())) {
                    icon(g, ICON_MASS, massBtn(i), blend(tl, i * ELEM_STEP + 0.02, 0.1) * (in(mouseX, mouseY, massBtn(i)) ? 1f : 0.7f));
                }
                icon(g, ICON_CLEAR, clearBtn(i), blend(tl, i * ELEM_STEP + 0.05, 0.1) * (in(mouseX, mouseY, clearBtn(i)) ? 1f : 0.7f));
                if (hover) {
                    hovered = r;
                    hoveredY = y;
                }
            } else {
                float addA = blend(tl, i * ELEM_STEP, 0.2) * (editing ? 0.8f : 0.4f);
                if (editing) {
                    input.setX(Math.round(menuX + 45 * S));
                    input.setY(Math.round(y + rowH / 2f - 4));
                } else {
                    text(g, Component.translatable("ability.academycraft.loctp.add"), menuX + 45 * S, y + rowH / 2f, 43,
                            withAlpha(0xFF000000 | ADD_TEXT, addA));
                }
                icon(g, ICON_CHECK, clearBtn(i), blend(tl, i * ELEM_STEP, 0.1) * (in(mouseX, mouseY, clearBtn(i)) ? 1f : 0.7f));
                if (hover) {
                    hoveredAdd = i;
                    hoveredY = y;
                }
            }
        }
        g.disableScissor();
        super.render(g, mouseX, mouseY, partialTick); // the name box

        // info box, level with the hovered row
        List<Component> info = null;
        if (hovered != null) {
            info = hovered.info();
        } else if (hoveredAdd >= 0) {
            Vec3 p = minecraft.player.position();
            info = List.of(Component.literal(minecraft.player.level().dimension().location().toString()),
                    Component.literal(String.format("(%.0f, %.0f, %.0f)", p.x, p.y, p.z)));
        }
        if (info != null && unroll >= 1) {
            drawInfo(g, info, hoveredY);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // The original drew nothing behind its panels: the world stays visible.
    }

    private void drawInfo(GuiGraphics g, List<Component> lines, float y) {
        float scale = 40 * S / font.lineHeight;
        int maxW = 0;
        for (Component c : lines) {
            maxW = Math.max(maxW, font.width(AcademyFont.of(c)));
        }
        float w = maxW * scale + 2 * 20 * S, h = lines.size() * 42 * S + 2 * 20 * S;
        float right = menuX - 6, left = right - w;
        int l = Math.round(left), tp = Math.round(y), r = Math.round(right), b = Math.round(y + h);
        g.fill(l, tp, r, b, 0x80353535);
        outline(g, l, tp, r, b, 0x9E7A929C);
        for (int i = 0; i < lines.size(); i++) {
            Component c = AcademyFont.of(lines.get(i));
            float tw = font.width(c) * scale;
            g.pose().pushPose();
            g.pose().translate(right - 20 * S - tw, y + 20 * S + 42 * S * i, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, c, 0, 0, TEXT_NORMAL, false);
            g.pose().popPose();
        }
    }

    private void text(GuiGraphics g, Component c, float x, float centreY, float size, int argb) {
        if ((argb >>> 24) < 5) {
            return;
        }
        float scale = size * S / font.lineHeight;
        g.pose().pushPose();
        g.pose().translate(x, centreY - font.lineHeight * scale / 2f, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, AcademyFont.of(c), 0, 0, argb, false);
        g.pose().popPose();
    }

    private void icon(GuiGraphics g, ResourceLocation tex, float[] b, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(0xC1 / 255f, 0xCF / 255f, 0xD5 / 255f, alpha);
        g.pose().pushPose();
        g.pose().translate(b[0], b[1], 0);
        g.pose().scale(b[2] / 48f, b[2] / 48f, 1);
        g.blit(tex, 0, 0, 0, 0, 48, 48, 48, 48);
        g.pose().popPose();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static void outline(GuiGraphics g, int l, int t, int r, int b, int c) {
        g.fill(l - 1, t - 1, r + 1, t, c);
        g.fill(l - 1, b, r + 1, b + 1, c);
        g.fill(l - 1, t, l, b, c);
        g.fill(r, t, r + 1, b, c);
    }

    private static int withAlpha(int argb, float a) {
        return ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | (argb & 0xFFFFFF);
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (int i = 0; i < rowCount(); i++) {
                if (!inRow(mx, my, i)) {
                    continue;
                }
                if (i < rows.size()) {
                    Row r = rows.get(i);
                    boolean go = r.usable() && in(mx, my, goBtn(i));
                    boolean mass = Boolean.TRUE.equals(r.massUsable()) && in(mx, my, massBtn(i));
                    if (go || mass) {
                        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.TP_TP.get(), 1f, 0.5f));
                        PacketDistributor.sendToServer(new ServerboundLocTeleportPayload(
                                mass ? ServerboundLocTeleportPayload.MASS_GO : ServerboundLocTeleportPayload.GO, r.index(), ""));
                        onClose();
                    } else if (in(mx, my, clearBtn(i))) {
                        PacketDistributor.sendToServer(new ServerboundLocTeleportPayload(ServerboundLocTeleportPayload.REMOVE, r.index(), ""));
                    }
                    return true;
                }
                if (editing && in(mx, my, clearBtn(i))) {
                    confirm();
                } else if (!editing) {
                    editing = true;
                    input.setValue("");
                    input.visible = true;
                    setFocused(input);
                    input.setFocused(true);
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void confirm() {
        if (rows.size() < LocTeleportData.MAX_LOCATIONS) {
            PacketDistributor.sendToServer(new ServerboundLocTeleportPayload(ServerboundLocTeleportPayload.ADD, 0, input.getValue()));
        } else {
            minecraft.player.displayClientMessage(Component.translatable("ability.academycraft.loctp.full", LocTeleportData.MAX_LOCATIONS), true);
        }
        editing = false;
        input.visible = false;
        input.setFocused(false);
        setFocused(null);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (editing && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            confirm();
            return true;
        }
        if (editing && key == GLFW.GLFW_KEY_ESCAPE) {
            editing = false;
            input.visible = false;
            setFocused(null);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Mth.clamp(scroll - (float) sy * (rowH + rowGap), 0, maxScroll());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
