package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: "let me learn this skill", paid for by the Ability Developer block at
 * {@code pos}'s energy buffer. Block-scoped counterpart of
 * {@link ServerboundRequestLearnSkillPayload} (which stays energy-free, for the future Portable
 * Developer item).
 */
public record ServerboundDeveloperLearnSkillPayload(BlockPos pos, ResourceLocation skillId) implements CustomPacketPayload {

    public static final Type<ServerboundDeveloperLearnSkillPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "developer_learn_skill"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundDeveloperLearnSkillPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundDeveloperLearnSkillPayload::pos,
                    ResourceLocation.STREAM_CODEC, ServerboundDeveloperLearnSkillPayload::skillId,
                    ServerboundDeveloperLearnSkillPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
