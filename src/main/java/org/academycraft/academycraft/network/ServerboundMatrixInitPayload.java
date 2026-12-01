package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client → server: set/update a Matrix's SSID + password (only allowed for the placer). */
public record ServerboundMatrixInitPayload(BlockPos pos, String ssid, String password) implements CustomPacketPayload {

    public static final Type<ServerboundMatrixInitPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "matrix_init"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundMatrixInitPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundMatrixInitPayload::pos,
            ByteBufCodecs.STRING_UTF8, ServerboundMatrixInitPayload::ssid,
            ByteBufCodecs.STRING_UTF8, ServerboundMatrixInitPayload::password,
            ServerboundMatrixInitPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
