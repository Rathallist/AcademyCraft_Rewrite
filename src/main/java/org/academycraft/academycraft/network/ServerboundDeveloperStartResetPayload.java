package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "start a Reset develop session against the Ability Developer at {@code pos}" --
 * sent by the console's {@code reset} command. Block-scoped counterpart of
 * {@link ServerboundPortableDeveloperStartResetPayload}. Real gating (level/tier/coil/factor, see
 * {@code ability.develop.action.DevelopActionReset.canReset}) happens server-side once the timed
 * session completes, same as every other develop action.
 */
public record ServerboundDeveloperStartResetPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<ServerboundDeveloperStartResetPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "developer_start_reset"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundDeveloperStartResetPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundDeveloperStartResetPayload::pos,
                    ServerboundDeveloperStartResetPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
