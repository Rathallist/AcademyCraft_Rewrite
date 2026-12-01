package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecGround;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.entity.PillarSpikeEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Vector Manipulation L3 -- Pillar From Under (user design: "reshape the ground into spear-like pillars attacking the
 * opponent from under"). Press: whatever you look at (an entity, or a spot on the ground, up to {@link #RANGE} blocks)
 * gets a stone spear rammed up from the ground beneath it -- heavy damage + launched upward. From {@link #RING_FROM_EXP}
 * exp, a ring of smaller spears erupts around it too. The spears are made of the ground's own block
 * (PillarSpikeEntity, visual); the ground under each one cracks. ALL tuning here.
 */
public final class PillarSkill extends Skill {

    private static final double RANGE = 24;
    private static final float OVERLOAD = 30f, CP = 180f;
    private static final float RING_FROM_EXP = 0.3f;
    private static final int SPIKE_LIFE = 34;

    public PillarSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        HitResult hit = RaytraceHelper.trace(player, RANGE);
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        Vec3 at = hit instanceof EntityHitResult eh ? eh.getEntity().position() : hit.getLocation();
        ServerLevel level = player.serverLevel();
        BlockPos ground = VecGround.surface(level, Mth.floor(at.x), Mth.floor(at.z), Mth.floor(at.y), 1, 8);
        if (ground == null) {
            return true; // nothing underneath to raise a pillar from (over the void / deep water)
        }
        float exp = data.getSkillExp(getId());
        if (!VecManip.consume(player, OVERLOAD, CP)) {
            return true;
        }
        Set<BlockPos> changed = new HashSet<>();
        Set<Entity> struck = new HashSet<>();
        double cx = at.x, cz = at.z;
        int hits = spike(player, level, cx, cz, ground, 2.4f + 1.4f * exp, (9 + 7 * exp), 0.95, 0f, 0f, changed, struck);
        if (exp >= RING_FROM_EXP) {
            int ring = 3 + Math.round((exp - RING_FROM_EXP) * 6);
            double radius = 1.6 + exp;
            double phase = player.getRandom().nextDouble() * Math.PI * 2;
            for (int i = 0; i < ring; i++) {
                double a = phase + i * Math.PI * 2 / ring;
                double x = cx + Math.cos(a) * radius, z = cz + Math.sin(a) * radius;
                BlockPos g = VecGround.surface(level, Mth.floor(x), Mth.floor(z), ground.getY(), 2, 3);
                if (g != null) {
                    // Lean outward a little, like the ground burst open.
                    float tilt = 14f;
                    hits += spike(player, level, x, z, g, 1.4f + 0.8f * exp, (5 + 4 * exp), 0.6,
                            (float) (Math.sin(a) * tilt), (float) (-Math.cos(a) * tilt), changed, struck);
                }
            }
        }
        VecGround.report(player, changed);
        level.playSound(null, ground.above(), SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.PLAYERS, 1.4f, 0.5f);
        level.playSound(null, ground.above(), SoundEvents.DRIPSTONE_BLOCK_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);

        data.addSkillExp(this, 0.004f + 0.003f * hits);
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(exp, 60f, 25f));
        CooldownTracker.setCooldown(player.getUUID(), getId(), level.getGameTime(), cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
        return true;
    }

    /** One spear at x/z rising from {@code ground}; returns how many entities it hit. */
    private static int spike(ServerPlayer player, ServerLevel level, double x, double z, BlockPos ground, float height, float damage,
                             double launch, float tiltX, float tiltZ, Set<BlockPos> changed, Set<Entity> struck) {
        BlockState state = level.getBlockState(ground);
        BlockState look = VecGround.changeable(level, ground, state) && state.isCollisionShapeFullBlock(level, ground)
                ? state : Blocks.STONE.defaultBlockState();
        double y = ground.getY() + 1;
        PillarSpikeEntity.spawn(level, x, y, z, look, height, SPIKE_LIFE, tiltX, tiltZ);
        VecGround.crack(level, ground, changed);
        VecGround.debris(level, ground, look, 12);
        int hits = 0;
        AABB box = new AABB(x - 0.7, y - 0.5, z - 0.7, x + 0.7, y + height, z + 0.7);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !struck.contains(e) && !(e instanceof Player p && !player.canHarmPlayer(p)))) {
            struck.add(e);
            e.hurt(player.damageSources().playerAttack(player), damage);
            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(v.x * 0.3, Math.max(v.y, 0) + launch, v.z * 0.3);
            e.hurtMarked = true;
            hits++;
        }
        return hits;
    }
}
