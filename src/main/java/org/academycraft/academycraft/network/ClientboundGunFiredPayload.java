package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> shooter: a shot really went off -- apply the camera recoil (degrees). */
public record ClientboundGunFiredPayload(float recoil) implements CustomPacketPayload {

    public static final Type<ClientboundGunFiredPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "gun_fired"));
    public static final StreamCodec<ByteBuf, ClientboundGunFiredPayload> STREAM_CODEC =
            ByteBufCodecs.FLOAT.map(ClientboundGunFiredPayload::new, ClientboundGunFiredPayload::recoil);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
