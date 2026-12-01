package org.academycraft.academycraft.implant;

import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.city.AlertCode;
import org.academycraft.academycraft.city.CityCrimes;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.contract.ContractData;
import org.academycraft.academycraft.contract.Rank;
import org.academycraft.academycraft.entity.npc.DeskClerkEntity;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.network.ClientboundSurgeryOpenPayload;
import org.academycraft.academycraft.network.ServerboundSurgeryActionPayload;
import org.academycraft.academycraft.terminal.TerminalAttachments;

/**
 * Implant surgery (Phase 5c; screen pass 2026-11-15). A surgeon is a DeskClerkEntity with role SURGEON:
 * <ul>
 *   <li><b>Institute</b> surgeon (affiliation = the institute): its specialty only (Biotech: everything). Installs an
 *   implant you carry for the install fee, or sells + installs one. Members get {@link Implant#MEMBER_DISCOUNT}.</li>
 *   <li><b>Hospital</b> surgeon (affiliation null): every kind, but ONLY implants you bring, at
 *   {@link #HOSPITAL_FEE} x the fee, no discount.</li>
 * </ul>
 * Removing / replacing costs {@link Implant#REMOVE_FEE} (the old implant is handed back). The rules below are
 * common code: the client screen ({@code client.screen.SurgeryScreen}) shows exactly what the server will accept,
 * and {@link #act} re-checks all of it (Code Orange, specialty, rank, balance, the item in the inventory).
 */
public final class SurgeryService {

    public static final String APP_ID = "implants";
    public static final float HOSPITAL_FEE = 1.5f;
    public static final int INSTALL_OWN = 0, BUY_INSTALL = 1, REMOVE = 2;
    private static final double REACH_SQ = 8 * 8;

    private SurgeryService() {
    }

    // ---- shared rules (client display + server validation) -----------------------------------------------------

    public static boolean member(Player player, @Nullable Affiliation institute) {
        return institute != null && player.getData(ModAttachments.AFFILIATION_DATA).isMember(institute);
    }

    private static int cost(float base, @Nullable Affiliation institute, boolean member) {
        float f = institute == null ? HOSPITAL_FEE : member ? 1f - Implant.MEMBER_DISCOUNT : 1f;
        return Math.round(base * f);
    }

    public static int installFee(Implant i, @Nullable Affiliation institute, boolean member) {
        return cost(i.price * Implant.INSTALL_FEE, institute, member);
    }

    public static int removeFee(Implant i, @Nullable Affiliation institute, boolean member) {
        return cost(i.price * Implant.REMOVE_FEE, institute, member);
    }

    /** Buying from an institute surgeon (hospitals don't sell implants). */
    public static int buyPrice(Implant i, boolean member) {
        return Math.round(i.price * (member ? 1f - Implant.MEMBER_DISCOUNT : 1f));
    }

    public static int findItem(Player player, Implant implant) {
        var inv = player.getInventory();
        for (int k = 0; k < inv.getContainerSize(); k++) {
            if (inv.getItem(k).getItem() instanceof ImplantItem it && it.implant() == implant) {
                return k;
            }
        }
        return -1;
    }

    /** Whether this surgeon performs {@code implant}'s surgery at all (hospital: yes, any kind). */
    public static boolean performs(@Nullable Affiliation institute, Implant implant) {
        return institute == null || implant.surgeonCan(institute);
    }

    /** Lang key of why {@code implant} can't be put in now, or null (money not included). */
    @Nullable
    public static Component refusal(Player player, @Nullable Affiliation institute, Implant implant, boolean buy) {
        if (!performs(institute, implant)) {
            return Component.translatable("surgery.academycraft.not_specialty", Component.translatable(implant.kind.institute().langKey()));
        }
        if (buy && institute == null) {
            return Component.translatable("surgery.academycraft.hospital_bring");
        }
        if (!Rank.of(player.getData(ModAttachments.CITY_REPUTATION).bestGood()).atLeast(implant.rank)) {
            return Component.translatable("contract.academycraft.rank_too_low", implant.rank.name());
        }
        if (!buy && findItem(player, implant) < 0) {
            return Component.translatable("surgery.academycraft.no_item", Component.translatable(implant.langKey()));
        }
        return null;
    }

    /** Total credits for installing {@code implant} (replacing whatever is in its slot). */
    public static int installTotal(Player player, @Nullable Affiliation institute, Implant implant, boolean buy) {
        boolean mem = member(player, institute);
        Implant cur = player.getData(ModAttachments.IMPLANT_DATA).get(implant.slot);
        return (buy ? buyPrice(implant, mem) : 0) + installFee(implant, institute, mem)
                + (cur == null || cur == implant ? 0 : removeFee(cur, institute, mem));
    }

    // ---- server ------------------------------------------------------------------------------------------------

    public static void open(ServerPlayer player, DeskClerkEntity clerk) {
        if (CityCrimes.codeOf(player).atLeast(AlertCode.ORANGE)) {
            player.displayClientMessage(Component.translatable("shop.academycraft.wanted").withStyle(ChatFormatting.RED), false);
            return;
        }
        Affiliation a = clerk.affiliation();
        PacketDistributor.sendToPlayer(player, new ClientboundSurgeryOpenPayload(clerk.getId(), a == null ? -1 : a.ordinal()));
    }

