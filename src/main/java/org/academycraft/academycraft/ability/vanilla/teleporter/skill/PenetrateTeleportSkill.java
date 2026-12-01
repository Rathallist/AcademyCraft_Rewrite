package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Penetrate Teleport (L4, "Replace" path; original {@code PenetrateTeleport}, "same as before"): HOLD -- the
 * original's ghost mark appears straight ahead THROUGH whatever is in the way; the MOUSE WHEEL moves it closer /
 * further (0.5 up to 10 -> 35 blocks, x Space Fluctuation, capped by what your CP can pay); RELEASE to teleport there.
 * The spot is pulled back along the sight line in 0.8-block steps until your body fits (original hasPlace).
 * <p>Original values: CP 14 -> 9 per block, overload 80 -> 50, cooldown 50 -> 30 ticks, exp +0.00014 per block. The
 * mark starts halfway (the original started at its max then you scrolled in).
 */
public class PenetrateTeleportSkill extends Skill {

    private static final Map<UUID, Float> DISTANCE = new ConcurrentHashMap<>();
    private static final float MIN_DIST = 0.5f;

    public PenetrateTeleportSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    private static float cpPerBlock(float exp) {
        return Mth.lerp(exp, 14f, 9f);
    }

    private static float maxDistance(ServerPlayer player, float exp) {
        float byCp = player.getData(ModAttachments.CP_DATA).getCp() / cpPerBlock(exp);
        return Math.min(Mth.lerp(exp, 10f, 35f) * Teleporter.rangeMultiplier(player), byCp);
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!Teleporter.ready(player, getId())) {
            return false;
        }
        DISTANCE.put(player.getUUID(), Mth.lerp(data.getSkillExp(getId()), 10f, 35f) * Teleporter.rangeMultiplier(player) / 2f);
        return true;
    }

    /** Mouse wheel while holding (ServerboundTpInputPayload.SCROLL). */
    public static void scroll(ServerPlayer player, int delta) {
        Float d = DISTANCE.get(player.getUUID());
        if (d == null) {
            return;
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Teleporter.PENETRATE_TELEPORT);
        DISTANCE.put(player.getUUID(), Mth.clamp(d + Math.signum(delta), MIN_DIST, Math.max(MIN_DIST, maxDistance(player, exp))));
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        Vec3 dest = destination(player, exp);
        boolean valid = dest != null;
        Vec3 at = valid ? dest : farPoint(player, exp); // invalid: red mark where you aim, not on yourself
        PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(-1, at.x, at.y, at.z,
                ClientboundTpMarkerPayload.MARK | ClientboundTpMarkerPayload.PENETRATE | (valid ? ClientboundTpMarkerPayload.AVAILABLE : 0)));
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(-1, 0, 0, 0,
                ClientboundTpMarkerPayload.MARK | ClientboundTpMarkerPayload.CLEAR));
        float exp = data.getSkillExp(getId());
        Vec3 dest = destination(player, exp);
        DISTANCE.remove(player.getUUID());
        if (dest == null) {
            return;
        }
        double distance = player.position().distanceTo(dest);
        if (!Teleporter.consume(player, Mth.lerp(exp, 80f, 50f), (float) distance * cpPerBlock(exp))) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Teleporter.puff(level, player.position(), player.getBbHeight());
        Teleporter.move(player, dest);
        Teleporter.puff(level, dest, player.getBbHeight());
        Teleporter.sound(level, dest, ModSounds.TP_TP.get(), 0.5f, 1f);
        data.addSkillExp(this, 0.00014f * (float) distance);
        player.syncData(ModAttachments.ABILITY_DATA);
        Teleporter.trainRange(player);
        Teleporter.cooldown(player, getId(), Math.round(Mth.lerp(exp, 50f, 30f)));
    }

    private static float chosen(ServerPlayer player, float exp) {
        return Math.min(DISTANCE.getOrDefault(player.getUUID(), MIN_DIST), maxDistance(player, exp));
    }

    /** Feet position of the aimed point at the chosen distance (for the red mark). */
    private static Vec3 farPoint(ServerPlayer player, float exp) {
        return player.getEyePosition().add(player.getLookAngle().scale(chosen(player, exp))).subtract(0, player.getEyeHeight(), 0);
    }

    /**
     * Feet position at the chosen distance straight ahead (through blocks), pulled back in 0.8-block steps until the
     * body fits (original hasPlace); at each step it also tries standing on the floor just below and the spots one /
     * two blocks up, so aiming slightly down at a wall still lands on the ground behind it. Null if never.
     */
    private static Vec3 destination(ServerPlayer player, float exp) {
        float d = chosen(player, exp);
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition();
        for (double s = d; s >= MIN_DIST; s -= 0.8) {
            Vec3 feet = eye.add(look.scale(s)).subtract(0, player.getEyeHeight(), 0);
            for (double dy : new double[]{0, 1, -1, 2}) {
                Vec3 q = feet.add(0, dy, 0);
                if (Teleporter.fits(player, q)) {
                    return q;
                }
            }
        }
        return null;
    }
}
