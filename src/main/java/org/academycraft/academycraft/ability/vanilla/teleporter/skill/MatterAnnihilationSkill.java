package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import org.academycraft.academycraft.particle.ModParticles;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Matter Annihilation (L4, "Replace" path, after Replace; user design 2026-12-01, feedback pass): PRESS AND HOLD -- the
 * cube is placed on the block you look at when you press (up to 30 blocks, x Space Fluctuation) and stays there until
 * the channel ends. The wireframe cube (only you see it) grows from 3x3x3 to 5x5x5, or 7x7x7 from half mastery, over
 * 8 s (grey; yellow once it can be released, after 3 s). Fully charged it turns RED and starts to break apart; held
 * 5 s more it fires by itself. RELEASE: all matter inside is teleported away -- every
 * block vanishes (no drops; unbreakable blocks and blocks holding things -- chests, machines -- stay), and every
 * living thing inside (not you) takes 30 -> 60 UNBLOCKABLE damage ({@code space_fold}). Destroying city blocks is an
 * ability crime.
 * <p>Costs for the L4 pool (3200 CP / 620 OL): CP 1200 -> 900 + 150 per size step above 3, overload 260 -> 200,
 * cooldown 30 -> 15 s. Exp +0.01 + 0.004 per creature hit.
 */
public class MatterAnnihilationSkill extends Skill {

    private static final int MIN_CHARGE = 60, FULL_CHARGE = 160, OVERCHARGE = 100;
    private static final Map<UUID, BlockPos> CENTRE = new ConcurrentHashMap<>();

    public MatterAnnihilationSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    private static int maxSize(float exp) {
        return exp >= 0.5f ? 7 : 5;
    }

    private static int size(float exp, int ticks) {
        int steps = (maxSize(exp) - 3) / 2;
        int done = Math.min(steps, (int) Math.floor(steps * Math.min(1f, ticks / (float) FULL_CHARGE) + 1.0E-4));
        return 3 + 2 * done;
    }

    private static BlockPos aim(ServerPlayer player) {
        double range = 30 * Teleporter.rangeMultiplier(player);
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? BlockPos.containing(end) : hit.getBlockPos();
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!Teleporter.ready(player, getId())) {
            return false;
        }
        CENTRE.put(player.getUUID(), aim(player)); // fixed for the whole channel
        Teleporter.sound(player.serverLevel(), player.position(), ModSounds.TP_PRE.get(), 0.6f, 0.7f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        BlockPos c = CENTRE.get(player.getUUID());
        if (c == null) {
            return false;
        }
        int size = size(data.getSkillExp(getId()), elapsedTicks);
        int flags = ClientboundTpMarkerPayload.CUBE | (elapsedTicks >= MIN_CHARGE ? ClientboundTpMarkerPayload.THREAT : 0);
        if (elapsedTicks >= FULL_CHARGE) {
            int decay = Math.min(15, (elapsedTicks - FULL_CHARGE) * 15 / OVERCHARGE);
            flags |= ClientboundTpMarkerPayload.READY | (decay << ClientboundTpMarkerPayload.DECAY_SHIFT);
            if (elapsedTicks == FULL_CHARGE) {
                Teleporter.sound(player.serverLevel(), Vec3.atCenterOf(c), ModSounds.TP_PRE.get(), 0.8f, 1.4f);
            }
        }
        PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(size, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, flags));
        return elapsedTicks < FULL_CHARGE + OVERCHARGE; // held way too long: it goes off by itself
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        PacketDistributor.sendToPlayer(player, ClientboundTpMarkerPayload.clear());
        BlockPos c = CENTRE.remove(player.getUUID());
        if (c == null || elapsedTicks < MIN_CHARGE || !Teleporter.ready(player, getId())) {
            return;
        }
        float exp = data.getSkillExp(getId());
        int size = size(exp, elapsedTicks);
        float cp = Mth.lerp(exp, 1200f, 900f) + 150f * (size - 3) / 2f;
        if (!Teleporter.consume(player, Mth.lerp(exp, 260f, 200f), cp)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        int h = size / 2;
        AABB cube = new AABB(c.getX() - h, c.getY() - h, c.getZ() - h, c.getX() + h + 1, c.getY() + h + 1, c.getZ() + h + 1);

        // Creatures first (before their footing vanishes).
        int hit = 0;
        float damage = Mth.lerp(exp, 30f, 60f);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, cube, e -> e != player && e.isAlive() && !e.isSpectator())) {
            e.invulnerableTime = 0;
            if (e.hurt(ModDamageTypes.source(ModDamageTypes.SPACE_FOLD, player, player), damage)) {
                hit++;
            }
        }
        // Then the blocks.
        List<BlockPos> removed = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-h, -h, -h), c.offset(h, h, h))) {
            BlockState st = level.getBlockState(p);
            if (st.isAir() || st.getDestroySpeed(level, p) < 0 || st.hasBlockEntity()) {
                continue;
            }
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            removed.add(p.immutable());
        }
        org.academycraft.academycraft.city.CityCrimes.reportAbilityBlocks(player, removed);

        var r = level.getRandom();
        for (int i = 0; i < size * size * 3; i++) {
            level.sendParticles(ModParticles.TP.get(), cube.minX + r.nextDouble() * size, cube.minY + r.nextDouble() * size,
                    cube.minZ + r.nextDouble() * size, 0, r.nextDouble() * 0.06 - 0.03, r.nextDouble() * 0.05, r.nextDouble() * 0.06 - 0.03, 1.0);
        }
        Teleporter.sound(level, Vec3.atCenterOf(c), ModSounds.TP_SHIFT.get(), 1.5f, 0.8f);
        data.addSkillExp(this, 0.01f + 0.004f * hit);
        player.syncData(ModAttachments.ABILITY_DATA);
        Teleporter.trainRange(player);
        Teleporter.cooldown(player, getId(), Math.round(Mth.lerp(exp, 600f, 300f)));
    }
}
