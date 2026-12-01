package org.academycraft.academycraft.ability.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.ModAttachments;

/**
 * Per-player CP (Concentration Point) and Overload resource pools that gate skill activation.
 * Mirrors {@code cn.academy.datapart.CPData}
 * (reference/AcademyCraft-original/src/main/java/cn/academy/datapart/CPData.java), minus the
 * original's {@code addMaxCP}/{@code addMaxOverload} mastery-growth accumulators and
 * {@code CalcEvent}-driven passive-skill multipliers -- no skill in this port grants either yet, so
 * those are a documented scope cut rather than dead-weight fields: each level's {@link #maxCp}/
 * {@link #maxOverload} ceiling here is always exactly {@link #INIT_CP}/{@link #INIT_OVERLOAD} for
 * the player's current level, never raised by usage like the original's accumulators do. Also skips
 * the original's "interference" concept entirely (no interferer skills ported yet).
 * <p>
 * {@code activated} is deliberately NOT here -- it stays on {@link PresetData}, where this port
 * already keeps it (see that field's own class doc for why activation lives there instead of
 * bundled with the resource pool like the original does).
 * <p>
 * Attached to {@link net.minecraft.world.entity.player.Player} via
 * {@link org.academycraft.academycraft.ability.ModAttachments#CP_DATA}. Server-authoritative:
 * regenerated/decayed once per tick by {@link #tick}, called from {@code Academycraft.onPlayerTick}
 * (same call site as {@code ChannelTracker.tick}), and fully refilled on sleep (mirrors the
 * original's {@code CPData.Events.playerWakeup}).
 */
public final class CpData {

    // Indexed by AbilityData level (0 = no category yet, 1-5 = develop-system levels; see
    // AbilityData.MAX_LEVEL). NOT the original's init_cp/init_overload numbers -- those were tuned
    // against the original's own flat 9-skill tree, and this port's Electromaster rework moved
    // skills to different levels (e.g. electric_sense from the original's level 3 down to level 2)
    // without touching the original's per-skill costs, which broke the original's own "your level's
    // pool covers your level's skill" balance. Recalculated instead (2026-08-14, real user
    // direction: "max cp and overload should be h[igher] as the player gain[s] level, at least
    // enough to use one time the skill of his level") directly from every skill's own worst-case
    // (across its 0-1 exp range) UPFRONT/ATOMIC cost -- i.e. the cost that's paid-or-refused in one
    // shot (onChannelStart's overload, an instant activate()'s overload+cp, WeatherChangeSkill's
    // final CP burst), not a channeled skill's graceful per-tick drain, which just shortens the
    // channel early rather than blocking it outright:
    //   L1 arc_gen:                        overload<=18,  cp<=70
    //   L2 thunder_bolt/electric_sense:     overload<=200, cp<=1500  (electric_sense is the max of the two)
    //   L2 magnetic_manipulation (launch):  overload<=200, cp<=120  (Magnetism path, see below)
    //   L3 thunder_clap (upfront only):     overload<=390, cp: no atomic min (per-tick drain), ~2500 covers a full max-length hold
    //   L4 weather_change:                  overload<=480, cp<=2600
    //   L4 magnet_cannon (full charge):     overload<=380, cp<=90   (Magnetism path)
    //   L4 iron_sand_manipulation (start):  overload<=60 + per-burst drain (30/burst, graceful -- a
    //                                        long hold vs. a crowd overloads by design, ~20 bursts)
    //   L5 railgun:                         overload<=900, cp<=180  (Magnetism path, see below)
    //   L5 iron_sand_sword_army (summon):   overload<=300, cp<=120 + per-tick drain while active
    //   L5 tempest (upfront only):          overload<=480, cp: no atomic min (per-tick drain, both CP
    //                                        and overload -- deliberately heavy enough to self-overload
    //                                        mid-channel most of the time at low skill exp)
    // Each level's pool below clears its own row with headroom (roughly 25-70%, proportionally
    // larger at the small end where flat margin matters more than percentage) and keeps growing
    // level-over-level, same shape as the original's own increasing curve -- with ONE deliberate
    // exception, also real user direction (2026-08-14): Magnetism-path skills (railgun today, more
    // later) manipulate physical ammo/tools rather than the caster's own concentration, so they cost
    // less CP and MORE overload than a comparable skill from another path, and are allowed to exceed
    // the overload pool and lock the caster out from a single use -- explicitly called out as a
    // level-5-only allowance, which is why L5's overload pool (700) sits BELOW what a naive
    // "just keep growing" curve would predict from L4's 620, instead of clearing railgun's 650-900
    // cost the way L1-L4 clear their own skill's cost. Hardcoded rather than exposed through
    // Config.java: the port has no HOCON-array-equivalent config layer yet and building one buys
    // nothing until a second consumer of it exists.
    private static final float[] INIT_CP = {120f, 120f, 2000f, 2600f, 3200f, 4200f};
    private static final float[] INIT_OVERLOAD = {30f, 30f, 280f, 500f, 620f, 700f};

