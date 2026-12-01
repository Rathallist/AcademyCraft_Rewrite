package org.academycraft.academycraft.city;

import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Credit value of items (Reformatory fines are paid by seizing confiscated items, most valuable first). A small
 * table of notable items, otherwise by rarity, +20 per enchantment level. Phase 5 shops can reuse/replace this.
 */
public final class ItemValues {

    private static final Map<Item, Integer> TABLE = Map.ofEntries(
            Map.entry(Items.NETHERITE_INGOT, 600), Map.entry(Items.NETHERITE_SCRAP, 150), Map.entry(Items.DIAMOND, 100),
            Map.entry(Items.EMERALD, 60), Map.entry(Items.GOLD_INGOT, 20), Map.entry(Items.IRON_INGOT, 6),
            Map.entry(Items.COPPER_INGOT, 2), Map.entry(Items.LAPIS_LAZULI, 3), Map.entry(Items.REDSTONE, 1),
            Map.entry(Items.DIAMOND_BLOCK, 900), Map.entry(Items.GOLD_BLOCK, 180), Map.entry(Items.IRON_BLOCK, 54),
            Map.entry(Items.ENDER_PEARL, 15), Map.entry(Items.TOTEM_OF_UNDYING, 400), Map.entry(Items.ELYTRA, 1500));

    private static final Map<String, Integer> MOD = Map.ofEntries(
            Map.entry("crystal_low", 15), Map.entry("crystal_normal", 40), Map.entry("crystal_pure", 120),
            Map.entry("reso_crystal", 30), Map.entry("imag_silicon_ingot", 25), Map.entry("constraint_ingot", 30),
            Map.entry("matrix_core", 200), Map.entry("robot_core", 150), Map.entry("circuit_board", 30),
            Map.entry("servo_motor", 25), Map.entry("robot_scrap", 8), Map.entry("raw_constraint_metal", 12),
            Map.entry("raw_imag_silicon", 10), Map.entry("blood_sample", 20),Map.entry("data_chip", 40), Map.entry("calc_chip", 60), Map.entry("schematic", 300),
            // Phase 6b armour (fine seizure / sell value; shop prices are in ShopCatalog.MOD)
            Map.entry("riot_helmet", 250), Map.entry("riot_vest", 400), Map.entry("riot_leggings", 320), Map.entry("riot_boots", 200),
            Map.entry("insulated_hood", 120), Map.entry("insulated_suit", 200), Map.entry("insulated_leggings", 160),
            Map.entry("insulated_boots", 100), Map.entry("judgment_jacket", 80), Map.entry("judgment_trousers", 60),
            Map.entry("judgment_shoes", 40), Map.entry("judgment_armband", 5));

    private ItemValues() {
    }

    /** Value of one item of this stack. */
    public static int unitValue(ItemStack stack) {
        Item item = stack.getItem();
        Integer v = TABLE.get(item);
        if (v == null) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            v = "academycraft".equals(id.getNamespace()) ? MOD.get(id.getPath()) : null;
        }
        if (v == null) {
            v = switch (stack.getRarity()) {
                case EPIC -> 200;
                case RARE -> 60;
                case UNCOMMON -> 15;
                default -> 1;
            };
        }
        int ench = stack.getEnchantments().entrySet().stream().mapToInt(e -> e.getIntValue()).sum();
        return v + 20 * ench;
    }

    public static int value(ItemStack stack) {
        return unitValue(stack) * stack.getCount();
    }
}
