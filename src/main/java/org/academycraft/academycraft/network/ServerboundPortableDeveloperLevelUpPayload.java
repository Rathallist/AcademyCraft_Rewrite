package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "let me level up", paid for by the {@code DeveloperPortableItem} held in
 * {@code hand}'s own stored energy. Item-scoped counterpart of {@link ServerboundDeveloperLevelUpPayload}.
 */
public record ServerboundPortableDeveloperLevelUpPayload(InteractionHand hand) implements CustomPacketPayload {

    public static final Type<ServerboundPortableDeveloperLevelUpPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "portable_developer_level_up"));

    // See ServerboundPortableDeveloperLearnSkillPayload's STREAM_CODEC comment for why this is
    // inlined rather than a separately-typed field.
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundPortableDeveloperLevelUpPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL.map(
                            b -> b ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
                            hand -> hand == InteractionHand.MAIN_HAND),
                    ServerboundPortableDeveloperLevelUpPayload::hand,
                    ServerboundPortableDeveloperLevelUpPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
