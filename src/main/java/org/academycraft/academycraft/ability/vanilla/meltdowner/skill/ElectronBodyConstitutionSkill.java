package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Meltdowner L4 -- Electron Body Constitution (user design: "passive, boost, defence: something similar to the AIM
 * Electric Field but protects against electric and electron (meltdowner) attacks"). No prerequisite, level only.
 * <ul>
 *   <li>DEFENCE: damage in {@link ModDamageTypes#ELECTRON_BODY_BLOCKABLE} (electric, electron, lightning) is dulled by
 *   the attacker's level gap, AIM's own table: 2+ levels below you -> nullified, 1 below -> 75 %, same level -> half,
 *   higher -> nothing. Lightning (no attacker) counts as level 0.</li>
 *   <li>Like AIM it costs {@link #CP_PER_POINT} CP per point blocked (no CP, no block). User 2026-11-18: it does NOT
 *   recharge CP (an earlier "absorbs the charge" reading of "boost" was removed).</li>
 * </ul>
 * Exp {@link #EXP_PER_POINT} per point blocked.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class ElectronBodyConstitutionSkill extends Skill {

    public static final float CP_PER_POINT = 3f, EXP_PER_POINT = 0.0015f;

    public ElectronBodyConstitutionSkill(ResourceLocation id, int level) {
        super(id, level);
        setCanControl(false);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        player.displayClientMessage(Component.translatable("md.academycraft.constitution_passive"), true);
        return true;
    }

    private static float reductionFor(int levelGap) {
        if (levelGap >= 2) {
            return 1f;
        }
        if (levelGap == 1) {
            return 0.75f;
        }
        return levelGap == 0 ? 0.5f : 0f;
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0
                || !event.getSource().is(ModDamageTypes.ELECTRON_BODY_BLOCKABLE)) {
            return;
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        if (!data.isSkillLearned(Meltdowner.ELECTRON_BODY)) {
            return;
        }
        int gap = ModDamageTypes.abilityLevel(player) - ModDamageTypes.abilityLevel(event.getSource().getEntity());
        float reduction = reductionFor(gap);
        if (reduction <= 0f) {
            return;
        }
        float blocked = event.getAmount() * reduction;
        CpData cp = player.getData(ModAttachments.CP_DATA);
        if (!cp.consume(player, 0f, blocked * CP_PER_POINT)) {
            return; // not enough CP to hold the constitution up against this hit
        }
        Skill self = CategoryManager.INSTANCE.findSkill(Meltdowner.ELECTRON_BODY);
        if (self != null) {
            data.addSkillExp(self, EXP_PER_POINT * blocked);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
        event.setAmount(event.getAmount() - blocked);
        if (event.getAmount() <= 0f) {
            event.setCanceled(true);
        }
        if (player.level() instanceof ServerLevel server) {
            Meltdowner.motes(server, player.position().add(0, 1, 0), 8, 0.4, 0.05);
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                SoundSource.PLAYERS, 0.4f, 2.0f);
    }
}
