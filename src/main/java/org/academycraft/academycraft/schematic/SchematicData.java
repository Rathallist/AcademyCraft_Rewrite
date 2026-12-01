package org.academycraft.academycraft.schematic;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Per-player set of unlocked Fabricator schematics (persisted, synced so the Fabricator screen can
 * explain a locked recipe, kept on death). Unlocked by using a Schematic item; later also from
 * structure loot, special NPC trades and quests (user design 2026-11-11).
 */
public final class SchematicData {

    public static final Codec<SchematicData> CODEC = ResourceLocation.CODEC.listOf()
            .xmap(list -> new SchematicData(new LinkedHashSet<>(list)), d -> List.copyOf(d.unlocked));
    public static final StreamCodec<ByteBuf, SchematicData> STREAM_CODEC = ResourceLocation.STREAM_CODEC
            .apply(ByteBufCodecs.list())
            .map(list -> new SchematicData(new LinkedHashSet<>(list)), d -> List.copyOf(d.unlocked));

    private final Set<ResourceLocation> unlocked;

    public SchematicData() {
        this(new LinkedHashSet<>());
    }

    private SchematicData(Set<ResourceLocation> unlocked) {
        this.unlocked = unlocked;
    }

    public boolean isUnlocked(ResourceLocation schematic) {
        return unlocked.contains(schematic);
    }

    /** @return true if newly unlocked. */
    public boolean unlock(ResourceLocation schematic) {
        return unlocked.add(schematic);
    }

    public Set<ResourceLocation> all() {
        return Collections.unmodifiableSet(unlocked);
    }
}
