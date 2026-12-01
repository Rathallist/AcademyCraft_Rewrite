package org.academycraft.academycraft.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.fluid.ModFluids;

import java.util.List;

/**
 * Port of {@code cn.academy.item.ItemMatterUnit}'s real behavior: a reusable container that
 * "recovers" a matched fluid from the world into itself, and can place it back. The original used
 * item damage as a material index ({@code MAT_NONE}/{@code MAT_PHASE_LIQUID}, extensible to more
 * materials that were never actually added) plus two separate interaction paths -- a generic
 * harvest-any-registered-material handler on the item itself, and a non-destructive "dip without
 * draining the source" handler special-cased on {@code BlockImagPhase}. This port keeps only the
 * one material that ever existed (Imag Phase Liquid) and only the destructive harvest/place path
 * (closer to vanilla's own bucket UX, which players already know), tracked via
 * {@link ModDataComponents#MATTER_MATERIAL} (absent = empty) instead of a damage value.
 * <p>
 * Unlike a vanilla {@code BucketItem}, this item stays stackable (up to 16, matching the original's
 * {@code setMaxStackSize(16)}) with empty and filled units able to coexist in the same inventory --
 * so filling/emptying only ever consumes exactly one unit from the clicked stack and gives back one
 * of the opposite state, instead of converting the whole stack/swapping to a different item.
 */
public class MatterUnitItem extends Item {

    public static final ResourceLocation IMAG_PHASE_LIQUID_ID =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "imag_phase_liquid");

    public MatterUnitItem(Properties properties) {
        super(properties);
    }

    public static boolean isFilled(ItemStack stack) {
        return stack.has(ModDataComponents.MATTER_MATERIAL.get());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean filled = isFilled(stack);

        BlockHitResult hit = getPlayerPOVHitResult(level, player, filled ? ClipContext.Fluid.NONE : ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(stack);
        }
        BlockPos pos = hit.getBlockPos();
        if (!level.mayInteract(player, pos)) {
            return InteractionResultHolder.pass(stack);
        }

        return filled ? tryPlace(level, player, hand, stack, hit) : tryHarvest(level, player, hand, stack, pos);
    }

    private InteractionResultHolder<ItemStack> tryHarvest(Level level, Player player, InteractionHand hand, ItemStack stack, BlockPos pos) {
        FluidState fluidState = level.getFluidState(pos);
        if (!fluidState.isSourceOfType(ModFluids.IMAG_PHASE_LIQUID_SOURCE.get())) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 11);
            level.gameEvent(player, GameEvent.FLUID_PICKUP, pos);
            player.playSound(SoundEvents.BUCKET_FILL, 1.0f, 1.0f);
            consumeAndGive(player, hand, stack, filledStack());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    private InteractionResultHolder<ItemStack> tryPlace(Level level, Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        BlockPos clicked = hit.getBlockPos();
        BlockState clickedState = level.getBlockState(clicked);
        BlockPos placePos = clickedState.canBeReplaced(ModFluids.IMAG_PHASE_LIQUID_SOURCE.get())
                ? clicked : clicked.relative(hit.getDirection());
        BlockState placeState = level.getBlockState(placePos);
        if (!placeState.canBeReplaced(ModFluids.IMAG_PHASE_LIQUID_SOURCE.get())) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide()) {
            level.setBlock(placePos, ModFluids.IMAG_PHASE_LIQUID_SOURCE.get().defaultFluidState().createLegacyBlock(), 11);
            level.gameEvent(player, GameEvent.FLUID_PLACE, placePos);
            player.playSound(SoundEvents.BUCKET_EMPTY, 1.0f, 1.0f);
            consumeAndGive(player, hand, stack, emptyStack());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    /** Shrinks {@code handStack} by 1 and hands the player one {@code resultStack} -- replacing the
     *  hand slot outright if that emptied it, otherwise adding/dropping it separately so the rest of
     *  the original stack (still the old state) is left untouched. */
    private static void consumeAndGive(Player player, InteractionHand hand, ItemStack handStack, ItemStack resultStack) {
        handStack.shrink(1);
        if (handStack.isEmpty()) {
            player.setItemInHand(hand, resultStack);
        } else if (!player.getInventory().add(resultStack)) {
            player.drop(resultStack, false);
        }
    }

    private ItemStack filledStack() {
        ItemStack stack = new ItemStack(this);
        stack.set(ModDataComponents.MATTER_MATERIAL.get(), IMAG_PHASE_LIQUID_ID);
        // Drives the filled-texture override in matter_unit.json's "overrides" (matches the
        // original's damage-value-driven icon switch, see class doc) -- 1.21.1 predates the
        // 1.21.4+ data-driven item model system, so a legacy custom_model_data predicate is still
        // the real mechanism here, not a simplification of it.
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
        return stack;
    }

    private ItemStack emptyStack() {
        return new ItemStack(this);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (isFilled(stack)) {
            tooltip.add(Component.translatable("item.academycraft.matter_unit.filled", Component.translatable("fluid_type.academycraft.imag_phase_liquid")));
        }
    }
}
