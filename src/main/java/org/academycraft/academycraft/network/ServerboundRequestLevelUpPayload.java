package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "let me level up (or, if I have no category yet, assign me one)". Stands in
 * for the original's physical Ability Developer minigame reaching completion
 * ({@code DevelopActionLevel.onLearned}).
 */
public record ServerboundRequestLevelUpPayload() implements CustomPacketPayload {

    public static final Type<ServerboundRequestLevelUpPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "request_level_up"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRequestLevelUpPayload> STREAM_CODEC =
            StreamCodec.unit(new ServerboundRequestLevelUpPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
