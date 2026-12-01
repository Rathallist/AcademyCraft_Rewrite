package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.entity.MdMineEntity;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Meltdowner L4 -- Electron Field (user design: "defence: summon static electron bombs in a wide zone around you";
 * answer 2026-11-18: FLOATING MINES; art + values from the original's {@code ElectronMissile}).
 * <ul>
 *   <li>HOLD (at least {@link #MIN_CHARGE} -> {@link #MIN_CHARGE_MASTERED} ticks; electron motes swirl around you),
 *   RELEASE: {@link #count} 6 -> 12 mines ({@link MdMineEntity}) appear scattered in a radius of 6 -> 12 blocks around you,
 *   hovering 1..2 blocks above the ground. Count and radius scale 60 % -> 100 % with charge, full at
 *   {@link #FULL_CHARGE} ticks (full-charge cue; user 2026-11-18).</li>
 *   <li>Each mine lives 20 -> 40 s and bursts when a hostile comes within 2 -> 3 blocks: 10 -> 18 electron damage
 *   (the original Electron Missile's) to every hostile within 3 blocks.</li>
 *   <li>Casting again replaces your previous field.</li>
 * </ul>
 * Costs: 400 -> 300 CP and 200 overload (the original's 200 "kept" overload) at release; cooldown 700 -> 400 ticks
 * (original); exp +0.003 per field, +0.001 per burst.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class ElectronFieldSkill extends Skill {

    public static final int MIN_CHARGE = 10, MIN_CHARGE_MASTERED = 5, FULL_CHARGE = 30;

    private static final Map<UUID, List<MdMineEntity>> FIELDS = new ConcurrentHashMap<>();

    public ElectronFieldSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static int count(float exp) {
        return Math.round(Mth.lerp(exp, 6f, 12f));
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        CpData cp = player.getData(ModAttachments.CP_DATA);
        if (!Meltdowner.ready(player, getId()) || cp.isOverloaded() || !cp.canConsume(Mth.lerp(data.getSkillExp(getId()), 400f, 300f))) {
            return false;
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_SIMPLE_CHARGE.get(),
                SoundSource.PLAYERS, 0.6f, 0.8f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks == FULL_CHARGE) {
            Meltdowner.fullChargeCue(player);
        }
        if (player.level() instanceof ServerLevel server) {
            double a = elapsedTicks * 0.6;
            for (int i = 0; i < 3; i++) {
                double t = a + i * Mth.TWO_PI / 3;
                server.sendParticles(org.academycraft.academycraft.particle.ModParticles.MD.get(),
                        player.getX() + Math.cos(t) * 1.2, player.getY() + 1.0, player.getZ() + Math.sin(t) * 1.2, 0, 0, 0.5, 0, 0.04);
            }
        }
        return elapsedTicks < 100;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (!(player.level() instanceof ServerLevel server)) {
            return;
        }
        float exp = data.getSkillExp(getId());
        int min = Math.round(Mth.lerp(exp, MIN_CHARGE, MIN_CHARGE_MASTERED));
        if (elapsedTicks < min || !Meltdowner.consume(player, 200f, Mth.lerp(exp, 400f, 300f))) {
            return;
        }
        clear(player.getUUID());
        float charge = 0.6f + 0.4f * Math.min(1f, elapsedTicks / (float) FULL_CHARGE);
        double radius = Mth.lerp(exp, 6f, 12f) * charge;
        int life = Math.round(Mth.lerp(exp, 400f, 800f));
        double trigger = Mth.lerp(exp, 2f, 3f);
        float damage = Mth.lerp(exp, 10f, 18f);
        List<MdMineEntity> mines = new ArrayList<>();
        int wanted = Math.max(1, Math.round(count(exp) * charge));
        for (int attempt = 0; attempt < wanted * 4 && mines.size() < wanted; attempt++) {
            Vec3 pos = spot(server, player, radius);
            if (pos != null) {
                mines.add(MdMineEntity.place(player, pos, life, trigger, damage));
                Meltdowner.motes(server, pos.add(0, 0.25, 0), 4, 0.1, 0.03);
            }
        }
        FIELDS.put(player.getUUID(), mines);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_BALLSHOOT.get(), SoundSource.PLAYERS, 0.8f, 0.7f);

        data.addSkillExp(this, 0.003f);
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.round(Mth.lerp(exp, 700f, 400f)));
    }

    /** A random free spot within {@code radius}, hovering 1..2 blocks over the ground (null if none found). */
    private static Vec3 spot(ServerLevel level, ServerPlayer player, double radius) {
        double r = Math.sqrt(player.getRandom().nextDouble()) * radius;
        double a = player.getRandom().nextDouble() * Mth.TWO_PI;
        Vec3 top = player.position().add(Math.cos(a) * r, 3, Math.sin(a) * r);
        BlockHitResult down = level.clip(new ClipContext(top, top.subtract(0, 9, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, player));
        if (down.getType() == HitResult.Type.MISS) {
            return null;
        }
        Vec3 p = down.getLocation().add(0, 1.0 + player.getRandom().nextDouble(), 0);
        BlockPos bp = BlockPos.containing(p);
        if (!level.getBlockState(bp).getCollisionShape(level, bp).isEmpty()) {
            return null;
        }
        // Must be reachable from the caster (no mines inside a sealed room behind a wall).
        return Meltdowner.clipBlocks(level, player.getEyePosition(), p, player).distanceToSqr(p) < 0.25 ? p : null;
    }

    /** A mine burst: exp for its owner. */
    public static void onBurst(ServerPlayer player) {
        Skill self = CategoryManager.INSTANCE.findSkill(Meltdowner.ELECTRON_FIELD);
        if (self != null) {
            player.getData(ModAttachments.ABILITY_DATA).addSkillExp(self, 0.001f);
        }
    }

    private static void clear(UUID id) {
        List<MdMineEntity> old = FIELDS.remove(id);
        if (old != null) {
            old.forEach(MdMineEntity::discard);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity().getUUID());
    }
}
