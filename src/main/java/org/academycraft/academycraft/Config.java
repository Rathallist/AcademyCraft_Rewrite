package org.academycraft.academycraft;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// An example config class. This is not required, but it's a good idea to have one to keep your config organized.
// Demonstrates how to use Neo's config APIs
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.MOD)
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.BooleanValue LOG_DIRT_BLOCK = BUILDER.comment("Whether to log the dirt block on common setup").define("logDirtBlock", true);

    private static final ModConfigSpec.IntValue MAGIC_NUMBER = BUILDER.comment("A magic number").defineInRange("magicNumber", 42, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.ConfigValue<String> MAGIC_NUMBER_INTRODUCTION = BUILDER.comment("What you want the introduction message to be for the magic number").define("magicNumberIntroduction", "The magic number is... ");

    // a list of strings that are treated as resource locations for items
    private static final ModConfigSpec.ConfigValue<List<? extends String>> ITEM_STRINGS = BUILDER.comment("A list of items to log on common setup.").defineListAllowEmpty("items", List.of("minecraft:iron_ingot"), Config::validateItemName);

    static final ModConfigSpec SPEC = BUILDER.build();

    public static boolean logDirtBlock;
    public static int magicNumber;
    public static String magicNumberIntroduction;
    public static Set<Item> items;

    private static boolean validateItemName(final Object obj) {
        return obj instanceof String itemName && BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(itemName));
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        // This handler fires for every registered spec's Loading/Reloading event (COMMON and, now,
        // CLIENT) — without this check it would try to read COMMON-only values while the CLIENT
        // spec is what's actually loading (or vice versa), which throws before that spec's own
        // values are readable.
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        logDirtBlock = LOG_DIRT_BLOCK.get();
        magicNumber = MAGIC_NUMBER.get();
        magicNumberIntroduction = MAGIC_NUMBER_INTRODUCTION.get();

        // convert the list of strings into a set of items
        items = ITEM_STRINGS.get().stream().map(itemName -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemName))).collect(Collectors.toSet());
    }

    // --- Client-side ability behavior toggles, editable from the Data Terminal's Settings app ---
    // Mirrors cn.academy.ability.ctrl.ClientHandler's "generic" checkbox properties
    // (attackPlayer/destroyBlocks/headsOrTails/useMouseWheel), stored in the original's own mod
    // config file rather than a lambdalib2 SettingsUI-backed Forge Configuration category.
    private static final ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.BooleanValue ATTACK_PLAYER = CLIENT_BUILDER
            .comment("Whether abilities are allowed to damage other players").define("attackPlayer", true);
    private static final ModConfigSpec.BooleanValue DESTROY_BLOCKS = CLIENT_BUILDER
            .comment("Whether abilities are allowed to destroy blocks").define("destroyBlocks", true);
    private static final ModConfigSpec.BooleanValue HEADS_OR_TAILS = CLIENT_BUILDER
            .comment("Whether ability activation uses the alternate 'heads or tails' input mode").define("headsOrTails", false);
    private static final ModConfigSpec.BooleanValue USE_MOUSE_WHEEL = CLIENT_BUILDER
            .comment("Whether the mouse wheel can be used to switch ability presets").define("useMouseWheel", true);

    public static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    public static boolean attackPlayer() {
        return ATTACK_PLAYER.get();
    }

    public static void setAttackPlayer(boolean value) {
        ATTACK_PLAYER.set(value);
        CLIENT_SPEC.save();
    }

    public static boolean destroyBlocks() {
        return DESTROY_BLOCKS.get();
    }

    public static void setDestroyBlocks(boolean value) {
        DESTROY_BLOCKS.set(value);
        CLIENT_SPEC.save();
    }

    public static boolean headsOrTails() {
        return HEADS_OR_TAILS.get();
    }

    public static void setHeadsOrTails(boolean value) {
        HEADS_OR_TAILS.set(value);
        CLIENT_SPEC.save();
    }

    public static boolean useMouseWheel() {
        return USE_MOUSE_WHEEL.get();
    }

    public static void setUseMouseWheel(boolean value) {
        USE_MOUSE_WHEEL.set(value);
        CLIENT_SPEC.save();
    }
}
