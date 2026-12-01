package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server -> player: open the shop screen for {@code shop} (ShopCatalog.Shop ordinal), bought through {@code source}
 * (ShopService.SOURCE_*: a clerk entity, a vending machine at {@code pos}). The stock itself is common code.
 */
public record ClientboundShopOpenPayload(int shop, int source, int entityId, BlockPos pos) implements CustomPacketPayload {

    public static final Type<ClientboundShopOpenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "shop_open"));

    public static final StreamCodec<ByteBuf, ClientboundShopOpenPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundShopOpenPayload::shop,
            ByteBufCodecs.VAR_INT, ClientboundShopOpenPayload::source,
            ByteBufCodecs.VAR_INT, ClientboundShopOpenPayload::entityId,
            BlockPos.STREAM_CODEC, ClientboundShopOpenPayload::pos,
            ClientboundShopOpenPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
