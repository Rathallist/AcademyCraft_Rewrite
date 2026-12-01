package org.academycraft.academycraft.contract;

import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.block.VendingMachineBlock;
import org.academycraft.academycraft.block.entity.VendingMachineBlockEntity;
import org.academycraft.academycraft.city.AlertCode;
import org.academycraft.academycraft.city.CityCrimes;
import org.academycraft.academycraft.city.CityTuning;
import org.academycraft.academycraft.entity.DeliveryDroneEntity;
import org.academycraft.academycraft.entity.npc.DeskClerkEntity;
import org.academycraft.academycraft.network.ClientboundShopOpenPayload;
import org.academycraft.academycraft.network.ServerboundShopActionPayload;
import org.academycraft.academycraft.terminal.TerminalAttachments;

/**
 * Shops, server side (Phase 5b). Every action is re-validated: the source (clerk alive and within reach / vending
 * machine there, within reach, not jammed / Shop app installed, near a linked city), the shop's access (members-only
 * shops, no service from Code Orange), the entry's rank, and the balance (a purchase never creates debt).
 * <ul>
 *   <li>Clerk and vending purchases go straight into the inventory (overflow drops at the player's feet).</li>
 *   <li>Shop app purchases pay a delivery fee and become a {@link ShopData.Order}; a {@link DeliveryDroneEntity}
 *   brings each order once it's due. The order is removed only when the drone hands it over.</li>
 *   <li>Selling: in person to clerks, items from {@link ShopCatalog#sellValues()} only.</li>
 *   <li>Kicking a vending machine: maybe a free drink (per-machine cooldown), vandalism if witnessed, may jam it.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class ShopService {

    public static final int SOURCE_CLERK = 0, SOURCE_VENDING = 1, SOURCE_APP = 2;
    public static final String APP_ID = "shop";
    private static final double REACH_SQ = 8 * 8;
    /** Shop app: how far from a linked city's terminal orders are accepted (blocks). */
    public static final int APP_RANGE = 512;
    private static final int DRONE_TIMEOUT = 1200;
    private static final int FREE_DRINK_COOLDOWN = 1200, JAM_TICKS = 6000;
    private static final java.util.Map<java.util.UUID, Long> LAST_KICK = new java.util.HashMap<>();

    private ShopService() {
    }

    private static void msg(ServerPlayer player, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(color), false);
    }

    /** Why {@code player} can't use {@code shop} at all, or null. Vending machines serve anyone. */
    @Nullable
    public static Component refusal(ServerPlayer player, ShopCatalog.Shop shop) {
        if (shop == ShopCatalog.Shop.VENDING) {
            return null;
        }
        boolean dark = shop.affiliation != null && shop.affiliation.kind == Affiliation.Kind.DARK_SIDE;
        if (!dark && CityCrimes.codeOf(player).atLeast(AlertCode.ORANGE)) {
            return Component.translatable("shop.academycraft.wanted"); // the black market serves wanted people
        }
        if (shop.affiliation != null && !player.getData(ModAttachments.AFFILIATION_DATA).isMember(shop.affiliation)) {
            return Component.translatable("shop.academycraft.members_only", Component.translatable(shop.affiliation.langKey()));
        }
        return null;
    }

    // ---- opening ----

    public static void openClerk(ServerPlayer player, DeskClerkEntity clerk) {
        ShopCatalog.Shop shop = ShopCatalog.Shop.of(clerk.affiliation());
        if (shop == null) {
            return;
        }
        Component no = refusal(player, shop);
        if (no != null) {
            player.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), false);
            return;
        }
        PacketDistributor.sendToPlayer(player, new ClientboundShopOpenPayload(shop.ordinal(), SOURCE_CLERK, clerk.getId(), clerk.blockPosition()));
    }

    /** Dark Side black market at a broker: the shop of the player's OWN group, in person only. */
    public static void openBroker(ServerPlayer player, DeskClerkEntity broker) {
        Affiliation g = player.getData(ModAttachments.AFFILIATION_DATA).dark();
        ShopCatalog.Shop shop = g == null ? null : ShopCatalog.Shop.of(g);
        if (shop == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new ClientboundShopOpenPayload(shop.ordinal(), SOURCE_CLERK, broker.getId(), broker.blockPosition()));
    }

    public static void openVending(ServerPlayer player, BlockPos pos) {
        if (!(player.level().getBlockEntity(pos) instanceof VendingMachineBlockEntity vm)) {
            return;
        }
        if (vm.isJammed(player.level().getGameTime())) {
            msg(player, "shop.academycraft.jammed", ChatFormatting.GRAY);
            return;
        }
        PacketDistributor.sendToPlayer(player, new ClientboundShopOpenPayload(ShopCatalog.Shop.VENDING.ordinal(), SOURCE_VENDING, -1, pos));
    }

    // ---- actions ----

    public static void act(ServerPlayer player, ServerboundShopActionPayload p) {
        ShopCatalog.Shop shop = resolve(player, p);
        if (shop == null) {
            return;
        }
        Component no = refusal(player, shop);
        if (no != null) {
            player.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), false);
            return;
        }
        if (p.action() == ServerboundShopActionPayload.BUY) {
            buy(player, shop, p.source(), p.index(), p.qty());
        } else if (p.action() == ServerboundShopActionPayload.SELL && p.source() == SOURCE_CLERK) {
            sell(player, shop, p.index(), p.qty());
        }
    }

    /** The shop this action really targets, from its validated source (never trusting the payload's shop id in person). */
    @Nullable
    private static ShopCatalog.Shop resolve(ServerPlayer player, ServerboundShopActionPayload p) {
        switch (p.source()) {
            case SOURCE_CLERK -> {
                Entity e = player.level().getEntity(p.entityId());
                if (e instanceof DeskClerkEntity clerk && clerk.isAlive() && clerk.role() == DeskClerkEntity.Role.SHOP
                        && clerk.distanceToSqr(player) <= REACH_SQ) {
                    return ShopCatalog.Shop.of(clerk.affiliation());
                }
                if (e instanceof DeskClerkEntity broker && broker.isAlive() && broker.role() == DeskClerkEntity.Role.BROKER
                        && broker.distanceToSqr(player) <= REACH_SQ) {
                    Affiliation g = player.getData(ModAttachments.AFFILIATION_DATA).dark();
                    return g == null ? null : ShopCatalog.Shop.of(g); // the member's own group's market
                }
                return null;
            }
            case SOURCE_VENDING -> {
                BlockPos pos = p.pos();
                if (player.distanceToSqr(Vec3.atCenterOf(pos)) > REACH_SQ
                        || !(player.level().getBlockEntity(pos) instanceof VendingMachineBlockEntity vm)) {
                    return null;
                }
                if (vm.isJammed(player.level().getGameTime())) {
                    msg(player, "shop.academycraft.jammed", ChatFormatting.GRAY);
                    return null;
                }
                return ShopCatalog.Shop.VENDING;
            }
            case SOURCE_APP -> {
                // The app is always the market view (general + the player's own affiliations' specials).
                return player.getData(TerminalAttachments.TERMINAL_DATA).hasApp(APP_ID) ? ShopCatalog.Shop.MARKET : null;
            }
            default -> {
                return null;
            }
        }
    }

    private static void buy(ServerPlayer player, ShopCatalog.Shop shop, int source, int index, int qty) {
        ShopCatalog.Entry e = ShopCatalog.entry(shop, index);
        if (e == null || !ShopCatalog.accepts(shop, e, player.getData(ModAttachments.AFFILIATION_DATA))) {
            return;
        }
        if (!ShopCatalog.rankOk(e, ContractService.rankOf(player))) {
            msg(player, "contract.academycraft.rank_too_low", ChatFormatting.RED, e.minRank().name());
            return;
        }
        int count = Math.max(1, Math.min(qty, e.maxPerPurchase()));
        long total = (long) e.price() * count;
        int distance = 0;
        if (source == SOURCE_APP) {
            distance = distanceToLinkedCity(player);
            if (distance < 0) {
                msg(player, "shop.academycraft.no_network", ChatFormatting.RED, APP_RANGE);
                return;
            }
            total += deliveryFee(distance);
        }
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        if (data.credits() < total) {
            msg(player, "shop.academycraft.no_money", ChatFormatting.RED, total, Math.max(0, data.credits()));
            return;
        }
        ItemStack bought = e.stack().copyWithCount(1);
        data.addCredits(-total, "bank.academycraft.tx.shop_buy", bought.getDescriptionId(), player.level().getGameTime());
        player.syncData(ModAttachments.CONTRACT_DATA);
        int max = bought.getMaxStackSize();
        if (source == SOURCE_APP) {
            // One delivery order per stack (orders are saved as plain item stacks).
            ShopData shopData = player.getData(ModAttachments.SHOP_DATA);
            long now = player.level().getGameTime();
            long due = now + deliveryDelay(distance);
            for (int left = count, k = 0; left > 0; left -= max, k++) {
                shopData.add(new ShopData.Order(now * 1000 + player.getRandom().nextInt(100) * 10 + k,
                        bought.copyWithCount(Math.min(max, left)), due, 0));
            }
            player.syncData(ModAttachments.SHOP_DATA);
            msg(player, "shop.academycraft.ordered", ChatFormatting.AQUA, count, bought.getHoverName(), total, (due - now) / 20);
            return;
        }
        for (int left = count; left > 0; left -= max) {
            give(player, bought.copyWithCount(Math.min(max, left)));
        }
        player.level().playSound(null, player.blockPosition(), source == SOURCE_VENDING ? SoundEvents.IRON_TRAPDOOR_CLOSE
                : SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 1.2f);
        msg(player, "shop.academycraft.bought", ChatFormatting.GREEN, count, bought.getHoverName(), total);
    }

    private static void sell(ServerPlayer player, ShopCatalog.Shop shop, int itemId, int qty) {
        Item item = BuiltInRegistries.ITEM.byId(itemId);
        var inv = player.getInventory();
        int have = 0;
        for (int k = 0; k < inv.getContainerSize(); k++) {
            ItemStack s = inv.getItem(k);
            if (s.is(item) && ShopCatalog.sellPrice(shop, s) > 0) {
                have += s.getCount();
            }
        }
        int n = Math.min(have, Math.max(1, qty));
        if (n <= 0) {
            return;
        }
        int unit = ShopCatalog.sellPrice(shop, new ItemStack(item));
        if (unit <= 0) {
            return;
        }
        int left = n;
        for (int k = 0; k < inv.getContainerSize() && left > 0; k++) {
            ItemStack s = inv.getItem(k);
            if (s.is(item) && ShopCatalog.sellPrice(shop, s) > 0) {
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
        }
        long total = (long) unit * n;
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        data.addCredits(total, "bank.academycraft.tx.shop_sell", item.getDescriptionId(), player.level().getGameTime());
        player.syncData(ModAttachments.CONTRACT_DATA);
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 0.9f);
        msg(player, "shop.academycraft.sold", ChatFormatting.GREEN, n, new ItemStack(item).getHoverName(), total);
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }

    // ---- delivery ----

    /** Horizontal distance to the nearest linked city terminal (overworld, within {@link #APP_RANGE}), else -1. */
    public static int distanceToLinkedCity(ServerPlayer player) {
        if (player.level().dimension() != Level.OVERWORLD) {
            return -1;
        }
        int best = -1;
        for (ContractData.LinkedCity c : player.getData(ModAttachments.CONTRACT_DATA).cities()) {
            double dx = c.x() - player.getX(), dz = c.z() - player.getZ();
            int d = (int) Math.sqrt(dx * dx + dz * dz);
            if (d <= APP_RANGE && (best < 0 || d < best)) {
                best = d;
            }
        }
        return best;
    }

    public static int deliveryFee(int distance) {
        return Math.min(40, 10 + distance / 32);
    }

    /** 10 s plus 1 s per 16 blocks from the city, at most a minute. */
    public static int deliveryDelay(int distance) {
        return Math.min(1200, 200 + distance / 16 * 20);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0 || !player.isAlive()
                || player.level().dimension() != Level.OVERWORLD) {
            return;
        }
        ShopData data = player.getData(ModAttachments.SHOP_DATA);
        if (data.orders().isEmpty()) {
            return;
        }
        long now = player.level().getGameTime();
        for (ShopData.Order o : java.util.List.copyOf(data.orders())) {
            boolean waiting = o.dispatchedAt() == 0 || now - o.dispatchedAt() > DRONE_TIMEOUT;
            if (o.due() <= now && waiting) {
                if (DeliveryDroneEntity.dispatch(player, o)) {
                    data.replace(new ShopData.Order(o.id(), o.stack(), o.due(), now));
                }
                break; // one drone at a time per tick
            }
        }
    }

    /** Called by the drone when it reaches its customer: hands the order over unless it was already delivered. */
    public static boolean deliver(ServerPlayer player, long orderId, Vec3 at) {
        ShopData data = player.getData(ModAttachments.SHOP_DATA);
        ShopData.Order o = data.find(orderId);
        if (o == null) {
            return false;
        }
        data.remove(orderId);
        player.syncData(ModAttachments.SHOP_DATA);
        ItemStack stack = o.stack().copy();
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            ItemEntity ie = new ItemEntity(player.level(), at.x, at.y, at.z, stack);
            ie.setTarget(player.getUUID());
            player.level().addFreshEntity(ie);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8f, 1f);
        msg(player, "shop.academycraft.delivered", ChatFormatting.AQUA, o.stack().getHoverName());
        return true;
    }

    // ---- vending kick ----

    public static void kick(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        Long last = LAST_KICK.get(player.getUUID());
        if (last != null && now - last < 10) {
            return;
        }
        LAST_KICK.put(player.getUUID(), now);
        if (!(level.getBlockEntity(pos) instanceof VendingMachineBlockEntity vm)) {
            return;
        }
        level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.25f, 1.6f);
        CityCrimes.report(player, CityCrimes.Crime.VANDALISM, pos, CityTuning.VANDALISM, null, true);
        if (vm.isJammed(now)) {
            return;
        }
        float roll = level.random.nextFloat();
        if (now - vm.lastFreeDrink() >= FREE_DRINK_COOLDOWN && roll < 0.25f) {
            vm.setLastFreeDrink(now);
            var drinks = ShopCatalog.vendingDrinks();
            ItemStack drink = drinks.get(level.random.nextInt(drinks.size())).stack().copy();
            var facing = level.getBlockState(pos).getValue(VendingMachineBlock.FACING);
            Vec3 out = Vec3.atBottomCenterOf(pos).add(facing.getStepX() * 0.7, 0.3, facing.getStepZ() * 0.7);
            ItemEntity ie = new ItemEntity(level, out.x, out.y, out.z, drink, facing.getStepX() * 0.1, 0.1, facing.getStepZ() * 0.1);
            level.addFreshEntity(ie);
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, 1.3f);
        } else if (roll > 0.9f) {
            vm.jam(now + JAM_TICKS);
            level.playSound(null, pos, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 0.8f, 0.6f);
            msg(player, "shop.academycraft.jammed_now", ChatFormatting.GRAY);
        }
    }
}
