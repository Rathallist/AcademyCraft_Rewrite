package org.academycraft.academycraft.ability;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.contract.AffiliationData;
import org.academycraft.academycraft.contract.ProgramService;

/**
 * Ability aptitude (user 2026-11-17): on a player's first login a category is rolled AT RANDOM among the categories
 * that have skills (ProgramService.developable) and kept, hidden, in AffiliationData.aptitude. The Power Curriculum
 * flow is unchanged: the Screening Device reveals it, the Ability Developer's first level awakens it (an Induction
 * Factor still overrides it). Players who already had a category / a screening result keep that as their aptitude.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class Aptitude {

    private Aptitude() {
    }

    /** The player's aptitude, rolled now if they have none yet (null only if no category has skills). */
    @Nullable
    public static Category get(ServerPlayer player) {
        AffiliationData aff = player.getData(ModAttachments.AFFILIATION_DATA);
        Category current = aff.aptitude() == null ? null : CategoryManager.INSTANCE.get(aff.aptitude());
        if (current != null) {
            return current;
        }
        Category rolled = existing(player, aff);
        if (rolled == null) {
            List<Category> options = ProgramService.developable();
            if (options.isEmpty()) {
                return null;
            }
            rolled = options.get(player.getRandom().nextInt(options.size()));
        }
        aff.setAptitude(rolled.getId());
        return rolled;
    }

    /** Older saves: the category they already have, else what screening already told them. */
    @Nullable
    private static Category existing(ServerPlayer player, AffiliationData aff) {
        var ability = player.getData(ModAttachments.ABILITY_DATA);
        if (ability.hasCategory()) {
            return CategoryManager.INSTANCE.get(ability.getCategory());
        }
        ResourceLocation screened = aff.screened();
        return screened == null ? null : CategoryManager.INSTANCE.get(screened);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            get(player);
        }
    }
}
