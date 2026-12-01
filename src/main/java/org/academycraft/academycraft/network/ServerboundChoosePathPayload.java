package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.Skill;

/**
 * Client → server: the player's one-time choice of which Electromaster branch to abandon at level 3
 * (see {@code AbilityDeveloperScreen}'s {@code PATH_CHOICE} modal and
 * {@code AbilityData#setAbandonedPath}) -- the other two paths remain learnable past level 3.
 */
public record ServerboundChoosePathPayload(Skill.SkillPath abandonedPath) implements CustomPacketPayload {

    public static final Type<ServerboundChoosePathPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "choose_path"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundChoosePathPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT.map(i -> Skill.SkillPath.values()[i], Enum::ordinal),
                    ServerboundChoosePathPayload::abandonedPath,
                    ServerboundChoosePathPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
