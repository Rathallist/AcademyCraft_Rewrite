package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipData;

/**
 * Vector Manipulation toggles (user design 2026-11-15): Deviation (L1, blocks fully analysed vectors) and Tactile
 * Telekinesis -- pseudo super strength (L2), Redirection (L3, sends fully analysed vectors back). Pressing the key flips the toggle stored in VecManipData (synced: the
 * client handles Tactile's super jump / dash input); upkeep, effects and auto-off live in VecManipEvents.
 */
public final class VecToggleSkill extends Skill {

    public enum Kind { DEVIATION, TACTILE, REDIRECTION }

    private final Kind kind;

    public VecToggleSkill(ResourceLocation id, int level, Kind kind) {
        super(id, level);
        this.kind = kind;
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        VecManipData d = player.getData(ModAttachments.VECMANIP_DATA);
        boolean on;
        String key;
        switch (kind) {
            case DEVIATION -> {
                on = !d.deviation();
                d.setDeviation(on);
                key = "deviation";
            }
            case TACTILE -> {
                on = !d.tactile();
                d.setTactile(on);
                key = "tactile";
            }
            case REDIRECTION -> {
                on = !d.redirection();
                d.setRedirection(on);
                key = "redirection";
            }
            default -> throw new IllegalStateException(kind.name());
        }
        player.syncData(ModAttachments.VECMANIP_DATA);
        player.displayClientMessage(Component.translatable("vecmanip.academycraft." + key + (on ? "_on" : "_off"))
                .withStyle(on ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
        player.level().playSound(null, player.blockPosition(), on ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BEACON_DEACTIVATE,
                SoundSource.PLAYERS, 0.5f, 1.6f);
        return true;
    }
}
