package org.academycraft.academycraft.city;

import net.minecraft.ChatFormatting;

/**
 * Academy City's automatic alert system, applied PER PLAYER from their global bad reputation (user design
 * 2026-11-14). Thresholds live in {@link CityTuning}.
 * <ul>
 *   <li>{@link #NONE} -- law-abiding.</li>
 *   <li>{@link #YELLOW} -- "attacks still possible": security robots tail and watch you.</li>
 *   <li>{@link #ORANGE} -- "threat incoming": city robots attack you on sight.</li>
 *   <li>{@link #RED} -- "terrorist confirmed": reinforcement waves hunt you in any working city (later Anti-Skill,
 *   powered suits...).</li>
 * </ul>
 */
public enum AlertCode {
    NONE(ChatFormatting.GRAY, 0xAAAAAA),
    YELLOW(ChatFormatting.YELLOW, 0xFFE040),
    ORANGE(ChatFormatting.GOLD, 0xFF8C1A),
    RED(ChatFormatting.RED, 0xFF3030);

    public final ChatFormatting chatColor;
    public final int rgb;

    AlertCode(ChatFormatting chatColor, int rgb) {
        this.chatColor = chatColor;
        this.rgb = rgb;
    }

    public static AlertCode of(int badReputation) {
        if (badReputation >= CityTuning.RED_AT) {
            return RED;
        }
        if (badReputation >= CityTuning.ORANGE_AT) {
            return ORANGE;
        }
        if (badReputation >= CityTuning.YELLOW_AT) {
            return YELLOW;
        }
        return NONE;
    }

    /** Code from bad reputation, but at least YELLOW while the player owes credits (debt from an unpaid fine). */
    public static AlertCode effective(net.minecraft.world.entity.player.Player player) {
        AlertCode c = player.getData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION).code();
        boolean debt = player.getData(org.academycraft.academycraft.ability.ModAttachments.CONTRACT_DATA).credits() < 0;
        return debt && c == NONE ? YELLOW : c;
    }

    /** In debt AND Orange+: law enforcement no longer holds back (user design). */
    public static boolean lethal(net.minecraft.world.entity.player.Player player) {
        return player.getData(org.academycraft.academycraft.ability.ModAttachments.CONTRACT_DATA).credits() < 0
                && player.getData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION).code().atLeast(ORANGE);
    }

    /**
     * Anti-Skill uses lethal force (assault rifle, no Subdue floor) when enforcement is lethal anyway, or against bad
     * reputation above {@link CityTuning#ANTI_SKILL_LETHAL_ABOVE} (user 2026-11-15). Judgment / espers / robots don't.
     */
    public static boolean antiSkillLethal(net.minecraft.world.entity.player.Player player) {
        return lethal(player) || player.getData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION).bad()
                > CityTuning.ANTI_SKILL_LETHAL_ABOVE;
    }

    public boolean atLeast(AlertCode other) {
        return ordinal() >= other.ordinal();
    }

    public String langKey() {
        return "city.academycraft.code." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
