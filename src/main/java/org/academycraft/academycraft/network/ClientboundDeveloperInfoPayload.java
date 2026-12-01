package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server → client: the Ability Developer's energy buffer, sent in reply to
 * {@link ServerboundRequestDeveloperInfoPayload}. {@code energy} isn't part of the synced
 * attachment (it's block state, not player state), so the machine panel needs this request/reply
 * instead of reading it directly like {@link org.academycraft.academycraft.ability.data.AbilityData}.
 * The linked-Node status/name is handled separately by the generic
 * {@link ClientboundNearbyNodesPayload} (same wireless-linking payloads Metal Former/Cat Engine use).
 * <p>
 * {@code tierOrdinal} ({@link org.academycraft.academycraft.block.DeveloperTier#ordinal()}) was
 * added so the console's {@code reset} command can pick the right client-side error message
 * ({@code reset_fail_dev} vs {@code reset_fail_other}) without a round trip — it needs to know
 * whether this machine is even ADVANCED-tier before checking coil/factor/level locally.
 */
public record ClientboundDeveloperInfoPayload(BlockPos pos, double energy, double capacity, double cps, int tierOrdinal) implements CustomPacketPayload {

    public static final Type<ClientboundDeveloperInfoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "developer_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundDeveloperInfoPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClientboundDeveloperInfoPayload::pos,
            ByteBufCodecs.DOUBLE, ClientboundDeveloperInfoPayload::energy,
            ByteBufCodecs.DOUBLE, ClientboundDeveloperInfoPayload::capacity,
            ByteBufCodecs.DOUBLE, ClientboundDeveloperInfoPayload::cps,
            ByteBufCodecs.VAR_INT, ClientboundDeveloperInfoPayload::tierOrdinal,
            ClientboundDeveloperInfoPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
