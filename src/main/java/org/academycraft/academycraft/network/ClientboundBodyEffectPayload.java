package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server -> caster + tracking players: a Body Electric body effect on an entity (see
 * {@code ability.vanilla.electromaster.skill.BodyEffects}) changed state, driving the client loop
 * sounds / crackling arcs ({@code client.BodyEffectClient}).
 * <ul>
 *   <li>{@link #ACTION_OFF}/{@link #ACTION_ON}: toggle state. ON is re-sent periodically while active so
 *   players who start tracking later also see/hear it (the client ignores duplicates).</li>
 *   <li>{@link #ACTION_BURST}: a one-off burst of arcs on the side facing ({@code dx,dz}) -- Ion Sheath
 *   blocking a hit, Rampage Dress dashing.</li>
 * </ul>
 */
public record ClientboundBodyEffectPayload(int entityId, int kind, int action, float dx, float dz) implements CustomPacketPayload {

    public static final int ACTION_OFF = 0, ACTION_ON = 1, ACTION_BURST = 2;

    public static final Type<ClientboundBodyEffectPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "body_effect"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundBodyEffectPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ClientboundBodyEffectPayload::entityId,
                    ByteBufCodecs.VAR_INT, ClientboundBodyEffectPayload::kind,
                    ByteBufCodecs.VAR_INT, ClientboundBodyEffectPayload::action,
                    ByteBufCodecs.FLOAT, ClientboundBodyEffectPayload::dx,
                    ByteBufCodecs.FLOAT, ClientboundBodyEffectPayload::dz,
                    ClientboundBodyEffectPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
