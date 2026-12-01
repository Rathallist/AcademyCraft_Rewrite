package org.academycraft.academycraft.armor;

import java.util.EnumMap;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

/**
 * Phase 6b armour materials. Vanilla reference (1.21.1): diamond 3/8/6/3 toughness 2 knockback 0 enchant 10;
 * netherite the same defence, toughness 3, knockback 0.1, enchant 15; iron 2/6/5/2. The riot set sits between
 * diamond and netherite (user 2026-11-15); its real identity is the bullet perk ({@link ArmorSet#RIOT_BULLET_PER_PIECE}).
 * The worn look is GeckoLib ({@code client.ArmorClient}); the vanilla layer texture named here is never drawn.
 */
public final class ModArmorMaterials {

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Academycraft.MODID);

    /** Durability factors (x the vanilla per-slot base 11/16/15/13): diamond 33, netherite 37, iron 15. */
    public static final int RIOT_DURABILITY = 35, INSULATED_DURABILITY = 20, JUDGMENT_DURABILITY = 12;

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> RIOT = register("riot", 3, 8, 6, 3, 12,
            SoundEvents.ARMOR_EQUIP_NETHERITE, 2.5f, 0.05f, () -> Ingredient.of(org.academycraft.academycraft.item.ModItems.REINFORCED_IRON_PLATE.get()));
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> INSULATED = register("insulated", 2, 6, 5, 2, 9,
            SoundEvents.ARMOR_EQUIP_LEATHER, 0.5f, 0f, () -> Ingredient.of(Items.DRIED_KELP_BLOCK));
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> JUDGMENT = register("judgment", 1, 5, 4, 1, 15,
            SoundEvents.ARMOR_EQUIP_LEATHER, 0f, 0f, () -> Ingredient.of(Items.LEATHER));

    /** Vector Choker (VecManip L5 device): no protection, it's an electrode, not armour. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> VECTOR_CHOKER = register("vector_choker", 0, 0, 0, 0, 0,
            SoundEvents.ARMOR_EQUIP_CHAIN, 0f, 0f, () -> Ingredient.of(org.academycraft.academycraft.item.ModItems.REINFORCED_IRON_PLATE.get()));

    private ModArmorMaterials() {
    }

    private static DeferredHolder<ArmorMaterial, ArmorMaterial> register(String name, int helmet, int chest, int legs, int boots, int enchant,
                                                                         Holder<SoundEvent> sound, float toughness, float knockback,
                                                                         Supplier<Ingredient> repair) {
        return ARMOR_MATERIALS.register(name, () -> {
            EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
            defense.put(ArmorItem.Type.HELMET, helmet);
            defense.put(ArmorItem.Type.CHESTPLATE, chest);
            defense.put(ArmorItem.Type.LEGGINGS, legs);
            defense.put(ArmorItem.Type.BOOTS, boots);
            defense.put(ArmorItem.Type.BODY, chest);
            return new ArmorMaterial(defense, enchant, sound, repair,
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, name))), toughness, knockback);
        });
    }
}
