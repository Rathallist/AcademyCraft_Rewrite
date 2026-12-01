package org.academycraft.academycraft.ability.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Per-player ability-key bindings. Mirrors {@code cn.academy.datapart.PresetData}
 * (reference/AcademyCraft-original/src/main/java/cn/academy/datapart/PresetData.java): 4 presets,
 * each a 4-slot binding of an ability key to a {@code Controllable} (this port's {@link
 * org.academycraft.academycraft.ability.Skill} is the only kind of {@code Controllable} so far, so
 * slots hold a skill {@link ResourceLocation} directly rather than the original's polymorphic
 * {@code Controllable} reference). Empty slots are represented by {@link #EMPTY_SLOT}, a reserved
 * id no real skill can ever have, instead of {@code Optional<ResourceLocation>} -- avoids a
 * per-list-element-optional {@link Codec}, which Mojang's codec combinators don't support cleanly
 * (unlike {@link AbilityData}'s single optional {@code category} field).
 * <p>
 * {@link #activated} mirrors {@code cn.academy.datapart.CPData.isActivated()} -- the original
 * bundles the ability-activation toggle with the CP (Concentration Point) resource pool, which this
 * port hasn't built yet (no skill actually costs or regenerates anything). Kept here instead of a
 * whole new attachment for one boolean: presets and activation are the same "current key-binding
 * mode" concern from the player's perspective, and both gate the same HUD overlay
 * ({@code client.AbilityModeOverlay}).
 * <p>
 * Attached to {@link net.minecraft.world.entity.player.Player} via
 * {@link org.academycraft.academycraft.ability.ModAttachments#PRESET_DATA}. Server-authoritative,
 * mutated via {@code ServerboundSetPresetSlotPayload}/{@code ServerboundSwitchPresetPayload}/
 * {@code ServerboundSetActivatedPayload}, same pattern as every other attachment in this project.
 */
public final class PresetData {

    public static final int MAX_PRESETS = 4;
    public static final int MAX_KEYS = 4;

    public static final ResourceLocation EMPTY_SLOT = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "empty");

    private final List<List<ResourceLocation>> presets;
    private final int activePreset;
    private final boolean activated;

    public PresetData() {
        this(defaultPresets(), 0, false);
    }

    private PresetData(List<List<ResourceLocation>> presets, int activePreset, boolean activated) {
        this.presets = presets;
        this.activePreset = activePreset;
        this.activated = activated;
    }

    private static List<List<ResourceLocation>> defaultPresets() {
        List<List<ResourceLocation>> presets = new ArrayList<>();
        for (int i = 0; i < MAX_PRESETS; i++) {
            presets.add(new ArrayList<>(Collections.nCopies(MAX_KEYS, EMPTY_SLOT)));
        }
        return presets;
    }

    private static final Codec<List<ResourceLocation>> PRESET_CODEC = ResourceLocation.CODEC.listOf();

    public static final Codec<PresetData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            PRESET_CODEC.listOf().optionalFieldOf("presets", defaultPresets()).forGetter(d -> d.presets),
            Codec.INT.optionalFieldOf("active_preset", 0).forGetter(d -> d.activePreset),
            Codec.BOOL.optionalFieldOf("activated", false).forGetter(d -> d.activated)
    ).apply(instance, PresetData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PresetData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.collection(ArrayList::new, ResourceLocation.STREAM_CODEC)),
            d -> d.presets,
            ByteBufCodecs.VAR_INT, d -> d.activePreset,
            ByteBufCodecs.BOOL, d -> d.activated,
            PresetData::new
    );

    public int getActivePreset() {
        return activePreset;
    }

    public boolean isActivated() {
        return activated;
    }

    /** The skill bound to {@code keySlot} in preset {@code presetIndex}, or {@code null} if empty. */
    @Nullable
    public ResourceLocation getBound(int presetIndex, int keySlot) {
        ResourceLocation id = presets.get(presetIndex).get(keySlot);
        return EMPTY_SLOT.equals(id) ? null : id;
    }

    public List<ResourceLocation> getPresetSlots(int presetIndex) {
        return List.copyOf(presets.get(presetIndex));
    }

    public boolean isBoundInPreset(int presetIndex, ResourceLocation skillId) {
        return presets.get(presetIndex).contains(skillId);
    }

    public PresetData withBinding(int presetIndex, int keySlot, @Nullable ResourceLocation skillId) {
        List<List<ResourceLocation>> next = copyPresets();
        next.get(presetIndex).set(keySlot, skillId == null ? EMPTY_SLOT : skillId);
        return new PresetData(next, activePreset, activated);
    }

    public PresetData withActivePreset(int index) {
        return new PresetData(presets, Math.floorMod(index, MAX_PRESETS), activated);
    }

    public PresetData withActivated(boolean activated) {
        return new PresetData(presets, activePreset, activated);
    }

    private List<List<ResourceLocation>> copyPresets() {
        List<List<ResourceLocation>> next = new ArrayList<>();
        for (List<ResourceLocation> preset : presets) {
            next.add(new ArrayList<>(preset));
        }
        return next;
    }
}
