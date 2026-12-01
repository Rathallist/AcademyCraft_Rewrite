package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: the player just opened MisakaCloud for the first time (its intro animation
 * played), so persist that on {@code TerminalData} — mirrors {@code GuiTutorial}'s {@code firstOpen}
 * flag write, moved server-side since this port's {@code TerminalData} is a synced attachment
 * rather than client-side entity data.
 */
public record ServerboundMarkTutorialOpenedPayload() implements CustomPacketPayload {

    public static final Type<ServerboundMarkTutorialOpenedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "mark_tutorial_opened"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundMarkTutorialOpenedPayload> STREAM_CODEC =
            StreamCodec.unit(new ServerboundMarkTutorialOpenedPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