    // Ticks of quiet before regen/decay resumes after a consume() -- reset on every successful
    // spend, matching the original's untilRecover/untilOverloadRecover cooldown windows.
    private static final int CP_RECOVER_COOLDOWN = 15;
    private static final int OVERLOAD_RECOVER_COOLDOWN = 32;

    // Server ticks between syncData() calls while dirty -- avoids resyncing this attachment every
    // single tick during sustained regen/decay. Simpler than the original CPData.tick's own
    // activated/dirty 4-term interval formula: this port has no interference/numeric-readout
    // concept driving that formula's finer cases, just a flat throttle.
    private static final int SYNC_INTERVAL = 4;

    private float curCp;
    private float maxCp = INIT_CP[0];
    private float curOverload;
    private float maxOverload = INIT_OVERLOAD[0];
    private boolean overloadFine = true;
    private int untilRecover;
    private int untilOverloadRecover;

    private transient boolean dirty;
    private transient int tickCounter;

    // Radio Noise awakened network (CloneNetwork.capacityBonus): flat extra pool on top of the level's
    // base maxCp/maxOverload. Kept SEPARATE from the base on purpose: tick() refills everything when
    // the base changes (level-up), and a clone dying must not count as that. Recomputed every
    // BONUS_REFRESH ticks, never persisted (the client gets base + bonus folded into one max).
    private static final int BONUS_REFRESH = 20;
    private transient float cpBonus;
    private transient float overloadBonus;
    private transient boolean bonusRefreshDue = true;

    public CpData() {
        this.curCp = maxCp;
    }

    private CpData(float curCp, float maxCp, float curOverload, float maxOverload,
                    boolean overloadFine, int untilRecover, int untilOverloadRecover) {
        this.curCp = curCp;
        this.maxCp = maxCp;
        this.curOverload = curOverload;
        this.maxOverload = maxOverload;
        this.overloadFine = overloadFine;
        this.untilRecover = untilRecover;
        this.untilOverloadRecover = untilOverloadRecover;
    }

