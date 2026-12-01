package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;

/**
 * Server → client: draw an iron sand effect (client side: {@code client.particle.IronSandFx}). One
 * small packet per effect instead of one vanilla particle packet per grain -- a single stream is ~100
 * particles.
 * <ul>
 *   <li>{@link #STREAM}: a curved, whip-like ribbon of sand flowing from {@code from} to {@code to}.</li>
 *   <li>{@link #AURA}: sand rising and swirling around {@code from} (the caster's feet) -- the original's
 *   {@code IronSandParticles} surround effect. {@code to} is unused.</li>
 * </ul>
 */
public record ClientboundIronSandFxPayload(byte kind, Vec3 from, Vec3 to, int seed) implements CustomPacketPayload {

    public static final byte STREAM = 0, AURA = 1;

    public static final Type<ClientboundIronSandFxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "iron_sand_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundIronSandFxPayload> STREAM_CODEC =
            StreamCodec.of((buf, p) -> {
                buf.writeByte(p.kind);
                buf.writeVec3(p.from);
                buf.writeVec3(p.to);
                buf.writeInt(p.seed);
            }, buf -> new ClientboundIronSandFxPayload(buf.readByte(), buf.readVec3(), buf.readVec3(), buf.readInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Sends a {@link #STREAM} to {@code caster} and everyone tracking them. */
    public static void stream(ServerPlayer caster, Vec3 from, Vec3 to) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster,
                new ClientboundIronSandFxPayload(STREAM, from, to, caster.getRandom().nextInt()));
    }

    /** Sends an {@link #AURA} around {@code caster} to them and everyone tracking them. */
    public static void aura(ServerPlayer caster) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster,
                new ClientboundIronSandFxPayload(AURA, caster.position(), caster.position(), caster.getRandom().nextInt()));
    }
}
