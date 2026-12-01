package org.academycraft.academycraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.academycraft.academycraft.Academycraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> owner: Radio Noise shared vision -- boxes to outline through walls: hostile mobs near the
 * owner's loaded clones ({@code hostile}) and the clones themselves. Replaces the previous set (an
 * empty list clears it). See {@code ability.clone.CloneNetwork} / {@code client.CloneVisionRenderer}.
 */
public record ClientboundCloneVisionPayload(List<Mark> marks) implements CustomPacketPayload {

    public record Mark(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, boolean hostile) {
        public static Mark of(Entity e, boolean hostile) {
            var b = e.getBoundingBox();
            return new Mark((float) b.minX, (float) b.minY, (float) b.minZ, (float) b.maxX, (float) b.maxY, (float) b.maxZ, hostile);
        }
    }

    public static final Type<ClientboundCloneVisionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "clone_vision"));

    public static final StreamCodec<FriendlyByteBuf, ClientboundCloneVisionPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.marks.size());
                for (Mark m : p.marks) {
                    buf.writeFloat(m.minX());
                    buf.writeFloat(m.minY());
                    buf.writeFloat(m.minZ());
                    buf.writeFloat(m.maxX());
                    buf.writeFloat(m.maxY());
                    buf.writeFloat(m.maxZ());
                    buf.writeBoolean(m.hostile());
                }
            },
            buf -> {
                int n = buf.readVarInt();
                List<Mark> marks = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    marks.add(new Mark(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                            buf.readFloat(), buf.readBoolean()));
                }
                return new ClientboundCloneVisionPayload(marks);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
