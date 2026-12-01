package org.academycraft.academycraft.armor;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.recipe.ModRecipes;

/**
 * Pins / unpins the Judgment armband (user 2026-11-15: no accessory slot, so it goes ON a chestplate):
 * <ul>
 *   <li>any chestplate WITHOUT an armband + the armband -> the chestplate with it pinned;</li>
 *   <li>a chestplate WITH an armband alone -> the chestplate without it, the armband stays in the grid.</li>
 * </ul>
 */
public class ArmbandRecipe extends CustomRecipe {

    public ArmbandRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static boolean chestplate(ItemStack s) {
        return s.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == EquipmentSlot.CHEST;
    }

    /** [armor slot, armband slot] (armband -1 when unpinning), or null when the grid isn't one of the two shapes. */
    private static int[] parse(CraftingInput input) {
        int armor = -1, band = -1;
        for (int i = 0; i < input.size(); i++) {
            ItemStack s = input.getItem(i);
            if (s.isEmpty()) {
                continue;
            }
            if (chestplate(s) && armor < 0) {
                armor = i;
            } else if (s.is(ArmorItems.JUDGMENT_ARMBAND.get()) && band < 0) {
                band = i;
            } else {
                return null;
            }
        }
        if (armor < 0) {
            return null;
        }
        boolean pinned = ArmorItems.hasArmband(input.getItem(armor));
        if (band >= 0 && pinned || band < 0 && !pinned) {
            return null;
        }
        return new int[]{armor, band};
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return parse(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        int[] p = parse(input);
        if (p == null) {
            return ItemStack.EMPTY;
        }
        ItemStack out = input.getItem(p[0]).copyWithCount(1);
        if (p[1] >= 0) {
            out.set(ArmorItems.ARMBAND.get(), true);
        } else {
            out.remove(ArmorItems.ARMBAND.get());
        }
        return out;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> rest = super.getRemainingItems(input);
        int[] p = parse(input);
        if (p != null && p[1] < 0) {
            rest.set(p[0], new ItemStack(ArmorItems.JUDGMENT_ARMBAND.get())); // unpinned: the armband is left behind
        }
        return rest;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.ARMBAND_SERIALIZER.get();
    }
}
