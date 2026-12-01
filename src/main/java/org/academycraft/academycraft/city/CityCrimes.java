package org.academycraft.academycraft.city;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.effect.ModMobEffects;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.entity.robot.CityRobotEntity;
import org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity;
import org.academycraft.academycraft.entity.robot.CleaningRobotEntity;

/**
 * Phase 3 crime system (user design 2026-11-14). Every crime goes through {@link #report}: it only counts inside
 * a working city ({@link CityZones}), never for creative/spectator players, and only when WITNESSED -- a live,
 * not-Data-Wiped {@link CitySecurityRobotEntity} within {@link CityTuning#WITNESS_RANGE} with line of sight to
 * the culprit (a robot being attacked is its own witness), or a security camera with it in its view cone. Witnessed crimes add global bad reputation, which sets
 * the player's {@link AlertCode}.
 * <p>
 * Sources: hand-breaking city blocks (blocks players placed are exempt, see {@link PlayerPlacedBlocks}); ability
 * block removal (Railgun, Magnetic Manipulation, iron sand -- called from those skills); taking items out of a
 * city chest; hurting/killing city robots (incl. Data Wipe); damaging esper abilities used on non-hostile targets;
 * killing citizens ({@link #CITIZENS}, empty until Phase 4 NPCs).
 * <p>
 * Known gaps: explosions (TNT), hoppers draining chests, double chests, abilities using vanilla damage types
 * other than the Magnet Slug. Witnesses must see the ACTOR (the player, or the clone that did it).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class CityCrimes {

    /** Citizens whose killing is a crime (Phase 4 NPCs go here). */
    public static final TagKey<EntityType<?>> CITIZENS =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "city_citizens"));

    /** City infrastructure: breaking it costs {@link CityTuning#BREAK_MACHINE} instead of a plain block's 1. */
    public static final TagKey<net.minecraft.world.level.block.Block> CITY_MACHINES =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "city_machines"));

    /** Items whose theft is a MAJOR crime (Phase 6 weapons go here). */
    public static final TagKey<net.minecraft.world.item.Item> DANGEROUS_ITEMS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "dangerous_items"));

    public enum Crime {
        BREAK_BLOCK, ABILITY_DESTRUCTION, LOOT_CHEST, ATTACK_ROBOT, KILL_ROBOT, ABILITY_USE, KILL_CITIZEN, ATTACK_CITIZEN, FORCE_GATE, VANDALISM,
        /** Phase 6b: hurting a Judgment member on duty / wearing the armband without being one. */
        ASSAULT_OFFICER, IMPERSONATION,
        /** Taking over a city camera with the Camera Hacking Tool (user 2026-12-01), if another camera / guard sees it. */
        HACK_CAMERA;

        public String langKey() {
            return "city.academycraft.crime." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** (player, crime) -> last counted game tick, for {@link CityTuning#REPEAT_COOLDOWN}. */
    private static final Map<UUID, Map<Crime, Long>> LAST = new HashMap<>();
    /** Open city-chest sessions: player -> (chest pos, item count at open). */
    private static final Map<UUID, ChestSession> CHESTS = new HashMap<>();

    private record ChestSession(BlockPos pos, Map<net.minecraft.world.item.Item, Integer> counts, int dangerous) {
    }

    private CityCrimes() {
    }

    // =====================================================================================================
    // Core
    // =====================================================================================================

    /**
     * Records a crime by {@code culprit} at {@code pos} if it happened in a working city and was witnessed.
     * {@code victim} (may be null) is a security robot that can witness its own assault.
     * @return true if it counted
     */
    public static boolean report(Player culprit, Crime crime, BlockPos pos, int severity, LivingEntity victim, boolean cooldown) {
        return report(culprit, culprit, crime, pos, severity, victim, cooldown);
    }

    /**
     * @param actor the entity that physically committed it (the player, or their clone) -- witnesses must see IT
     */
    public static boolean report(Player culprit, Entity actor, Crime crime, BlockPos pos, int severity, LivingEntity victim, boolean cooldown) {
        if (!(culprit instanceof ServerPlayer player) || player.isCreative() || player.isSpectator() || severity <= 0) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        if (!CityZones.inWorkingCity(level, pos)) {
            return false;
        }
        // Judgment authority (Phase 6b, user: "cameras don't report"): an officer on duty breaking blocks / using
        // abilities isn't filmed by cameras -- guards and enforcers still see it, and breaking city machines never
        // counts as on-duty work.
        boolean camerasLookAway = (crime == Crime.ABILITY_DESTRUCTION || crime == Crime.ABILITY_USE
                || crime == Crime.BREAK_BLOCK && severity < CityTuning.BREAK_MACHINE)
                && org.academycraft.academycraft.armor.ArmorPerks.onDuty(player);
        if (cooldown) {
            Long last = LAST.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).get(crime);
            if (last != null && level.getGameTime() - last < CityTuning.REPEAT_COOLDOWN) {
                return false;
            }
        }
        // Dark Side GROUP (infiltration): cameras miss their theft / block breaking / gate forcing.
        camerasLookAway |= org.academycraft.academycraft.contract.DarkSideService.camerasMiss(player, crime);
        if (!witnessed(actor instanceof LivingEntity le ? le : player, victim, !camerasLookAway)) {
            return false;
        }
        if (cooldown) {
            LAST.get(player.getUUID()).put(crime, level.getGameTime());
        }
        if (crime == Crime.KILL_CITIZEN || (crime == Crime.KILL_ROBOT && severity >= CityTuning.KILL_SECURITY_ROBOT)) {
            player.getData(ModAttachments.CITY_REPUTATION).markMajorCrime();
        }
        addBadReputation(player, severity, Component.translatable(crime.langKey()));
        return true;
    }

    /** @param actor who did it (player or clone): a guard must be in range of / see the actor */
    public static boolean witnessed(LivingEntity actor, LivingEntity victim) {
        return witnessed(actor, victim, true);
    }

    public static boolean witnessed(LivingEntity actor, LivingEntity victim, boolean cameras) {
        if (victim instanceof CitySecurityRobotEntity guard && isWitness(guard, actor, false)) {
            return true;
        }
        if (victim instanceof org.academycraft.academycraft.entity.npc.CityNpcEntity npc && npc.isAlive()) {
            return true; // an assaulted citizen reports it themselves
        }
        if (victim instanceof Player officer && officer.isAlive() && org.academycraft.academycraft.armor.ArmorPerks.onDuty(officer)) {
            return true; // a Judgment officer on duty reports their own assault
        }
        for (org.academycraft.academycraft.entity.npc.EnforcerEntity e : actor.level().getEntitiesOfClass(
                org.academycraft.academycraft.entity.npc.EnforcerEntity.class, actor.getBoundingBox().inflate(CityTuning.WITNESS_RANGE))) {
            if (e != victim && e.isAlive() && e.hasLineOfSight(actor)) {
                return true; // Judgment / Anti-Skill witnesses
            }
        }
        for (org.academycraft.academycraft.entity.robot.SecurityCameraEntity camera : !cameras ? java.util.List.<org.academycraft.academycraft.entity.robot.SecurityCameraEntity>of() : actor.level().getEntitiesOfClass(
                org.academycraft.academycraft.entity.robot.SecurityCameraEntity.class, actor.getBoundingBox().inflate(CityTuning.CAMERA_RANGE))) {
            if (camera != victim && !camera.isPersonal() && camera.canSee(actor)) { // personal cameras never report
                return true;
            }
        }
        for (CitySecurityRobotEntity guard : actor.level().getEntitiesOfClass(CitySecurityRobotEntity.class,
                actor.getBoundingBox().inflate(CityTuning.WITNESS_RANGE))) {
            if (isWitness(guard, actor, true)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWitness(CitySecurityRobotEntity guard, LivingEntity player, boolean needSight) {
        return guard.isAlive() && !guard.hasEffect(ModMobEffects.DATA_WIPED)
                && guard.distanceToSqr(player) <= CityTuning.WITNESS_RANGE * CityTuning.WITNESS_RANGE
                && (!needSight || guard.hasLineOfSight(player));
    }

    /** Adds bad reputation, syncs it, tells the player (action bar) and announces code changes. */
    public static void addBadReputation(ServerPlayer player, int amount, Component reason) {
        CityReputation rep = player.getData(ModAttachments.CITY_REPUTATION);
        AlertCode before = AlertCode.effective(player);
        rep.setBad(rep.bad() + amount);
        player.syncData(ModAttachments.CITY_REPUTATION);
        player.displayClientMessage(Component.translatable("city.academycraft.crime_witnessed", reason, amount)
                .withStyle(net.minecraft.ChatFormatting.RED), true);
        announceIfChanged(player, before, AlertCode.effective(player));
    }

    public static void announceIfChanged(ServerPlayer player, AlertCode before, AlertCode after) {
        if (before != after) {
            player.sendSystemMessage(Component.translatable("city.academycraft.code_changed",
                    Component.translatable(after.langKey()).withStyle(after.chatColor, net.minecraft.ChatFormatting.BOLD),
                    Component.translatable(after.langKey() + ".desc")));
            if (after.atLeast(AlertCode.ORANGE)) {
                player.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), net.minecraft.sounds.SoundSource.HOSTILE, 1f, 0.6f);
            }
        }
    }

    public static AlertCode codeOf(Player player) {
        return AlertCode.effective(player);
    }

    /** Who is responsible for an entity's action: players, a clone's owner, a projectile's shooter. */
    public static Player culprit(Entity e) {
        for (int depth = 0; e != null && depth < 4; depth++) {
            if (e instanceof Player p) {
                return p;
            }
            if (e instanceof CloneEntity clone) {
                return clone.getOwner();
            }
            if (e instanceof Projectile projectile) {
                e = projectile.getOwner();
                continue;
            }
            return null;
        }
        return null;
    }

    // ---- ability hooks (called from skills that remove blocks directly) ----

    /** One crime per ability cast that removed city blocks; severity = blocks removed, capped. */
    public static void reportAbilityBlocks(Player player, Collection<BlockPos> removed) {
        if (!(player instanceof ServerPlayer sp) || removed.isEmpty()) {
            return;
        }
        PlayerPlacedBlocks placed = PlayerPlacedBlocks.get(sp.serverLevel());
        int count = 0;
        BlockPos any = null;
        for (BlockPos pos : removed) {
            if (placed.isPlayerPlaced(pos)) {
                placed.remove(pos);
            } else if (CityZones.inWorkingCity(sp.serverLevel(), pos)) {
                count++;
                any = pos;
            }
        }
        if (any != null) {
            report(player, Crime.ABILITY_DESTRUCTION, any, Math.min(count, CityTuning.ABILITY_BLOCKS_MAX), null, false);
        }
    }

    public static void reportAbilityBlock(Player player, BlockPos pos) {
        reportAbilityBlocks(player, java.util.List.of(pos.immutable()));
    }

    // =====================================================================================================
    // Event sources
    // =====================================================================================================

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getLevel() instanceof ServerLevel level
                && CityZones.inWorkingCity(level, event.getPos())) {
            PlayerPlacedBlocks.get(level).add(event.getPos());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        PlayerPlacedBlocks placed = PlayerPlacedBlocks.get(level);
        if (placed.isPlayerPlaced(pos)) {
            placed.remove(pos);
            return;
        }
        BlockState state = event.getState();
        // Weeds/flowers/instant-break junk isn't vandalism.
        if (state.canBeReplaced() || state.getDestroySpeed(level, pos) == 0) {
            return;
        }
        // Breaking a city chest spills its loot: that's theft, not mere vandalism.
        if (level.getBlockEntity(pos) instanceof Container container && hasLoot(container)) {
            report(event.getPlayer(), Crime.LOOT_CHEST, pos, CityTuning.LOOT_CHEST, null, false);
            return;
        }
        report(event.getPlayer(), Crime.BREAK_BLOCK, pos,
                state.is(CITY_MACHINES) ? CityTuning.BREAK_MACHINE : CityTuning.BREAK_BLOCK, null, false);
    }

    @SubscribeEvent
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getContainer() instanceof ChestMenu menu)
                || !(menu.getContainer() instanceof BlockEntity be)) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        if (!PlayerPlacedBlocks.get(player.serverLevel()).isPlayerPlaced(pos) && CityZones.inWorkingCity(player.serverLevel(), pos)) {
            CHESTS.put(player.getUUID(), new ChestSession(pos, counts(menu.getContainer()), dangerousCount(menu.getContainer())));
        }
    }

    @SubscribeEvent
    public static void onContainerClose(PlayerContainerEvent.Close event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ChestSession session = CHESTS.remove(player.getUUID());
        if (session != null && event.getContainer() instanceof ChestMenu menu && tookAny(session.counts(), counts(menu.getContainer()))) {
            boolean counted = report(player, Crime.LOOT_CHEST, session.pos(), CityTuning.LOOT_CHEST, null, false);
            // Per stack (a poison and a healing potion are the same item): fewer dangerous items left = one was taken.
            boolean dangerous = dangerousCount(menu.getContainer()) < session.dangerous();
            if (counted && dangerous) {
                player.getData(ModAttachments.CITY_REPUTATION).markMajorCrime(); // stealing dangerous items is MAJOR
                player.syncData(ModAttachments.CITY_REPUTATION);
            }
        }
    }

    /** Per-item counts (so swapping junk in for the loot still reads as taking the loot). */
    /** Dangerous items in a container: the #academycraft:dangerous_items tag or ShopCatalog.isDangerous. */
    private static int dangerousCount(Container container) {
        int n = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty() && (s.is(DANGEROUS_ITEMS) || org.academycraft.academycraft.contract.ShopCatalog.isDangerous(s))) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static Map<net.minecraft.world.item.Item, Integer> counts(Container container) {
        Map<net.minecraft.world.item.Item, Integer> m = new HashMap<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty()) {
                m.merge(s.getItem(), s.getCount(), Integer::sum);
            }
        }
        return m;
    }

    private static boolean tookAny(Map<net.minecraft.world.item.Item, Integer> before, Map<net.minecraft.world.item.Item, Integer> after) {
        for (var e : before.entrySet()) {
            if (after.getOrDefault(e.getKey(), 0) < e.getValue()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasLoot(Container container) {
        if (container instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity r && r.getLootTable() != null) {
            return true; // never-opened city chest: its loot table hasn't rolled yet
        }
        return !container.isEmpty();
    }

    /** Ability damage on non-hostile targets in a city (city robots are handled as assault instead). */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || victim instanceof CityRobotEntity || victim instanceof Enemy
                || victim instanceof org.academycraft.academycraft.entity.npc.CityNpcEntity) { // NPCs: assault instead
            return;
        }
        DamageSource src = event.getSource();
        boolean ability = src.is(ModDamageTypes.ELECTRIC) || src.is(ModDamageTypes.MAGNETIC) || src.is(ModDamageTypes.MENTAL)
                || src.is(ModDamageTypes.BLOOD_FLOW) || src.is(ModDamageTypes.VECTOR_IMPACT) || src.is(ModDamageTypes.ELECTRON)
                || src.is(ModDamageTypes.TELEPORT) || src.is(ModDamageTypes.SPACE_FOLD)
                || src.getDirectEntity() instanceof org.academycraft.academycraft.entity.MagnetSlugEntity;
        if (!ability) {
            return;
        }
        Player culprit = culprit(src.getEntity());
        if (culprit != null && culprit != victim) {
            report(culprit, src.getEntity(), Crime.ABILITY_USE, victim.blockPosition(), CityTuning.ABILITY_USE, null, true);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        Player culprit = culprit(event.getSource().getEntity());
        if (culprit == null) {
            return;
        }
        if (victim instanceof org.academycraft.academycraft.entity.robot.SecurityCameraEntity cam && cam.isPersonal()) {
            return; // someone's own camera: not city property
        }
        if (victim instanceof CityRobotEntity) {
            int sev = victim instanceof org.academycraft.academycraft.entity.robot.SecurityCameraEntity ? CityTuning.KILL_CAMERA
                    : victim instanceof CleaningRobotEntity ? CityTuning.KILL_CLEANING_ROBOT : CityTuning.KILL_SECURITY_ROBOT;
            // A destroyed robot can't report its own destruction: only other guards count here.
            report(culprit, event.getSource().getEntity(), Crime.KILL_ROBOT, victim.blockPosition(), sev, null, false);
        } else if (victim.getType().is(CITIZENS)) {
            report(culprit, event.getSource().getEntity(), Crime.KILL_CITIZEN, victim.blockPosition(), CityTuning.KILL_CITIZEN, null, false);
        }
    }

    /** Called by {@link CityRobotEntity#hurt} / Data Wipe: assaulting a city robot. */
    public static void reportRobotAssault(Entity attacker, CityRobotEntity robot) {
        if (robot instanceof org.academycraft.academycraft.entity.robot.SecurityCameraEntity cam && cam.isPersonal()) {
            return; // someone's own camera: not city property
        }
        Player culprit = culprit(attacker);
        if (culprit != null) {
            report(culprit, attacker, Crime.ATTACK_ROBOT, robot.blockPosition(), CityTuning.ATTACK_ROBOT, robot, true);
        }
    }

    /** Called by {@code CityNpcEntity#hurt}: assaulting a citizen (the victim witnesses it). */
    public static void reportCitizenAssault(Entity attacker, LivingEntity npc) {
        Player culprit = culprit(attacker);
        if (culprit != null) {
            report(culprit, attacker, Crime.ATTACK_CITIZEN, npc.blockPosition(), CityTuning.ATTACK_CITIZEN, npc, true);
        }
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
        CHESTS.remove(event.getEntity().getUUID());
    }
}
