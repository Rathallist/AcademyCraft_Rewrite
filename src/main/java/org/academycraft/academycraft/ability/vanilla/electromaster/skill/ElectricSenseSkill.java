package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.network.ClientboundOreHighlightPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Body Electric path, level 2. Renamed from the original's {@code mine_detect} ("Mine Detection") --
 * ported from {@code reference/AcademyCraft-original/.../electromaster/skill/MineDetect.scala}: an
 * instant activation that blinds the caster for a fixed duration while highlighting nearby ore
 * blocks. This port's Electromaster rework moves it from level 3 to level 2 and renames it "Electric
 * Sense" to make room for the user's planned mastery upgrade (see below) -- see {@code
 * ElectromasterSkills}'s class doc for why the whole tree's level placement was redesigned.
 * <p>
 * Costs {@code overload lerp(exp, 60, 40)} (was the original's 200->180; lowered on user feedback) / {@code CP lerp(exp, 1500, 1000)} -- both fall as
 * mastery rises (a big scan is expensive at first, cheaper once practiced), matching the original's
 * own {@code mine_detect} consume call; the heaviest of this port's 7 wired-up skills relative to a
 * level-2 player's max CP pool.
 * <p>
 * <b>Scope cuts</b> (documented, not silent):
 * <ul>
 *   <li><b>Ore detection only</b> -- the user's design wants this to "also see entity, trap and
 *   chest" once mastered; that upgrade is new content, deliberately deferred.</li>
 *   <li>No harvest-level color-coding (the original's "advanced mode," gated on skill level ≥ 4 and
 *   exp &gt; 0.5) -- this port's tree caps this skill at level 2, so that gate can never trigger
 *   here anyway; the color-coding itself is deferred along with the mastery upgrade above.</li>
 *   <li><b>One-shot scan instead of a continuously-refreshed handler.</b> The original re-scans
 *   every 5 ticks for the duration via a client-side handler entity; this port scans once at
 *   activation and sends the full result list to the client, capped at {@link #MAX_RESULTS} ore
 *   blocks to bound the packet size and the scan cost of a single large-radius cube search.</li> * </ul>
 */
public final class ElectricSenseSkill extends Skill {

    private static final int DURATION_TICKS = 100;
    private static final int MAX_RESULTS = 64;

    public ElectricSenseSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        ResourceLocation skillId = getId();
        ServerLevel level = (ServerLevel) player.level();
        long gameTime = level.getGameTime();
        if (!CooldownTracker.isReady(player.getUUID(), skillId, gameTime)) {
            return true;
        }

        float exp = data.getSkillExp(skillId);
        int range = Math.round(Mth.lerp(exp, 15f, 30f));
        int cooldownTicks = Math.round(Mth.lerp(exp, 900f, 400f));

        CpData cpData = player.getData(ModAttachments.CP_DATA);
        // Overload lowered from the original's 200->180 on user feedback (it nearly maxed the L2 pool).
        if (!cpData.consume(player, Mth.lerp(exp, 60f, 40f), Mth.lerp(exp, 1500f, 1000f))) {
            return true;
        }

        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, DURATION_TICKS, 0));

        List<BlockPos> ores = findNearbyOres(level, player.blockPosition(), range);
        PacketDistributor.sendToPlayer(player, new ClientboundOreHighlightPayload(ores, DURATION_TICKS));

        if (!ores.isEmpty()) {
            data.addSkillExp(this, 0.01f);
            player.syncData(ModAttachments.ABILITY_DATA);
        }

        CooldownTracker.setCooldown(player.getUUID(), skillId, gameTime, cooldownTicks);
        return true;
    }

    private static List<BlockPos> findNearbyOres(ServerLevel level, BlockPos center, int range) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.withinManhattan(center, range, range, range)) {
            if (isOre(level.getBlockState(pos))) {
                found.add(pos.immutable());
                if (found.size() >= MAX_RESULTS) {
                    break;
                }
            }
        }
        return found;
    }

    private static boolean isOre(BlockState state) {
        return state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES) || state.is(BlockTags.COPPER_ORES)
                || state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.REDSTONE_ORES) || state.is(BlockTags.EMERALD_ORES)
                || state.is(BlockTags.LAPIS_ORES) || state.is(BlockTags.DIAMOND_ORES);
    }
}
