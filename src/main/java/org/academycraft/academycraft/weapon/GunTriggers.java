package org.academycraft.academycraft.weapon;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ClientboundGunFiredPayload;

/**
 * Server side of the gun controls (user 2026-11-15: right-click aims, LEFT-click shoots; logic adapted from the Fate
 * addon's Calico off-hand trigger): the client reports when the attack key goes down / up while a gun is in the main
 * hand. Pressing fires once; an automatic gun keeps firing every {@link GunType#cooldown} ticks while held.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class GunTriggers {

    private static final Map<UUID, Boolean> DOWN = new ConcurrentHashMap<>();

    private GunTriggers() {
    }

    public static void trigger(ServerPlayer player, boolean down) {
        if (down) {
            DOWN.put(player.getUUID(), true);
            tryFire(player);
        } else {
            DOWN.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !DOWN.containsKey(player.getUUID())) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem gun) || !player.isAlive()) {
            DOWN.remove(player.getUUID());
            return;
        }
        if (gun.type().auto) {
            tryFire(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DOWN.remove(event.getEntity().getUUID());
    }

    private static void tryFire(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem gun) || player.getCooldowns().isOnCooldown(gun) || player.isSpectator()) {
            return;
        }
        boolean infinite = player.getAbilities().instabuild;
        boolean fired = gun.fire(player, stack, GunItem.aimPoint(player), infinite, gun.isAiming(player));
        player.getCooldowns().addCooldown(gun, fired ? gun.type().cooldown : 8);
        if (fired) {
            PacketDistributor.sendToPlayer(player, new ClientboundGunFiredPayload(gun.type().recoil()));
        } else {
            DOWN.remove(player.getUUID()); // dry: one click per press
        }
    }
}
