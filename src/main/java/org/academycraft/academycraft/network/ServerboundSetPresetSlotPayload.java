package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

import java.util.Optional;

/**
 * Client → server: bind (or, with an empty {@code skillId}, clear) one ability-key slot of one
 * preset. Server validates the skill is controllable and actually learned before binding -- see
 * {@code PayloadHandler}'s handler, mirrors the original's {@code PresetEditUI.onEdit} ->
 * {@code PresetData.setPresetFromClient}.
 */
public record ServerboundSetPresetSlotPayload(int presetIndex, int keySlot, Optional<ResourceLocation> skillId) implements CustomPacketPayload {

    public static final Type<ServerboundSetPresetSlotPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "set_preset_slot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSetPresetSlotPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ServerboundSetPresetSlotPayload::presetIndex,
                    ByteBufCodecs.VAR_INT, ServerboundSetPresetSlotPayload::keySlot,
                    ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), ServerboundSetPresetSlotPayload::skillId,
                    ServerboundSetPresetSlotPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
