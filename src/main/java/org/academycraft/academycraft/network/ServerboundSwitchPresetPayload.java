package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: switch the player's active preset to {@code index} (wraps mod
 * {@code PresetData.MAX_PRESETS}, see {@code PresetData.withActivePreset}). Sent both by
 * {@code KeyBindings.SWITCH_PRESET} (cycles +1) and by clicking a page tab in
 * {@code client.screen.PresetEditScreen}.
 */
public record ServerboundSwitchPresetPayload(int index) implements CustomPacketPayload {

    public static final Type<ServerboundSwitchPresetPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "switch_preset"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSwitchPresetPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ServerboundSwitchPresetPayload::index,
                    ServerboundSwitchPresetPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
