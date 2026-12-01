package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;

/**
 * Meltdowner L4 -- Unstable State (user design: "boost when low HP: Meltdowner abilities grow stronger with low HP").
 * Passive, no prerequisite (level only). Below {@link #THRESHOLD} of your max health every electron hit you deal is
 * multiplied by 1 + bonus x lowness, where lowness goes 0 -> 1 from {@link #THRESHOLD} down to 0 HP and bonus is
 * 0.5 -> 1.0 with exp: up to x1.5 unmastered, x2 mastered, near death. Applied first (HIGHEST priority) so the victim's
 * defences still work on the boosted hit. While active, green motes flicker around you. Exp per boosted hit, scaled by
 * how unstable you were.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class UnstableStateSkill extends Skill {

    public static final float THRESHOLD = 0.5f;

    public UnstableStateSkill(ResourceLocation id, int level) {
        super(id, level);
        setCanControl(false);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        player.displayClientMessage(Component.translatable("md.academycraft.unstable_passive"), true);
        return true;
    }

    /** 0 at/above the threshold, 1 at 0 HP. */
    public static float lowness(Player player) {
        float ratio = player.getHealth() / Math.max(1f, player.getMaxHealth());
        return Mth.clamp((THRESHOLD - ratio) / THRESHOLD, 0f, 1f);
    }

    private static boolean has(ServerPlayer player) {
        return player.getData(ModAttachments.ABILITY_DATA).isSkillLearned(Meltdowner.UNSTABLE_STATE);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!event.getSource().is(ModDamageTypes.ELECTRON) || !(event.getSource().getEntity() instanceof ServerPlayer caster)
                || caster == event.getEntity() || !has(caster)) {
            return;
        }
        float low = lowness(caster);
        if (low <= 0f) {
            return;
        }
        AbilityData data = caster.getData(ModAttachments.ABILITY_DATA);
        float exp = data.getSkillExp(Meltdowner.UNSTABLE_STATE);
        event.setAmount(event.getAmount() * (1f + Mth.lerp(exp, 0.5f, 1.0f) * low));
        Skill self = CategoryManager.INSTANCE.findSkill(Meltdowner.UNSTABLE_STATE);
        if (self != null) {
            data.addSkillExp(self, 0.002f * low);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0
                || !(player.level() instanceof ServerLevel server)) {
            return;
        }
        float low = lowness(player);
        if (low > 0f && has(player)) {
            Meltdowner.motes(server, player.position().add(0, 1, 0), 1 + Math.round(3 * low), 0.45, 0.04 + 0.04 * low);
        }
    }
}
