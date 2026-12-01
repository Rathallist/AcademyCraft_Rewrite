package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.network.ClientboundTpStatePayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Flashing (L4, "Self" path; original {@code Flashing}, user rework 2026-12-01): press to turn Flashing ON (press
 * again to turn it off -- no time limit). While on, W/A/S/D (+ Space = straight up) no longer walk: press and RELEASE
 * one (client.FlashingClient; no aiming mark -- user feedback) to blink 12 -> 18 blocks
 * (x Space Fluctuation), stopping short of walls; after each blink you hover briefly (original GravityCancellor,
 * client side). No fall damage while it's on.
 * <p>Costs (user: each jump costs CP AND overload, unlike the original's locked overload): turning on CP 80 -> 60 +
 * overload 50 -> 30 (original 80/250 start costs were for a timed mode); each blink CP 90 -> 60, overload 25 -> 15,
 * x (1 + 0.35 per blink already in the current CHAIN -- blinks less than 2 s apart; user: consecutive blinks cost more
 * and more); it switches off by itself when you can't pay. Cooldown after turning off 10 -> 5 s (original 45 -> 20 s after its time
 * limit). Exp +0.002 per blink (original).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public class FlashingSkill extends Skill {

    /** Blink directions (relative to where you look, original dirs[] + Space up). */
    public static final int DIR_FORWARD = 0, DIR_BACK = 1, DIR_LEFT = 2, DIR_RIGHT = 3, DIR_UP = 4;

    private static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
    /** Blink chains: {blinks so far, game time of the last one}. A pause over CHAIN_RESET ticks starts a new chain. */
    private static final java.util.Map<UUID, long[]> CHAIN = new ConcurrentHashMap<>();
    private static final int CHAIN_RESET = 40;
    private static final float CHAIN_STEP = 0.35f;

    public FlashingSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    public static boolean isActive(Player player) {
        return ACTIVE.contains(player.getUUID());
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (ACTIVE.contains(player.getUUID())) {
            stop(player, true);
            return true;
        }
        if (!Teleporter.ready(player, getId())) {
            return true;
        }
        float exp = data.getSkillExp(getId());
        if (!Teleporter.consume(player, Mth.lerp(exp, 50f, 30f), Mth.lerp(exp, 80f, 60f))) {
            return true;
        }
        ACTIVE.add(player.getUUID());
        PacketDistributor.sendToPlayer(player, new ClientboundTpStatePayload(ClientboundTpStatePayload.FLASHING, 1));
        Teleporter.sound(player.serverLevel(), player.position(), ModSounds.TP_PRE.get(), 0.5f, 1.2f);
        player.displayClientMessage(Component.translatable("ability.academycraft.flashing.on").withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    public static void stop(ServerPlayer player, boolean cooldown) {
        CHAIN.remove(player.getUUID());
        if (!ACTIVE.remove(player.getUUID())) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new ClientboundTpStatePayload(ClientboundTpStatePayload.FLASHING, 0));
        player.displayClientMessage(Component.translatable("ability.academycraft.flashing.off").withStyle(ChatFormatting.GRAY), true);
        if (cooldown) {
            float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Teleporter.FLASHING);
            Teleporter.cooldown(player, Teleporter.FLASHING, Math.round(Mth.lerp(exp, 200f, 100f)));
        }
    }

    /** A blink (ServerboundTpInputPayload.FLASH). */
    public static void blink(ServerPlayer player, int dir) {
        if (!ACTIVE.contains(player.getUUID()) || !Teleporter.learned(player, Teleporter.FLASHING)) {
            return;
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Teleporter.FLASHING);
        Vec3 dest = destination(player, dir, exp, Teleporter.rangeMultiplier(player));
        if (dest == null) {
            return;
        }
        long now = player.level().getGameTime();
        long[] chain = CHAIN.computeIfAbsent(player.getUUID(), u -> new long[]{0, 0});
        if (now - chain[1] > CHAIN_RESET) {
            chain[0] = 0;
        }
        float mult = 1f + CHAIN_STEP * chain[0];
        if (!Teleporter.consume(player, Mth.lerp(exp, 25f, 15f) * mult, Mth.lerp(exp, 90f, 60f) * mult)) {
            stop(player, true);
            return;
        }
        chain[0]++;
        chain[1] = now;
        if (chain[0] > 1) {
            player.displayClientMessage(Component.translatable("ability.academycraft.flashing.chain", chain[0],
                    Math.round((mult + CHAIN_STEP - 1f) * 100)).withStyle(ChatFormatting.GOLD), true);
        }
        ServerLevel level = player.serverLevel();
        Teleporter.puff(level, player.position(), player.getBbHeight());
        Teleporter.move(player, dest);
        Teleporter.sound(level, dest, ModSounds.TP_FLASHING.get(), 0.5f, 1f);
        Teleporter.addExp(player, Teleporter.FLASHING, 0.002f);
        Teleporter.trainRange(player);
    }

    /** World direction of a blink: forward/back/left/right follow your yaw AND pitch (original), up is straight up. */
    public static Vec3 direction(Player player, int dir) {
        if (dir == DIR_UP) {
            return new Vec3(0, 1, 0);
        }
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1.0E-6 ? Vec3.directionFromRotation(0, player.getYRot() + 90).scale(-1) : right.normalize();
        return switch (dir) {
            case DIR_BACK -> look.scale(-1);
            case DIR_LEFT -> right.scale(-1);
            case DIR_RIGHT -> right;
            default -> look;
        };
    }

    /**
     * Feet position of a blink (shared by the server and the client preview): {@code 12 -> 18 x rangeMult} blocks from
     * the eyes along {@link #direction}, stopping in front of the first block hit, pulled back until the body fits.
     */
    public static Vec3 destination(Player player, int dir, float exp, float rangeMult) {
        double dist = Mth.lerp(exp, 12f, 18f) * rangeMult;
        Vec3 d = direction(player, dir);
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(d.scale(dist));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 stop = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
        if (hit.getType() != HitResult.Type.MISS && hit.getDirection() == Direction.UP) {
            stop = stop.add(0, player.getEyeHeight(), 0); // landing on a floor: stand on it
        }
        Vec3 step = d.scale(-0.4);
        Vec3 p = stop.subtract(0, player.getEyeHeight(), 0);
        for (int i = 0; i < 60; i++) {
            AABB box = player.getDimensions(player.getPose()).makeBoundingBox(p).deflate(0.01);
            if (player.level().noCollision(player, box)) {
                return p.distanceToSqr(player.position()) < 1 ? null : p;
            }
            p = p.add(step);
        }
        return null;
    }

    // ---- lifecycle ----

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ACTIVE.contains(player.getUUID())) {
            return;
        }
        player.resetFallDistance(); // blinking and hovering never hurt
        if (!player.isAlive() || !Teleporter.learned(player, Teleporter.FLASHING)) {
            stop(player, false);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity().getUUID());
        CHAIN.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            stop(p, true);
        }
    }
}
