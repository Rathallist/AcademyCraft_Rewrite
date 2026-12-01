package org.academycraft.academycraft.contract;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Paid Shop app orders waiting for (or riding on) a delivery drone. The order lives HERE until the drone hands it
 * over (the drone is only presentation): a drone that unloads, or a player who logs out / changes dimension, just
 * gets the order re-dispatched later. Persisted and kept on death; the client only gets the count (app display).
 */
public final class ShopData {

    /** {@code dispatchedAt} = game time a drone left with it (0 = waiting). */
    public record Order(long id, ItemStack stack, long due, long dispatchedAt) {
        static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("id").forGetter(Order::id),
                ItemStack.CODEC.fieldOf("stack").forGetter(Order::stack),
                Codec.LONG.fieldOf("due").forGetter(Order::due),
                Codec.LONG.optionalFieldOf("dispatched", 0L).forGetter(Order::dispatchedAt)
        ).apply(i, Order::new));
    }

    public static final Codec<ShopData> CODEC = Order.CODEC.listOf().xmap(l -> {
        ShopData d = new ShopData();
        d.orders.addAll(l);
        return d;
    }, d -> d.orders);

    public static final StreamCodec<ByteBuf, ShopData> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(n -> {
        ShopData d = new ShopData();
        d.clientCount = n;
        return d;
    }, d -> d.orders.size());

    private final List<Order> orders = new ArrayList<>();
    private int clientCount;

    public List<Order> orders() {
        return orders;
    }

    /** Orders on the way (client side: the synced count). */
    public int pending() {
        return Math.max(orders.size(), clientCount);
    }

    public void add(Order o) {
        orders.add(o);
    }

    public Order find(long id) {
        for (Order o : orders) {
            if (o.id() == id) {
                return o;
            }
        }
        return null;
    }

    public void replace(Order o) {
        for (int k = 0; k < orders.size(); k++) {
            if (orders.get(k).id() == o.id()) {
                orders.set(k, o);
                return;
            }
        }
    }

    public boolean remove(long id) {
        return orders.removeIf(o -> o.id() == id);
    }
}
