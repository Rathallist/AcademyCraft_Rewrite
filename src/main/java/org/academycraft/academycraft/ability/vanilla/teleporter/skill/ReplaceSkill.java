package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.network.ClientboundTpMarkerPayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Replace (L3, "Replace" path root; user design 2026-12-01): switch the positions of two entities. HOLD: the first
 * entity you look at is LOCKED (yellow brackets, stays marked while you keep holding); aim at a second one (grey ->
 * yellow brackets) and RELEASE to swap them. Released with only the first one locked (or aiming at it again): it
 * swaps with YOU. Range 15 -> 25 (x Space Fluctuation); the locked one is dropped if it gets beyond 1.5x that.
 * <p>Swappable: creatures, players, boats, minecarts, armour stands... (pickable, not projectiles / hanging
 * decorations), bounding box under 80 m3 like Location Teleport's carry rule. Each must fit where the other stood
 * (or one block higher), else nothing happens (no cost). Rotations are kept.
 * <p>Costs for the L3 pool: CP 300 -> 200 + 8 per block between the two, overload 80 -> 50, cooldown 5 -> 2.5 s,
 * exp +0.008 a swap.
 */
public class ReplaceSkill extends Skill {

    private static final Map<UUID, Integer> LOCKED = new ConcurrentHashMap<>();

    public ReplaceSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    private static boolean swappable(Entity e) {
        return e.isPickable() && !(e instanceof Projectile) && !(e instanceof HangingEntity)
                && e.getBbWidth() * e.getBbWidth() * e.getBbHeight() < 80f;
    }

    private static double range(ServerPlayer player, float exp) {
        return Mth.lerp(exp, 15f, 25f) * Teleporter.rangeMultiplier(player);
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        LOCKED.remove(player.getUUID());
        return Teleporter.ready(player, getId());
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        double range = range(player, data.getSkillExp(getId()));
        Entity aim = Teleporter.lookEntity(player, range, ReplaceSkill::swappable);
        Entity locked = lockedEntity(player, range);
        if (locked == null && aim != null) {
            LOCKED.put(player.getUUID(), aim.getId());
            locked = aim;
            Teleporter.sound(player.serverLevel(), aim.position(), ModSounds.TP_PRE.get(), 0.4f, 1.3f);
        }
        if (locked != null) {
            PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(locked.getId(), 0, 0, 0,
                    ClientboundTpMarkerPayload.LOCK));
        }
        if (aim != null && aim != locked) {
            PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(aim.getId(), 0, 0, 0, ClientboundTpMarkerPayload.THREAT));
        }
        return true;
    }

    /** The locked entity if still valid (alive, same level, within 1.5x range), else null (and unlocked). */
    private static Entity lockedEntity(ServerPlayer player, double range) {
        Integer id = LOCKED.get(player.getUUID());
        if (id == null) {
            return null;
        }
        Entity e = player.serverLevel().getEntity(id);
        if (e == null || !e.isAlive() || e.distanceTo(player) > range * 1.5) {
            LOCKED.remove(player.getUUID());
            PacketDistributor.sendToPlayer(player, new ClientboundTpMarkerPayload(-1, 0, 0, 0,
                    ClientboundTpMarkerPayload.LOCK | ClientboundTpMarkerPayload.CLEAR));
            return null;
        }
        return e;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        PacketDistributor.sendToPlayer(player, ClientboundTpMarkerPayload.clear());
        float exp = data.getSkillExp(getId());
        double range = range(player, exp);
        Entity a = lockedEntity(player, range);
        LOCKED.remove(player.getUUID());
        if (a == null || !Teleporter.ready(player, getId())) {
            return;
        }
        Entity b = Teleporter.lookEntity(player, range, ReplaceSkill::swappable);
        if (b == null || b == a) {
            b = player; // only one marked: swap it with yourself
        }
        Vec3 pa = a.position(), pb = b.position();
        Vec3 toB = landing(a, pb), toA = landing(b, pa);
        if (toB == null || toA == null) {
            player.displayClientMessage(Component.translatable("ability.academycraft.replace.no_room").withStyle(ChatFormatting.RED), true);
            return;
        }
        float cp = Mth.lerp(exp, 300f, 200f) + 8f * (float) pa.distanceTo(pb);
        if (!Teleporter.consume(player, Mth.lerp(exp, 80f, 50f), cp)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Teleporter.puff(level, pa, a.getBbHeight());
        Teleporter.puff(level, pb, b.getBbHeight());
        Teleporter.move(a, toB);
        Teleporter.move(b, toA);
        Teleporter.sound(level, toB, ModSounds.TP_TP.get(), 0.5f, 1f);
        Teleporter.sound(level, toA, ModSounds.TP_TP.get(), 0.5f, 1f);
        data.addSkillExp(this, 0.008f);
        player.syncData(ModAttachments.ABILITY_DATA);
        Teleporter.trainRange(player);
        Teleporter.cooldown(player, getId(), Math.round(Mth.lerp(exp, 100f, 50f)));
    }

    /** Where {@code e} lands when sent to {@code spot}: there, or one block higher; null if it fits nowhere. */
    private static Vec3 landing(Entity e, Vec3 spot) {
        if (Teleporter.fits(e, spot)) {
            return spot;
        }
        Vec3 up = spot.add(0, 1, 0);
        return Teleporter.fits(e, up) ? up : null;
    }
}
