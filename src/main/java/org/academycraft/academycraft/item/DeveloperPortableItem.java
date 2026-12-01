package org.academycraft.academycraft.item;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.develop.DevelopData;
import org.academycraft.academycraft.ability.develop.DeveloperRef;
import org.academycraft.academycraft.ability.develop.action.DevelopActionLevel;
import org.academycraft.academycraft.ability.develop.action.DevelopActionReset;
import org.academycraft.academycraft.ability.develop.action.DevelopActionSkill;
import org.academycraft.academycraft.block.DeveloperTier;
import org.academycraft.academycraft.client.ClientItemActions;
import net.minecraft.network.chat.Component;

/**
 * Port of {@code cn.academy.item.ItemDeveloper} / {@code DeveloperType.PORTABLE} -- the handheld
 * Ability Developer. Right-clicking opens the same {@link org.academycraft.academycraft.client.screen.AbilityDeveloperScreen}
 * the fixed multiblock uses, in its {@code PORTABLE} {@code Kind} (own energy panel, no Node-link
 * row, {@link #LEVEL_CAP}-gated learning). Energy storage itself (capacity/bandwidth, the
 * {@code IEnergyStorage} capability, the durability-style charge bar) is inherited from
 * {@link EnergyItemBase} -- same base class the original's {@code ItemDeveloper} shares with plain
 * {@code cn.academy.item.ItemEnergyBase} instances like {@link EnergyUnitItem}.
 * <p>
 * Unlike the original's {@code IFItemManager} (any external IF charger, passively, over time),
 * this port has no generic item-charging infrastructure except the ones already built for
 * {@link org.academycraft.academycraft.block.entity.NodeBlockEntity}'s charge slots and
 * {@link org.academycraft.academycraft.block.entity.MetalFormerBlockEntity}'s battery slot -- so
 * that's this item's real charging path too: drop it in either one. It also works with any other
 * mod's charger, same as the original's IF integration, since both read the standard capability.
 * <p>
 * Scope cut: the original renders a real 3D held model via a custom TEISR
 * ({@code developer_portable.obj}) with distinct empty/half/full textures; this port uses a single
 * flat 2D icon (matching every other simplified-render item in this project).
 */
public class DeveloperPortableItem extends EnergyItemBase {

    public static final int CAPACITY = (int) DeveloperTier.PORTABLE.capacity;
    public static final int BANDWIDTH = 50; // DeveloperType.PORTABLE.bandwidth == IFConstants.LATENCY_MK1
    public static final float SYNC_RATE = 0.3f; // DeveloperType.PORTABLE.syncRate
    public static final double CPS = DeveloperTier.PORTABLE.cps; // energy per stimulation
    /** "Portable Ability Developer only allows you to learn skills in level one or two." -- ability_developer.md */
    public static final int LEVEL_CAP = 2;

    public DeveloperPortableItem(Properties properties) {
        super(properties, CAPACITY, BANDWIDTH);
    }

    /** Same shape as {@code AbilityDeveloperBlockEntity.levelUpCost}, just at this tier's {@link #CPS}. */
    public static double levelUpCost(int currentLevel) {
        return 5.0 * (currentLevel + 1) * CPS;
    }

    public static double learnCost(int skillLevel) {
        return 5.0 * skillLevel * CPS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) {
            ClientItemActions.openPortableDeveloper(hand);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** Starts a timed develop session draining the held stack's own energy -- see
     *  {@code AbilityDeveloperBlockEntity#startLevelUp} for the block-scoped counterpart. */
    public void startLevelUp(ServerPlayer player, InteractionHand hand) {
        DevelopData.get(player.getUUID()).startDeveloping(player, new DeveloperRef.OfPortable(hand), new DevelopActionLevel(), DeveloperTier.PORTABLE);
    }

    /** Preserves the original {@link #LEVEL_CAP} gate (checked here rather than inside
     *  {@code DevelopActionSkill}, which has no portable-specific knowledge) -- same message/location
     *  the old instant path used. */
    public void startLearnSkill(ServerPlayer player, InteractionHand hand, ResourceLocation skillId) {
        Skill skill = CategoryManager.INSTANCE.findSkill(skillId);
        if (skill == null) {
            return;
        }
        if (skill.getLevel() > LEVEL_CAP) {
            player.sendSystemMessage(Component.literal("The Portable Ability Developer can only learn level 1-2 skills."));
            return;
        }
        DevelopData.get(player.getUUID()).startDeveloping(player, new DeveloperRef.OfPortable(hand), new DevelopActionSkill(skill), DeveloperTier.PORTABLE);
    }

    public void startReset(ServerPlayer player, InteractionHand hand) {
        DevelopData.get(player.getUUID()).startDeveloping(player, new DeveloperRef.OfPortable(hand), new DevelopActionReset(), DeveloperTier.PORTABLE);
    }
}
