package org.academycraft.academycraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.network.ClientboundCloneListPayload;
import org.academycraft.academycraft.network.ServerboundCloneNetworkPayload;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

/**
 * Radio Noise network status: every clone you own (from the server's registry -- including ones in
 * unloaded chunks or other dimensions) with name, level, behaviour, health, location and distance, plus
 * the bonuses your network gives you. Opened by using Radio Noise without looking at a clone. Scrolls
 * with the mouse wheel.
 * <p>
 * Editing: click a row to select it, then rename it / move it with the bottom bar. The list order is the
 * awakened network's sacrifice priority -- the bottom clone absorbs overload first. The header button
 * turns overload sharing on/off. Every edit goes to the server, which answers with a fresh list that
 * {@link #open} applies to this same screen (keeping the selection and the name being typed).
 */
public class CloneListScreen extends Screen {

    private static final int ROW_H = 24, PANEL_W = 300, BAR_H = 22;
    private static final UUID NONE = new UUID(0, 0);

    private List<ClientboundCloneListPayload.Entry> clones;
    private int regenBonus, networkSize, capacityBonus;
    private boolean sharing;
    private int scroll;
    private UUID selected;

    private EditBox nameBox;
    private Button saveButton, upButton, downButton, sharingButton;

    private CloneListScreen(ClientboundCloneListPayload payload) {
        super(Component.translatable("gui.academycraft.clone_list.title"));
        apply(payload);
    }

    public static void open(ClientboundCloneListPayload payload) {
        if (Minecraft.getInstance().screen instanceof CloneListScreen screen) {
            screen.apply(payload);
            screen.refreshWidgets(false);
        } else {
            Minecraft.getInstance().setScreen(new CloneListScreen(payload));
        }
    }

    private void apply(ClientboundCloneListPayload payload) {
        this.clones = payload.clones();
        this.regenBonus = payload.regenBonusPercent();
        this.networkSize = payload.networkSize();
        this.capacityBonus = payload.capacityBonusPercent();
        this.sharing = payload.sharingEnabled();
        if (selected != null && indexOf(selected) < 0) {
            selected = null; // It died.
        }
        scroll = Mth.clamp(scroll, 0, Math.max(0, clones.size() - visibleRows()));
    }

