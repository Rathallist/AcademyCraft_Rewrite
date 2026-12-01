package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "start a Reset develop session against the {@code DeveloperPortableItem} held
 * in {@code hand}". Item-scoped counterpart of {@link ServerboundDeveloperStartResetPayload}. In
 * practice this can never actually succeed -- {@code DevelopActionReset.canReset} requires
 * {@code DeveloperTier.ADVANCED}, and the portable item is always {@code DeveloperTier.PORTABLE} --
 * but the console still needs to route the command somewhere when held in a portable context, and
 * the resulting {@code reset_fail_dev} message is exactly the original's own real behavior there.
 */
public record ServerboundPortableDeveloperStartResetPayload(InteractionHand hand) implements CustomPacketPayload {

    public static final Type<ServerboundPortableDeveloperStartResetPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "portable_developer_start_reset"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundPortableDeveloperStartResetPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL.map(
                            b -> b ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
                            hand -> hand == InteractionHand.MAIN_HAND),
                    ServerboundPortableDeveloperStartResetPayload::hand,
                    ServerboundPortableDeveloperStartResetPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
