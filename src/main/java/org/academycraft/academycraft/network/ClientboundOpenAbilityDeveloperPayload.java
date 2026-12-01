package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server → client: open the Ability Developer screen for the master at {@code masterPos}. Sent
 * when a player right-clicks one of the multiblock's non-master part positions -- the part block
 * entity doesn't sync its master pointer to the client (nothing else needs it there, same as
 * {@code MatrixPartBlockEntity}), so the server resolves part->master and tells the client which
 * screen to open, instead of the client resolving it locally like it does for a direct master
 * click.
 */
public record ClientboundOpenAbilityDeveloperPayload(BlockPos masterPos) implements CustomPacketPayload {

    public static final Type<ClientboundOpenAbilityDeveloperPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "open_ability_developer"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundOpenAbilityDeveloperPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ClientboundOpenAbilityDeveloperPayload::masterPos,
                    ClientboundOpenAbilityDeveloperPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
