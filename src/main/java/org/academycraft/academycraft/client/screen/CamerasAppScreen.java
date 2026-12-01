package org.academycraft.academycraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ClientboundCameraListPayload;
import org.academycraft.academycraft.network.ServerboundCameraAppPayload;

/**
 * Cameras app (Data Terminal, installed with the first camera link; user 2026-12-01): every linked camera -- your
 * Personal Cameras and hacked ones -- with where it is and whether it can be watched now; View looks through it
 * (the terminal closes; mouse wheel switches camera, Esc leaves), Unlink forgets it. An Asport user can hold Asport
 * while watching to teleport there. The list comes from the server (contract.CameraService).
 */
public class CamerasAppScreen extends TerminalAppScreen {

    private static final int OK = 0xFF80FF80, BAD = 0xFFFF7070, INFO = 0xFF8FD8F0;
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/apps/cameras/icon.png");
    private static List<ClientboundCameraListPayload.Entry> entries = null;

    public CamerasAppScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.app_cameras"), parent);
    }

    public static void receive(ClientboundCameraListPayload payload) {
        entries = new ArrayList<>(payload.entries());
        if (Minecraft.getInstance().screen instanceof CamerasAppScreen s) {
            s.refresh();
        }
    }

    @Override
    protected void init() {
        entries = null;
        super.init();
        PacketDistributor.sendToServer(new ServerboundCameraAppPayload(ServerboundCameraAppPayload.LIST, 0));
    }

    @Override
    protected void buildRows() {
        if (entries == null) {
            addWrapped(Component.translatable("camera.academycraft.app.loading"), DIM);
            return;
        }
        if (entries.isEmpty()) {
            addWrapped(Component.translatable("camera.academycraft.app.empty"), DIM);
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            ClientboundCameraListPayload.Entry e = entries.get(i);
            final int idx = i;
            Component name = !e.name().isEmpty() ? Component.literal(e.name())
                    : Component.translatable(e.hacked() ? "camera.academycraft.app.hacked" : "camera.academycraft.app.personal", i + 1);
            Component status = e.online() ? Component.translatable("camera.academycraft.app.online")
                    : Component.translatable("camera.academycraft.app.offline");
            addCard(ICON, 32, name, e.online() ? OK : LINE, status, e.online() ? OK : BAD,
                    Component.translatable("camera.academycraft.app.where", e.x(), e.y(), e.z(), e.dimension()), DIM);
            rows.remove(rows.size() - 1); // the card's spacer: actions go first
            if (e.online()) {
                rows.add(new Row(Component.empty(), DIM, Component.translatable("camera.academycraft.app.view"), INFO,
                        () -> PacketDistributor.sendToServer(new ServerboundCameraAppPayload(ServerboundCameraAppPayload.VIEW, idx))));
            }
            rows.add(new Row(Component.empty(), DIM, Component.translatable("camera.academycraft.app.rename"), LINE,
                    () -> minecraft.setScreen(new CameraRenameScreen(this, idx, e.name()))));
            rows.add(new Row(Component.empty(), DIM, Component.translatable("camera.academycraft.app.unlink"), BAD,
                    () -> PacketDistributor.sendToServer(new ServerboundCameraAppPayload(ServerboundCameraAppPayload.UNLINK, idx))));
            rows.add(Row.text(Component.empty(), DIM));
        }
        addWrapped(Component.translatable("camera.academycraft.app.hint"), DIM);
    }
}
