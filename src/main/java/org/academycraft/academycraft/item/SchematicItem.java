package org.academycraft.academycraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.schematic.SchematicData;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A Fabricator schematic: use it to permanently learn how to fabricate one thing (consumed). Which
 * one is the {@link ModDataComponents#SCHEMATIC} component -- by convention the id of the item the
 * schematic's recipe produces. Obtained (later) from structure chests, special NPC trades and quests.
 */
public class SchematicItem extends Item {

    /** Every schematic the mod currently has a Fabricator recipe for (creative tab, debug command). */
    public static final List<ResourceLocation> KNOWN = List.of(
            id("bio_culture_cell"), id("neural_imprint_chip"), id("cloning_tank"), id("cloning_tank_advanced"),
            id("personal_camera"),
            // Phase 5c implants (also in city semi-ruin/working chests)
            id("implant_cp_booster"), id("implant_calc_coprocessor"), id("implant_night_optics"), id("implant_threat_scanner"),
            id("implant_reinforced_skeleton"), id("implant_neural_accelerator"), id("implant_overload_buffer"),
            id("implant_regen_cells"), id("implant_toxin_filter"), id("implant_adrenal_gland"), id("implant_grip_servos"),
            id("implant_servo_legs"), id("implant_subdermal_plating"), id("implant_field_coil_arms"),
            // Phase 6 guns
            id("pistol"), id("assault_rifle"), id("shotgun"), id("stun_gun"),
            // Vector Manipulation L5 assist: supercomputer multiblock + choker
            id("supercomputer_core"), id("server_rack"), id("cooling_unit"), id("vector_choker"));

    public SchematicItem(Properties properties) {
        super(properties);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    public static ItemStack of(ResourceLocation schematic) {
        ItemStack stack = new ItemStack(ModItems.SCHEMATIC.get());
        stack.set(ModDataComponents.SCHEMATIC.get(), schematic);
        return stack;
    }

    @Nullable
    public static ResourceLocation schematicOf(ItemStack stack) {
        return stack.get(ModDataComponents.SCHEMATIC.get());
    }

    /** Display name of what a schematic unlocks (the produced item's name when it's an item id). */
    public static Component describe(ResourceLocation schematic) {
        Item item = BuiltInRegistries.ITEM.get(schematic);
        return item != null && BuiltInRegistries.ITEM.getKey(item).equals(schematic)
                ? item.getDescription() : Component.literal(schematic.toString());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ResourceLocation schematic = schematicOf(stack);
        if (schematic == null) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            SchematicData data = serverPlayer.getData(ModAttachments.SCHEMATIC_DATA);
            if (!data.unlock(schematic)) {
                serverPlayer.displayClientMessage(Component.translatable("item.academycraft.schematic.known", describe(schematic)), true);
                return InteractionResultHolder.fail(stack);
            }
            serverPlayer.syncData(ModAttachments.SCHEMATIC_DATA);
            serverPlayer.displayClientMessage(Component.translatable("item.academycraft.schematic.learned", describe(schematic)), false);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
            stack.consume(1, player);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation schematic = schematicOf(stack);
        return schematic == null ? super.getName(stack)
                : Component.translatable("item.academycraft.schematic.named", describe(schematic));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.academycraft.schematic.hint").withStyle(ChatFormatting.GRAY));
    }
}
