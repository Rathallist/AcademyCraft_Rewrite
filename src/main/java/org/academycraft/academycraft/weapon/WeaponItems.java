package org.academycraft.academycraft.weapon;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.academycraft.academycraft.item.ModDataComponents;
import org.academycraft.academycraft.item.ModItems;

/** Phase 6 weapon items (registered through ModItems.ITEMS / ModDataComponents' register; see {@link #init()}). */
public final class WeaponItems {

    /** Rounds loaded in a ballistic gun. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ROUNDS =
            ModDataComponents.DATA_COMPONENT_TYPES.register("rounds", () -> DataComponentType.<Integer>builder()
                    .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredItem<GunItem> PISTOL = gun("pistol", GunType.PISTOL, Rarity.UNCOMMON);
    public static final DeferredItem<GunItem> ASSAULT_RIFLE = gun("assault_rifle", GunType.ASSAULT_RIFLE, Rarity.RARE);
    public static final DeferredItem<GunItem> SHOTGUN = gun("shotgun", GunType.SHOTGUN, Rarity.RARE);
    public static final DeferredItem<GunItem> STUN_GUN = gun("stun_gun", GunType.STUN_GUN, Rarity.UNCOMMON);

    public static final DeferredItem<Item> PISTOL_MAGAZINE = ModItems.ITEMS.registerSimpleItem("pistol_magazine", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> RIFLE_MAGAZINE = ModItems.ITEMS.registerSimpleItem("rifle_magazine", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> SHOTGUN_SHELLS = ModItems.ITEMS.registerSimpleItem("shotgun_shells", new Item.Properties().stacksTo(16));

    private WeaponItems() {
    }

    private static DeferredItem<GunItem> gun(String id, GunType type, Rarity rarity) {
        return ModItems.ITEMS.register(id, () -> new GunItem(type, new Item.Properties().rarity(rarity)));
    }

    /** Touch the class so the static registrations above run (called from ModItems' static init). */
    public static void init() {
    }
}
