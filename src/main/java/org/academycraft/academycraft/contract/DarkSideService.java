package org.academycraft.academycraft.contract;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.city.CityCrimes;
import org.academycraft.academycraft.entity.npc.DeskClerkEntity;
import org.academycraft.academycraft.item.ModItems;

/**
 * The Dark Side (user design 2026-11-15). ALL tuning is here.
 * <ul>
 *   <li><b>Invitation</b>: once bad reputation reaches {@link #INVITE_BAD}, an "unknown number" message gives the
 *   nearest known broker hideout (semi-ruin lot -radius,-radius). Held until a hideout is known; sent once.</li>
 *   <li><b>Broker</b> ({@link DeskClerkEntity.Role#BROKER}): offers each group's initiation job (needs a criminal record
 *   of at least {@link #JOB_BAD} when TAKING it, and no Judgment / Anti-Skill membership), accepts the hand-in (joins),
 *   runs the member's black market in person (no drone delivery) and lets members leave. Serves wanted players.</li>
 *   <li><b>Jobs</b>: ITEM (mercenaries) -- destroy {@link #ITEM_ROBOTS} city Security Robots (counted whether or not
 *   it was witnessed; each one is still the usual major crime if it was); SCHOOL (esper unit) -- bring
 *   {@link #SCHOOL_FILES} classified file; GROUP (intelligence) -- bring {@link #GROUP_FILES}. Classified files only
 *   come from working-city chests, so getting one is theft.</li>
 *   <li><b>Perks</b>: ITEM {@link #ITEM_GUN_BONUS} more bullet damage; SCHOOL {@link #SCHOOL_CP_REGEN} faster CP
 *   regeneration; GROUP -- cameras don't film your theft / block breaking / gate forcing (guards and enforcers still
 *   do).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class DarkSideService {

    public static final int INVITE_BAD = org.academycraft.academycraft.city.CityTuning.YELLOW_AT;
    public static final int JOB_BAD = org.academycraft.academycraft.city.CityTuning.YELLOW_AT;
    public static final int ITEM_ROBOTS = 2, SCHOOL_FILES = 1, GROUP_FILES = 2;
    public static final float ITEM_GUN_BONUS = 0.15f, SCHOOL_CP_REGEN = 0.15f;
    private static final int INVITE_CHECK = 200;

    // Dialog option ids: own range (40+) so they never collide with the program / info desk ids.
    private static final int HELLO = -1, WHO = 41, JOB_ITEM = 42, JOB_SCHOOL = 43, JOB_GROUP = 44, HAND_IN = 45, MARKET = 46,
            LEAVE = 47, CONFIRM_LEAVE = 48, DROP_JOB = 49;

    private DarkSideService() {
    }

    private static MutableComponent t(String key, Object... args) {
        return Component.translatable(key, args);
    }

    private static Component name(Affiliation a) {
        return Component.translatable(a.langKey());
    }

    /** What each group wants as proof. */
    public static int jobNeeded(Affiliation a) {
        return switch (a) {
            case ITEM -> ITEM_ROBOTS;
            case SCHOOL_UNIT -> SCHOOL_FILES;
            default -> GROUP_FILES;
        };
    }

    private static Component jobText(Affiliation a) {
        return t("darkside.academycraft.job." + a.name().toLowerCase(java.util.Locale.ROOT), jobNeeded(a));
    }

    // ---- broker dialog -------------------------------------------------------------------------------------

    /** Called by DeskService for a BROKER clerk; {@code option} already re-validated (clerk alive, in reach). */
    static Component dialog(ServerPlayer player, DeskClerkEntity clerk, int option, List<Component> lines, List<Component> opts, List<Integer> ids) {
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        Affiliation member = data.dark();
        switch (option) {
            case WHO -> {
                lines.add(t("darkside.academycraft.who1"));
                lines.add(t("darkside.academycraft.who2"));
                lines.add(t("darkside.academycraft.who3"));
            }
            case JOB_ITEM, JOB_SCHOOL, JOB_GROUP -> {
                Affiliation a = option == JOB_ITEM ? Affiliation.ITEM : option == JOB_SCHOOL ? Affiliation.SCHOOL_UNIT : Affiliation.GROUP;
                Component no = jobRefusal(player, data);
                if (no != null) {
                    lines.add(no.copy().withStyle(ChatFormatting.RED));
                } else {
                    data.startInitiation(a);
                    player.syncData(ModAttachments.AFFILIATION_DATA);
                    lines.add(t("darkside.academycraft.job_taken", name(a)).withStyle(ChatFormatting.DARK_PURPLE));
                    lines.add(jobText(a));
                }
            }
            case HAND_IN -> handIn(player, data, lines);
            case DROP_JOB -> {
                data.startInitiation(null);
                player.syncData(ModAttachments.AFFILIATION_DATA);
                lines.add(t("darkside.academycraft.job_dropped"));
            }
            case MARKET -> {
                if (member != null) {
                    ShopService.openBroker(player, clerk);
                    return null; // the shop screen replaces the dialog
                }
            }
            case LEAVE -> {
                if (member != null) {
                    lines.add(t("darkside.academycraft.leave_warn", name(member)).withStyle(ChatFormatting.GOLD));
                    opt(opts, ids, CONFIRM_LEAVE, t("darkside.academycraft.opt_confirm_leave"));
                    opt(opts, ids, HELLO, t("desk.academycraft.back"));
                    return t("darkside.academycraft.title");
                }
            }
            case CONFIRM_LEAVE -> {
                if (member != null) {
                    data.leave(member);
                    player.syncData(ModAttachments.AFFILIATION_DATA);
                    lines.add(t("darkside.academycraft.left", name(member)));
                    member = null;
                }
            }
            default -> lines.add(member != null ? t("darkside.academycraft.hello_member", name(member))
                    : data.initiation() != null ? t("darkside.academycraft.hello_job", name(data.initiation()))
                    : t("darkside.academycraft.hello"));
        }
        // Options for the current state.
        if (member != null) {
            opt(opts, ids, MARKET, t("darkside.academycraft.opt_market", name(member)));
            opt(opts, ids, LEAVE, t("darkside.academycraft.opt_leave", name(member)));
        } else if (data.initiation() != null) {
            Affiliation a = data.initiation();
            if (a == Affiliation.ITEM) {
                lines.add(t("darkside.academycraft.progress", data.initiationProgress(), jobNeeded(a)).withStyle(ChatFormatting.GRAY));
            }
            opt(opts, ids, HAND_IN, t("darkside.academycraft.opt_hand_in", name(a)));
            opt(opts, ids, DROP_JOB, t("darkside.academycraft.opt_drop"));
        } else {
            opt(opts, ids, JOB_ITEM, t("darkside.academycraft.opt_job", name(Affiliation.ITEM), t("darkside.academycraft.tag.item")));
            opt(opts, ids, JOB_SCHOOL, t("darkside.academycraft.opt_job", name(Affiliation.SCHOOL_UNIT), t("darkside.academycraft.tag.school_unit")));
            opt(opts, ids, JOB_GROUP, t("darkside.academycraft.opt_job", name(Affiliation.GROUP), t("darkside.academycraft.tag.group")));
        }
        opt(opts, ids, WHO, t("darkside.academycraft.opt_who"));
        opt(opts, ids, 0, t("desk.academycraft.bye"));
        return t("darkside.academycraft.title");
    }

    private static void opt(List<Component> opts, List<Integer> ids, int id, Component label) {
        opts.add(label);
        ids.add(id);
    }

    /** Why the player can't take a job now, or null. Checked when TAKING it (a Reformatory stay clears bad rep). */
    private static Component jobRefusal(ServerPlayer player, AffiliationData data) {
        if (data.law() != null) {
            return t("darkside.academycraft.no_cops", name(data.law()));
        }
        if (data.dark() != null) {
            return t("darkside.academycraft.already", name(data.dark()));
        }
        if (player.getData(ModAttachments.CITY_REPUTATION).bad() < JOB_BAD) {
            return t("darkside.academycraft.too_clean", JOB_BAD);
        }
        return null;
    }

    private static void handIn(ServerPlayer player, AffiliationData data, List<Component> lines) {
        Affiliation a = data.initiation();
        if (a == null || data.dark() != null) {
            return;
        }
        if (data.law() != null) {
            lines.add(t("darkside.academycraft.no_cops", name(data.law())).withStyle(ChatFormatting.RED));
            return;
        }
        int need = jobNeeded(a);
        if (a == Affiliation.ITEM) {
            if (data.initiationProgress() < need) {
                lines.add(t("darkside.academycraft.not_done", data.initiationProgress(), need).withStyle(ChatFormatting.RED));
                return;
            }
        } else {
            int have = player.getInventory().countItem(ModItems.CLASSIFIED_FILE.get());
            if (have < need) {
                lines.add(t("darkside.academycraft.need_files", have, need).withStyle(ChatFormatting.RED));
                return;
            }
            removeFiles(player, need);
        }
        ContractService.joinDark(player, a);
        lines.add(t("darkside.academycraft.welcome", name(a)).withStyle(ChatFormatting.DARK_PURPLE));
        lines.add(t("darkside.academycraft.perk." + a.name().toLowerCase(java.util.Locale.ROOT)));
    }

    private static void removeFiles(ServerPlayer player, int n) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(ModItems.CLASSIFIED_FILE.get())) {
                int take = Math.min(n, s.getCount());
                s.shrink(take);
                n -= take;
            }
        }
    }

    // ---- invitation --------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % INVITE_CHECK != 0) {
            return;
        }
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        if (data.invited() || data.dark() != null || data.law() != null
                || player.getData(ModAttachments.CITY_REPUTATION).bad() < INVITE_BAD) {
            return;
        }
        BlockPos hideout = CityDirectory.nearestHideout(player.serverLevel(), player.blockPosition());
        if (hideout == null) {
            return; // held until some hideout is known (worldgen registers them)
        }
        data.setInvited(true);
        player.sendSystemMessage(t("darkside.academycraft.invite1").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        player.sendSystemMessage(t("darkside.academycraft.invite2", hideout.getX(), hideout.getZ()).withStyle(ChatFormatting.DARK_PURPLE));
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.8f, 0.6f);
    }

    // ---- job progress + perks -------------------------------------------------------------------------------

    /** ITEM's job: city Security Robots destroyed by the player (or their clone / projectile), witnessed or not. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity)) {
            return;
        }
        if (CityCrimes.culprit(event.getSource().getEntity()) instanceof ServerPlayer player) {
            AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
            if (data.initiation() == Affiliation.ITEM && data.dark() == null) {
                data.addInitiationProgress(1);
                player.syncData(ModAttachments.AFFILIATION_DATA);
                player.displayClientMessage(t("darkside.academycraft.progress", Math.min(data.initiationProgress(), ITEM_ROBOTS), ITEM_ROBOTS)
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
            }
        }
    }

    /** ITEM perk: more bullet damage. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().is(ModDamageTypes.BULLET)
                && CityCrimes.culprit(event.getSource().getEntity()) instanceof Player p && p != event.getEntity()
                && p.getData(ModAttachments.AFFILIATION_DATA).dark() == Affiliation.ITEM) {
            event.setAmount(event.getAmount() * (1f + ITEM_GUN_BONUS));
        }
    }

    /** SCHOOL perk: CP regeneration multiplier (used by ImplantEffects.cpRegenMultiplier). */
    public static float cpRegenMultiplier(Player player) {
        return player.getData(ModAttachments.AFFILIATION_DATA).dark() == Affiliation.SCHOOL_UNIT ? 1f + SCHOOL_CP_REGEN : 1f;
    }

    /** GROUP perk: cameras miss these crimes of theirs. */
    public static boolean camerasMiss(Player player, CityCrimes.Crime crime) {
        return (crime == CityCrimes.Crime.LOOT_CHEST || crime == CityCrimes.Crime.BREAK_BLOCK || crime == CityCrimes.Crime.FORCE_GATE)
                && player.getData(ModAttachments.AFFILIATION_DATA).dark() == Affiliation.GROUP;
    }
}