    public static final Codec<CpData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.FLOAT.fieldOf("cur_cp").forGetter(d -> d.curCp),
            Codec.FLOAT.fieldOf("max_cp").forGetter(d -> d.maxCp),
            Codec.FLOAT.fieldOf("cur_overload").forGetter(d -> d.curOverload),
            Codec.FLOAT.fieldOf("max_overload").forGetter(d -> d.maxOverload),
            Codec.BOOL.fieldOf("overload_fine").forGetter(d -> d.overloadFine),
            Codec.INT.fieldOf("until_recover").forGetter(d -> d.untilRecover),
            Codec.INT.fieldOf("until_overload_recover").forGetter(d -> d.untilOverloadRecover)
    ).apply(instance, CpData::new));

    // Only 5 fields, not all 7 -- StreamCodec.composite tops out at Function6/6 fields, and the two
    // recover-cooldown counters are pure server-tick bookkeeping the client never reads (it never
    // calls tick() or consume()), so they're left out and reconstructed as 0 on the client's copy.
    public static final StreamCodec<RegistryFriendlyByteBuf, CpData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, d -> d.curCp,
            ByteBufCodecs.FLOAT, CpData::getMaxCp,
            ByteBufCodecs.FLOAT, d -> d.curOverload,
            ByteBufCodecs.FLOAT, CpData::getMaxOverload,
            ByteBufCodecs.BOOL, d -> d.overloadFine,
            (curCp, maxCp, curOverload, maxOverload, overloadFine) ->
                    new CpData(curCp, maxCp, curOverload, maxOverload, overloadFine, 0, 0)
    );

    public float getCp() {
        return curCp;
    }

    /** Effective max: the level's base plus any Radio Noise network bonus. */
    public float getMaxCp() {
        return maxCp + cpBonus;
    }

    /** The level's base max only -- what a possession snapshot must store (see PossessionManager). */
    public float getBaseMaxCp() {
        return maxCp;
    }

    public float getBaseMaxOverload() {
        return maxOverload;
    }

    public float getOverload() {
        return curOverload;
    }

    public float getMaxOverload() {
        return maxOverload + overloadBonus;
    }

    /**
     * {@code true} once overload has hit its cap and hasn't yet decayed all the way back down to 0
     * -- mirrors the original's {@code CPData.isOverloaded()}. While true, skill activation is
     * refused entirely (see the dispatch check in {@code PayloadHandler}).
     */
    public boolean isOverloaded() {
        return !overloadFine;
    }

    /** Pure pre-check, no side effect -- mirrors the original's {@code AbilityContext.canConsumeCP}. */
    public boolean canConsume(float cp) {
        return curCp >= cp;
    }

    /**
     * Spends {@code cp} from the pool and adds {@code overload} to the overload gauge, atomically:
     * if there isn't enough CP, nothing is deducted from either pool and this returns {@code false}.
     * Mirrors the original's {@code AbilityContext.consume(overload, cp)} -- the same argument order
     * (overload first, cp second) is kept deliberately so lerp values copied straight from original
     * skill call sites don't need reordering, which avoids the argument-swap bug found in the
     * original's own {@code LightShield.java} (line 153 swaps the two).
     * <p>
     * Creative-mode players always succeed at zero cost to either pool, matching the original's
     * {@code performInternal} creative bypass.
     */
    public boolean consume(ServerPlayer player, float overload, float cp) {
        if (player.isCreative()) {
            return true;
        }
        if (!canConsume(cp)) {
            return false;
        }
        curCp = Math.max(0, curCp - cp);
        untilRecover = CP_RECOVER_COOLDOWN;
        addOverload(player, overload);
        dirty = true;
        return true;
    }

    /** {@link #consume} for Magnetism-path skills: implants may lower their overload (Field Coil Arms). */
    public boolean consumeMagnetism(ServerPlayer player, float overload, float cp) {
        return consume(player, overload * org.academycraft.academycraft.implant.ImplantEffects.magnetismOverloadFactor(player), cp);
    }

    private void addOverload(ServerPlayer player, float amount) {
        if (amount <= 0) {
            return;
        }
        float max = getMaxOverload();
        float raw = curOverload + amount;
        untilOverloadRecover = OVERLOAD_RECOVER_COOLDOWN;
        if (raw >= max) {
            // Awakened Radio Noise network: clones die one by one to soak the overflow.
            raw = org.academycraft.academycraft.ability.clone.CloneNetwork.absorbOverload(player, raw, max);
            if (raw < max) {
                bonusRefreshDue = true; // A clone died -> the capacity bonus shrinks.
            }
        }
        curOverload = Math.min(max, raw);
        if (curOverload >= max) {
            overloadFine = false;
        }
    }

    /** Re-derive the transient capacity bonus on the next tick (a bonus source changed). */
    public void requestBonusRefresh() {
        bonusRefreshDue = true;
    }

    private void refreshBonus(ServerPlayer player) {
        bonusRefreshDue = false;
        float factor = org.academycraft.academycraft.ability.clone.CloneNetwork.capacityBonus(player);
        float newCp = maxCp * (factor + org.academycraft.academycraft.implant.ImplantEffects.cpBonus(player)
                + org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.cpBonus(player));
        // Brain Modding's overload tolerance stacks additively with the clone network's capacity bonus.
        float newOverload = maxOverload * (factor
                + org.academycraft.academycraft.ability.vanilla.electromaster.skill.BrainModdingTracker.overloadBonus(player)
                + org.academycraft.academycraft.implant.ImplantEffects.overloadBonus(player));
        if (newCp != cpBonus || newOverload != overloadBonus) {
            cpBonus = newCp;
            overloadBonus = newOverload;
            curCp = Math.min(curCp, getMaxCp());
            curOverload = Math.min(curOverload, getMaxOverload());
            dirty = true;
        }
    }

    /**
     * Regenerates CP, decays overload, and re-derives {@link #maxCp}/{@link #maxOverload} from the
     * player's current {@code AbilityData} level. That last part is a self-heal, run every tick
     * instead of hooked to specific level-up/category-assign/death events like the original's
     * {@code CPData.Events} -- one code path instead of four. On a level/category change (or a
     * freshly-attached default instance after death, since this attachment isn't copied on death) it
     * refills CP to the new max and zeroes overload, same as the original's {@code recalcMaxValue}.
     */
    public void tick(ServerPlayer player) {
        AbilityData aData = player.getData(ModAttachments.ABILITY_DATA);
        if (!aData.hasCategory()) {
            return;
        }

        // While controlling a Radio Noise clone, the pools are the clone's level's (see PossessionManager).
        int level = org.academycraft.academycraft.ability.clone.PossessionManager.effectiveLevel(player, aData.getLevel());
        boolean clone = org.academycraft.academycraft.ability.clone.PossessionManager.isPossessing(player);
        float newMaxCp = clone ? cloneMaxCp(level) : INIT_CP[level];
        float newMaxOverload = clone ? cloneMaxOverload(level) : INIT_OVERLOAD[level];
        if (maxCp != newMaxCp || maxOverload != newMaxOverload) {
            maxCp = newMaxCp;
            maxOverload = newMaxOverload;
            curCp = maxCp;
            curOverload = 0;
            overloadFine = true;
            dirty = true;
        }
        if (bonusRefreshDue || player.tickCount % BONUS_REFRESH == 0) {
            refreshBonus(player);
        }
        float effMaxCp = getMaxCp();
        float effMaxOverload = getMaxOverload();

        if (untilRecover > 0) {
            untilRecover--;
        } else if (curCp < effMaxCp) {
            // Radio Noise network: each linked clone adds "computing power" (see CloneNetwork).
            float raw = 0.0003f * effMaxCp * lerp(1f, 2f, curCp / effMaxCp)
                    * org.academycraft.academycraft.ability.clone.CloneNetwork.regenMultiplier(player)
                    * org.academycraft.academycraft.implant.ImplantEffects.cpRegenMultiplier(player)
                    * org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.regenMultiplier(player);
            curCp = Math.min(effMaxCp, curCp + raw);
            dirty = true;
        }

        if (untilOverloadRecover > 0) {
            untilOverloadRecover--;
        } else if (curOverload > 0) {
            float raw = Math.max(0.002f * effMaxOverload,
                    0.007f * effMaxOverload * lerp(1f, 0.5f, curOverload / effMaxOverload / 2f))
                    * org.academycraft.academycraft.implant.ImplantEffects.overloadRecoveryMultiplier(player);
            curOverload = Math.max(0, curOverload - raw);
            if (curOverload <= 0) {
                overloadFine = true;
            }
            dirty = true;
        }

        if (dirty && ++tickCounter >= SYNC_INTERVAL) {
            dirty = false;
            tickCounter = 0;
            player.syncData(ModAttachments.CP_DATA);
        }
    }

    /**
     * Puts back a snapshot taken before a Radio Noise possession, max values included, so the next
     * {@link #tick} sees no level change and doesn't refill -- otherwise possessing and returning
     * would be a free full CP refill.
     */
    public void restoreSnapshot(ServerPlayer player, float maxCp, float cp, float maxOverload, float overload, boolean fine) {
        // maxCp/maxOverload are BASE values (getBaseMax*). The network bonus is dropped and re-derived
        // next tick, which also clamps; the generous bound here keeps a returning player's bonus CP.
        float bound = 1f + org.academycraft.academycraft.ability.clone.CloneNetwork.MAX_CAPACITY_BONUS;
        this.cpBonus = 0;
        this.overloadBonus = 0;
        this.bonusRefreshDue = true;
        this.maxCp = maxCp;
        this.curCp = Math.min(cp, maxCp * bound);
        this.maxOverload = maxOverload;
        this.curOverload = Math.min(overload, maxOverload * bound);
        this.overloadFine = fine;
        player.syncData(ModAttachments.CP_DATA);
    }

    /** A Radio Noise clone's own (weaker) pools: {@link #CLONE_POOL_FACTOR} of a player's at that level. */
    public static final float CLONE_POOL_FACTOR = 0.5f;

    public static float cloneMaxCp(int level) {
        return INIT_CP[Math.max(0, Math.min(INIT_CP.length - 1, level))] * CLONE_POOL_FACTOR;
    }

    public static float cloneMaxOverload(int level) {
        return INIT_OVERLOAD[Math.max(0, Math.min(INIT_OVERLOAD.length - 1, level))] * CLONE_POOL_FACTOR;
    }

    /** Adds {@code fraction} of max CP (capped), e.g. a Black Bean Cider from a vending machine. */
    public void restoreFraction(ServerPlayer player, float fraction) {
        curCp = Math.min(getMaxCp(), curCp + getMaxCp() * fraction);
        player.syncData(ModAttachments.CP_DATA);
    }

    /** Full refill -- mirrors the original's {@code CPData.recoverAll()}, called on sleep. */
    public void recoverAll(ServerPlayer player) {
        curCp = getMaxCp();
        curOverload = 0;
        overloadFine = true;
        player.syncData(ModAttachments.CP_DATA);
    }

    /**
     * Debug-only: forces {@link #curOverload} straight to its cap and flips {@link #overloadFine}
     * false, without waiting for real skill usage to build it up there. Lets
     * {@code AcademyDebugCommand}'s {@code cp overload} exercise the full lockout path end to end
     * (HUD back_overload/front_overload/highlight_overload swap, the {@code PayloadHandler}
     * dispatch refusal, decay-back-to-0 unlock) on demand -- also resets
     * {@link #untilOverloadRecover} to a real cooldown window, same as a genuine {@link #consume}
     * would, so decay starts from a normal state afterward instead of an inconsistent one. Caller is
     * responsible for {@code player.syncData(ModAttachments.CP_DATA)} immediately after, same as
     * every other debug mutation in this project -- this only sets {@link #dirty} for the normal
     * tick-throttled path, which a debug command shouldn't have to wait on.
     */
    public void forceOverload() {
        curOverload = getMaxOverload();
        overloadFine = false;
        untilOverloadRecover = OVERLOAD_RECOVER_COOLDOWN;
        dirty = true;
    }

    private static float lerp(float from, float to, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        return from + (to - from) * clamped;
    }
}
