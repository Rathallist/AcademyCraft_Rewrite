package org.academycraft.academycraft.network;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

import java.util.UUID;

/**
 * Client -> server: an edit made in the Radio Noise network screen. {@code cloneId} is ignored for
 * {@link Action#TOGGLE_SHARING}; {@code text} is only used by {@link Action#RENAME}. The server answers
 * with a fresh {@link ClientboundCloneListPayload}.
 */
public record ServerboundCloneNetworkPayload(Action action, UUID cloneId, String text) implements CustomPacketPayload {

    public static final int MAX_NAME_LENGTH = 24;

    public enum Action {
        RENAME, MOVE_UP, MOVE_DOWN, TOGGLE_SHARING
    }

    public static final Type<ServerboundCloneNetworkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "clone_network"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundCloneNetworkPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT.map(i -> Action.values()[Math.floorMod(i, Action.values().length)], Enum::ordinal),
                    ServerboundCloneNetworkPayload::action,
                    UUIDUtil.STREAM_CODEC, ServerboundCloneNetworkPayload::cloneId,
                    ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH * 4), ServerboundCloneNetworkPayload::text,
                    ServerboundCloneNetworkPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
