package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.sound.ModSounds;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import org.academycraft.academycraft.particle.ModParticles;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Threatening Teleport (L1, "Other" path; original {@code ThreateningTeleport}, "same as before"): HOLD to aim -- the
 * original's corner-bracket marker (only you see it) sits on the creature you target (yellow) or where the item would
 * land (grey); RELEASE to teleport ONE of the held items there (range 8 -> 15). On a creature: damage 3 -> 6, x1.5 for
 * a Needle, as Teleporter damage (ignores armour; Dimension Folding makes part of it unblockable). The item is used
 * up; it reappears where it struck 30% of the time (always when nothing was hit). A trail of the original's
 * {@code tp_particle} specks joins you and the drop point.
 * <p>Original values: range, damage, needle bonus, drop chances, overload 18 -> 10, cooldown 30 -> 15, exp +0.003 on a
 * hit (+0.0006 on a miss). The original's CP went UP with mastery (35 -> 100); here it goes down 35 -> 25 like every
 * other skill in the port.
 */
public class ThreateningTeleportSkill extends Skill {

    public ThreateningTeleportSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    /** Where the item goes: the targeted creature (null = none) and the drop point (original calcDropPos). */
    private record Aim(Entity target, Vec3 at) {
    }

    private static Aim aim(ServerPlayer player, float exp) {
        ServerLevel level = player.serverLevel();
        double range = Mth.lerp(exp, 8f, 15f) * Teleporter.rangeMultiplier(player); // Space Fluctuation
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        EntityHitResult ent = ProjectileUtil.getEntityHitResult(level, player, eye, stop, new AABB(eye, stop).inflate(1.0),
                e -> e instanceof LivingEntity && e != player && e.isAlive() && !e.isSpectator());
        if (ent != null) {
            Entity t = ent.getEntity();
            return new Aim(t, new Vec3(t.getX(), t.getY() + t.getBbHeight(), t.getZ()));
        }
        return new Aim(null, stop);
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        return !player.getMainHandItem().isEmpty() && Teleporter.ready(player, getId());
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (player.getMainHandItem().isEmpty()) {
            PacketDistributor.sendToPlayer(player, ClientboundTpMarkerPayload.clear());
            return false;
        }
        Aim aim = aim(player, data.getSkillExp(getId()));
        PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(aim.target() == null ? -1 : aim.target().getId(),
                aim.at().x, aim.at().y, aim.at().z, aim.target() == null ? 0 : ClientboundTpMarkerPayload.THREAT));
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        PacketDistributor.sendToPlayer(player, ClientboundTpMarkerPayload.clear());
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || !Teleporter.ready(player, getId())) {
            return;
        }
        float exp = data.getSkillExp(getId());
        if (!Teleporter.consume(player, Mth.lerp(exp, 18f, 10f), Mth.lerp(exp, 35f, 25f))) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Aim aim = aim(player, exp);
        Entity target = aim.target();
        Vec3 at = aim.at();

        ItemStack one = held.copyWithCount(1);
        float dropChance = 1f;
        if (target != null) {
            float damage = Mth.lerp(exp, 3f, 6f) * (held.is(ModItems.NEEDLE.get()) ? 1.5f : 1f);
            Teleporter.attack(player, target, damage);
            dropChance = 0.3f;
        }
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        if (player.getRandom().nextFloat() < dropChance) {
            ItemEntity drop = new ItemEntity(level, at.x, at.y, at.z, one);
            drop.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(drop);
        }
        trail(level, player.position().add(0, 0.5, 0), at, player.getRandom());
        Teleporter.sound(level, player.position(), ModSounds.TP_TP.get(), 0.5f, 1f);
        data.addSkillExp(this, target != null ? 0.003f : 0.0006f);
        Teleporter.trainRange(player);
        player.syncData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
        Teleporter.cooldown(player, getId(), Math.round(Mth.lerp(exp, 30f, 15f)));
    }

    /** Original c_end: a tp speck every 1..2 blocks from you to the drop point, drifting slightly upwards. */
    static void trail(ServerLevel level, Vec3 from, Vec3 to, net.minecraft.util.RandomSource r) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1.0E-3) {
            return;
        }
        Vec3 dir = d.scale(1 / len);
        for (double s = 0; s <= len; s += 1 + r.nextDouble()) {
            Vec3 p = from.add(dir.scale(s));
            level.sendParticles(ModParticles.TP.get(), p.x, p.y, p.z, 0,
                    -0.02 + r.nextDouble() * 0.04, -0.02 + r.nextDouble() * 0.07, -0.02 + r.nextDouble() * 0.04, 1.0);
        }
    }
}
