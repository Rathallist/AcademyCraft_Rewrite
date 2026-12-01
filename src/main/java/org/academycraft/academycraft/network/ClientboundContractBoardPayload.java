package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> player: a linked city's mission board for today (Contract app). */
public record ClientboundContractBoardPayload(long city, List<OfferView> offers) implements CustomPacketPayload {

    public record OfferView(int index, int type, int tier, int needed, int credits, int reputation, boolean taken) {
        static final StreamCodec<ByteBuf, OfferView> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public OfferView decode(ByteBuf b) {
                return new OfferView(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                        ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                        ByteBufCodecs.BOOL.decode(b));
            }

            @Override
            public void encode(ByteBuf b, OfferView o) {
                ByteBufCodecs.VAR_INT.encode(b, o.index());
                ByteBufCodecs.VAR_INT.encode(b, o.type());
                ByteBufCodecs.VAR_INT.encode(b, o.tier());
                ByteBufCodecs.VAR_INT.encode(b, o.needed());
                ByteBufCodecs.VAR_INT.encode(b, o.credits());
                ByteBufCodecs.VAR_INT.encode(b, o.reputation());
                ByteBufCodecs.BOOL.encode(b, o.taken());
            }
        };
    }

    public static final Type<ClientboundContractBoardPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "contract_board"));

    public static final StreamCodec<ByteBuf, ClientboundContractBoardPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, ClientboundContractBoardPayload::city,
            OfferView.STREAM_CODEC.apply(ByteBufCodecs.list()), ClientboundContractBoardPayload::offers,
            ClientboundContractBoardPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
