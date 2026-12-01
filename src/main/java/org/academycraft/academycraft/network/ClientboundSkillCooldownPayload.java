package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server → client: a skill's real cooldown (see {@code ability.CooldownTracker}, which is
 * server-only in-memory state, invisible to the client otherwise) just started. Sent to the
 * activating player alone right after {@code CooldownTracker.setCooldown} in a skill's
 * {@code Skill#activate}. The client stores the receipt tick + duration locally and counts down
 * using its own {@code ClientLevel} game time -- close enough for a UI cooldown wipe, no need for
 * a tick-exact resync.
 */
public record ClientboundSkillCooldownPayload(ResourceLocation skillId, int cooldownTicks) implements CustomPacketPayload {

    public static final Type<ClientboundSkillCooldownPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "skill_cooldown"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundSkillCooldownPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ResourceLocation.STREAM_CODEC, ClientboundSkillCooldownPayload::skillId,
                    ByteBufCodecs.VAR_INT, ClientboundSkillCooldownPayload::cooldownTicks,
                    ClientboundSkillCooldownPayload::new
            );

    /** The payload for a cooldown just set via {@code CooldownTracker.setCooldown} (same scaling). */
    public static ClientboundSkillCooldownPayload scaled(java.util.UUID player, ResourceLocation skillId, int cooldownTicks) {
        return new ClientboundSkillCooldownPayload(skillId,
                org.academycraft.academycraft.ability.CooldownTracker.scale(player, cooldownTicks));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
