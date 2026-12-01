package org.academycraft.academycraft.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.storage.loot.LootTable;
import org.academycraft.academycraft.Academycraft;

/**
 * The three city states (user design 2026-11-14): RUIN (collapsed, traps + vanilla mob spawners, poor loot),
 * SEMI_RUIN (damaged, hostile robots incl. wall/floor turrets, good loot), WORKING (intact, lit, canon
 * security + cleaning robots, very good loot -- taking it becomes a crime in Phase 3).
 */
public enum CityKind implements StringRepresentable {
    RUIN("ruin"),
    SEMI_RUIN("semi_ruin"),
    WORKING("working");

    public static final Codec<CityKind> CODEC = StringRepresentable.fromEnum(CityKind::values);

    private final String name;
    private final ResourceKey<LootTable> chestLoot;

    CityKind(String name) {
        this.name = name;
        this.chestLoot = ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "chests/city_" + name));
    }

    public ResourceKey<LootTable> chestLoot() {
        return chestLoot;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
