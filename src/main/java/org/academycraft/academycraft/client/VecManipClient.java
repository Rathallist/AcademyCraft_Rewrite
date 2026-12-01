package org.academycraft.academycraft.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.network.ServerboundVecTactilePayload;

/**
 * Tactile Telekinesis (strength) movement, client side (player motion is client-authoritative): while the toggle is on,
 * CROUCH on the ground to charge (up to {@link #MAX_CHARGE} ticks), then JUMP = super jump; SPRINT + JUMP = dash
 * forward. The server is told so it can charge the cost (VecManipEvents.onTactileMove; can't pay -> Tactile off).
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class VecManipClient {

    private static final int MIN_CHARGE = 10, MAX_CHARGE = 50, RELEASE_GRACE = 6;
    /** Super jump vertical speed: base jump + this x charge (full charge ~ 9-10 blocks up). */
    private static final double SUPER_JUMP_EXTRA = 1.05, DASH_SPEED = 1.3, DASH_LIFT = 0.45;

    private static int charge, sinceRelease;

    private VecManipClient() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.getData(ModAttachments.VECMANIP_DATA).tactile()
                || org.academycraft.academycraft.entity.CurrentWingEntity.localWings() != null) {
            charge = 0;
            return;
        }
        if (player.isCrouching() && player.onGround()) {
            charge = Math.min(MAX_CHARGE, charge + 1);
            sinceRelease = 0;
            if (charge >= MIN_CHARGE && charge % 5 == 0) {
                int bars = Math.round(10f * charge / MAX_CHARGE);
                player.displayClientMessage(Component.literal("|".repeat(bars) + ".".repeat(10 - bars)).withStyle(ChatFormatting.AQUA), true);
            }
        } else if (charge > 0 && ++sinceRelease > RELEASE_GRACE) {
            charge = 0; // stood up without jumping: charge lost
        }
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.getEntity() != player || player == null || !player.getData(ModAttachments.VECMANIP_DATA).tactile()
                || org.academycraft.academycraft.entity.CurrentWingEntity.localWings() != null) {
            return; // flying: Space / Shift steer the flight, no super jump / dash
        }
        Vec3 v = player.getDeltaMovement();
        if (charge >= MIN_CHARGE) {
            float c = (float) charge / MAX_CHARGE;
            player.setDeltaMovement(v.x, v.y + SUPER_JUMP_EXTRA * c, v.z);
            PacketDistributor.sendToServer(new ServerboundVecTactilePayload(true, c));
            charge = 0;
        } else if (player.isSprinting()) {
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z).normalize().scale(DASH_SPEED);
            player.setDeltaMovement(v.x + flat.x, Math.max(v.y, DASH_LIFT), v.z + flat.z);
            PacketDistributor.sendToServer(new ServerboundVecTactilePayload(false, 0f));
        }
    }
}
