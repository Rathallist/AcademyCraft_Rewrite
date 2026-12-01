package org.academycraft.academycraft.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.FlashingSkill;
import org.academycraft.academycraft.network.ServerboundTpInputPayload;

/**
 * Client half of Flashing (original Flashing.MainContext's client part): while the mode is on, W/A/S/D/Space don't
 * move you; releasing one sends the blink (no aiming mark -- user feedback 2026-12-01). After each blink the original GravityCancellor keeps you
 * hovering: +0.072 upward speed a tick while airborne (nearly cancels gravity) for 30 ticks.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class FlashingClient {

    private static final int HOVER_TICKS = 30;
    private static boolean active;
    private static int held = -1, hover;

    private FlashingClient() {
    }

    public static void setActive(boolean on) {
        active = on;
        held = -1;
    }

    private static KeyMapping key(Minecraft mc, int dir) {
        return switch (dir) {
            case FlashingSkill.DIR_BACK -> mc.options.keyDown;
            case FlashingSkill.DIR_LEFT -> mc.options.keyLeft;
            case FlashingSkill.DIR_RIGHT -> mc.options.keyRight;
            case FlashingSkill.DIR_UP -> mc.options.keyJump;
            default -> mc.options.keyUp;
        };
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            active = false;
            return;
        }
        if (hover > 0) {
            hover--;
            if (!mc.player.onGround()) {
                Vec3 v = mc.player.getDeltaMovement();
                mc.player.setDeltaMovement(v.x, v.y + 0.072, v.z);
            } else {
                hover = 0;
            }
        }
        if (!active || mc.screen != null) {
            return;
        }
        if (held >= 0 && !key(mc, held).isDown()) {
            PacketDistributor.sendToServer(new ServerboundTpInputPayload(ServerboundTpInputPayload.FLASH, held, ""));
            held = -1;
            hover = HOVER_TICKS;
            return;
        }
        if (held < 0) {
            for (int d = 0; d <= FlashingSkill.DIR_UP; d++) {
                if (key(mc, d).isDown()) {
                    held = d;
                    break;
                }
            }
        }
    }

    /** Flashing replaces walking with blinking. */
    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!active) {
            return;
        }
        var in = event.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
    }
}
