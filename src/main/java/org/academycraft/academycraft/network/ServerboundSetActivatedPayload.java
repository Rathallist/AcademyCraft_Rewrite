package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: set the player's ability-activation ("mode") toggle, sent by
 * {@code KeyBindings.ACTIVATE}. Mirrors {@code cn.academy.datapart.CPData}'s activation flag (see
 * {@code PresetData.activated}'s class doc for why it lives on {@code PresetData} in this port
 * instead of a ported {@code CPData}) -- gates {@code client.AbilityModeOverlay}.
 */
public record ServerboundSetActivatedPayload(boolean activated) implements CustomPacketPayload {

    public static final Type<ServerboundSetActivatedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "set_activated"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSetActivatedPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, ServerboundSetActivatedPayload::activated,
                    ServerboundSetActivatedPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
