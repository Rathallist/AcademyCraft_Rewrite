package org.academycraft.academycraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.network.ServerboundTpInputPayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Asport through a map: the held filled map drawn large (vanilla map renderer, with its markers); the cursor shows the
 * world coordinates under it; a click asks the server to put you on the ground there (AsportSkill.mapClick).
 */
public class AsportMapScreen extends Screen {

    private final int hand;
    private int left, top, size;

    private AsportMapScreen(int hand) {
        super(Component.translatable("ability.skill.academycraft.asport.name"));
        this.hand = hand;
    }

    public static void open(int hand) {
        Minecraft.getInstance().setScreen(new AsportMapScreen(hand));
    }

    private ItemStack stack() {
        return minecraft.player.getItemInHand(InteractionHand.values()[Math.max(0, Math.min(1, hand))]);
    }

    @Override
    protected void init() {
        size = Math.max(128, Math.min(width, height) - 40);
        left = (width - size) / 2;
        top = (height - size) / 2;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ItemStack s = stack();
        MapId id = s.get(DataComponents.MAP_ID);
        MapItemSavedData data = id == null ? null : MapItem.getSavedData(id, minecraft.level);
        if (data == null) {
            onClose();
            return;
        }
        g.fill(left - 3, top - 3, left + size + 3, top + size + 3, 0xFF7A929C);
        g.pose().pushPose();
        g.pose().translate(left, top, 1);
        g.pose().scale(size / 128f, size / 128f, 1);
        var buffers = minecraft.renderBuffers().bufferSource();
        minecraft.gameRenderer.getMapRenderer().render(g.pose(), buffers, id, data, false, LightTexture.FULL_BRIGHT);
        buffers.endBatch();
        g.pose().popPose();
        int[] uv = uv(mouseX, mouseY);
        if (uv != null) {
            int scale = 1 << data.scale;
            int x = data.centerX + (uv[0] - 64) * scale, z = data.centerZ + (uv[1] - 64) * scale;
            Component c = Component.translatable("ability.academycraft.asport.map_hint", x, z);
            g.drawString(font, c, (width - font.width(c)) / 2, top + size + 8, 0xFFC1CFD5, true);
        }
    }

    private int[] uv(double mx, double my) {
        if (mx < left || my < top || mx >= left + size || my >= top + size) {
            return null;
        }
        return new int[]{(int) ((mx - left) * 128 / size), (int) ((my - top) * 128 / size)};
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int[] uv = uv(mx, my);
        if (button == 0 && uv != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.TP_TP.get(), 1f, 0.5f));
            PacketDistributor.sendToServer(new ServerboundTpInputPayload(ServerboundTpInputPayload.ASPORT_MAP,
                    hand * 16384 + uv[0] * 128 + uv[1], ""));
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
