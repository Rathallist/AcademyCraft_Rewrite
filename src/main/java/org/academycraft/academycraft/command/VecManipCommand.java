package org.academycraft.academycraft.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.vanilla.VanillaCategories;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VectorKind;

/**
 * Vector Manipulation dev commands (op):
 * <ul>
 *   <li>{@code /academycraft vector get <player>} -- analysis per kind + cost factor.</li>
 *   <li>{@code /academycraft vector set <player> <kind|all> <0..1>} / {@code clear <player>}.</li>
 *   <li>{@code /academycraft vector test} -- headless self-test (log VECTEST): damage-kind classifier table, cost factor
 *   at 0 / half / full analysis, codec round trip, tree node spacing.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecManipCommand {

    private VecManipCommand() {
    }

    private static void log(CommandSourceStack src, String s) {
        LogUtils.getLogger().info(s);
        src.sendSuccess(() -> Component.literal(s), false);
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("academycraft").requires(s -> s.hasPermission(2))
                .then(Commands.literal("vector")
                        .then(Commands.literal("get").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                            VecManipData d = VecManip.data(p);
                            StringBuilder sb = new StringBuilder("Vector analysis of " + p.getName().getString() + ":");
                            for (VectorKind k : VectorKind.values()) {
                                sb.append(' ').append(k.name().toLowerCase(Locale.ROOT)).append('=').append(Math.round(d.progress(k) * 100)).append('%');
                            }
                            sb.append(" | cost x").append(String.format(Locale.ROOT, "%.2f", VecManip.costFactor(p)))
                                    .append(" deviation=").append(d.deviation()).append(" tactile=").append(d.tactile());
                            log(ctx.getSource(), sb.toString());
                            return 1;
                        })))
                        .then(Commands.literal("set").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("kind", StringArgumentType.word())
                                        .then(Commands.argument("value", FloatArgumentType.floatArg(0, 1)).executes(ctx -> {
                                            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                                            String k = StringArgumentType.getString(ctx, "kind").toUpperCase(Locale.ROOT);
                                            float v = FloatArgumentType.getFloat(ctx, "value");
                                            VecManipData d = VecManip.data(p);
                                            if (k.equals("ALL")) {
                                                for (VectorKind kind : VectorKind.values()) {
                                                    d.set(kind, v);
                                                }
                                            } else {
                                                try {
                                                    d.set(VectorKind.valueOf(k), v);
                                                } catch (IllegalArgumentException e) {
                                                    log(ctx.getSource(), "unknown kind " + k + " (melee projectile bullet explosion fire fall electric magic all)");
                                                    return 0;
                                                }
                                            }
                                            p.syncData(ModAttachments.VECMANIP_DATA);
                                            log(ctx.getSource(), "set " + k + " = " + v + " for " + p.getName().getString());
                                            return 1;
                                        })))))
                        .then(Commands.literal("clear").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                            VecManip.data(p).clear();
                            p.syncData(ModAttachments.VECMANIP_DATA);
                            log(ctx.getSource(), "cleared vector analysis of " + p.getName().getString());
                            return 1;
                        })))
                        .then(Commands.literal("test").executes(ctx -> test(ctx.getSource())))));
    }

    private static int test(CommandSourceStack src) {
        ServerLevel level = src.getServer().overworld();
        DamageSources ds = level.damageSources();
        // Classifier table: source -> expected kind.
        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        var bullet = org.academycraft.academycraft.entity.ModEntityTypes.BULLET.get().create(level);
        var bolt = org.academycraft.academycraft.entity.ModEntityTypes.ENERGY_BOLT.get().create(level);
        var swordsman = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        swordsman.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        var drowned = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        drowned.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TRIDENT));
        var arrow = net.minecraft.world.entity.EntityType.ARROW.create(level);
        var fireball = net.minecraft.world.entity.EntityType.SMALL_FIREBALL.create(level);
        var snowball = net.minecraft.world.entity.EntityType.SNOWBALL.create(level);
        Object[][] table = {
                {"unarmed mob", ds.mobAttack(zombie), VectorKind.BLUNT},
                {"sword mob", ds.mobAttack(swordsman), VectorKind.SLASH},
                {"trident melee", ds.mobAttack(drowned), VectorKind.PIERCE},
                {"arrow", ds.arrow(arrow, null), VectorKind.PROJECTILE},
                {"snowball/egg", ds.thrown(snowball, null), VectorKind.PROJECTILE},
                {"blaze fireball", ds.fireball(fireball, null), VectorKind.FIRE},
                {"bullet", ModDamageTypes.source(ModDamageTypes.BULLET, bullet, null), VectorKind.PROJECTILE},
                {"taser (electric, bullet entity)", ModDamageTypes.source(ModDamageTypes.ELECTRIC, bullet, null), VectorKind.ELECTRIC},
                {"energy bolt", ds.mobProjectile(bolt, zombie), VectorKind.PROJECTILE},
                {"lightning", ds.lightningBolt(), VectorKind.ELECTRIC},
                {"explosion", ds.explosion(null, null), VectorKind.EXPLOSION},
                {"fire", ds.inFire(), VectorKind.FIRE},
                {"burning", ds.onFire(), VectorKind.FIRE},
                {"lava", ds.lava(), VectorKind.HEAT},
                {"magma floor", ds.hotFloor(), VectorKind.HEAT},
                {"sonic boom", ds.sonicBoom(zombie), VectorKind.SOUND},
                {"freezing", ds.freeze(), null},
                {"fall", ds.fall(), VectorKind.FALL},
                {"magic", ds.magic(), VectorKind.MAGIC},
                {"magnetic (thrown block)", ModDamageTypes.source(ModDamageTypes.MAGNETIC, zombie, null), VectorKind.PROJECTILE},
                {"void (bypass)", ds.fellOutOfWorld(), null},
                {"/kill", ds.genericKill(), null},
                {"starve", ds.starve(), null},
                {"drown", ds.drown(), null},
                {"blood flow", ModDamageTypes.source(ModDamageTypes.BLOOD_FLOW, zombie, zombie), VectorKind.BLUNT},
                {"vector impact", ModDamageTypes.source(ModDamageTypes.VECTOR_IMPACT, zombie, zombie), VectorKind.BLUNT}};
        int bad = 0;
        for (Object[] row : table) {
            VectorKind got = VectorKind.of((DamageSource) row[1]);
            if (got != row[2]) {
                bad++;
                log(src, "VECTEST classifier MISMATCH " + row[0] + ": got " + got + " expected " + row[2]);
            }
        }
        log(src, "VECTEST classifier: " + (table.length - bad) + "/" + table.length + " correct");
        // Cost factor + codec, on a scratch data object.
        VecManipData d = new VecManipData();
        float f0 = 1f - VecManip.MAX_DISCOUNT * d.overall();
        for (VectorKind k : VectorKind.values()) {
            d.set(k, 0.5f);
        }
        float fHalf = 1f - VecManip.MAX_DISCOUNT * d.overall();
        for (VectorKind k : VectorKind.values()) {
            d.set(k, 1f);
        }
        float fFull = 1f - VecManip.MAX_DISCOUNT * d.overall();
        log(src, String.format(Locale.ROOT, "VECTEST cost factor: none %.2f, half %.2f, full %.2f (expected 1.00 0.75 0.50)", f0, fHalf, fFull));
        d.set(VectorKind.FIRE, 0.3f);
        d.setDeviation(true);
        d.setRedirection(true);
        var tag = VecManipData.CODEC.encodeStart(NbtOps.INSTANCE, d).getOrThrow();
        VecManipData back = VecManipData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        log(src, "VECTEST codec: fire=" + back.progress(VectorKind.FIRE) + " blunt=" + back.progress(VectorKind.BLUNT)
                + " deviation=" + back.deviation() + " tactile=" + back.tactile() + " redirection=" + back.redirection()
                + " (expected 0.3 1.0 true false true)");
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        VecManipData.STREAM_CODEC.encode(buf, d);
        VecManipData netData = VecManipData.STREAM_CODEC.decode(buf);
        log(src, "VECTEST stream codec: fire=" + netData.progress(VectorKind.FIRE) + " deviation=" + netData.deviation()
                + " redirection=" + netData.redirection() + " (expected 0.3 true true)");
        net.minecraft.nbt.CompoundTag old = new net.minecraft.nbt.CompoundTag();
        net.minecraft.nbt.CompoundTag oldMap = new net.minecraft.nbt.CompoundTag();
        oldMap.putFloat("MELEE", 0.6f);
        oldMap.putFloat("BULLET", 0.4f);
        old.put("analysis", oldMap);
        VecManipData migrated = VecManipData.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        log(src, "VECTEST old save: blunt=" + migrated.progress(VectorKind.BLUNT) + " projectile=" + migrated.progress(VectorKind.PROJECTILE)
                + " redirection=" + migrated.redirection() + " (expected 0.6 0.4 false)");
        // Tree spacing: every pair of nodes at least a widget apart.
        List<Skill> skills = new ArrayList<>(VanillaCategories.VECMANIP.getSkills());
        double minD = Double.MAX_VALUE;
        String pair = "";
        for (int i = 0; i < skills.size(); i++) {
            for (int j = i + 1; j < skills.size(); j++) {
                double dx = skills.get(i).getGuiX() - skills.get(j).getGuiX(), dy = skills.get(i).getGuiY() - skills.get(j).getGuiY();
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist < minD) {
                    minD = dist;
                    pair = skills.get(i).getId().getPath() + "/" + skills.get(j).getId().getPath();
                }
            }
        }
        log(src, String.format(Locale.ROOT, "VECTEST tree: %d skills, closest pair %s at %.1f px (widget 24; want > 26)", skills.size(), pair, minD));
        // L4 data: blood flow ignores armour + protection; bloodless tag resolves (incl. the nested robots tag).
        DamageSource blood = ModDamageTypes.source(ModDamageTypes.BLOOD_FLOW, zombie, zombie);
        var bloodless = org.academycraft.academycraft.ability.vanilla.vecmanip.skill.BloodFlowSkill.BLOODLESS;
        log(src, "VECTEST L4: blood bypasses_armor=" + blood.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)
                + " bypasses_enchantments=" + blood.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ENCHANTMENTS)
                + " impact bypasses_armor=" + ModDamageTypes.source(ModDamageTypes.VECTOR_IMPACT, zombie, zombie).is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)
                + " | bloodless skeleton=" + net.minecraft.world.entity.EntityType.SKELETON.is(bloodless)
                + " security_bot=" + org.academycraft.academycraft.entity.ModEntityTypes.SECURITY_BOT.get().is(bloodless)
                + " zombie=" + net.minecraft.world.entity.EntityType.ZOMBIE.is(bloodless)
                + " iron_golem=" + net.minecraft.world.entity.EntityType.IRON_GOLEM.is(bloodless)
                + " (expected true true false | true true false true)");
        // L5: build a supercomputer high in the sky (5 racks, 1 cooler -> 4 working), power it, tick it.
        {
            net.minecraft.core.BlockPos c = level.getSharedSpawnPos().atY(300);
            level.setBlock(c, org.academycraft.academycraft.block.ModBlocks.SUPERCOMPUTER_CORE.get().defaultBlockState(), 3);
            for (int i = 1; i <= 5; i++) {
                level.setBlock(c.east(i), org.academycraft.academycraft.block.ModBlocks.SERVER_RACK.get().defaultBlockState(), 3);
            }
            level.setBlock(c.west(), org.academycraft.academycraft.block.ModBlocks.COOLING_UNIT.get().defaultBlockState(), 3);
            var be = org.academycraft.academycraft.block.entity.SupercomputerBlockEntity.at(level, c);
            String r1 = "no BE";
            String r2 = "";
            if (be != null) {
                be.receiveEnergy(5000);
                for (int t = 0; t < 25; t++) {
                    org.academycraft.academycraft.block.entity.SupercomputerBlockEntity.tick(level, c, level.getBlockState(c), be);
                }
                var gp = net.minecraft.core.GlobalPos.of(level.dimension(), c);
                r1 = "racks=" + be.getRacks() + " coolers=" + be.getCoolers() + " working=" + be.getWorking() + " online=" + be.isOnline()
                        + " registry=" + org.academycraft.academycraft.block.entity.SupercomputerBlockEntity.workingRacks(gp)
                        + " litState=" + level.getBlockState(c).getValue(org.academycraft.academycraft.block.SupercomputerCoreBlock.ONLINE);
                level.setBlock(c.west(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                for (int t = 0; t < 25; t++) {
                    org.academycraft.academycraft.block.entity.SupercomputerBlockEntity.tick(level, c, level.getBlockState(c), be);
                }
                r2 = " | no cooler: working=" + be.getWorking() + " online=" + be.isOnline()
                        + " registry=" + org.academycraft.academycraft.block.entity.SupercomputerBlockEntity.workingRacks(gp);
            }
            for (int i = -1; i <= 5; i++) {
                level.setBlock(c.east(i), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            log(src, "VECTEST L5 supercomputer: " + r1 + r2 + " (expected 5 1 4 true 4 true | 0 false -1)");
            var rm = src.getServer().getRecipeManager();
            StringBuilder rec = new StringBuilder();
            for (String n : new String[]{"supercomputer_core", "server_rack", "cooling_unit", "vector_choker"}) {
                rec.append(n).append('=').append(rm.byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("academycraft", n)).isPresent()).append(' ');
            }
            log(src, "VECTEST L5 link math: range(0)=" + org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.range(0)
                    + " range(10)=" + org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.range(10)
                    + " bonus(10)=" + org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.cpBonusFor(10)
                    + " bonus(60)=" + org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.cpBonusFor(60)
                    + " (expected 64 224 0.4 2.0) | recipes " + rec);
        }
        {
            var aff = new org.academycraft.academycraft.contract.AffiliationData();
            aff.setAptitude(VanillaCategories.VECMANIP.getId());
            var t = org.academycraft.academycraft.contract.AffiliationData.CODEC.encodeStart(NbtOps.INSTANCE, aff).getOrThrow();
            var affBack = org.academycraft.academycraft.contract.AffiliationData.CODEC.parse(NbtOps.INSTANCE, t).getOrThrow();
            var affOld = org.academycraft.academycraft.contract.AffiliationData.CODEC.parse(NbtOps.INSTANCE, new net.minecraft.nbt.CompoundTag()).getOrThrow();
            log(src, "VECTEST aptitude: saved=" + affBack.aptitude() + " oldSave=" + affOld.aptitude()
                    + " pool=" + org.academycraft.academycraft.contract.ProgramService.developable().stream().map(c -> c.getId().getPath()).toList()
                    + " (expected academycraft:vecmanip null [electromaster, vecmanip])");
        }
        zombie.discard();
        swordsman.discard();
        drowned.discard();
        bullet.discard();
        bolt.discard();
        return 1;
    }
}
