package org.academycraft.academycraft.network;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server -> player: show (or refresh) a desk clerk's dialog: a title, text lines, and answer buttons
 * ({@code optionIds[i]} is sent back in {@link ServerboundDeskActionPayload} when {@code options[i]} is clicked;
 * id 0 = close, handled client-side).
 */
public record ClientboundDeskDialogPayload(int entityId, Component title, List<Component> lines, List<Component> options,
                                           List<Integer> optionIds) implements CustomPacketPayload {

    public static final Type<ClientboundDeskDialogPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "desk_dialog"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundDeskDialogPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundDeskDialogPayload::entityId,
            ComponentSerialization.TRUSTED_STREAM_CODEC, ClientboundDeskDialogPayload::title,
            ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(32)), ClientboundDeskDialogPayload::lines,
            ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(8)), ClientboundDeskDialogPayload::options,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(8)), ClientboundDeskDialogPayload::optionIds,
            ClientboundDeskDialogPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
