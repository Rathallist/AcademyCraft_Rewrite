package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Player -> server: the attack key (gun trigger) went down / up with a gun in the main hand (weapon.GunTriggers). */
public record ServerboundGunTriggerPayload(boolean down) implements CustomPacketPayload {

    public static final Type<ServerboundGunTriggerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "gun_trigger"));
    public static final StreamCodec<ByteBuf, ServerboundGunTriggerPayload> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(ServerboundGunTriggerPayload::new, ServerboundGunTriggerPayload::down);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
