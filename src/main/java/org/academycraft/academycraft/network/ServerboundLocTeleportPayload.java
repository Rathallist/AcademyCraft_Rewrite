package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: Location Teleport picker action -- {@link #ADD} saves the current position as {@code name},
 * {@link #REMOVE} / {@link #GO} act on spot {@code index}. Re-validated in LocationTeleportSkill.act.
 */
public record ServerboundLocTeleportPayload(int action, int index, String name) implements CustomPacketPayload {

    public static final int ADD = 1, REMOVE = 2, GO = 3, MASS_GO = 4;

    public static final Type<ServerboundLocTeleportPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "loc_teleport"));

    public static final StreamCodec<ByteBuf, ServerboundLocTeleportPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundLocTeleportPayload::action,
            ByteBufCodecs.VAR_INT, ServerboundLocTeleportPayload::index,
            ByteBufCodecs.stringUtf8(128), ServerboundLocTeleportPayload::name,
            ServerboundLocTeleportPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
