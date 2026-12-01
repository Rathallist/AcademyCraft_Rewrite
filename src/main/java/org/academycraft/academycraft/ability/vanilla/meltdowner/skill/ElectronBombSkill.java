package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.entity.MdBallEntity;
import org.academycraft.academycraft.entity.MdRayEntity;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Meltdowner L1 -- Electron Bomb (user design: attack, middle range; port of the original's {@code ElectronBomb}).
 * HOLD: an electron ball gathers beside you ({@link MdBallEntity}); RELEASE after the minimum charge
 * ({@link #MIN_CHARGE} -> {@link #MIN_CHARGE_MASTERED} ticks with exp): the ball fires a small ray at your crosshair
 * (range {@link #RANGE} + 5 x exp), hitting the first creature on the way. Released too early = the ball fizzles,
 * nothing spent. Holding longer (up to {@link #FULL_CHARGE}) adds up to +50 % damage; held {@link #AUTO_FIRE} ticks it
 * fires by itself.
 * <p>
 * Original values: damage 6 -> 12 with exp, cooldown 20 -> 10 ticks, exp +0.005 per shot. Costs set for the L1 pool
 * (120 CP / 30 overload): 35 -> 25 CP, 16 -> 10 overload.
 */
public final class ElectronBombSkill extends Skill {

    public static final int MIN_CHARGE = 10, MIN_CHARGE_MASTERED = 5, FULL_CHARGE = 30, AUTO_FIRE = 100;
    public static final double RANGE = 15;

    private static final Map<UUID, MdBallEntity> BALLS = new ConcurrentHashMap<>();

    public ElectronBombSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!Meltdowner.ready(player, getId())) {
            return false;
        }
        float exp = data.getSkillExp(getId());
        if (!player.getData(ModAttachments.CP_DATA).canConsume(Mth.lerp(exp, 35f, 25f))) {
            return false;
        }
        dropBall(player);
        BALLS.put(player.getUUID(), MdBallEntity.spawn(player));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_SIMPLE_CHARGE.get(),
                SoundSource.PLAYERS, 0.4f, 1.3f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        MdBallEntity ball = BALLS.get(player.getUUID());
        if (ball == null || ball.isRemoved()) {
            return false;
        }
        if (elapsedTicks % 4 == 0 && player.level() instanceof ServerLevel server) {
            Meltdowner.motes(server, ball.position(), 1, 0.15, 0.01);
        }
        return elapsedTicks < AUTO_FIRE;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        MdBallEntity ball = BALLS.remove(player.getUUID());
        if (ball == null || ball.isRemoved() || !(player.level() instanceof ServerLevel server)) {
            return;
        }
        float exp = data.getSkillExp(getId());
        int minCharge = Math.round(Mth.lerp(exp, MIN_CHARGE, MIN_CHARGE_MASTERED));
        if (elapsedTicks < minCharge || !Meltdowner.consume(player, Mth.lerp(exp, 16f, 10f), Mth.lerp(exp, 35f, 25f))) {
            ball.discard(); // fizzles
            return;
        }
        float charge = Math.min(1f, elapsedTicks / (float) FULL_CHARGE);
        float damage = Mth.lerp(exp, 6f, 12f) * (1f + 0.5f * charge);

        Vec3 from = ball.position();
        Vec3 dest = Meltdowner.lookTarget(player, RANGE + 5 * exp);
        Vec3 end = Meltdowner.clipBlocks(server, from, dest, player);
        LivingEntity hit = Meltdowner.firstLiving(server, player, from, end, 0.3);
        if (hit != null) {
            end = hit.getBoundingBox().clip(from, end).orElse(hit.position().add(0, hit.getBbHeight() / 2, 0));
            Meltdowner.attack(player, hit, damage);
        }
        MdRayEntity.spawn(server, player, from, end.subtract(from), (float) from.distanceTo(end), MdRayEntity.Style.SMALL);
        server.playSound(null, from.x, from.y, from.z, ModSounds.MD_RAY_SMALL.get(), SoundSource.PLAYERS, 0.8f, 1.0f);
        Meltdowner.motes(server, end, 6, 0.2, 0.03);
        ball.fire();

        data.addSkillExp(this, hit != null ? 0.008f : 0.005f);
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.round(Mth.lerp(exp, 20f, 10f)));
    }

    private static void dropBall(ServerPlayer player) {
        MdBallEntity old = BALLS.remove(player.getUUID());
        if (old != null) {
            old.discard();
        }
    }
}
