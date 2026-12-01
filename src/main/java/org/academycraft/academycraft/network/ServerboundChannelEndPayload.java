package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: the player released a held ability key. A safe no-op on the server if they
 * don't currently have an active {@code ability.ChannelTracker} session (e.g. the key wasn't bound
 * to a channeled skill at all, or an auto-cap already ended it this same tick) -- the client sends
 * this unconditionally on every ability-key release rather than first checking client-side whether
 * the bound skill is channeled, since the server-side no-op is just as cheap and keeps the client
 * simpler. See {@code ServerboundTriggerAbilityKeyPayload} for the press-side counterpart (reused
 * as-is for a channeled skill's press too -- see {@code PayloadHandler}'s handler for that payload).
 */
public record ServerboundChannelEndPayload() implements CustomPacketPayload {

    public static final Type<ServerboundChannelEndPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "channel_end"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundChannelEndPayload> STREAM_CODEC =
            StreamCodec.unit(new ServerboundChannelEndPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
