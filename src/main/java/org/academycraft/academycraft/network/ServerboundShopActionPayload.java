package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: BUY entry {@code index} of {@code shop} ({@code qty} lots), or SELL {@code qty} of the item with
 * registry id {@code index}, through {@code source} (clerk {@code entityId} / vending machine {@code pos} / Shop app).
 * Everything is re-validated in ShopService.
 */
public record ServerboundShopActionPayload(int action, int source, int entityId, BlockPos pos, int shop, int index, int qty)
        implements CustomPacketPayload {

    public static final int BUY = 0, SELL = 1;

    public static final Type<ServerboundShopActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "shop_action"));

    public static final StreamCodec<ByteBuf, ServerboundShopActionPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ByteBufCodecs.VAR_INT.encode(buf, p.action());
                ByteBufCodecs.VAR_INT.encode(buf, p.source());
                ByteBufCodecs.VAR_INT.encode(buf, p.entityId());
                BlockPos.STREAM_CODEC.encode(buf, p.pos());
                ByteBufCodecs.VAR_INT.encode(buf, p.shop());
                ByteBufCodecs.VAR_INT.encode(buf, p.index());
                ByteBufCodecs.VAR_INT.encode(buf, p.qty());
            },
            buf -> new ServerboundShopActionPayload(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), BlockPos.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