    private int indexOf(UUID id) {
        for (int i = 0; i < clones.size(); i++) {
            if (clones.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private int x0() {
        return (width - PANEL_W) / 2;
    }

    private int listTop() {
        return 70;
    }

    private int barY() {
        return height - 12 - BAR_H;
    }

    private int visibleRows() {
        return Math.max(1, (barY() - 4 - listTop()) / ROW_H);
    }

    @Override
    protected void init() {
        int x0 = x0();
        sharingButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(ServerboundCloneNetworkPayload.Action.TOGGLE_SHARING))
                .bounds(x0 + PANEL_W - 130, 10, 130, 16).build());
        int by = barY();
        nameBox = addRenderableWidget(new EditBox(font, x0, by + 2, PANEL_W - 110, 18, Component.empty()));
        nameBox.setMaxLength(ServerboundCloneNetworkPayload.MAX_NAME_LENGTH);
        saveButton = addRenderableWidget(Button.builder(Component.translatable("gui.academycraft.clone_list.save"), b -> rename())
                .bounds(x0 + PANEL_W - 104, by + 2, 50, 18).build());
        upButton = addRenderableWidget(Button.builder(Component.literal("▲"), b -> send(ServerboundCloneNetworkPayload.Action.MOVE_UP))
                .bounds(x0 + PANEL_W - 50, by + 2, 24, 18).build());
        downButton = addRenderableWidget(Button.builder(Component.literal("▼"), b -> send(ServerboundCloneNetworkPayload.Action.MOVE_DOWN))
                .bounds(x0 + PANEL_W - 24, by + 2, 24, 18).build());
        refreshWidgets(true);
    }

    /** Syncs widget state with the data; {@code resetName} reloads the name box from the selected clone. */
    private void refreshWidgets(boolean resetName) {
        if (nameBox == null) {
            return;
        }
        sharingButton.setMessage(Component.translatable(sharing ? "gui.academycraft.clone_list.sharing_on"
                : "gui.academycraft.clone_list.sharing_off"));
        sharingButton.visible = capacityBonus >= 0; // Only meaningful once the network is awakened.
        int idx = selected == null ? -1 : indexOf(selected);
        boolean has = idx >= 0;
        nameBox.active = has;
        nameBox.setEditable(has);
        nameBox.setHint(has ? Component.empty() : Component.translatable("gui.academycraft.clone_list.name_hint"));
        if (resetName) {
            nameBox.setValue(has ? clones.get(idx).name() : "");
        }
        saveButton.active = has;
        upButton.active = has && idx > 0;
        downButton.active = has && idx < clones.size() - 1;
    }

    private void send(ServerboundCloneNetworkPayload.Action action) {
        PacketDistributor.sendToServer(new ServerboundCloneNetworkPayload(action, selected == null ? NONE : selected, ""));
        if (action != ServerboundCloneNetworkPayload.Action.TOGGLE_SHARING && selected != null) {
            // Keep the moved clone in view.
            int idx = indexOf(selected) + (action == ServerboundCloneNetworkPayload.Action.MOVE_UP ? -1 : 1);
            if (idx < scroll) {
                scroll = Math.max(0, idx);
            } else if (idx >= scroll + visibleRows()) {
                scroll = Math.min(Math.max(0, clones.size() - visibleRows()), idx - visibleRows() + 1);
            }
        }
    }

    private void rename() {
        if (selected != null) {
            PacketDistributor.sendToServer(new ServerboundCloneNetworkPayload(ServerboundCloneNetworkPayload.Action.RENAME,
                    selected, nameBox.getValue()));
            nameBox.setFocused(false);
            setFocused(null);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameBox != null && nameBox.isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            rename();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int x0 = x0();
        if (button == 0 && mouseX >= x0 && mouseX < x0 + PANEL_W && mouseY >= listTop()) {
            int row = (int) ((mouseY - listTop()) / ROW_H);
            int idx = scroll + row;
            if (row < visibleRows() && idx < clones.size() && mouseY - listTop() - row * ROW_H < ROW_H - 2) {
                UUID id = clones.get(idx).id();
                selected = id.equals(selected) ? null : id;
                refreshWidgets(true);
                return true;
            }
        }
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x0 = x0();
        g.fill(x0 - 6, 6, x0 + PANEL_W + 6, height - 6, 0xC0101018);
        g.renderOutline(x0 - 6, 6, PANEL_W + 12, height - 12, 0x88FFFFFF);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x0 = x0();
        g.drawString(font, AcademyFont.of(title), x0, 14, 0xFFFFFFFF, false);
        g.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.clone_list.summary",
                clones.size(), networkSize, regenBonus)), x0, 30, 0xFF8FE0FF, false);
        Component awakened = capacityBonus >= 0
                ? Component.translatable("gui.academycraft.clone_list.awakened", capacityBonus)
                : Component.translatable("gui.academycraft.clone_list.dormant");
        g.drawString(font, AcademyFont.of(awakened), x0, 42, capacityBonus >= 0 ? 0xFFFFD27F : 0xFF808080, false);
        boolean sacrificing = capacityBonus >= 0 && sharing;
        if (sacrificing) {
            g.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.clone_list.order_hint")),
                    x0, 54, 0xFFB0B0B0, false);
        }
        if (clones.isEmpty()) {
            g.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.clone_list.none")), x0, listTop() + 4, 0xFF909090, false);
            return;
        }
        UUID next = null;
        if (sacrificing) {
            for (int i = clones.size() - 1; i >= 0; i--) {
                if (!clones.get(i).possessed()) {
                    next = clones.get(i).id();
                    break;
                }
            }
        }
        var player = Minecraft.getInstance().player;
        String here = player == null ? "" : player.level().dimension().location().toString();
        int y = listTop();
        for (int i = scroll; i < Math.min(clones.size(), scroll + visibleRows()); i++) {
            ClientboundCloneListPayload.Entry c = clones.get(i);
            boolean sel = c.id().equals(selected);
            boolean hover = mouseX >= x0 && mouseX < x0 + PANEL_W && mouseY >= y && mouseY < y + ROW_H - 2;
            g.fill(x0, y, x0 + PANEL_W, y + ROW_H - 2, sel ? 0x6060B0FF : hover ? 0x58FFFFFF : 0x40FFFFFF);
            if (sel) {
                g.renderOutline(x0, y, PANEL_W, ROW_H - 2, 0xFF8FE0FF);
            }
            String mode = CloneEntity.Mode.values()[Mth.clamp(c.mode(), 0, CloneEntity.Mode.values().length - 1)].name().toLowerCase();
            String label = "#" + (i + 1) + (c.name().isEmpty() ? "" : " " + c.name());
            Component head = Component.translatable("gui.academycraft.clone_list.row", label, c.level(),
                    Component.translatable("gui.academycraft.clone_list.mode." + mode));
            g.drawString(font, AcademyFont.of(head), x0 + 4, y + 2, 0xFFFFFFFF, false);
            Component tag = c.possessed() ? Component.translatable("gui.academycraft.clone_list.possessed")
                    : c.id().equals(next) ? Component.translatable("gui.academycraft.clone_list.next") : null;
            if (tag != null) {
                g.drawString(font, AcademyFont.of(tag), x0 + PANEL_W - 4 - font.width(AcademyFont.of(tag)), y + 2,
                        c.possessed() ? 0xFFFFE070 : 0xFFFF9050, false);
            }
            String dim = c.dimension().substring(c.dimension().indexOf(':') + 1);
            String where = c.x() + ", " + c.y() + ", " + c.z() + "  (" + dim + ")";
            if (player != null && c.dimension().equals(here)) {
                where += "  " + (int) Math.sqrt(player.distanceToSqr(c.x() + 0.5, c.y(), c.z() + 0.5)) + "m";
            }
            g.drawString(font, where, x0 + 4, y + 12, 0xFFB0B0B0, false);
            // Health bar
            float frac = c.maxHealth() <= 0 ? 0 : Mth.clamp(c.health() / c.maxHealth(), 0, 1);
            int bx = x0 + PANEL_W - 64, by = y + 14;
            g.fill(bx, by, bx + 60, by + 4, 0xFF303030);
            g.fill(bx, by, bx + (int) (60 * frac), by + 4, frac > 0.5f ? 0xFF50D050 : frac > 0.25f ? 0xFFE0C040 : 0xFFE05040);
            y += ROW_H;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, clones.size() - visibleRows()));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
