package org.academycraft.academycraft.item;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

/**
 * Custom {@link DataComponentType}s.
 * <p>
 * {@link #ENERGY}: every {@link EnergyItemBase} subclass's own stored-charge value -- the modern
 * per-{@code ItemStack} equivalent of the original's {@code IFItemManager}-backed NBT field,
 * exposed to the rest of the game (Node/Metal Former charge slots, hoppers of energy-aware mods)
 * through the standard {@code IEnergyStorage} item capability rather than a bespoke API.
 * <p>
 * {@link #MATTER_MATERIAL}: which fluid a {@link MatterUnitItem} stack is currently holding
 * (absent = empty), the modern equivalent of the original's {@code ItemMatterUnit} damage-value
 * material index (see that class's doc).
 */
public final class ModDataComponents {

    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENT_TYPES =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, Academycraft.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY =
            DATA_COMPONENT_TYPES.register("energy", () -> DataComponentType.<Integer>builder()
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> MATTER_MATERIAL =
            DATA_COMPONENT_TYPES.register("matter_material", () -> DataComponentType.<ResourceLocation>builder()
                    .persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC)
                    .build());

    /** Whose blood a Blood Sample holds (see SyringeItem / BloodSampleItem) -- the clone it grows
     *  in a Cloning Tank belongs to (and looks like) this player. */
    public record BloodOwner(java.util.UUID id, String name) {
        public static final Codec<BloodOwner> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                net.minecraft.core.UUIDUtil.CODEC.fieldOf("id").forGetter(BloodOwner::id),
                Codec.STRING.fieldOf("name").forGetter(BloodOwner::name)
        ).apply(i, BloodOwner::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, BloodOwner> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.core.UUIDUtil.STREAM_CODEC, BloodOwner::id,
                        ByteBufCodecs.STRING_UTF8, BloodOwner::name,
                        BloodOwner::new);
    }

    /** Vector Choker: the supercomputer core it is bound to (VecLink). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.core.GlobalPos>> LINKED_CORE =
            DATA_COMPONENT_TYPES.register("linked_core", () -> DataComponentType.<net.minecraft.core.GlobalPos>builder()
                    .persistent(net.minecraft.core.GlobalPos.CODEC)
                    .networkSynchronized(net.minecraft.core.GlobalPos.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BloodOwner>> BLOOD_OWNER =
            DATA_COMPONENT_TYPES.register("blood_owner", () -> DataComponentType.<BloodOwner>builder()
                    .persistent(BloodOwner.CODEC)
                    .networkSynchronized(BloodOwner.STREAM_CODEC)
                    .build());

    /** Which Fabricator schematic a Schematic item teaches (see SchematicItem). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> SCHEMATIC =
            DATA_COMPONENT_TYPES.register("schematic", () -> DataComponentType.<ResourceLocation>builder()
                    .persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC)
                    .build());

    /** Sealed Package (Contract DELIVER mission): which mission it belongs to and the destination city's id. */
    public record Delivery(java.util.UUID mission, long destination) {
        public static final com.mojang.serialization.Codec<Delivery> CODEC =
                com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                        net.minecraft.core.UUIDUtil.CODEC.fieldOf("mission").forGetter(Delivery::mission),
                        com.mojang.serialization.Codec.LONG.fieldOf("destination").forGetter(Delivery::destination)
                ).apply(i, Delivery::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, Delivery> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.core.UUIDUtil.STREAM_CODEC, Delivery::mission,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, Delivery::destination, Delivery::new);
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Delivery>> DELIVERY =
            DATA_COMPONENT_TYPES.register("delivery", () -> DataComponentType.<Delivery>builder()
                    .persistent(Delivery.CODEC)
                    .networkSynchronized(Delivery.STREAM_CODEC)
                    .build());

    private ModDataComponents() {
    }
}
