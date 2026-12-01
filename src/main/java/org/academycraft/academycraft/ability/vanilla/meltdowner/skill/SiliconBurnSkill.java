package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.entity.MdRayEntity;
import org.academycraft.academycraft.entity.SilbarnEntity;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Meltdowner L3 -- Silicon Burn (user design: "use silicon tools to fire in multiple directions in a large zone";
 * user answer 2026-11-18: the original Silicon Barn, but LAUNCHED BY THE SKILL instead of thrown by hand). Port of the
 * original's {@code RayBarrage}.
 * <ul>
 *   <li>HOLD: if you carry a Silicon Barn, one is used up and launched ahead of you ({@link SilbarnEntity}: brakes and
 *   hangs about 5 blocks out, then drops).</li>
 *   <li>RELEASE (after {@link #MIN_CHARGE} -> {@link #MIN_CHARGE_MASTERED} ticks): the ray AIMS ITSELF at the barn
 *   wherever it is (user 2026-11-18), it SHATTERS into a barrage of {@link #BARRAGE_RAYS} rays sweeping a wide cone
 *   onward along you -> barn (+-{@link #CONE_YAW} deg, 20 + 10 x exp blocks from the barn): every creature in it, in
 *   sight of the barn, takes 10 -> 18 (original).</li>
 *   <li>No barn (none carried, or it already broke on a wall / is out of sight): ONE plain beam at the crosshair,
 *   25 -> 60 damage (original) -- "can only fire in one direction if not using tools".</li>
 * </ul>
 * Original costs at release: 450 -> 380 CP, 300 -> 140 overload; cooldown 100 -> 40 ticks; exp +0.005.
 */
public final class SiliconBurnSkill extends Skill {

    public static final int MIN_CHARGE = 10, MIN_CHARGE_MASTERED = 6, AUTO_FIRE = 80, BARRAGE_RAYS = 26;
    public static final double REACH = 25, PLAIN_RANGE = 20, CONE_YAW = 40, CONE_PITCH = 22;

    private static final Map<UUID, SilbarnEntity> BARNS = new ConcurrentHashMap<>();

    public SiliconBurnSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static float cpCost(float exp) {
        return Mth.lerp(exp, 450f, 380f);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        CpData cp = player.getData(ModAttachments.CP_DATA);
        if (!Meltdowner.ready(player, getId()) || cp.isOverloaded() || !cp.canConsume(cpCost(data.getSkillExp(getId())))) {
            return false;
        }
        BARNS.remove(player.getUUID());
        if (takeBarn(player)) {
            BARNS.put(player.getUUID(), SilbarnEntity.launch(player));
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EGG_THROW,
                    SoundSource.PLAYERS, 0.5f, 0.4f / (player.getRandom().nextFloat() * 0.4f + 0.8f));
        } else {
            player.displayClientMessage(Component.translatable("md.academycraft.no_silbarn").withStyle(ChatFormatting.GRAY), true);
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_SIMPLE_CHARGE.get(),
                SoundSource.PLAYERS, 0.5f, 1.0f);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks % 3 == 0 && player.level() instanceof ServerLevel server) {
            Vec3 hand = player.getEyePosition().add(player.getLookAngle().scale(0.8)).subtract(0, 0.3, 0);
            Meltdowner.motes(server, hand, 1, 0.1, 0.01);
        }
        return elapsedTicks < AUTO_FIRE;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        SilbarnEntity barn = BARNS.remove(player.getUUID());
        if (!(player.level() instanceof ServerLevel server)) {
            return;
        }
        float exp = data.getSkillExp(getId());
        int min = Math.round(Mth.lerp(exp, MIN_CHARGE, MIN_CHARGE_MASTERED));
        if (elapsedTicks < min || !Meltdowner.consume(player, Mth.lerp(exp, 300f, 140f), cpCost(exp))) {
            return; // a launched barn flies on and breaks by itself
        }
        Vec3 eye = player.getEyePosition();
        // The ray homes onto the barn on its own: any barn still flying (not broken, not absurdly far) is hit.
        boolean barrage = barn != null && !barn.isRemoved() && barn.distanceTo(player) <= REACH;
        int hits = barrage ? barrage(server, player, barn, exp) : plain(server, player, exp);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_RAY_SMALL.get(), SoundSource.PLAYERS, 0.9f, 1.0f);

        data.addSkillExp(this, 0.005f + 0.001f * Math.min(hits, 5));
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), Math.round(Mth.lerp(exp, 100f, 40f)));
    }

    /** The barn shatters into a ray barrage over a wide cone ahead; returns how many creatures were hit. */
    private static int barrage(ServerLevel server, ServerPlayer player, SilbarnEntity barn, float exp) {
        Vec3 eye = player.getEyePosition();
        Vec3 at = barn.position().add(0, 0.2, 0);
        MdRayEntity.spawn(server, player, eye, at.subtract(eye), (float) eye.distanceTo(at), MdRayEntity.Style.SMALL);
        barn.shatter(true);

        double range = 20 + 10 * exp;
        float damage = Mth.lerp(exp, 10f, 18f);
        // The barrage carries on in the direction the ray travelled (you -> barn).
        Vec3 onward = at.subtract(eye).lengthSqr() > 1.0E-4 ? at.subtract(eye).normalize() : player.getLookAngle();
        float yaw = (float) -Math.toDegrees(Math.atan2(onward.x, onward.z));
        float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(onward.y, -1, 1)));
        // Everything in the zone: rays aimed at each victim first...
        List<LivingEntity> victims = Meltdowner.inCone(server, player, at, onward, range, CONE_YAW, 64);
        int hits = 0;
        for (LivingEntity e : victims) {
            if (!inZone(at, e.position().add(0, e.getBbHeight() / 2, 0), yaw, pitch)) {
                continue;
            }
            Vec3 c = e.position().add(0, e.getBbHeight() / 2, 0);
            MdRayEntity.spawn(server, player, at, c.subtract(at), (float) at.distanceTo(c), MdRayEntity.Style.SMALL);
            if (Meltdowner.volleyHit(player, e, damage)) {
                hits++;
            }
            Meltdowner.motes(server, c, 4, 0.2, 0.04);
        }
        // ...then the rest of the barrage sprayed at random across the zone (the original: 25..30 sub-rays).
        for (int i = hits; i < BARRAGE_RAYS; i++) {
            float ry = yaw + (float) ((server.random.nextDouble() * 2 - 1) * CONE_YAW);
            float rp = Mth.clamp(pitch + (float) ((server.random.nextDouble() * 2 - 1) * CONE_PITCH), -89f, 89f);
            Vec3 dir = Vec3.directionFromRotation(rp, ry);
            Vec3 end = Meltdowner.clipBlocks(server, at, at.add(dir.scale(range * (0.6 + 0.4 * server.random.nextDouble()))), player);
            MdRayEntity.spawn(server, player, at, dir, (float) at.distanceTo(end), MdRayEntity.Style.SMALL);
        }
        Meltdowner.motes(server, at, 20, 0.4, 0.08);
        return hits;
    }

    /** Within the barrage's yaw / pitch window seen from {@code from}. */
    private static boolean inZone(Vec3 from, Vec3 point, float yaw, float pitch) {
        Vec3 d = point.subtract(from);
        double ey = -Math.toDegrees(Math.atan2(d.x, d.z));
        double ep = -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        return Math.abs(Mth.wrapDegrees(ey - yaw)) <= CONE_YAW && Math.abs(ep - pitch) <= CONE_PITCH + 10;
    }

    /** No tool: a single beam at the crosshair (the original's un-scattered ray). */
    private static int plain(ServerLevel server, ServerPlayer player, float exp) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = Meltdowner.clipBlocks(server, eye, eye.add(player.getLookAngle().scale(PLAIN_RANGE)), player);
        LivingEntity hit = Meltdowner.firstLiving(server, player, eye, end, 0.3);
        if (hit != null) {
            end = hit.getBoundingBox().clip(eye, end).orElse(hit.position().add(0, hit.getBbHeight() / 2, 0));
            Meltdowner.attack(player, hit, Mth.lerp(exp, 25f, 60f));
        }
        MdRayEntity.spawn(server, player, eye, player.getLookAngle(), (float) eye.distanceTo(end), MdRayEntity.Style.MEDIUM);
        Meltdowner.motes(server, end, 8, 0.25, 0.05);
        return hit != null ? 1 : 0;
    }

    /** Uses up one Silicon Barn from the inventory (creative: free). */
    private static boolean takeBarn(ServerPlayer player) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(ModItems.SILBARN.get())) {
                st.shrink(1);
                return true;
            }
        }
        return false;
    }
}
