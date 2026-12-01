package org.academycraft.academycraft.ability.clone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-wide source of truth for every Radio Noise clone, per owner. The entity alone can't be the
 * record: the status list, CP regen bonus and overload sacrifice must all work on clones sitting in
 * unloaded chunks. Stored in the overworld's data storage.
 * <p>
 * Clones refresh their own record periodically while loaded; a record whose clone was killed while
 * unloaded (sacrificed) is flagged {@link CloneRecord#dead}, and the entity removes itself on load.
 */
public final class CloneRegistry extends SavedData {

    private static final String NAME = "academycraft_clones";

    public static final class CloneRecord {
        public final UUID id;
        public int level;
        public ResourceKey<Level> dimension;
        public BlockPos pos;
        public float health;
        public float maxHealth;
        public boolean possessed;
        public boolean dead;
        public int mode;
        /** Player-given name ("" = unnamed). Shown on the clone's name tag and in network messages. */
        public String name = "";

        CloneRecord(UUID id, int level, ResourceKey<Level> dimension, BlockPos pos, float health, float maxHealth) {
            this.id = id;
            this.level = level;
            this.dimension = dimension;
            this.pos = pos;
            this.health = health;
            this.maxHealth = maxHealth;
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("id", id);
            tag.putInt("level", level);
            tag.putString("dim", dimension.location().toString());
            tag.putInt("x", pos.getX());
            tag.putInt("y", pos.getY());
            tag.putInt("z", pos.getZ());
            tag.putFloat("health", health);
            tag.putFloat("max_health", maxHealth);
            tag.putBoolean("possessed", possessed);
            tag.putBoolean("dead", dead);
            tag.putInt("mode", mode);
            tag.putString("name", name);
            return tag;
        }

        static CloneRecord load(CompoundTag tag) {
            CloneRecord r = new CloneRecord(tag.getUUID("id"), tag.getInt("level"),
                    ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("dim"))),
                    new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z")),
                    tag.getFloat("health"), tag.getFloat("max_health"));
            r.possessed = tag.getBoolean("possessed");
            r.dead = tag.getBoolean("dead");
            r.mode = tag.getInt("mode");
            r.name = tag.getString("name");
            return r;
        }
    }

    // Per owner, in list order -- which is also the overload sacrifice priority (last = first to die).
    private final Map<UUID, Map<UUID, CloneRecord>> byOwner = new LinkedHashMap<>();
    /** Owners who turned awakened overload sharing off. */
    private final Set<UUID> sharingOff = new HashSet<>();

    public static CloneRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CloneRegistry::new, CloneRegistry::load, null), NAME);
    }

    private static CloneRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        CloneRegistry registry = new CloneRegistry();
        for (Tag ownerEntry : tag.getList("owners", Tag.TAG_COMPOUND)) {
            CompoundTag ownerTag = (CompoundTag) ownerEntry;
            UUID owner = ownerTag.getUUID("owner");
            Map<UUID, CloneRecord> clones = new LinkedHashMap<>();
            for (Tag cloneEntry : ownerTag.getList("clones", Tag.TAG_COMPOUND)) {
                CloneRecord r = CloneRecord.load((CompoundTag) cloneEntry);
                clones.put(r.id, r);
            }
            registry.byOwner.put(owner, clones);
        }
        for (Tag t : tag.getList("sharing_off", Tag.TAG_INT_ARRAY)) {
            registry.sharingOff.add(NbtUtils.loadUUID(t));
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag owners = new ListTag();
        byOwner.forEach((owner, clones) -> {
            CompoundTag ownerTag = new CompoundTag();
            ownerTag.putUUID("owner", owner);
            ListTag list = new ListTag();
            clones.values().forEach(r -> list.add(r.save()));
            ownerTag.put("clones", list);
            owners.add(ownerTag);
        });
        tag.put("owners", owners);
        ListTag off = new ListTag();
        sharingOff.forEach(u -> off.add(NbtUtils.createUUID(u)));
        tag.put("sharing_off", off);
        return tag;
    }

    /** Creates or refreshes a clone's record. */
    public void update(UUID owner, UUID clone, int level, ResourceKey<Level> dim, BlockPos pos, float health, float maxHealth, int mode) {
        CloneRecord r = byOwner.computeIfAbsent(owner, k -> new LinkedHashMap<>())
                .computeIfAbsent(clone, k -> new CloneRecord(clone, level, dim, pos, health, maxHealth));
        r.level = level;
        r.dimension = dim;
        r.pos = pos;
        r.health = health;
        r.maxHealth = maxHealth;
        r.mode = mode;
        setDirty();
    }

    public void setPossessed(UUID owner, UUID clone, boolean possessed) {
        CloneRecord r = find(owner, clone);
        if (r != null) {
            r.possessed = possessed;
            setDirty();
        }
    }

    /** Sacrificed: drops out of {@link #clonesOf} now; the entity cleans the record up when it next ticks. */
    public void markDead(UUID owner, UUID clone) {
        CloneRecord r = find(owner, clone);
        if (r != null) {
            r.dead = true;
            setDirty();
        }
    }

    public void rename(UUID owner, UUID clone, String name) {
        CloneRecord r = find(owner, clone);
        if (r != null) {
            r.name = name;
            setDirty();
        }
    }

    /** Moves a clone {@code delta} places in its owner's list (negative = up). */
    public void move(UUID owner, UUID clone, int delta) {
        Map<UUID, CloneRecord> clones = byOwner.get(owner);
        if (clones == null || !clones.containsKey(clone)) {
            return;
        }
        List<CloneRecord> order = new ArrayList<>(clones.values());
        int from = order.indexOf(clones.get(clone));
        int to = Math.max(0, Math.min(order.size() - 1, from + delta));
        if (from == to) {
            return;
        }
        order.add(to, order.remove(from));
        clones.clear();
        order.forEach(r -> clones.put(r.id, r));
        setDirty();
    }

    public boolean isSharingEnabled(UUID owner) {
        return !sharingOff.contains(owner);
    }

    public void setSharingEnabled(UUID owner, boolean enabled) {
        if (enabled ? sharingOff.remove(owner) : sharingOff.add(owner)) {
            setDirty();
        }
    }

    public void remove(UUID owner, UUID clone) {
        Map<UUID, CloneRecord> clones = byOwner.get(owner);
        if (clones != null && clones.remove(clone) != null) {
            setDirty();
        }
    }

    public CloneRecord find(UUID owner, UUID clone) {
        Map<UUID, CloneRecord> clones = byOwner.get(owner);
        return clones == null ? null : clones.get(clone);
    }

    /** Living clones of {@code owner}, in creation order. */
    public List<CloneRecord> clonesOf(UUID owner) {
        Map<UUID, CloneRecord> clones = byOwner.get(owner);
        if (clones == null) {
            return Collections.emptyList();
        }
        List<CloneRecord> alive = new ArrayList<>();
        for (CloneRecord r : clones.values()) {
            if (!r.dead) {
                alive.add(r);
            }
        }
        return alive;
    }
}
