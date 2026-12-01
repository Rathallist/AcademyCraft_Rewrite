package org.academycraft.academycraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server -> owner: the Radio Noise clone status list (from the CloneRegistry, so it includes clones in
 * unloaded chunks and other dimensions, in the owner's chosen order) plus the current network CP regen
 * bonus and, when the network is awakened, its max CP/overload bonus ({@code capacityBonusPercent},
 * -1 = not awakened) and whether overload sharing is on. Opens the network screen, or refreshes it
 * in place if it's already open.
 */
public record ClientboundCloneListPayload(List<Entry> clones, int regenBonusPercent, int networkSize,
                                          int capacityBonusPercent, boolean sharingEnabled) implements CustomPacketPayload {

    public record Entry(UUID id, String name, int level, String dimension, int x, int y, int z, float health,
                        float maxHealth, boolean possessed, byte mode) {
    }

    public static final Type<ClientboundCloneListPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "clone_list"));

    public static final StreamCodec<FriendlyByteBuf, ClientboundCloneListPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.clones.size());
                for (Entry e : p.clones) {
                    buf.writeUUID(e.id());
                    buf.writeUtf(e.name());
                    buf.writeVarInt(e.level());
                    buf.writeUtf(e.dimension());
                    buf.writeInt(e.x());
                    buf.writeInt(e.y());
                    buf.writeInt(e.z());
                    buf.writeFloat(e.health());
                    buf.writeFloat(e.maxHealth());
                    buf.writeBoolean(e.possessed());
                    buf.writeByte(e.mode());
                }
                buf.writeVarInt(p.regenBonusPercent);
                buf.writeVarInt(p.networkSize);
                buf.writeVarInt(p.capacityBonusPercent + 1);
                buf.writeBoolean(p.sharingEnabled);
            },
            buf -> {
                int n = buf.readVarInt();
                List<Entry> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    list.add(new Entry(buf.readUUID(), buf.readUtf(), buf.readVarInt(), buf.readUtf(), buf.readInt(),
                            buf.readInt(), buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readByte()));
                }
                int regen = buf.readVarInt();
                int size = buf.readVarInt();
                int capacity = buf.readVarInt() - 1;
                return new ClientboundCloneListPayload(list, regen, size, capacity, buf.readBoolean());
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
