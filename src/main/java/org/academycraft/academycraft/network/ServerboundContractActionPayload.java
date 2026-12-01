package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: a Contract app action. {@code action}: {@link #BOARD} request a city's board, {@link #ACCEPT}
 * offer {@code index} of {@code city}, {@link #CLAIM} / {@link #ABANDON} mission {@code mission}. Everything is
 * re-validated server-side (ContractService).
 */
public record ServerboundContractActionPayload(int action, long city, int index, UUID mission) implements CustomPacketPayload {

    public static final int BOARD = 0, ACCEPT = 1, CLAIM = 2, ABANDON = 3, JOIN = 4, LEAVE = 5;

    public static final Type<ServerboundContractActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "contract_action"));

    public static final StreamCodec<ByteBuf, ServerboundContractActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundContractActionPayload::action,
            ByteBufCodecs.VAR_LONG, ServerboundContractActionPayload::city,
            ByteBufCodecs.VAR_INT, ServerboundContractActionPayload::index,
            UUIDUtil.STREAM_CODEC, ServerboundContractActionPayload::mission,
            ServerboundContractActionPayload::new);

    public static final UUID NONE = new UUID(0, 0);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
