package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import java.util.Arrays;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VectorKind;

/**
 * A Vector Manipulation skill unlocked by FULLY analysing vectors (user design 2026-11-15): Light Block (LIGHT), Sound
 * Block (SOUND), Heat Mastery (FIRE + HEAT). Learnable at the developer only once every listed kind is at 100%.
 * Passive ones (Heat Mastery) just say so when the key is pressed; their effects live in VecManipEvents.
 */
public class AnalysedSkill extends Skill {

    private final VectorKind[] needs;

    public AnalysedSkill(ResourceLocation id, int level, VectorKind... needs) {
        super(id, level);
        this.needs = needs;
    }

    public VectorKind[] needs() {
        return needs;
    }

    @Override
    public boolean extraRequirementMet(Player player) {
        return Arrays.stream(needs).allMatch(k -> VecManip.data(player).fullyAnalysed(k));
    }

    @Override
    public Component extraRequirementText() {
        MutableComponent list = Component.empty();
        for (int i = 0; i < needs.length; i++) {
            if (i > 0) {
                list.append(" + ");
            }
            list.append(Component.translatable(needs[i].langKey()));
        }
        return Component.translatable("vecmanip.academycraft.needs_full_analysis", list);
    }

    /** Passive by default: nothing to trigger. */
    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        player.displayClientMessage(Component.translatable("vecmanip.academycraft.passive").withStyle(ChatFormatting.GRAY), true);
        return true;
    }
}
