package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client → server: "send me the current energy/linked-node state of the Ability Developer at pos." */
public record ServerboundRequestDeveloperInfoPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<ServerboundRequestDeveloperInfoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "request_developer_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRequestDeveloperInfoPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundRequestDeveloperInfoPayload::pos,
                    ServerboundRequestDeveloperInfoPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
