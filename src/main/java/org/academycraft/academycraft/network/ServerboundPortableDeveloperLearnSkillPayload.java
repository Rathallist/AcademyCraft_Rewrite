package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "let me learn this skill", paid for by the {@code DeveloperPortableItem} held
 * in {@code hand}'s own stored energy. Item-scoped counterpart of
 * {@link ServerboundDeveloperLearnSkillPayload} (block-scoped) -- also enforces the portable
 * item's level-1/2-only cap server-side (see {@code DeveloperPortableItem.LEVEL_CAP}), the actual
 * source of truth behind the client's greyed-out Learn button.
 */
public record ServerboundPortableDeveloperLearnSkillPayload(InteractionHand hand, ResourceLocation skillId) implements CustomPacketPayload {

    public static final Type<ServerboundPortableDeveloperLearnSkillPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "portable_developer_learn_skill"));

    // Inlined directly into composite() (rather than a separately-typed field) so the map()'s
    // resulting StreamCodec<ByteBuf, InteractionHand> can satisfy composite()'s wildcarded
    // StreamCodec<? super RegistryFriendlyByteBuf, ...> parameter -- ByteBuf being a supertype of
    // RegistryFriendlyByteBuf is exactly what that wildcard allows, but generics are invariant for
    // an exact field type, so a named StreamCodec<RegistryFriendlyByteBuf, InteractionHand> field
    // wouldn't compile the same assignment.
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundPortableDeveloperLearnSkillPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL.map(
                            b -> b ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
                            hand -> hand == InteractionHand.MAIN_HAND),
                    ServerboundPortableDeveloperLearnSkillPayload::hand,
                    ResourceLocation.STREAM_CODEC, ServerboundPortableDeveloperLearnSkillPayload::skillId,
                    ServerboundPortableDeveloperLearnSkillPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
