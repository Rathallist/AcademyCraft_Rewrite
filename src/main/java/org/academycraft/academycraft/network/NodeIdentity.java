package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A Node's own broadcastable identity — {@code GuiNode.scala}'s "Information" section
 * (owner/node_name/password property rows) — bundled into its own small record so the outer
 * {@link ClientboundNearbyMatricesPayload} doesn't exceed {@link StreamCodec#composite}'s 6-field
 * limit. Distinct from any Matrix ssid/password this Node might be linked to (left side of the
 * Wireless page) -- this is the Node's own name/password that Users connect to it with.
 */
public record NodeIdentity(String owner, String nodeName, String password, boolean canEdit) {

    public static final StreamCodec<RegistryFriendlyByteBuf, NodeIdentity> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, NodeIdentity::owner,
            ByteBufCodecs.STRING_UTF8, NodeIdentity::nodeName,
            ByteBufCodecs.STRING_UTF8, NodeIdentity::password,
            ByteBufCodecs.BOOL, NodeIdentity::canEdit,
            NodeIdentity::new
    );
}
