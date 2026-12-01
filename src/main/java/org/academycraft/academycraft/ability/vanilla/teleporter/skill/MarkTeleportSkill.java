package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.sound.ModSounds;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Mark Teleport (L2, "Self" path; original {@code MarkTeleport}, "same as before"): hold to mark where you look -- the
 * mark (the original's ghost figure, client.TpMarkClient, seen only by you) reaches 2 blocks further each tick, up to 25 -> 60 blocks or what your CP can pay for --
 * release to teleport there. Under 3 blocks nothing happens.
 * <p>Original values: CP 12 -> 4 per block travelled, overload 40 -> 20, cooldown 30 -> 0 ticks, exp +0.00018 per block.
 * Landing spot: the original nudged a fixed amount off the face it hit; here the player is placed standing on /
 * against / under that face and pulled back along the sight line until their body fits (never inside blocks).
 */
public class MarkTeleportSkill extends Skill {

    private static final double MIN_DISTANCE = 3.0;

    public MarkTeleportSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    private static float cpPerBlock(float exp) {
        return Mth.lerp(exp, 12f, 4f);
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!Teleporter.ready(player, getId())) {
            return false;
        }
        Teleporter.sound(player.serverLevel(), player.position(), ModSounds.TP_PRE.get(), 0.4f, 1f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        Vec3 dest = destination(player, data.getSkillExp(getId()), elapsedTicks);
        boolean valid = player.position().distanceTo(dest) >= MIN_DISTANCE;
        PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(-1, dest.x, dest.y, dest.z,
                ClientboundTpMarkerPayload.MARK | (valid ? ClientboundTpMarkerPayload.AVAILABLE : 0)));
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(-1, 0, 0, 0,
                ClientboundTpMarkerPayload.MARK | ClientboundTpMarkerPayload.CLEAR));
        float exp = data.getSkillExp(getId());
        Vec3 dest = destination(player, exp, elapsedTicks);
        double distance = player.position().distanceTo(dest);
        if (distance < MIN_DISTANCE || !Teleporter.consume(player, Mth.lerp(exp, 40f, 20f), (float) distance * cpPerBlock(exp))) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Teleporter.puff(level, player.position(), player.getBbHeight());
        Teleporter.move(player, dest);
        Teleporter.puff(level, dest, player.getBbHeight());
        Teleporter.sound(level, dest, ModSounds.TP_TP.get(), 0.5f, 1f);
        data.addSkillExp(this, 0.00018f * (float) distance);
        Teleporter.trainRange(player);
        player.syncData(ModAttachments.ABILITY_DATA);
        Teleporter.cooldown(player, getId(), Math.round(Mth.lerp(exp, 30f, 0f)));
    }

    /** How far the mark reaches after {@code ticks}: 2 blocks per tick, capped by mastery and by the CP you have. */
    private static double reach(ServerPlayer player, float exp, int ticks) {
        double max = Mth.lerp(exp, 25f, 60f) * Teleporter.rangeMultiplier(player); // Space Fluctuation
        double byCp = player.getData(ModAttachments.CP_DATA).getCp() / cpPerBlock(exp);
        return Math.min((ticks + 1) * 2.0, Math.min(max, byCp));
    }

    /** FEET position the player would land at. */
    public static Vec3 destination(ServerPlayer player, float exp, int ticks) {
        ServerLevel level = player.serverLevel();
        double dist = reach(player, exp, ticks);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(dist));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        EntityHitResult ent = ProjectileUtil.getEntityHitResult(level, player, eye, stop, new AABB(eye, stop).inflate(1.0),
                e -> e != player && e.isAlive() && e.isPickable() && !e.isSpectator());
        Vec3 feet;
        if (ent != null) {
            Entity e = ent.getEntity();
            feet = new Vec3(e.getX(), e.getY() + e.getBbHeight(), e.getZ()); // stand on top of it
        } else if (block.getType() == HitResult.Type.MISS) {
            feet = end.subtract(0, player.getEyeHeight(), 0);
        } else {
            Vec3 hit = block.getLocation();
            Direction side = block.getDirection();
            BlockPos bp = block.getBlockPos();
            feet = switch (side) {
                case UP -> hit;
                case DOWN -> hit.subtract(0, player.getBbHeight() + 0.05, 0);
                default -> new Vec3(hit.x + side.getStepX() * 0.35, bp.getY(), hit.z + side.getStepZ() * 0.35);
            };
        }
        return fit(player, feet, look);
    }

    /** Pulls {@code feet} back along the sight line (and tries one block up) until the player's body fits. */
    private static Vec3 fit(ServerPlayer player, Vec3 feet, Vec3 look) {
        ServerLevel level = player.serverLevel();
        Vec3 back = new Vec3(look.x, 0, look.z);
        back = back.lengthSqr() < 1.0E-6 ? Vec3.ZERO : back.normalize().scale(-0.25);
        Vec3 p = feet;
        for (int i = 0; i < 40; i++) {
            if (free(player, p)) {
                return p;
            }
            if (free(player, p.add(0, 1, 0))) {
                return p.add(0, 1, 0);
            }
            p = p.add(back).add(0, look.y > 0 ? -0.1 : 0.1, 0);
            if (p.distanceToSqr(player.position()) < 1) {
                break;
            }
        }
        return player.position();
    }

    private static boolean free(ServerPlayer player, Vec3 feet) {
        AABB box = player.getDimensions(player.getPose()).makeBoundingBox(feet).deflate(0.01);
        return player.serverLevel().noCollision(player, box);
    }
}
