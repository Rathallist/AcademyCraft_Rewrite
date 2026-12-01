package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "let me learn this skill". Stands in for the original's physical Ability
 * Developer minigame reaching completion ({@code DevelopActionSkill.onLearned}).
 */
public record ServerboundRequestLearnSkillPayload(ResourceLocation skillId) implements CustomPacketPayload {

    public static final Type<ServerboundRequestLearnSkillPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "request_learn_skill"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRequestLearnSkillPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ResourceLocation.STREAM_CODEC, ServerboundRequestLearnSkillPayload::skillId,
                    ServerboundRequestLearnSkillPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
