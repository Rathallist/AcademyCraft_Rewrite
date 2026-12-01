package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.LocTeleportData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.network.ClientboundOpenLocTeleportPayload;
import org.academycraft.academycraft.network.ServerboundLocTeleportPayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Location Teleport (L1, "Other" path; original {@code LocationTeleport}): the key opens the original spot list; save
 * where you stand, teleport back to a spot from anywhere in the same dimension. Teleports YOU only (user 2026-12-01):
 * bringing nearby creatures along is its upgrade, {@link MassTeleportSkill} (L3), from the same menu. Crossing
 * dimensions needs String Theory (L4 course): then spots in other dimensions work too, costed as an 800-block trip x2
 * (the original's cross-dimension penalty).
 * <p>Costs rescaled to fit the level-1 pool (120 CP / 30 overload; the original's 240 OL + up to ~5600 CP was a
 * level-3 skill): CP = lerp(4 -> 3) x max(8, sqrt(min(800, distance))) = 24..113, overload 20 -> 15. Cooldown
 * 10 -> 5 s (user: bigger than the original's 1.5 -> 1 s). Exp +0.015 (+0.03 from 200 blocks).
 * <p>Mass Teleport: also every creature within 5 blocks (bounding box under 80 m3, the original's selector), keeping
 * its offset. CP = the Location cost (by Mass Teleport's own mastery) x (1.5 + 0.25 per creature, max 12), overload
 * 40 -> 30, cooldown 30 -> 15 s, exp +0.02 (+0.04 from 200 blocks) + 0.003 per creature.
 */
public class LocationTeleportSkill extends Skill {

    public static final double CARRY_RADIUS = 5;
    public static final int MAX_CARRIED_COST = 12;
    /** Cost distance of a trip to another dimension (the cost curve's cap), before the x2. */
    public static final double CROSS_DIM_DISTANCE = 800;

    public LocationTeleportSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    public static float cpCost(float exp, double distance) {
        return Mth.lerp(exp, 4f, 3f) * (float) Math.max(8, Math.sqrt(Math.min(800, distance)));
    }

    public static float overloadCost(float exp) {
        return Mth.lerp(exp, 20f, 15f);
    }

    public static float massCpCost(float massExp, double distance, int carried) {
        return cpCost(massExp, distance) * (1.5f + 0.25f * Math.min(MAX_CARRIED_COST, carried));
    }

    public static float massOverloadCost(float massExp) {
        return Mth.lerp(massExp, 40f, 30f);
    }

    /** Creatures Mass Teleport takes along (same rule client side for the cost preview). */
    public static List<LivingEntity> carried(net.minecraft.world.entity.player.Player player) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(CARRY_RADIUS),
                e -> e != player && e.isAlive() && !e.isSpectator()
                        && e.getBbWidth() * e.getBbWidth() * e.getBbHeight() < 80f
                        && e.distanceToSqr(player) <= CARRY_RADIUS * CARRY_RADIUS);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        PacketDistributor.sendToPlayer(player, new ClientboundOpenLocTeleportPayload());
        return true;
    }

    /** Server side of the picker screen (re-validated: skill learned and not abandoned). */
    public static void act(ServerPlayer player, ServerboundLocTeleportPayload p) {
        if (!Teleporter.learned(player, Teleporter.LOCATION_TELEPORT)) {
            return;
        }
        LocTeleportData data = player.getData(ModAttachments.LOC_TELEPORT_DATA);
        switch (p.action()) {
            case ServerboundLocTeleportPayload.ADD -> {
                String name = p.name().strip();
                if (name.isEmpty()) {
                    name = "#" + (data.spots().size() + 1);
                }
                if (name.length() > LocTeleportData.MAX_NAME) {
                    name = name.substring(0, LocTeleportData.MAX_NAME);
                }
                if (data.add(new LocTeleportData.Spot(name, player.level().dimension(), player.getX(), player.getY(), player.getZ()))) {
                    player.syncData(ModAttachments.LOC_TELEPORT_DATA);
                } else {
                    msg(player, Component.translatable("ability.academycraft.loctp.full", LocTeleportData.MAX_LOCATIONS));
                }
            }
            case ServerboundLocTeleportPayload.REMOVE -> {
                data.remove(p.index());
                player.syncData(ModAttachments.LOC_TELEPORT_DATA);
            }
            case ServerboundLocTeleportPayload.GO, ServerboundLocTeleportPayload.MASS_GO -> {
                boolean mass = p.action() == ServerboundLocTeleportPayload.MASS_GO;
                List<LocTeleportData.Spot> spots = data.spots();
                if ((!mass || Teleporter.learned(player, Teleporter.MASS_TELEPORT)) && p.index() >= 0 && p.index() < spots.size()) {
                    perform(player, spots.get(p.index()), mass);
                }
            }
            default -> {
            }
        }
    }

    private static void perform(ServerPlayer player, LocTeleportData.Spot spot, boolean mass) {
        boolean crossDim = spot.dimension() != player.level().dimension();
        ServerLevel toLevel = crossDim ? player.server.getLevel(spot.dimension()) : player.serverLevel();
        if (crossDim && (!Teleporter.learned(player, Teleporter.STRING_THEORY) || toLevel == null)) {
            msg(player, Component.translatable("ability.academycraft.loctp.other_dim"));
            return;
        }
        ResourceLocation skill = mass ? Teleporter.MASS_TELEPORT : Teleporter.LOCATION_TELEPORT;
        if (!Teleporter.ready(player, skill)) {
            msg(player, Component.translatable("ability.academycraft.loctp.cooldown"));
            return;
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(skill);
        Vec3 from = player.position();
        // Another dimension (String Theory): costed as the longest trip, x2 (the original's dimension penalty).
        double dist = crossDim ? CROSS_DIM_DISTANCE : from.distanceTo(spot.pos());
        List<LivingEntity> carried = mass ? carried(player) : List.of();
        float cp = (mass ? massCpCost(exp, dist, carried.size()) : cpCost(exp, dist)) * (crossDim ? 2f : 1f);
        if (!Teleporter.consume(player, mass ? massOverloadCost(exp) : overloadCost(exp), cp)) {
            msg(player, Component.translatable("ability.academycraft.loctp.no_cp"));
            return;
        }
        ServerLevel level = player.serverLevel();
        // Original: no particles, just the tp.tp sound (the original played it client-side on the click).
        Teleporter.sound(level, from, ModSounds.TP_TP.get(), 0.5f, 1f);
        for (Entity e : carried) {
            Vec3 to = spot.pos().add(e.position().subtract(from));
            if (crossDim) {
                StringTheorySkill.cross(e, toLevel, to);
            } else {
                Teleporter.move(e, to);
            }
        }
        if (crossDim) {
            StringTheorySkill.cross(player, toLevel, spot.pos());
        } else {
            Teleporter.move(player, spot.pos());
        }
        Teleporter.sound(toLevel, spot.pos(), ModSounds.TP_TP.get(), 0.5f, 1f);
        if (mass) {
            Teleporter.addExp(player, skill, (dist >= 200 ? 0.04f : 0.02f) + 0.003f * Math.min(MAX_CARRIED_COST, carried.size()));
            Teleporter.cooldown(player, skill, Math.round(Mth.lerp(exp, 600f, 300f)));
        } else {
            Teleporter.addExp(player, skill, dist >= 200 ? 0.03f : 0.015f);
            Teleporter.cooldown(player, skill, Math.round(Mth.lerp(exp, 200f, 100f)));
        }
    }

    private static void msg(ServerPlayer player, Component c) {
        player.displayClientMessage(c.copy().withStyle(ChatFormatting.RED), true);
    }
}
