package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server -> nearby players, every tick: where a Plasma Sphere ball is ({@code ability.vanilla.vecmanip.VecPlasma}) and
 * what it's doing ({@link #CHARGING} / {@link #FLYING} / {@link #GONE}), driving the original plasma-body shader and
 * charging tornado ({@code client.PlasmaClient}).
 */
public record ClientboundPlasmaPayload(int id, double x, double y, double z, int state) implements CustomPacketPayload {

    public static final int CHARGING = 0, FLYING = 1, GONE = 2;

    public static final Type<ClientboundPlasmaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "plasma"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundPlasmaPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundPlasmaPayload::id,
            ByteBufCodecs.DOUBLE, ClientboundPlasmaPayload::x,
            ByteBufCodecs.DOUBLE, ClientboundPlasmaPayload::y,
            ByteBufCodecs.DOUBLE, ClientboundPlasmaPayload::z,
            ByteBufCodecs.VAR_INT, ClientboundPlasmaPayload::state,
            ClientboundPlasmaPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
