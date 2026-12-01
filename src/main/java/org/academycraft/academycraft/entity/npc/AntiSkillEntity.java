package org.academycraft.academycraft.entity.npc;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Anti-Skill: armed teachers serving as Academy City's police (navy tactical gear, visor helmet). Guards the
 * Endymion tower and forms the Code Red reinforcement waves (replacing the hostile semi-ruin drones, which also
 * attacked uninvolved players). Tougher than Judgment; non-lethal like all enforcers for now.
 */
public class AntiSkillEntity extends EnforcerEntity {

    private static final String[] SKINS = {"anti_skill_0"};

    /** Spawned by a Code Red wave: may despawn (residents never do) so waves don't pile up. */
    private boolean pursuer;

    public AntiSkillEntity(EntityType<? extends AntiSkillEntity> type, Level level) {
        super(type, level);
    }

    /** Phase 6: Anti-Skill carry a stun gun (non-lethal taser bolts) and fire it from range; melee up close. */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new StunGunGoal());
    }

    @Override
    public void tick() {
        super.tick();
        // Weapon: stun gun, or an assault rifle when enforcement against the target is LETHAL (debt + Orange+,
        // AlertCode.lethal; user 2026-11-15). Never dropped.
        if (!level().isClientSide && tickCount % 20 == 0) {
            boolean lethal = getTarget() instanceof net.minecraft.world.entity.player.Player p
                    && org.academycraft.academycraft.city.AlertCode.antiSkillLethal(p);
            net.minecraft.world.item.Item want = lethal ? org.academycraft.academycraft.weapon.WeaponItems.ASSAULT_RIFLE.get()
                    : org.academycraft.academycraft.weapon.WeaponItems.STUN_GUN.get();
            if (!getMainHandItem().is(want)) {
                setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(want));
                setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0f); // no free police guns
            }
        }
        // Phase 6b: Anti-Skill wear their riot gear (also re-equips officers spawned before it existed). Never dropped.
        if (!level().isClientSide && tickCount % 20 == 1 && getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
            Object[][] gear = {
                    {net.minecraft.world.entity.EquipmentSlot.HEAD, org.academycraft.academycraft.armor.ArmorItems.RIOT_HELMET.get()},
                    {net.minecraft.world.entity.EquipmentSlot.CHEST, org.academycraft.academycraft.armor.ArmorItems.RIOT_VEST.get()},
                    {net.minecraft.world.entity.EquipmentSlot.LEGS, org.academycraft.academycraft.armor.ArmorItems.RIOT_LEGGINGS.get()},
                    {net.minecraft.world.entity.EquipmentSlot.FEET, org.academycraft.academycraft.armor.ArmorItems.RIOT_BOOTS.get()}};
            for (Object[] g : gear) {
                var slot = (net.minecraft.world.entity.EquipmentSlot) g[0];
                setItemSlot(slot, new net.minecraft.world.item.ItemStack((net.minecraft.world.item.Item) g[1]));
                setDropChance(slot, 0f);
            }
        }
    }

    /** Fires the stun gun at the target between 3 and 16 blocks with line of sight; doesn't claim movement/look. */
    /** Lethal mode: one rifle round every this many ticks (a short burst cadence, slower than a player). */
    public static final int RIFLE_COOLDOWN = 8;

    private final class StunGunGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private int cooldown;

        @Override
        public boolean canUse() {
            var t = getTarget();
            return t != null && t.isAlive() && getMainHandItem().getItem() instanceof org.academycraft.academycraft.weapon.GunItem;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            var t = getTarget();
            if (t == null || --cooldown > 0) {
                return;
            }
            double d = distanceTo(t);
            boolean rifle = getMainHandItem().getItem() instanceof org.academycraft.academycraft.weapon.GunItem g
                    && g.type() == org.academycraft.academycraft.weapon.GunType.ASSAULT_RIFLE;
            if (d >= 3 && d <= (rifle ? 24 : 16) && getSensing().hasLineOfSight(t)) {
                getLookControl().setLookAt(t, 30f, 30f);
                org.academycraft.academycraft.weapon.GunItem.fireAt(AntiSkillEntity.this, t);
                swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                cooldown = rifle ? RIFLE_COOLDOWN : 30;
            }
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4);
    }

    @Override
    protected String[] skins() {
        return SKINS;
    }

    public void makePursuer(Player target) {
        pursuer = true;
        respondTo(target);
    }

    public boolean isPursuer() {
        return pursuer;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return pursuer;
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Pursuer", pursuer);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        pursuer = tag.getBoolean("Pursuer");
    }
}
