package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: cycle the Metal Former at {@code pos} one step in {@code direction} (+1 or -1).
 * Sent when the player clicks the left/right arrow either side of the mode icon, mirroring the
 * original's {@code GuiMetalFormer.handleAlt(dir)}.
 */
public record ServerboundCycleMetalFormerModePayload(BlockPos pos, int direction) implements CustomPacketPayload {

    public static final Type<ServerboundCycleMetalFormerModePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "cycle_metal_former_mode"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundCycleMetalFormerModePayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundCycleMetalFormerModePayload::pos,
                    ByteBufCodecs.VAR_INT, ServerboundCycleMetalFormerModePayload::direction,
                    ServerboundCycleMetalFormerModePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
