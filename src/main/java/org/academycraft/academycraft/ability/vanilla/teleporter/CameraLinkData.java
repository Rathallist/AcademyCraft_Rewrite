package org.academycraft.academycraft.ability.vanilla.teleporter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Cameras a player is linked to (user 2026-12-01): your OWN Personal Cameras (right-click one) and city cameras taken
 * over with the Camera Hacking Tool. Each link remembers where the camera was (the Cameras app lists it even when it's
 * far away / unloaded). Viewed through the Data Terminal's Cameras app (contract.CameraService); an Asport user can
 * teleport from the view. Persisted (server only), kept on death.
 */
public final class CameraLinkData {

    public static final int MAX_LINKS = 32;

    public static final int MAX_NAME = 24;

    /** {@code name}: set by the player in the Cameras app ("" = default "Personal / Hacked camera #n"). */
    public record Link(UUID camera, ResourceKey<Level> dimension, BlockPos pos, boolean hacked, String name) {
        static final Codec<Link> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("camera").forGetter(Link::camera),
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dim").forGetter(Link::dimension),
                BlockPos.CODEC.fieldOf("pos").forGetter(Link::pos),
                Codec.BOOL.optionalFieldOf("hacked", false).forGetter(Link::hacked),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Link::name)
        ).apply(i, Link::new));

        public Link(UUID camera, ResourceKey<Level> dimension, BlockPos pos, boolean hacked) {
            this(camera, dimension, pos, hacked, "");
        }
    }

    /** Old saves (plain UUID list, dev command only) are dropped -- lenient field. */
    public static final Codec<CameraLinkData> CODEC = Codec.withAlternative(
            Link.CODEC.listOf().xmap(CameraLinkData::new, d -> new ArrayList<>(d.links)),
            UUIDUtil.CODEC.listOf().xmap(old -> new CameraLinkData(), d -> List.of()));

    private final List<Link> links = new ArrayList<>();

    public CameraLinkData() {
    }

    private CameraLinkData(List<Link> list) {
        list.stream().limit(MAX_LINKS).forEach(links::add);
    }

    public List<Link> links() {
        return List.copyOf(links);
    }

    public boolean has(UUID camera) {
        return links.stream().anyMatch(l -> l.camera().equals(camera));
    }

    /** Adds (or refreshes the position of) a link -- keeping its name and place in the list; false when full. */
    public boolean link(Link link) {
        for (int i = 0; i < links.size(); i++) {
            Link old = links.get(i);
            if (old.camera().equals(link.camera())) {
                links.set(i, new Link(link.camera(), link.dimension(), link.pos(), link.hacked(), old.name()));
                return true;
            }
        }
        if (links.size() >= MAX_LINKS) {
            return false;
        }
        links.add(link);
        return true;
    }

    public void rename(int index, String name) {
        if (index >= 0 && index < links.size()) {
            String n = name.strip();
            if (n.length() > MAX_NAME) {
                n = n.substring(0, MAX_NAME);
            }
            Link l = links.get(index);
            links.set(index, new Link(l.camera(), l.dimension(), l.pos(), l.hacked(), n));
        }
    }

    public void unlink(UUID camera) {
        links.removeIf(l -> l.camera().equals(camera));
    }

    public void clear() {
        links.clear();
    }
}
