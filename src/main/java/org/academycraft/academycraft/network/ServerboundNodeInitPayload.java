package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: set/update a Node's own name + password (only allowed for the placer) --
 * {@code GuiNode.scala}'s {@code MSG_RENAME}/{@code MSG_CHANGE_PASS}, sent together as one payload
 * the same way {@link ServerboundMatrixInitPayload} covers both of Matrix's fields.
 */
public record ServerboundNodeInitPayload(BlockPos nodePos, String nodeName, String password) implements CustomPacketPayload {

    public static final Type<ServerboundNodeInitPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "node_init"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundNodeInitPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundNodeInitPayload::nodePos,
            ByteBufCodecs.STRING_UTF8, ServerboundNodeInitPayload::nodeName,
            ByteBufCodecs.STRING_UTF8, ServerboundNodeInitPayload::password,
            ServerboundNodeInitPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
