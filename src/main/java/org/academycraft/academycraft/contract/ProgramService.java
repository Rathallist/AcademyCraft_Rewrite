package org.academycraft.academycraft.contract;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.city.AlertCode;
import org.academycraft.academycraft.city.CityZones;
import org.academycraft.academycraft.city.Reformatory;

/**
 * Power Curriculum Program (Phase 5a, user design): the NORMAL way to get and develop an ability, in school /
 * institute buildings, in two steps:
 * <ol>
 *   <li><b>Screening</b> (Screening Device): tells you what you would get -- your aptitude category and the skills it
 *   opens -- and records it ({@link AffiliationData#screened}).</li>
 *   <li><b>Development</b> (the building's city-powered Ability Developer): the real develop sessions; awakening grants
 *   exactly the screened category (see DevelopActionLevel). Free for members.</li>
 * </ol>
 * Only members of a school or institute; not while wanted (Orange+) or imprisoned; only inside a working city.
 */
public final class ProgramService {

    private ProgramService() {
    }

    /**
     * Why this player can't use the Program's development facilities right now, or null if they can. Membership is
     * required even in creative (a creative tester joins through the Contract app like anyone).
     */
    public static Component refusal(ServerPlayer player, BlockPos pos) {
        Component no = facilityRefusal(player, pos);
        if (no != null) {
            return no;
        }
        if (!player.getData(ModAttachments.AFFILIATION_DATA).hasProgramAccess()) {
            return Component.translatable("program.academycraft.members_only");
        }
        return null;
    }

    /** Screening (front desk) is open to non-members too -- it's how you find out whether to join. */
    public static Component facilityRefusal(ServerPlayer player, BlockPos pos) {
        if (player.level().dimension() != Level.OVERWORLD || !CityZones.inWorkingCity(player.serverLevel(), pos)) {
            return Component.translatable("program.academycraft.no_network");
        }
        if (Reformatory.isImprisoned(player)) {
            return Component.translatable("prison.academycraft.sealed");
        }
        if (AlertCode.effective(player).atLeast(AlertCode.ORANGE)) {
            return Component.translatable("contract.academycraft.denied");
        }
        return null;
    }

    /** Categories that can actually be developed (some registered categories have no skills yet). */
    public static List<Category> developable() {
        return CategoryManager.INSTANCE.all().stream().filter(c -> !c.getSkills().isEmpty()).toList();
    }

    /** Screening step (Screening Device): report what the Program would give this player, in chat. */
    public static void screen(ServerPlayer player, BlockPos pos) {
        Component no = facilityRefusal(player, pos);
        if (no != null) {
            player.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), true);
            return;
        }
        player.sendSystemMessage(Component.translatable("program.academycraft.screening_title").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        for (Component line : screenLines(player, pos)) {
            player.sendSystemMessage(line);
        }
    }

    /**
     * Screening result lines (shared by the Screening Device and the reception desk). On first screening this
     * determines and records the player's aptitude category. Open to non-members: it's how you decide to join.
     */
    public static List<Component> screenLines(ServerPlayer player, BlockPos pos) {
        List<Component> out = new java.util.ArrayList<>();
        Component no = facilityRefusal(player, pos);
        if (no != null) {
            out.add(no.copy().withStyle(ChatFormatting.RED));
            return out;
        }
        player.level().playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.7f, 1.6f);
        AbilityData ability = player.getData(ModAttachments.ABILITY_DATA);
        AffiliationData aff = player.getData(ModAttachments.AFFILIATION_DATA);
        if (ability.hasCategory()) {
            Category cat = CategoryManager.INSTANCE.get(ability.getCategory());
            out.add(Component.translatable("program.academycraft.current",
                    cat == null ? Component.literal(ability.getCategory().toString()) : Component.translatable(cat.getTranslationKey()),
                    ability.getLevel()).withStyle(ChatFormatting.GRAY));
            out.add(Component.translatable(ability.canLevelUp() ? "program.academycraft.next_level" : "program.academycraft.no_level",
                    ability.getLevel() + 1).withStyle(ChatFormatting.GRAY));
            return out;
        }
        Category cat = aff.screened() == null ? null : CategoryManager.INSTANCE.get(aff.screened());
        if (cat == null) {
            // Your aptitude: rolled at random on your first login (ability.Aptitude), revealed here.
            cat = org.academycraft.academycraft.ability.Aptitude.get(player);
            if (cat == null) {
                out.add(Component.translatable("program.academycraft.nothing").withStyle(ChatFormatting.GRAY));
                return out;
            }
            aff.setScreened(cat.getId());
            player.syncData(ModAttachments.AFFILIATION_DATA);
        }
        out.add(Component.translatable("program.academycraft.aptitude",
                Component.translatable(cat.getTranslationKey()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)).withStyle(ChatFormatting.GRAY));
        List<Skill> first = cat.getSkillsOfLevel(1);
        if (!first.isEmpty()) {
            Component names = Component.empty();
            for (int i = 0; i < first.size(); i++) {
                names = names.copy().append(i > 0 ? Component.literal(", ") : Component.empty())
                        .append(Component.translatable(first.get(i).getTranslationKey()));
            }
            out.add(Component.translatable("program.academycraft.first_skills", names).withStyle(ChatFormatting.GRAY));
        }
        out.add(Component.translatable("program.academycraft.go_develop").withStyle(ChatFormatting.GRAY));
        return out;
    }
}
