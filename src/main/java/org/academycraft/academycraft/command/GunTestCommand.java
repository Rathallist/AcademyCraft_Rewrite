package org.academycraft.academycraft.command;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.weapon.GunItem;
import org.academycraft.academycraft.weapon.WeaponItems;

/**
 * {@code /academycraft gun test} (op, dev): for each gun, a NoAI husk fires N shots in ONE tick at a NoAI iron golem
 * 4 blocks away; 15 ticks later logs the golem's health loss ({@code GUNTEST}). Proves the bullet damage type
 * loads, invulnerability frames are reset per hit (N shots all count), and the stun gun stops at half a heart
 * (its golem starts at 3 HP).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class GunTestCommand {

    private record Pending(String name, IronGolem target, Mob shooter, float before, long checkAt, String expect) {
    }

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final List<net.minecraft.world.entity.LivingEntity> TURRETS = new ArrayList<>();

    private GunTestCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("academycraft").requires(s -> s.hasPermission(2))
                .then(Commands.literal("gun").then(Commands.literal("test").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    Vec3 base = ctx.getSource().getPosition().add(0, 0, 8);
                    Object[][] tests = {
                            {"pistol", WeaponItems.PISTOL.get(), 3, 100f, "-18 (3 x 6)"},
                            {"assault_rifle", WeaponItems.ASSAULT_RIFLE.get(), 5, 100f, "-25 (5 x 5)"},
                            {"shotgun", WeaponItems.SHOTGUN.get(), 1, 100f, "up to -20 (8 pellets x 2.5, spread)"},
                            {"stun_gun", WeaponItems.STUN_GUN.get(), 3, 3f, "3 -> 1 (never below half a heart)"}};
                    for (int k = 0; k < tests.length; k++) {
                        Vec3 tp = base.add(k * 6, 0, 0);
                        IronGolem golem = EntityType.IRON_GOLEM.create(level);
                        Husk husk = EntityType.HUSK.create(level);
                        if (golem == null || husk == null) {
                            return 0;
                        }
                        golem.moveTo(tp.x, tp.y, tp.z + 4, 180f, 0f);
                        golem.setNoAi(true);
                        golem.setHealth((Float) tests[k][3]);
                        husk.moveTo(tp.x, tp.y, tp.z, 0f, 0f);
                        husk.setNoAi(true);
                        husk.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack((GunItem) tests[k][1]));
                        level.addFreshEntity(golem);
                        level.addFreshEntity(husk);
                        float before = golem.getHealth();
                        for (int n = 0; n < (Integer) tests[k][2]; n++) {
                            GunItem.fireAt(husk, golem);
                        }
                        PENDING.add(new Pending((String) tests[k][0], golem, husk, before, level.getGameTime() + 15, (String) tests[k][4]));
                    }
                    // Security Gunner (2026-11-15): real rifle rounds, and robots never hit robots (a turret in the line of fire).
                    {
                        Vec3 tp = base.add(tests.length * 6, 0, 0);
                        IronGolem golem = EntityType.IRON_GOLEM.create(level);
                        var gunner = org.academycraft.academycraft.entity.ModEntityTypes.SECURITY_GUNNER.get().create(level);
                        var turret = org.academycraft.academycraft.entity.ModEntityTypes.SENTRY_TURRET.get().create(level);
                        golem.moveTo(tp.x, tp.y, tp.z + 4, 180f, 0f);
                        golem.setNoAi(true);
                        gunner.moveTo(tp.x, tp.y, tp.z, 0f, 0f);
                        gunner.setNoAi(true);
                        turret.moveTo(tp.x, tp.y, tp.z + 2, 0f, 0f);
                        turret.setNoAi(true);
                        level.addFreshEntity(golem);
                        level.addFreshEntity(gunner);
                        level.addFreshEntity(turret);
                        gunner.tick(); // equips the rifle (tickCount % 20 == 1)
                        gunner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(WeaponItems.ASSAULT_RIFLE.get()));
                        float turretBefore = turret.getHealth();
                        for (int n = 0; n < 3; n++) {
                            gunner.performRangedAttack(golem, 1f);
                        }
                        PENDING.add(new Pending("security_gunner (turret in the way: " + turretBefore + " hp)", golem, gunner, golem.getHealth(),
                                level.getGameTime() + 15, "-15 (3 x 5); turret untouched"));
                        TURRETS.add(turret);
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("Gun test fired; results in 15 ticks (log GUNTEST)"), false);
                    return 1;
                }))));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        long now = event.getServer().overworld().getGameTime();
        PENDING.removeIf(p -> {
            if (now < p.checkAt()) {
                return false;
            }
            String msg = "GUNTEST " + p.name() + ": " + p.before() + " -> " + p.target().getHealth() + " (alive=" + p.target().isAlive()
                    + ", expected " + p.expect() + ")";
            LogUtils.getLogger().info(msg);
            event.getServer().getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
            p.target().discard();
            p.shooter().discard();
            for (var t : TURRETS) {
                String tm = "GUNTEST turret in the line of fire: health " + t.getHealth() + " / " + t.getMaxHealth() + " (expected full)";
                LogUtils.getLogger().info(tm);
                t.discard();
            }
            TURRETS.clear();
            return true;
        });
    }
}
