package org.academycraft.academycraft.ability;

import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.PresetData;

/**
 * Abilities survive death by default (user request 2026-11-11): {@code ABILITY_DATA} and
 * {@code PRESET_DATA} are registered {@code copyOnDeath}. The old behaviour -- category, level,
 * skills and presets wiped on death -- is opt-in via the gamerule
 * {@code /gamerule academycraftResetAbilitiesOnDeath true}, applied here after the copy (the clone
 * event fires once the attachments have been carried over).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class AbilityDeathRules {

    public static final GameRules.Key<GameRules.BooleanValue> RESET_ABILITIES_ON_DEATH =
            GameRules.register("academycraftResetAbilitiesOnDeath", GameRules.Category.PLAYER, GameRules.BooleanValue.create(false));

    private AbilityDeathRules() {
    }

    /** Forces class init (and so the gamerule registration) during mod construction. */
    public static void init() {
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath() && event.getEntity().level().getGameRules().getBoolean(RESET_ABILITIES_ON_DEATH)) {
            event.getEntity().setData(ModAttachments.ABILITY_DATA, new AbilityData());
            event.getEntity().setData(ModAttachments.PRESET_DATA, new PresetData());
            event.getEntity().setData(ModAttachments.VECMANIP_DATA, new org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipData());
        }
    }

    /** Push the (kept or reset) data to the respawned player's client right away. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            player.syncData(ModAttachments.ABILITY_DATA);
            player.syncData(ModAttachments.PRESET_DATA);
            player.syncData(ModAttachments.VECMANIP_DATA);
            player.syncData(ModAttachments.SCHEMATIC_DATA);
            player.syncData(org.academycraft.academycraft.terminal.TerminalAttachments.TERMINAL_DATA);
            player.syncData(org.academycraft.academycraft.terminal.TerminalAttachments.CLOUD_UNLOCKS);
        }
    }
}
