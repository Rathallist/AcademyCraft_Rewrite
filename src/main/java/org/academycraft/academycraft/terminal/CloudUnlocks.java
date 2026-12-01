package org.academycraft.academycraft.terminal;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.VanillaCategories;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.item.ItemApp;
import org.academycraft.academycraft.item.ModItems;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Misaka Cloud page unlocks -- the original's {@code TutorialInit} conditions ({@code itemObtained},
 * any one of a page's items unlocks it), ported for real this time (they used to be permanently
 * locked), plus conditions for the new pages (user design 2026-11-11: Radio Noise needs Electromaster
 * level 2+, the Cloning Tank needs its schematic or Electromaster level 2+, ...).
 * <p>
 * The server checks each still-locked page every {@link #CHECK_INTERVAL} ticks and remembers what was
 * unlocked in the persisted, synced {@link Data} attachment -- "obtained once" stays unlocked after
 * the item is gone, like the original.
 */
public final class CloudUnlocks {

    private static final int CHECK_INTERVAL = 40;

    /** Pages gated by a condition, in sidebar order. Pages not listed here are always readable. */
    public static final Map<String, Predicate<ServerPlayer>> CONDITIONS = new LinkedHashMap<>();

    static {
        CONDITIONS.put("electromaster", p -> isElectromaster(p, 1));
        CONDITIONS.put("iron_sand", p -> has(p, ModItems.IRON_POWDER.get(), ModItems.IRON_SAND_JAR.get(), ModItems.IRON_SAND_LAYER.get())
                || learned(p, "iron_sand_manipulation"));
        CONDITIONS.put("radio_noise", p -> isElectromaster(p, 2));
        CONDITIONS.put("cloning_tank", p -> isElectromaster(p, 2) || knowsSchematic(p, "cloning_tank") || knowsSchematic(p, "cloning_tank_advanced"));
        CONDITIONS.put("fabricator", p -> has(p, ModItems.FABRICATOR.get(), ModItems.SCHEMATIC.get())
                || !p.getData(ModAttachments.SCHEMATIC_DATA).all().isEmpty());
        CONDITIONS.put("ores", p -> has(p, ModBlocks.CONSTRAINT_METAL.get(), ModBlocks.IMAGSIL_ORE.get(),
                ModBlocks.CRYSTAL_ORE.get(), ModBlocks.RESO_ORE.get()));
        CONDITIONS.put("phase_generator", p -> has(p, ModBlocks.PHASE_GEN.get()));
        CONDITIONS.put("solar_generator", p -> has(p, ModBlocks.SOLAR_GEN.get()));
        CONDITIONS.put("wind_generator", p -> has(p, ModBlocks.WINDGEN_BASE.get(), ModItems.WINDGEN_FAN.get(),
                ModBlocks.WINDGEN_MAIN.get(), ModBlocks.WINDGEN_PILLAR.get()));
        CONDITIONS.put("metal_former", p -> has(p, ModBlocks.METAL_FORMER.get()));
        CONDITIONS.put("imag_fusor", p -> has(p, ModBlocks.IMAG_FUSOR.get()));
        CONDITIONS.put("terminal", p -> has(p, ModItems.TERMINAL_INSTALLER.get())
                || p.getInventory().items.stream().anyMatch(s -> s.getItem() instanceof ItemApp));
        CONDITIONS.put("ability_developer", p -> has(p, ModItems.DEVELOPER_PORTABLE.get(), ModBlocks.ABILITY_DEVELOPER.get(),
                ModBlocks.ABILITY_DEVELOPER_ADVANCED.get()));
    }

    private CloudUnlocks() {
    }

    private static boolean has(ServerPlayer player, ItemLike... items) {
        for (ItemStack stack : player.getInventory().items) {
            for (ItemLike item : items) {
                if (!stack.isEmpty() && stack.is(item.asItem())) {
                    return true;
                }
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            for (ItemLike item : items) {
                if (stack.is(item.asItem())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isElectromaster(ServerPlayer player, int minLevel) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        return data.hasCategory() && VanillaCategories.ELECTROMASTER.getId().equals(data.getCategory()) && data.getLevel() >= minLevel;
    }

    private static boolean learned(ServerPlayer player, String skill) {
        return player.getData(ModAttachments.ABILITY_DATA).isSkillLearned(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, skill));
    }

    private static boolean knowsSchematic(ServerPlayer player, String schematic) {
        return player.getData(ModAttachments.SCHEMATIC_DATA).isUnlocked(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, schematic));
    }

    /** Called from {@code Academycraft.onPlayerTick}. */
    public static void tick(ServerPlayer player) {
        if (player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        Data data = player.getData(TerminalAttachments.CLOUD_UNLOCKS);
        boolean changed = false;
        for (Map.Entry<String, Predicate<ServerPlayer>> e : CONDITIONS.entrySet()) {
            if (!data.isUnlocked(e.getKey()) && e.getValue().test(player)) {
                data.unlock(e.getKey());
                changed = true;
            }
        }
        if (changed) {
            player.syncData(TerminalAttachments.CLOUD_UNLOCKS);
        }
    }

    /** Persisted, synced set of unlocked page ids. */
    public static final class Data {
        public static final Codec<Data> CODEC = Codec.STRING.listOf().xmap(l -> new Data(new LinkedHashSet<>(l)), d -> List.copyOf(d.ids));
        public static final StreamCodec<ByteBuf, Data> STREAM_CODEC = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list())
                .map(l -> new Data(new LinkedHashSet<>(l)), d -> List.copyOf(d.ids));

        private final Set<String> ids;

        public Data() {
            this(new LinkedHashSet<>());
        }

        private Data(Set<String> ids) {
            this.ids = ids;
        }

        public boolean isUnlocked(String id) {
            return ids.contains(id);
        }

        void unlock(String id) {
            ids.add(id);
        }
    }
}
