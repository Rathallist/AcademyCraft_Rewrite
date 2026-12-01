package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.clone.PossessionManager;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Body Electric path, level 2 -- AIM Electric Field, a <b>passive</b> (user feedback 2026-11-11: not a
 * toggle). A diffusion field that dulls <i>weaker</i> electric and mental abilities: only damage in the
 * {@link ModDamageTypes#AIM_BLOCKABLE} tag (electric, mental -- not magnetism's physical iron sand or
 * thrown blocks, not vanilla poison/harming), and only by how much weaker the attacker is:
 * <table>
 *   <tr><td>attacker 2+ levels below you</td><td>fully nullified</td></tr>
 *   <tr><td>1 level below</td><td>{@link #ONE_LEVEL_BELOW} reduction</td></tr>
 *   <tr><td>same level</td><td>half</td></tr>
 *   <tr><td>higher level</td><td>none</td></tr>
 * </table>
 * Levels via {@link ModDamageTypes#abilityLevel}; anything without an ability level counts as 0.
 * <p>
 * Who has it: players who learned it, players controlling a clone of level 2+, and level-2 clones
 * themselves. Players pay {@link #CP_PER_DAMAGE_BLOCKED} CP per point blocked (no CP, no block) and gain
 * exp from it; clones block for free.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class AimElectricFieldSkill extends Skill {

    private static final float ONE_LEVEL_BELOW = 0.75f;
    private static final float SAME_LEVEL = 0.5f;
    private static final float CP_PER_DAMAGE_BLOCKED = 3f;
    private static final float EXP_PER_DAMAGE_BLOCKED = 0.0015f;
    private static final int SKILL_LEVEL = 2;

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "aim_electric_field");

    public AimElectricFieldSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.aim_field_passive"), true);
        return true;
    }

    /** Fraction of the damage blocked, from the defender's level minus the attacker's. */
    private static float reductionFor(int levelGap) {
        if (levelGap >= 2) {
            return 1f;
        }
        if (levelGap == 1) {
            return ONE_LEVEL_BELOW;
        }
        return levelGap == 0 ? SAME_LEVEL : 0f;
    }

    private static boolean hasField(LivingEntity entity) {
        if (entity instanceof CloneEntity clone) {
            return clone.getCloneLevel() >= SKILL_LEVEL;
        }
        if (entity instanceof ServerPlayer player) {
            if (PossessionManager.isPossessing(player)) {
                return ModDamageTypes.abilityLevel(player) >= SKILL_LEVEL;
            }
            return player.getData(ModAttachments.ABILITY_DATA).isSkillLearned(ID);
        }
        return false;
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !event.getSource().is(ModDamageTypes.AIM_BLOCKABLE) || !hasField(victim)) {
            return;
        }
        int gap = ModDamageTypes.abilityLevel(victim) - ModDamageTypes.abilityLevel(event.getSource().getEntity());
        float reduction = reductionFor(gap);
        if (reduction <= 0f) {
            return;
        }
        float blocked = event.getAmount() * reduction;
        if (victim instanceof ServerPlayer player) {
            CpData cpData = player.getData(ModAttachments.CP_DATA);
            if (!cpData.consume(player, 0f, blocked * CP_PER_DAMAGE_BLOCKED)) {
                return; // Not enough CP to hold the field up against this hit.
            }
            AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
            Skill skill = CategoryManager.INSTANCE.findSkill(ID);
            if (skill != null && data.isSkillLearned(ID)) {
                data.addSkillExp(skill, EXP_PER_DAMAGE_BLOCKED * blocked);
                player.syncData(ModAttachments.ABILITY_DATA);
            }
        }
        event.setAmount(event.getAmount() - blocked);
        if (event.getAmount() <= 0f) {
            event.setCanceled(true);
        }
        victim.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), ModSounds.EM_ARC_WEAK.get(),
                SoundSource.PLAYERS, 0.5f, 1.8f);
    }
}
