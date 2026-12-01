package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Server → caster: the ore positions found by Electric Sense (see {@code
 * ability.vanilla.electromaster.skill.ElectricSenseSkill}), for the client to draw as wireframe
 * outlines for {@code durationTicks} -- mirrors the original's client-only {@code HandlerEntity}/
 * {@code HandlerRender} ore-box overlay.
 */
public record ClientboundOreHighlightPayload(List<BlockPos> positions, int durationTicks) implements CustomPacketPayload {

    public static final Type<ClientboundOreHighlightPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "ore_highlight"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundOreHighlightPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.collection(ArrayList::new, BlockPos.STREAM_CODEC), ClientboundOreHighlightPayload::positions,
            ByteBufCodecs.VAR_INT, ClientboundOreHighlightPayload::durationTicks,
            ClientboundOreHighlightPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
