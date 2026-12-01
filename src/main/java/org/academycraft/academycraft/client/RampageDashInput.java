package org.academycraft.academycraft.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ServerboundRampageDashPayload;

/**
 * Double-tap-a-movement-key dash while Rampage Dress is on -- port of the user's Fate addon
 * {@code ManaBurstDashInputHandler}: watches the real movement keybinds' {@link KeyMapping#isDown()} press
 * edges (not {@code consumeClick}, which vanilla movement already drains), and a second fresh press of the
 * same key within {@link #WINDOW_TICKS} asks the server to dash. Gated on the client's view of the effect
 * ({@link BodyEffectClient#isActive}); the server re-checks.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class RampageDashInput {

    private static final int WINDOW_TICKS = 12;

    private static final boolean[] wasDown = new boolean[4]; // 0 fwd, 1 back, 2 left, 3 right
    private static int lastEdgeDir = -1;
    private static int lastEdgeTick = Integer.MIN_VALUE;
    private static int tickCounter;
    private static boolean jumpWasDown;
    private static int airTicks;
    private static final int MIN_AIR_TICKS = 3;

    private RampageDashInput() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        tickCounter++;
        KeyMapping[] keys = {mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight};
        boolean heavenly = BodyEffectClient.isActive(player.getId(), BodyEffectClient.Kind.HEAVENLY);
        // Heavenly Garment double jump: a fresh jump press after being airborne for a few ticks (the server
        // checks charges). Not just "!onGround": by ClientTickEvent.Post the ground jump itself has already
        // lifted the player, so the initial jump press read as a mid-air one and spent the double jump at once.
        airTicks = player.onGround() ? 0 : airTicks + 1;
        boolean jumpDown = mc.options.keyJump.isDown();
        if (heavenly && mc.screen == null && jumpDown && !jumpWasDown && airTicks >= MIN_AIR_TICKS && !player.isInWater()
                && !player.getAbilities().flying) {
            PacketDistributor.sendToServer(new ServerboundRampageDashPayload(
                    org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressTracker.DOUBLE_JUMP));
        }
        jumpWasDown = jumpDown;
        if (mc.screen != null || !(heavenly || BodyEffectClient.isActive(player.getId(), BodyEffectClient.Kind.RAMPAGE))) {
            // No stale edge from before the effect was on.
            lastEdgeDir = -1;
            for (int i = 0; i < keys.length; i++) {
                wasDown[i] = keys[i].isDown();
            }
            return;
        }
        for (int i = 0; i < keys.length; i++) {
            boolean down = keys[i].isDown();
            boolean before = wasDown[i];
            wasDown[i] = down;
            if (!down || before) {
                continue; // only a fresh press counts
            }
            if (lastEdgeDir == i && tickCounter - lastEdgeTick <= WINDOW_TICKS) {
                lastEdgeDir = -1;
                PacketDistributor.sendToServer(new ServerboundRampageDashPayload(i));
            } else {
                lastEdgeDir = i;
                lastEdgeTick = tickCounter;
            }
        }
    }
}