    private static void msg(ServerPlayer player, Component c, ChatFormatting color) {
        player.displayClientMessage(c.copy().withStyle(color), false);
    }

    public static void act(ServerPlayer player, ServerboundSurgeryActionPayload p) {
        Entity e = player.level().getEntity(p.entityId());
        if (!(e instanceof DeskClerkEntity clerk) || !clerk.isAlive() || clerk.role() != DeskClerkEntity.Role.SURGEON
                || clerk.distanceToSqr(player) > REACH_SQ) {
            return;
        }
        if (CityCrimes.codeOf(player).atLeast(AlertCode.ORANGE)) {
            msg(player, Component.translatable("shop.academycraft.wanted"), ChatFormatting.RED);
            return;
        }
        Affiliation inst = clerk.affiliation();
        if (p.action() == REMOVE) {
            if (p.index() >= 0 && p.index() < ImplantSlot.values().length) {
                remove(player, inst, ImplantSlot.values()[p.index()]);
            }
        } else if (p.index() >= 0 && p.index() < Implant.values().length) {
            install(player, inst, Implant.values()[p.index()], p.action() == BUY_INSTALL);
        }
    }

    private static void install(ServerPlayer player, @Nullable Affiliation inst, Implant implant, boolean buy) {
        Component no = refusal(player, inst, implant, buy);
        if (no != null) {
            msg(player, no, ChatFormatting.RED);
            return;
        }
        ImplantData data = player.getData(ModAttachments.IMPLANT_DATA);
        Implant cur = data.get(implant.slot);
        if (cur == implant) {
            return;
        }
        int total = installTotal(player, inst, implant, buy);
        ContractData money = player.getData(ModAttachments.CONTRACT_DATA);
        if (money.credits() < total) {
            msg(player, Component.translatable("shop.academycraft.no_money", total, Math.max(0, money.credits())), ChatFormatting.RED);
            return;
        }
        if (!buy) {
            player.getInventory().getItem(findItem(player, implant)).shrink(1);
        }
        money.addCredits(-total, "bank.academycraft.tx.surgery", implant.langKey(), player.level().getGameTime());
        player.syncData(ModAttachments.CONTRACT_DATA);
        if (cur != null) {
            data.remove(implant.slot);
            give(player, ModItems.implant(cur));
        }
        data.install(implant);
        player.syncData(ModAttachments.IMPLANT_DATA);
        ImplantEffects.refresh(player);
        installApp(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7f, 1.5f);
        msg(player, Component.translatable("surgery.academycraft.installed", Component.translatable(implant.langKey()), total), ChatFormatting.GREEN);
    }

    private static void remove(ServerPlayer player, @Nullable Affiliation inst, ImplantSlot slot) {
        ImplantData data = player.getData(ModAttachments.IMPLANT_DATA);
        Implant cur = data.get(slot);
        if (cur == null || !performs(inst, cur)) {
            return;
        }
        int fee = removeFee(cur, inst, member(player, inst));
        ContractData money = player.getData(ModAttachments.CONTRACT_DATA);
        if (money.credits() < fee) {
            msg(player, Component.translatable("shop.academycraft.no_money", fee, Math.max(0, money.credits())), ChatFormatting.RED);
            return;
        }
        money.addCredits(-fee, "bank.academycraft.tx.surgery_remove", cur.langKey(), player.level().getGameTime());
        player.syncData(ModAttachments.CONTRACT_DATA);
        data.remove(slot);
        player.syncData(ModAttachments.IMPLANT_DATA);
        ImplantEffects.refresh(player);
        give(player, ModItems.implant(cur));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6f, 1.3f);
        msg(player, Component.translatable("surgery.academycraft.removed", Component.translatable(cur.langKey()), fee), ChatFormatting.GREEN);
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }

    /** "Brain: CP Booster" lines (admin command). */
    public static void statusLines(ImplantData data, long now, java.util.List<Component> lines) {
        if (data.isEmpty()) {
            lines.add(Component.translatable("surgery.academycraft.none_installed").withStyle(ChatFormatting.GRAY));
            return;
        }
        for (var e : data.installed().entrySet()) {
            lines.add(Component.translatable("surgery.academycraft.status_line", Component.translatable(e.getKey().langKey()),
                    Component.translatable(e.getValue().langKey())));
        }
        if (data.disrupted(now)) {
            lines.add(Component.translatable("implant.academycraft.disrupted").withStyle(ChatFormatting.RED));
        }
    }

    /** The Implants terminal app comes with the first surgery (when a terminal is installed). */
    public static void installApp(ServerPlayer player) {
        var terminal = player.getData(TerminalAttachments.TERMINAL_DATA);
        if (terminal.isInstalled() && !terminal.hasApp(APP_ID)) {
            player.setData(TerminalAttachments.TERMINAL_DATA, terminal.installedApp(APP_ID));
            player.syncData(TerminalAttachments.TERMINAL_DATA);
            msg(player, Component.translatable("surgery.academycraft.app_installed"), ChatFormatting.AQUA);
        }
    }
}
