package org.academycraft.academycraft.armor;

import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.academycraft.academycraft.item.ModDataComponents;
import org.academycraft.academycraft.item.ModItems;

/** Phase 6b armour items (registered through ModItems.ITEMS from its static init, like WeaponItems). */
public final class ArmorItems {

    /** A Judgment armband pinned onto this chestplate ({@link ArmbandRecipe}); drawn on the right arm. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> ARMBAND =
            ModDataComponents.DATA_COMPONENT_TYPES.register("judgment_armband", () -> DataComponentType.<Boolean>builder()
                    .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());

    public static final DeferredItem<GearArmorItem> RIOT_HELMET = piece("riot_helmet", ArmorSet.RIOT, ArmorItem.Type.HELMET);
    public static final DeferredItem<GearArmorItem> RIOT_VEST = piece("riot_vest", ArmorSet.RIOT, ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<GearArmorItem> RIOT_LEGGINGS = piece("riot_leggings", ArmorSet.RIOT, ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<GearArmorItem> RIOT_BOOTS = piece("riot_boots", ArmorSet.RIOT, ArmorItem.Type.BOOTS);
    public static final DeferredItem<GearArmorItem> INSULATED_HOOD = piece("insulated_hood", ArmorSet.INSULATED, ArmorItem.Type.HELMET);
    public static final DeferredItem<GearArmorItem> INSULATED_SUIT = piece("insulated_suit", ArmorSet.INSULATED, ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<GearArmorItem> INSULATED_LEGGINGS = piece("insulated_leggings", ArmorSet.INSULATED, ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<GearArmorItem> INSULATED_BOOTS = piece("insulated_boots", ArmorSet.INSULATED, ArmorItem.Type.BOOTS);
    public static final DeferredItem<GearArmorItem> JUDGMENT_JACKET = piece("judgment_jacket", ArmorSet.JUDGMENT, ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<GearArmorItem> JUDGMENT_TROUSERS = piece("judgment_trousers", ArmorSet.JUDGMENT, ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<GearArmorItem> JUDGMENT_SHOES = piece("judgment_shoes", ArmorSet.JUDGMENT, ArmorItem.Type.BOOTS);

    public static final DeferredItem<Item> JUDGMENT_ARMBAND = ModItems.ITEMS.register("judgment_armband",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)) {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
                    tooltip.add(Component.translatable("item.academycraft.judgment_armband.desc").withStyle(ChatFormatting.GRAY));
                }
            });

    /** Every armour piece, set order then slot order (creative tab, catalog checks, model registration). */
    public static List<DeferredItem<GearArmorItem>> pieces() {
        return List.of(RIOT_HELMET, RIOT_VEST, RIOT_LEGGINGS, RIOT_BOOTS, INSULATED_HOOD, INSULATED_SUIT, INSULATED_LEGGINGS,
                INSULATED_BOOTS, JUDGMENT_JACKET, JUDGMENT_TROUSERS, JUDGMENT_SHOES);
    }

    private ArmorItems() {
    }

    private static DeferredItem<GearArmorItem> piece(String id, ArmorSet set, ArmorItem.Type type) {
        return ModItems.ITEMS.register(id, () -> switch (set) {
            case RIOT -> new GearArmorItem(set, ModArmorMaterials.RIOT, type, ModArmorMaterials.RIOT_DURABILITY,
                    new Item.Properties().rarity(Rarity.RARE));
            case INSULATED -> new GearArmorItem(set, ModArmorMaterials.INSULATED, type, ModArmorMaterials.INSULATED_DURABILITY,
                    new Item.Properties().rarity(Rarity.UNCOMMON));
            case JUDGMENT -> new GearArmorItem(set, ModArmorMaterials.JUDGMENT, type, ModArmorMaterials.JUDGMENT_DURABILITY,
                    new Item.Properties().rarity(Rarity.UNCOMMON));
        });
    }

    /** Is a Judgment armband pinned on this stack. */
    public static boolean hasArmband(ItemStack stack) {
        return !stack.isEmpty() && Boolean.TRUE.equals(stack.get(ARMBAND.get()));
    }

    /** Touch the class so the static registrations above run (called from ModItems' static init). */
    public static void init() {
    }
}
