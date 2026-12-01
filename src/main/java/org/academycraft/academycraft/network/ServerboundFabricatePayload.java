package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client -> server: "Manufacture" pressed in the Fabricator at {@code pos} for recipe {@code recipeId}. */
public record ServerboundFabricatePayload(BlockPos pos, ResourceLocation recipeId) implements CustomPacketPayload {

    public static final Type<ServerboundFabricatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "fabricate"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundFabricatePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundFabricatePayload::pos,
            ResourceLocation.STREAM_CODEC, ServerboundFabricatePayload::recipeId,
            ServerboundFabricatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
