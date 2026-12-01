package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "level me up (or, if I have no category yet, assign me one)", paid for by the
 * Ability Developer block at {@code pos}'s energy buffer. Block-scoped counterpart of
 * {@link ServerboundRequestLevelUpPayload} (which stays energy-free, for the future Portable
 * Developer item).
 */
public record ServerboundDeveloperLevelUpPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<ServerboundDeveloperLevelUpPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "developer_level_up"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundDeveloperLevelUpPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundDeveloperLevelUpPayload::pos,
                    ServerboundDeveloperLevelUpPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
