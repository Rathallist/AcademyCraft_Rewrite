package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: the player pressed one of the 4 ability keys while ability mode is activated.
 * Mirrors the original's {@code Controllable.activate(ClientRuntime, int)} registering a
 * {@code KeyDelegate} that actually runs the skill -- this port has no skill effects to run yet
 * (see {@code ability/Skill}'s class doc), so the server just replies with which skill (if any) is
 * bound, same real-feedback-over-silent-no-op pattern as every other placeholder in this project
 * (e.g. {@code AbilityActions.Result} messages).
 */
public record ServerboundTriggerAbilityKeyPayload(int keySlot) implements CustomPacketPayload {

    public static final Type<ServerboundTriggerAbilityKeyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "trigger_ability_key"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundTriggerAbilityKeyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ServerboundTriggerAbilityKeyPayload::keySlot,
                    ServerboundTriggerAbilityKeyPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
