package org.academycraft.academycraft.ability.vanilla.meltdowner.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.block.ElectronWallBlock;
import org.academycraft.academycraft.sound.ModSounds;


/**
 * Meltdowner L5 -- Hard Electron Construct (user design: "creation, boost: produce an arm made of electron particles;
 * this arm works as a powerful multi-tool that grows with mastery; you can also produce a wall of particles on use, and
 * if used in the air a foothold under you"; user answers 2026-11-18: the BARE HAND counts as the right tool for any
 * block and as a weapon; the arm is PASSIVE -- formed while you're in ability mode, a normal arm otherwise).
 * <ul>
 *   <li>ARM (passive): while the skill is learned and ability mode is on (PresetData.isActivated) and you're not
 *   overloaded, {@link ModAttachments#CONSTRUCT_ARM} is on (synced; kept by the server every tick). Empty main hand:
 *   every block is mined as with the right tool -- harvest tier iron (exp < 0.3) -> diamond (< 0.7) -> netherite, speed
 *   {@link #toolSpeed} 6 -> 35 (netherite + Efficiency V at full mastery); hits deal +5 -> +12 damage at sword speed
 *   (own attribute modifiers: stack with potions, never saved).</li>
 *   <li>PRESS (the skill key): a WALL of electron blocks ({@link ElectronWallBlock}) rises 2 blocks in front of you,
 *   3 wide (5 from exp 0.5) x 3 high, for 10 -> 20 s -- or, if you're in the air, a 3 x 3 FOOTHOLD under your feet for
 *   5 -> 10 s. Only fills air / replaceable blocks. 120 -> 70 CP + 15 overload, cooldown 1 s.</li>
 * </ul>
 * Exp: wall 0.002, block mined with the arm 0.0003, hit 0.001.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class HardElectronConstructSkill extends Skill {

    private static final ResourceLocation DAMAGE_ID = Meltdowner.skillId("construct_arm_damage");
    private static final ResourceLocation SPEED_ID = Meltdowner.skillId("construct_arm_speed");
    private static final int WALL_COOLDOWN = 20;

    public HardElectronConstructSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    /** Mining speed of the arm, like a tool's (iron 6, diamond 8, netherite 9; + up to Efficiency V's 26). */
    public static float toolSpeed(float exp) {
        float base = exp < 0.3f ? 6f : exp < 0.7f ? 8f : 9f;
        return base + 26f * exp * exp;
    }

    /** Can the arm (at this mastery) harvest {@code state} properly? */
    public static boolean canHarvest(BlockState state, float exp) {
        if (exp < 0.3f) {
            return !state.is(BlockTags.INCORRECT_FOR_IRON_TOOL);
        }
        if (exp < 0.7f) {
            return !state.is(BlockTags.INCORRECT_FOR_DIAMOND_TOOL);
        }
        return !state.is(BlockTags.INCORRECT_FOR_NETHERITE_TOOL);
    }

    /** Arm out and main hand empty (both sides: the attachment is synced). */
    public static boolean armInUse(Player player) {
        return player.getData(ModAttachments.CONSTRUCT_ARM) && player.getMainHandItem().isEmpty();
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        float exp = data.getSkillExp(getId());
        if (!Meltdowner.ready(player, getId()) || !Meltdowner.consume(player, 15f, Mth.lerp(exp, 120f, 70f))) {
            return true;
        }
        buildWall(player, exp);
        data.addSkillExp(this, 0.002f);
        player.syncData(ModAttachments.ABILITY_DATA);
        Meltdowner.cooldown(player, getId(), WALL_COOLDOWN);
        return true;
    }

    /** A wall in front of you, or a foothold under you when airborne. */
    private static void buildWall(ServerPlayer player, float exp) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        int placed = 0;
        if (!player.onGround() && !player.isInWater()) {
            int life = Math.round(Mth.lerp(exp, 100f, 200f));
            BlockPos under = BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    placed += tryPlace(level, under.offset(dx, 0, dz), life);
                }
            }
            player.fallDistance = 0;
        } else {
            int life = Math.round(Mth.lerp(exp, 200f, 400f));
            Direction facing = player.getDirection();
            Direction side = facing.getClockWise();
            int half = exp >= 0.5f ? 2 : 1;
            BlockPos base = player.blockPosition().relative(facing, 2);
            for (int i = -half; i <= half; i++) {
                for (int j = 0; j < 3; j++) {
                    placed += tryPlace(level, base.relative(side, i).above(j), life);
                }
            }
        }
        if (placed > 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.4f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_BALLSHOOT.get(), SoundSource.PLAYERS, 0.5f, 1.6f);
        }
    }

    private static int tryPlace(ServerLevel level, BlockPos pos, int life) {
        BlockState st = level.getBlockState(pos);
        if (!st.canBeReplaced() || !st.getFluidState().isEmpty()) {
            return 0;
        }
        ElectronWallBlock.place(level, pos, life + level.random.nextInt(10));
        Meltdowner.motes(level, Vec3.atCenterOf(pos), 2, 0.3, 0.03);
        return 1;
    }

    /** Should the arm be out? Learned + ability mode on + not overloaded. */
    private static boolean shouldForm(ServerPlayer player) {
        return player.isAlive() && player.getData(ModAttachments.ABILITY_DATA).isSkillLearned(Meltdowner.HARD_CONSTRUCT)
                && player.getData(ModAttachments.PRESET_DATA).isActivated()
                && !player.getData(ModAttachments.CP_DATA).isOverloaded();
    }

    private static void setArm(ServerPlayer player, boolean on) {
        if (player.getData(ModAttachments.CONSTRUCT_ARM) == on) {
            return;
        }
        player.setData(ModAttachments.CONSTRUCT_ARM, on);
        player.syncData(ModAttachments.CONSTRUCT_ARM);
        if (!on) {
            clearModifiers(player);
        }
        if (player.level() instanceof ServerLevel server) {
            Meltdowner.motes(server, player.position().add(0, 1, 0), on ? 10 : 6, 0.4, 0.05);
            if (on) {
                server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.MD_SHIELD_STARTUP.get(),
                        SoundSource.PLAYERS, 0.35f, 1.5f);
            }
        }
    }

    private static void clearModifiers(ServerPlayer player) {
        AttributeInstance dmg = player.getAttribute(Attributes.ATTACK_DAMAGE);
        AttributeInstance spd = player.getAttribute(Attributes.ATTACK_SPEED);
        if (dmg != null) {
            dmg.removeModifier(DAMAGE_ID);
        }
        if (spd != null) {
            spd.removeModifier(SPEED_ID);
        }
    }

    // ---------------------------------------------------------------- events

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean on = shouldForm(player);
        setArm(player, on);
        if (!on) {
            return;
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Meltdowner.HARD_CONSTRUCT);
        // Weapon: own modifiers only while the hand is empty.
        AttributeInstance dmg = player.getAttribute(Attributes.ATTACK_DAMAGE);
        AttributeInstance spd = player.getAttribute(Attributes.ATTACK_SPEED);
        boolean bare = player.getMainHandItem().isEmpty();
        if (dmg != null && spd != null) {
            if (bare && !dmg.hasModifier(DAMAGE_ID)) {
                dmg.addTransientModifier(new AttributeModifier(DAMAGE_ID, Mth.lerp(exp, 5f, 12f), AttributeModifier.Operation.ADD_VALUE));
                spd.addTransientModifier(new AttributeModifier(SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE));
            } else if (!bare && dmg.hasModifier(DAMAGE_ID)) {
                clearModifiers(player);
            }
        }
        if (bare && player.tickCount % 4 == 0 && player.level() instanceof ServerLevel server) {
            Meltdowner.motes(server, handPos(player), 1, 0.12, 0.01);
        }
    }

    /** Roughly where the right hand is, for motes. */
    private static Vec3 handPos(Player player) {
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        return player.position().add(-Mth.cos(yaw) * 0.38, 0.75, -Mth.sin(yaw) * 0.38);
    }

    /** Mining speed of the bare hand (both sides). */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (!armInUse(player)) {
            return;
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Meltdowner.HARD_CONSTRUCT);
        event.setNewSpeed(event.getNewSpeed() * toolSpeed(exp));
    }

    /** "Right tool for any block" (both sides). */
    @SubscribeEvent
    public static void onHarvestCheck(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        if (!event.canHarvest() && armInUse(player)
                && canHarvest(event.getTargetBlock(), player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Meltdowner.HARD_CONSTRUCT))) {
            event.setCanHarvest(true);
        }
    }

    @SubscribeEvent
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && armInUse(player)) {
            grantExp(player, 0.0003f);
        }
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && armInUse(player)) {
            grantExp(player, 0.001f);
            if (player.level() instanceof ServerLevel server) {
                Meltdowner.motes(server, event.getTarget().getBoundingBox().getCenter(), 6, 0.2, 0.05);
            }
        }
    }

    private static void grantExp(ServerPlayer player, float amount) {
        Skill self = CategoryManager.INSTANCE.findSkill(Meltdowner.HARD_CONSTRUCT);
        if (self != null) {
            player.getData(ModAttachments.ABILITY_DATA).addSkillExp(self, amount);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            setArm(player, false);
        }
    }
}
