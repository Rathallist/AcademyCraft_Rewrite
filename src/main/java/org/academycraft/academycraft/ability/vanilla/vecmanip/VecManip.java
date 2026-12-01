package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.VanillaCategories;

/**
 * Vector Manipulation shared rules (user design 2026-11-15) -- ALL tuning for the analysis mechanic lives here.
 * <ul>
 *   <li>ANALYSIS: being hit by a damage kind adds {@link #HIT_GAIN}; scanning it with Vector Analysis adds
 *   {@link #SCAN_GAIN}; both x (0.5 + Vector Analysis exp). Full = 1.0 (Deviation then blocks that kind).</li>
 *   <li>COST: every Vector Manipulation skill pays {@link #consume}: CP AND overload x {@link #costFactor} = 1 -
 *   {@link #MAX_DISCOUNT} x overall analysis (average over all kinds). Analysing everything halves every cost.</li>
 * </ul>
 */
public final class VecManip {

    public static final float HIT_GAIN = 0.04f, SCAN_GAIN = 0.08f;
    /** A hit's secondary kind (an arrow's PIERCE) gets this share of the analysis. */
    public static final float SECONDARY_SHARE = 0.5f;
    public static final float MAX_DISCOUNT = 0.5f;

    private VecManip() {
    }

    public static ResourceLocation skillId(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    public static final ResourceLocation ANALYSIS = skillId("vector_analysis");
    public static final ResourceLocation DEVIATION = skillId("deviation");
    public static final ResourceLocation TACTILE = skillId("tactile_strength");
    public static final ResourceLocation ACCELERATION = skillId("acceleration");
    public static final ResourceLocation REDIRECTION = skillId("redirection");
    public static final ResourceLocation FLIGHT = skillId("flight");
    public static final ResourceLocation EARTHQUAKE = skillId("earthquake");
    public static final ResourceLocation PILLAR = skillId("pillar_from_under");
    public static final ResourceLocation TACTILE_SHOOT = skillId("tactile_shoot");
    public static final ResourceLocation BLOOD_FLOW = skillId("blood_flow_control");
    public static final ResourceLocation RAVINE = skillId("ravine");
    public static final ResourceLocation PLASMA = skillId("plasma_sphere");
    public static final ResourceLocation KINETIC = skillId("kinetic_earth");

    public static boolean isVecManip(Player player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        return data.hasCategory() && VanillaCategories.VECMANIP.getId().equals(data.getCategory());
    }

    public static boolean learned(Player player, ResourceLocation skill) {
        return isVecManip(player) && player.getData(ModAttachments.ABILITY_DATA).isSkillLearned(skill);
    }

    public static VecManipData data(Player player) {
        return player.getData(ModAttachments.VECMANIP_DATA);
    }

    /** CP / overload multiplier from analysis (1 = nothing analysed, 1 - MAX_DISCOUNT = everything). */
    public static float costFactor(Player player) {
        return 1f - MAX_DISCOUNT * data(player).overall();
    }

    /** Every Vector Manipulation cost goes through here (both CP and overload scale with analysis). */
    public static boolean consume(ServerPlayer player, float overload, float cp) {
        float f = costFactor(player);
        return player.getData(ModAttachments.CP_DATA).consume(player, overload * f, cp * f);
    }

    /** Adds analysis of {@code kind}, scaled by Vector Analysis exp; tells the player (action bar) and syncs. */
    public static void analyse(ServerPlayer player, VectorKind kind, float base) {
        VecManipData d = data(player);
        float before = d.progress(kind);
        if (before >= 1f) {
            return;
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(ANALYSIS);
        float after = d.add(kind, base * (0.5f + exp));
        player.syncData(ModAttachments.VECMANIP_DATA);
        Component name = Component.translatable(kind.langKey());
        if (after >= 1f) {
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.fully_analysed", name)
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        } else {
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.analysed", name,
                    String.format(Locale.ROOT, "%d", Math.round(after * 100))).withStyle(ChatFormatting.DARK_AQUA), true);
        }
    }

    static CpData cp(Player player) {
        return player.getData(ModAttachments.CP_DATA);
    }
}
