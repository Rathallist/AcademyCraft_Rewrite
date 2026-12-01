package org.academycraft.academycraft.contract;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import org.academycraft.academycraft.city.ItemValues;
import org.academycraft.academycraft.item.ModItems;

/**
 * Every shop's stock and the clerks' buy-back list. Common code: client and server build the SAME list (item registry
 * walked by numeric id, which the client gets synced from the server), so payloads only carry an entry index and the
 * server re-validates it with {@link #accepts}.
 *
 * <p>Feedback pass 2026-11-15 (user): the city sells "pretty much anything", sorted by type with a search bar, but
 * most of it gated -- DANGEROUS items behind the player's rank, SPECIAL items behind an affiliation. So the catalog
 * is now generated from the whole item registry:
 * <ul>
 *   <li>{@link Category} from code-side item properties (class, components, block type, id keywords) -- not tags,
 *   which aren't bound yet when the catalog may first be built.</li>
 *   <li>Price per single item: {@link #MOD} table / material + piece count for gear / storage block = 9x its item /
 *   food value / rarity, never below {@link ItemValues} (so a clerk never buys back above cost).</li>
 *   <li>Rank: {@link #dangerRank} (explosives, fire, end-game items, harmful splash potions...), or the {@link #MOD}
 *   table. Armour is ungated; weapons ({@link #isWeapon}) are never sold; bows/arrows only by the sports academy.</li>
 *   <li>Affiliation: the {@link #MOD} table (+ a few premium vanilla items) -- those items are only sold to members,
 *   at their school/institute counter or through the Shop app.</li>
 *   <li>{@link #EXCLUDED} + all ores (Fortune would turn bought ore into profit): creative/technical items, quest items (research_data counts for RETRIEVE missions),
 *   city infrastructure (Network Terminal, gates, Screening Device, vending machines), the Data Terminal installer,
 *   schematics (found in cities only), spawn eggs.</li>
 * </ul>
 * Where an item is sold: the general store clerk = entries with no affiliation; a members' counter = that
 * affiliation's entries; the Shop app ({@link Shop#MARKET}) = both, for your own affiliation(s). Entries above your
 * rank are hidden (the UI just counts them). Vending machines keep their own small list.
 */
public final class ShopCatalog {

    public static final float SELL_RATE = 0.4f, SPECIALTY_RATE = 0.6f;
    /** Most stacks one purchase may buy (clerk: into the inventory; app: one delivery order per stack). */
    public static final int MAX_STACKS = 9;

    // ---- shops ------------------------------------------------------------------------------------------------

    public enum Shop {
        GENERAL(null), VENDING(null),
        NAGATENJOUKI(Affiliation.NAGATENJOUKI), KIRIGAOKA(Affiliation.KIRIGAOKA), TOKIWADAI(Affiliation.TOKIWADAI),
        SPORTS_ACADEMY(Affiliation.SPORTS_ACADEMY), ROBOTICS_LAB(Affiliation.ROBOTICS_LAB), BIOTECH_CENTER(Affiliation.BIOTECH_CENTER), ABILITY_INSTITUTE(Affiliation.ABILITY_INSTITUTE),
        /** The Shop app: general stock + the specials of the player's own affiliation(s). */
        MARKET(null),
        /** Law groups' counters (Phase 6b): Judgment branch office / Reformatory yard. Appended: ids are ordinals. */
        JUDGMENT(Affiliation.JUDGMENT), ANTI_SKILL(Affiliation.ANTI_SKILL),
        /** Dark Side black markets (at a broker, in person only; never in the Shop app). Appended: ids are ordinals. */
        ITEM_MARKET(Affiliation.ITEM), SCHOOL_MARKET(Affiliation.SCHOOL_UNIT), GROUP_MARKET(Affiliation.GROUP);

        /** Members-only counters: the affiliation. Null = open to everyone. */
        @Nullable
        public final Affiliation affiliation;

        Shop(@Nullable Affiliation affiliation) {
            this.affiliation = affiliation;
        }

        /** The clerk shop for a counter: null affiliation = the general store. */
        @Nullable
        public static Shop of(@Nullable Affiliation a) {
            if (a == null) {
                return GENERAL;
            }
            for (Shop s : values()) {
                if (s.affiliation == a) {
                    return s;
                }
            }
            return null;
        }

        public static Shop byId(int id) {
            return id >= 0 && id < values().length ? values()[id] : GENERAL;
        }

        public String langKey() {
            if (affiliation != null && affiliation.kind == Affiliation.Kind.DARK_SIDE) {
                return "shop.academycraft.black_market";
            }
            return affiliation != null ? "shop.academycraft.members_shop" : "shop.academycraft." + name().toLowerCase(Locale.ROOT);
        }

        /** Entry list this shop indexes into (vending machines have their own). */
        public List<Entry> entries() {
            return this == VENDING ? vending() : all();
        }

        /** Items this shop pays {@link #SPECIALTY_RATE} for. */
        public boolean isSpecialty(Item item) {
            Set<Item> s = ShopCatalog.specialties().get(this);
            return s != null && s.contains(item);
        }
    }

    // ---- categories -------------------------------------------------------------------------------------------

    public enum Category {
        BUILDING("stone_bricks"), DECOR("cyan_wool"), NATURE("oak_sapling"), FUNCTIONAL("crafting_table"),
        REDSTONE("redstone"), TOOLS("iron_pickaxe"), COMBAT("iron_sword"), FOOD("bread"), POTIONS("potion"),
        MATERIALS("iron_ingot"), ACADEMY("academycraft:crystal_normal"), MISC("music_disc_cat");

        private final String iconId;
        private ItemStack icon;

        Category(String iconId) {
            this.iconId = iconId;
        }

        public ItemStack icon() {
            if (icon == null) {
                icon = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(iconId)));
            }
            return icon;
        }

        public String langKey() {
            return "shop.academycraft.cat." + name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * One offer: one {@code stack} item for {@code price} credits, from rank {@code minRank}; {@code affiliations}
     * empty = sold to anyone (else members of one of them only).
     */
    public record Entry(int index, ItemStack stack, int price, Category category, Rank minRank, Set<Affiliation> affiliations) {
        public boolean general() {
            return affiliations.isEmpty();
        }

        public int maxPerPurchase() {
            return stack.getMaxStackSize() * MAX_STACKS;
        }
    }

    /** Is {@code e} sold by {@code shop} to someone with these memberships (rank NOT checked -- see {@link #rankOk}). */
    public static boolean accepts(Shop shop, Entry e, @Nullable AffiliationData aff) {
        return switch (shop) {
            case VENDING -> true;
            case GENERAL -> e.general();
            // The app never lists black-market goods (in person only), even to Dark Side members.
            case MARKET -> e.general() || (aff != null && e.affiliations().stream().anyMatch(a -> a.kind != Affiliation.Kind.DARK_SIDE && aff.isMember(a)));
            default -> e.affiliations().contains(shop.affiliation);
        };
    }

    public static boolean rankOk(Entry e, Rank rank) {
        return rank.atLeast(e.minRank());
    }

    // ---- tables (tune here) -----------------------------------------------------------------------------------

    private record Mod(int price, Rank rank, Set<Affiliation> aff) {
    }

    private static Mod mod(int price, Rank rank, Affiliation... aff) {
        return new Mod(price, rank, aff.length == 0 ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(List.of(aff))));
    }

    private static final Affiliation NAGA = Affiliation.NAGATENJOUKI, KIRI = Affiliation.KIRIGAOKA, TOKI = Affiliation.TOKIWADAI,
            SPORT = Affiliation.SPORTS_ACADEMY, ROBO = Affiliation.ROBOTICS_LAB, BIO = Affiliation.BIOTECH_CENTER, INST = Affiliation.ABILITY_INSTITUTE;

    /** AcademyCraft items (and a few premium vanilla ones): price, rank, affiliation(s). Path = registry path. */
    private static final Map<String, Mod> MOD = new HashMap<>();

    static {
        // General store: city building blocks, everyday mod items.
        for (String b : new String[]{"city_concrete", "city_concrete_grey", "city_concrete_stairs", "cracked_city_concrete",
                "mossy_city_concrete", "asphalt", "road_paint", "sidewalk_tiles"}) {
            MOD.put(b, mod(2, Rank.D));
        }
        MOD.put("concrete_panel", mod(3, Rank.D));
        MOD.put("window_glass", mod(3, Rank.D));
        MOD.put("steel_floor_plate", mod(6, Rank.D));
        MOD.put("steel_girder", mod(6, Rank.D));
        MOD.put("steel_beam", mod(8, Rank.D));
        MOD.put("light_panel", mod(5, Rank.D));
        MOD.put("street_lamp_post", mod(10, Rank.D));
        MOD.put("street_lamp", mod(15, Rank.D));
        MOD.put("glass_door", mod(25, Rank.D));
        MOD.put("barbed_wire", mod(6, Rank.C));
        MOD.put("coin", mod(2, Rank.D));
        MOD.put("needle", mod(2, Rank.D));
        MOD.put("silbarn", mod(5, Rank.D));
        MOD.put("reinforced_iron_plate", mod(10, Rank.D));
        MOD.put("iron_powder", mod(3, Rank.D));
        MOD.put("iron_sand_layer", mod(3, Rank.D));
        MOD.put("iron_sand_jar", mod(25, Rank.C));
        MOD.put("energy_unit", mod(120, Rank.C));
        MOD.put("melon_bread", mod(4, Rank.D));
        MOD.put("coconut_cider", mod(8, Rank.D));
        MOD.put("strawberry_oden", mod(10, Rank.D));
        MOD.put("black_bean_cider", mod(12, Rank.D));
        MOD.put("academy_energy", mod(15, Rank.D));
        // Nagatenjouki (ordinary school): the student apps and media.
        MOD.put("app_skill_tree", mod(100, Rank.D, NAGA));
        MOD.put("app_media_player", mod(80, Rank.D, NAGA));
        MOD.put("app_freq_transmitter", mod(200, Rank.C, NAGA));
        // Kirigaoka (unusual abilities): ability control.
        MOD.put("magnetic_coil", mod(300, Rank.C, KIRI, INST));
        for (String f : new String[]{"factor_electromaster", "factor_meltdowner", "factor_teleporter", "factor_vecmanip"}) {
            MOD.put(f, mod(600, Rank.B, KIRI));
        }
        // Tokiwadai (elite school): premium goods.
        MOD.put("developer_portable", mod(2000, Rank.A, TOKI));
        MOD.put("minecraft:golden_apple", mod(150, Rank.B, TOKI));
        MOD.put("minecraft:enchanted_golden_apple", mod(1500, Rank.A, TOKI));
        MOD.put("minecraft:experience_bottle", mod(30, Rank.B, TOKI));
        MOD.put("minecraft:name_tag", mod(60, Rank.D, TOKI));
        // Sports academy: archery (user 2026-11-15: bows/arrows are fine to sell, but only through the sports school).
        MOD.put("minecraft:bow", mod(40, Rank.D, SPORT));
        MOD.put("minecraft:arrow", mod(2, Rank.D, SPORT));
        MOD.put("minecraft:spectral_arrow", mod(5, Rank.D, SPORT));
        MOD.put("minecraft:target", mod(10, Rank.D, SPORT));
        // Robotics Engineering Lab: robot parts, machines.
        MOD.put("robot_scrap", mod(15, Rank.D, ROBO));
        MOD.put("personal_camera", mod(180, Rank.D, ROBO)); // also a Fabricator schematic
        MOD.put("camera_hacking_tool", mod(350, Rank.D, Affiliation.GROUP)); // Dark Side GROUP market only
        MOD.put("servo_motor", mod(70, Rank.D, ROBO));
        MOD.put("circuit_board", mod(80, Rank.D, ROBO));
        MOD.put("info_component", mod(120, Rank.D, ROBO));
        MOD.put("resonance_component", mod(120, Rank.D, ROBO));
        MOD.put("energy_convert_component", mod(150, Rank.D, ROBO));
        MOD.put("machine_frame", mod(150, Rank.D, ROBO));
        MOD.put("node_basic", mod(250, Rank.D, ROBO));
        MOD.put("solar_gen", mod(300, Rank.D, ROBO));
        MOD.put("robot_core", mod(400, Rank.C, ROBO));
        MOD.put("data_chip", mod(100, Rank.C, ROBO));
        MOD.put("brain_component", mod(200, Rank.C, ROBO));
        MOD.put("metal_former", mod(400, Rank.C, ROBO));
        MOD.put("node_standard", mod(500, Rank.C, ROBO));
        MOD.put("phase_gen", mod(500, Rank.C, ROBO));
        MOD.put("imag_fusor", mod(600, Rank.C, ROBO));
        for (String w : new String[]{"windgen_base", "windgen_pillar", "windgen_main"}) {
            MOD.put(w, mod(250, Rank.C, ROBO));
        }
        MOD.put("windgen_fan", mod(300, Rank.C, ROBO));
        MOD.put("matrix_core", mod(500, Rank.B, ROBO));
        MOD.put("node_advanced", mod(900, Rank.B, ROBO));
        MOD.put("matrix", mod(1200, Rank.B, ROBO));
        MOD.put("fabricator", mod(1500, Rank.B, ROBO));
        MOD.put("matrix_core_2", mod(900, Rank.A, ROBO));
        MOD.put("matrix_core_3", mod(1500, Rank.S, ROBO));
        // Biotech Research Center: medical, cloning.
        MOD.put("syringe", mod(30, Rank.D, BIO));
        MOD.put("bio_culture_cell", mod(150, Rank.C, BIO));
        MOD.put("neural_imprint_chip", mod(400, Rank.B, BIO));
        MOD.put("cloning_tank", mod(1500, Rank.B, BIO));
        MOD.put("cloning_tank_advanced", mod(3000, Rank.A, BIO));
        // Ability Development Institute: crystals, imaginary silicon, development hardware.
        MOD.put("crystal_low", mod(20, Rank.D, INST));
        MOD.put("crystal_normal", mod(100, Rank.D, INST));
        MOD.put("reso_crystal", mod(70, Rank.D, INST));
        MOD.put("imag_silicon_piece", mod(15, Rank.D, INST));
        MOD.put("imag_silicon_ingot", mod(30, Rank.D, INST));
        MOD.put("imag_silicon_wafer", mod(60, Rank.D, INST));
        MOD.put("matter_unit", mod(10, Rank.D, INST));
        MOD.put("calc_chip", mod(150, Rank.B, INST));
        MOD.put("crystal_pure", mod(300, Rank.B, INST));
        MOD.put("ability_developer", mod(3000, Rank.B, INST));
        MOD.put("ability_developer_advanced", mod(6000, Rank.A, INST));
        // Phase 6 weapons. Guns + their ammo are DANGEROUS (DANGEROUS_MOD -> Dark Side only); the non-lethal stun gun is
        // law-enforcement gear (Judgment / Anti-Skill members).
        MOD.put("pistol", mod(1200, Rank.D));
        MOD.put("assault_rifle", mod(3200, Rank.D));
        MOD.put("shotgun", mod(2200, Rank.D));
        MOD.put("pistol_magazine", mod(40, Rank.D));
        MOD.put("rifle_magazine", mod(90, Rank.D));
        MOD.put("shotgun_shells", mod(50, Rank.D));
        MOD.put("stun_gun", mod(900, Rank.C, Affiliation.JUDGMENT, Affiliation.ANTI_SKILL));
        // Phase 6b armour. Riot gear: Anti-Skill; uniform + spare armbands: Judgment; insulated suit: Robotics / Biotech.
        MOD.put("riot_helmet", mod(700, Rank.B, Affiliation.ANTI_SKILL));
        MOD.put("riot_vest", mod(1100, Rank.B, Affiliation.ANTI_SKILL));
        MOD.put("riot_leggings", mod(900, Rank.B, Affiliation.ANTI_SKILL));
        MOD.put("riot_boots", mod(600, Rank.B, Affiliation.ANTI_SKILL));
        MOD.put("insulated_hood", mod(350, Rank.C, ROBO, BIO));
        MOD.put("insulated_suit", mod(550, Rank.C, ROBO, BIO));
        MOD.put("insulated_leggings", mod(450, Rank.C, ROBO, BIO));
        MOD.put("insulated_boots", mod(300, Rank.C, ROBO, BIO));
        MOD.put("judgment_jacket", mod(250, Rank.C, Affiliation.JUDGMENT));
        MOD.put("judgment_trousers", mod(200, Rank.C, Affiliation.JUDGMENT));
        MOD.put("judgment_shoes", mod(120, Rank.C, Affiliation.JUDGMENT));
        MOD.put("judgment_armband", mod(60, Rank.C, Affiliation.JUDGMENT));
    }

    private static final Mod MEDIA = mod(40, Rank.D, NAGA);

    /** Dangerous items are sold to members of any Dark Side group only. */
    public static final Set<Affiliation> DARK_SIDE = Collections.unmodifiableSet(
            EnumSet.of(Affiliation.ITEM, Affiliation.SCHOOL_UNIT, Affiliation.GROUP));

    private static final Set<Affiliation> SCHOOL_STOCK = Set.of(Affiliation.SCHOOL_UNIT), GROUP_STOCK = Set.of(Affiliation.GROUP);

    /** Explosives (user: TNT yes, fireworks no). */
    private static final Set<String> EXPLOSIVES = Set.of("tnt", "tnt_minecart", "end_crystal");

    /** AcademyCraft items that count as dangerous (phase 6 guns go here). Registry paths. */
    private static final Set<String> DANGEROUS_MOD = Set.of("pistol", "assault_rifle", "shotgun", "pistol_magazine", "rifle_magazine",
            "shotgun_shells");

    /** Never sold. Registry paths (vanilla "minecraft:" implied when no namespace). */
    private static final Set<String> EXCLUDED = Set.of(
            "air", "bedrock", "barrier", "light", "command_block", "chain_command_block", "repeating_command_block",
            "command_block_minecart", "structure_block", "structure_void", "jigsaw", "debug_stick", "knowledge_book",
            "spawner", "trial_spawner", "vault", "reinforced_deepslate", "end_portal_frame", "budding_amethyst", "dragon_egg",
            "petrified_oak_slab", "written_book", "filled_map", "enchanted_book", "farmland", "dirt_path", "frogspawn",
            "suspicious_sand", "suspicious_gravel", "trial_key", "ominous_trial_key", "ominous_bottle", "player_head",
            "potion", "splash_potion", "lingering_potion", "tipped_arrow", // re-added per potion below
            "academycraft:imag_phase_liquid_bucket", "academycraft:schematic", "academycraft:research_data", "academycraft:classified_file",
            "academycraft:sealed_package", "academycraft:terminal_installer", "academycraft:network_terminal",
            "academycraft:security_gate", "academycraft:screening_device", "academycraft:vending_machine",
            "academycraft:ability_developer_part", "academycraft:blood_sample",
            "academycraft:cat_engine"); // "Toast and Cat": creative-only infinite generator

    /** Danger rank by explicit id (vanilla); gear goes by material in {@link #dangerRank}. */
    private static final Map<String, Rank> DANGER = Map.ofEntries(
            Map.entry("respawn_anchor", Rank.A), Map.entry("fire_charge", Rank.C), Map.entry("flint_and_steel", Rank.C),
            Map.entry("lava_bucket", Rank.C), Map.entry("powder_snow_bucket", Rank.C), Map.entry("ender_pearl", Rank.C),
            Map.entry("ender_eye", Rank.C), Map.entry("totem_of_undying", Rank.A), Map.entry("elytra", Rank.A),
            Map.entry("nether_star", Rank.S), Map.entry("beacon", Rank.S), Map.entry("wither_skeleton_skull", Rank.A),
            Map.entry("wither_rose", Rank.B), Map.entry("dragon_head", Rank.S), Map.entry("dragon_breath", Rank.B),
            Map.entry("firework_rocket", Rank.C), Map.entry("heavy_core", Rank.A), Map.entry("wind_charge", Rank.C),
            Map.entry("shulker_shell", Rank.B), Map.entry("ender_chest", Rank.B), Map.entry("conduit", Rank.A),
            Map.entry("netherite_ingot", Rank.A), Map.entry("netherite_block", Rank.A), Map.entry("ancient_debris", Rank.B),
            Map.entry("netherite_upgrade_smithing_template", Rank.A));

    /** Explicit vanilla prices (per item) where the generic rules are off. */
    private static final Map<String, Integer> PRICE = Map.ofEntries(
            Map.entry("elytra", 3000), Map.entry("totem_of_undying", 800), Map.entry("nether_star", 2500),
            Map.entry("beacon", 3000), Map.entry("end_crystal", 400), Map.entry("trident", 400), Map.entry("mace", 1500),
            Map.entry("heavy_core", 800), Map.entry("conduit", 1200), Map.entry("dragon_head", 1500),
            Map.entry("wither_skeleton_skull", 300), Map.entry("shulker_shell", 120), Map.entry("ender_pearl", 50),
            Map.entry("ender_eye", 70), Map.entry("blaze_rod", 25), Map.entry("ghast_tear", 60), Map.entry("saddle", 60),
            Map.entry("name_tag", 60), Map.entry("bow", 40), Map.entry("crossbow", 60), Map.entry("arrow", 2),
            Map.entry("spectral_arrow", 5), Map.entry("shield", 25), Map.entry("tnt", 40), Map.entry("tnt_minecart", 60),
            Map.entry("fire_charge", 10), Map.entry("flint_and_steel", 15), Map.entry("bucket", 25), Map.entry("lava_bucket", 40),
            Map.entry("water_bucket", 26), Map.entry("milk_bucket", 30), Map.entry("powder_snow_bucket", 30),
            Map.entry("respawn_anchor", 600), Map.entry("ancient_debris", 180), Map.entry("enchanting_table", 300),
            Map.entry("anvil", 200), Map.entry("brewing_stand", 60), Map.entry("ender_chest", 300), Map.entry("compass", 30),
            Map.entry("recovery_compass", 200), Map.entry("clock", 60), Map.entry("map", 20), Map.entry("spyglass", 40),
            Map.entry("lead", 20), Map.entry("experience_bottle", 30), Map.entry("firework_rocket", 6),
            Map.entry("wind_charge", 15), Map.entry("trial_key", 100), Map.entry("echo_shard", 150), Map.entry("nautilus_shell", 80),
            Map.entry("heart_of_the_sea", 600), Map.entry("dragon_breath", 80), Map.entry("phantom_membrane", 30),
            Map.entry("rabbit_foot", 30), Map.entry("slime_ball", 6), Map.entry("glowstone_dust", 4), Map.entry("quartz", 4),
            Map.entry("amethyst_shard", 8), Map.entry("prismarine_shard", 6), Map.entry("prismarine_crystals", 8),
            Map.entry("coal", 3), Map.entry("charcoal", 3), Map.entry("string", 2), Map.entry("leather", 5),
            Map.entry("feather", 2), Map.entry("gunpowder", 8), Map.entry("bone", 2), Map.entry("book", 15),
            Map.entry("paper", 1), Map.entry("writable_book", 20), Map.entry("iron_nugget", 1), Map.entry("gold_nugget", 3),
            Map.entry("netherite_scrap", 150), Map.entry("netherite_upgrade_smithing_template", 800), Map.entry("bundle", 20),
            Map.entry("torch", 1), Map.entry("lantern", 5), Map.entry("chest", 8), Map.entry("crafting_table", 4),
            Map.entry("furnace", 8), Map.entry("golden_carrot", 10), Map.entry("glistering_melon_slice", 15),
            Map.entry("cake", 20), Map.entry("enchanted_golden_apple", 1500), Map.entry("golden_apple", 150));

    // ---- build ------------------------------------------------------------------------------------------------

    private static List<Entry> all;
    private static List<Entry> vending;
    private static Map<Shop, Set<Item>> specialties;
    private static Map<Item, Integer> sell;
    private static final Map<Item, Integer> PRICE_MEMO = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Item, Rank> DANGER_MEMO = new java.util.concurrent.ConcurrentHashMap<>();

    private ShopCatalog() {
    }

    public static List<Entry> all() {
        if (all == null) {
            build();
        }
        return all;
    }

    public static List<Entry> vending() {
        if (vending == null) {
            build();
        }
        return vending;
    }

    /** Vending drinks (the kick's free-drink pool: not the bread). */
    public static List<Entry> vendingDrinks() {
        return vending().stream().filter(e -> !e.stack().is(ModItems.MELON_BREAD.get())).toList();
    }

    @Nullable
    public static Entry entry(Shop shop, int index) {
        List<Entry> list = shop.entries();
        return index >= 0 && index < list.size() ? list.get(index) : null;
    }

    private static Map<Shop, Set<Item>> specialties() {
        if (specialties == null) {
            build();
        }
        return specialties;
    }

    private static String key(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return "minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString();
    }

    @Nullable
    private static Mod modEntry(Item item) {
        if (item instanceof org.academycraft.academycraft.implant.ImplantItem ii) {
            // Implants: their institute's members' shop (anyone of the right rank can also buy one AT the surgeon).
            var imp = ii.implant();
            return mod(imp.price, imp.rank, imp.kind.institute());
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if ("academycraft".equals(id.getNamespace())) {
            Mod m = MOD.get(id.getPath());
            return m == null && id.getPath().startsWith("media_") ? MEDIA : m; // Media Player tracks: student stuff
        }
        return MOD.get(id.toString());
    }

    private static synchronized void build() {
        if (all != null) {
            return;
        }
        List<Entry> list = new ArrayList<>();
        List<Entry> potions = new ArrayList<>();
        int size = BuiltInRegistries.ITEM.size();
        for (int id = 0; id < size; id++) {
            Item item = BuiltInRegistries.ITEM.byId(id);
            String path0 = BuiltInRegistries.ITEM.getKey(item).getPath();
            ItemStack probe = new ItemStack(item);
            boolean dangerous = isDangerous(probe);
            if (item == Items.AIR || EXCLUDED.contains(key(item)) || item instanceof SpawnEggItem || isWeapon(item) && !dangerous
                    || path0.endsWith("_ore") // ores: Fortune multiplies drops -> buy ore, sell ingots/gems at a profit
                    || !item.requiredFeatures().isSubsetOf(FeatureFlags.VANILLA_SET)) { // experimental (bundle...)
                continue;
            }
            Mod m = modEntry(item);
            Rank rank = dangerous ? Rank.D : m != null ? max(m.rank(), dangerRank(item)) : dangerRank(item);
            // Dangerous non-potion goods (guns, ammo, explosives, heavy weapons) = ITEM's black market.
            Set<Affiliation> aff = dangerous ? Set.of(Affiliation.ITEM) : m != null ? m.aff() : Set.of();
            list.add(new Entry(0, probe, price(item), category(item), rank, aff));
        }
        // Potions: drinkable for every brewable effect, splash for the harmful ones (dangerous).
        for (int id = 0; id < BuiltInRegistries.POTION.size(); id++) {
            var holder = BuiltInRegistries.POTION.getHolder(id).orElse(null);
            if (holder == null) {
                continue;
            }
            Potion potion = holder.value();
            if (potion.getEffects().isEmpty()) {
                continue; // water, mundane, thick, awkward
            }
            boolean harmful = potion.getEffects().stream().anyMatch(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL);
            String path = holder.unwrapKey().map(k -> k.location().getPath()).orElse("");
            boolean strong = path.startsWith("strong_") || path.startsWith("long_");
            int base = 20 + (strong ? 15 : 0);
            Rank r = harmful ? Rank.C : strong ? Rank.C : Rank.D;
            if (!harmful) {
                potions.add(new Entry(0, PotionContents.createItemStack(Items.POTION, holder), base, Category.POTIONS, r, Set.of()));
            } else {
                // Poisons / debilitating drugs: dangerous -> dark side only, drinkable, splash and lingering.
                // = SCHOOL's black market (the esper unit's drugs).
                potions.add(new Entry(0, PotionContents.createItemStack(Items.POTION, holder), base, Category.POTIONS, Rank.D, SCHOOL_STOCK));
                potions.add(new Entry(0, PotionContents.createItemStack(Items.SPLASH_POTION, holder), base + 15, Category.POTIONS, Rank.D, SCHOOL_STOCK));
                potions.add(new Entry(0, PotionContents.createItemStack(Items.LINGERING_POTION, holder), base + 30, Category.POTIONS, Rank.D, SCHOOL_STOCK));
            }
            // GROUP (infiltration): invisibility you can throw.
            if (path.equals("invisibility") || path.equals("long_invisibility")) {
                potions.add(new Entry(0, PotionContents.createItemStack(Items.SPLASH_POTION, holder), base + 25, Category.POTIONS, Rank.D, GROUP_STOCK));
                potions.add(new Entry(0, PotionContents.createItemStack(Items.LINGERING_POTION, holder), base + 40, Category.POTIONS, Rank.D, GROUP_STOCK));
            }
        }
        // GROUP: ender pearls (fast exits). SCHOOL: ability implants off the books -- no rank gate, 25% markup.
        potions.add(new Entry(0, new ItemStack(Items.ENDER_PEARL), Math.max(30, price(Items.ENDER_PEARL)), Category.COMBAT, Rank.D, GROUP_STOCK));
        for (var imp : ModItems.IMPLANTS.entrySet()) {
            if (imp.getKey().kind.institute() == Affiliation.ABILITY_INSTITUTE) {
                Item it = imp.getValue().get();
                potions.add(new Entry(0, new ItemStack(it), imp.getKey().price * 5 / 4, category(it), Rank.D, SCHOOL_STOCK));
            }
        }
        list.addAll(potions);
        // Stable order: by category, then registry order. Indices are positions in this final list.
        List<Entry> sorted = new ArrayList<>(list);
        sorted.sort(java.util.Comparator.comparingInt(e -> e.category().ordinal()));
        List<Entry> indexed = new ArrayList<>(sorted.size());
        for (Entry e : sorted) {
            indexed.add(new Entry(indexed.size(), e.stack(), e.price(), e.category(), e.minRank(), e.affiliations()));
        }
        List<Entry> vend = new ArrayList<>();
        Object[][] v = {{ModItems.COCONUT_CIDER.get(), 8}, {ModItems.STRAWBERRY_ODEN.get(), 10}, {ModItems.BLACK_BEAN_CIDER.get(), 12},
                {ModItems.ACADEMY_ENERGY.get(), 15}, {ModItems.MELON_BREAD.get(), 6}};
        for (Object[] o : v) {
            vend.add(new Entry(vend.size(), new ItemStack((Item) o[0]), (Integer) o[1], Category.FOOD, Rank.D, Set.of()));
        }
        Map<Shop, Set<Item>> spec = new HashMap<>();
        spec.put(Shop.ROBOTICS_LAB, Set.of(ModItems.ROBOT_SCRAP.get(), ModItems.SERVO_MOTOR.get(), ModItems.CIRCUIT_BOARD.get(),
                ModItems.ROBOT_CORE.get(), ModItems.DATA_CHIP.get(), ModItems.MATRIX_CORE.get()));
        spec.put(Shop.ABILITY_INSTITUTE, Set.of(ModItems.CRYSTAL_LOW.get(), ModItems.CRYSTAL_NORMAL.get(), ModItems.CRYSTAL_PURE.get(),
                ModItems.RESO_CRYSTAL.get(), ModItems.IMAG_SILICON_INGOT.get(), ModItems.RAW_IMAG_SILICON.get(), ModItems.CALC_CHIP.get()));
        spec.put(Shop.TOKIWADAI, Set.of(Items.DIAMOND, Items.EMERALD, Items.GOLD_INGOT, Items.NETHERITE_INGOT));
        spec.put(Shop.BIOTECH_CENTER, Set.of(ModItems.BLOOD_SAMPLE.get()));
        spec.put(Shop.KIRIGAOKA, Set.of(Items.ENDER_PEARL, ModItems.RESO_CRYSTAL.get()));
        specialties = spec;
        vending = List.copyOf(vend);
        all = List.copyOf(indexed);
        checkNoArbitrage();
        Map<String, Integer> stats = new java.util.TreeMap<>();
        for (Entry e : all) {
            stats.merge(e.category() + (e.general() ? "" : "/aff") + "/" + e.minRank(), 1, Integer::sum);
        }
        LogUtils.getLogger().info("ShopCatalog: {} entries {}", all.size(), stats);
    }

    private static Rank max(Rank a, Rank b) {
        return a.atLeast(b) ? a : b;
    }

    // ---- classification ---------------------------------------------------------------------------------------

    private static final String[] COLORS = {"white_", "orange_", "magenta_", "light_blue_", "yellow_", "lime_", "pink_", "gray_",
            "light_gray_", "cyan_", "purple_", "blue_", "brown_", "green_", "red_", "black_"};
    private static final String[] REDSTONE = {"redstone", "repeater", "comparator", "piston", "observer", "dispenser", "dropper",
            "hopper", "lever", "_button", "pressure_plate", "daylight_detector", "target", "tripwire", "rail", "note_block",
            "sculk_sensor", "tnt", "_lamp", "crafter", "lightning_rod", "trapped_chest", "slime_block", "honey_block"};
    private static final String[] NATURE = {"_ore", "dirt", "grass", "sand", "gravel", "clay", "mud", "moss", "snow", "ice",
            "_log", "_wood", "_stem", "_hyphae", "mushroom", "coral", "sponge", "cactus", "vine", "seeds", "sapling", "propagule",
            "leaves", "netherrack", "nylium", "soul_soil", "end_stone", "podzol", "mycelium", "amethyst", "dripstone", "_bud",
            "kelp", "lily", "flower", "bamboo", "sugar_cane", "wart", "roots", "obsidian", "magma", "raw_"};
    private static final String[] TOOL_PIECES = {"_pickaxe", "_shovel", "_hoe"};

    private static boolean has(String path, String[] keys) {
        for (String k : keys) {
            if (path.contains(k)) {
                return true;
            }
        }
        return false;
    }

    public static Category category(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        String path = id.getPath();
        boolean mod = "academycraft".equals(id.getNamespace());
        if (item.components().has(DataComponents.FOOD)) {
            return Category.FOOD;
        }
        if (item instanceof org.academycraft.academycraft.weapon.GunItem || path.endsWith("_magazine") || path.equals("shotgun_shells")) {
            return Category.COMBAT;
        }
        if (item instanceof SwordItem || item instanceof ArmorItem || item instanceof AnimalArmorItem
                || item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof MaceItem
                || item instanceof ShieldItem || item instanceof ArrowItem || path.equals("end_crystal") || path.equals("wind_charge")
                || path.equals("fire_charge") || path.equals("totem_of_undying")) {
            return Category.COMBAT;
        }
        if (mod) {
            if (item instanceof BlockItem bi) {
                String b = BuiltInRegistries.BLOCK.getKey(bi.getBlock()).getPath();
                if (b.endsWith("_ore")) {
                    return Category.NATURE;
                }
                Mod m = MOD.get(path);
                if (m != null && m.aff().isEmpty() && m.price() <= 30) {
                    return Category.BUILDING; // city building blocks
                }
            }
            return Category.ACADEMY;
        }
        if (item instanceof DiggerItem || item instanceof ShearsItem || item instanceof FishingRodItem || item instanceof FlintAndSteelItem
                || item instanceof BucketItem || item instanceof SolidBucketItem || item instanceof MinecartItem || item instanceof BoatItem
                || item instanceof CompassItem || item instanceof ElytraItem || item instanceof BrushItem || item instanceof SpyglassItem
                || item instanceof LeadItem || item instanceof NameTagItem || item instanceof SaddleItem || item instanceof EmptyMapItem
                || item instanceof FoodOnAStickItem || path.equals("clock") || path.equals("bundle") || path.equals("goat_horn")) {
            return Category.TOOLS;
        }
        if (item.components().has(DataComponents.JUKEBOX_PLAYABLE) || path.startsWith("music_disc") || path.endsWith("_pottery_sherd")
                || path.endsWith("_banner_pattern") || path.endsWith("smithing_template")) {
            return Category.MISC;
        }
        if (item instanceof BlockItem bi) {
            Block block = bi.getBlock();
            if (has(path, REDSTONE)) {
                return Category.REDSTONE;
            }
            if (block instanceof BushBlock || block instanceof LeavesBlock || has(path, NATURE)) {
                return path.endsWith("_planks") || path.contains("stairs") || path.contains("slab") || path.contains("bricks")
                        ? Category.BUILDING : Category.NATURE;
            }
            if (block instanceof BaseEntityBlock || has(path, new String[]{"crafting_table", "furnace", "smoker", "anvil", "_table",
                    "loom", "grindstone", "stonecutter", "composter", "cauldron", "torch", "lantern", "ladder", "scaffolding",
                    "_bed", "campfire", "candle", "flower_pot", "end_rod", "chain", "_head", "_skull", "lodestone"})) {
                return Category.FUNCTIONAL;
            }
            for (String c : COLORS) {
                if (path.startsWith(c)) {
                    return Category.DECOR;
                }
            }
            return Category.BUILDING;
        }
        if (path.endsWith("_dye")) {
            return Category.DECOR;
        }
        return Category.MATERIALS;
    }

    /** The rank a DANGEROUS item needs to be bought (D = not dangerous). Shop gating only (theft uses the item tag). */
    public static Rank dangerRank(Item item) {
        return DANGER_MEMO.computeIfAbsent(item, ShopCatalog::computeDanger);
    }

    private static Rank computeDanger(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        String path = id.getPath();
        if (!"minecraft".equals(id.getNamespace())) {
            return Rank.D; // mod items: the MOD table's rank
        }
        Rank r = DANGER.get(path);
        if (r != null) {
            return r;
        }
        if (path.endsWith("shulker_box")) {
            return Rank.B;
        }
        return Rank.D; // armour is fine at any rank; weapons aren't sold at all (isWeapon)
    }

    /**
     * Never sold (user 2026-11-15): swords, crossbows, tridents, maces. Axes count as tools; bows/arrows are sold by
     * the sports academy only.
     */
    public static boolean isWeapon(Item item) {
        return item instanceof SwordItem || item instanceof CrossbowItem || item instanceof TridentItem || item instanceof MaceItem;
    }

    /**
     * DANGEROUS (user 2026-11-15): weapons above iron tier (diamond/netherite swords, trident, mace), guns
     * ({@link #DANGEROUS_MOD}), explosives (TNT, TNT minecart, end crystal -- not fireworks), poisons and
     * debilitating drugs (any potion with a harmful effect). Sold only to Dark Side members; stealing one from a
     * city chest is a MAJOR crime (CityCrimes, together with the #academycraft:dangerous_items tag).
     */
    public static boolean isDangerous(ItemStack stack) {
        Item item = stack.getItem();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        String path = id.getPath();
        if ("academycraft".equals(id.getNamespace())) {
            return DANGEROUS_MOD.contains(path);
        }
        if (item instanceof SwordItem) {
            return path.startsWith("diamond_") || path.startsWith("netherite_");
        }
        if (item instanceof TridentItem || item instanceof MaceItem || EXPLOSIVES.contains(path)) {
            return true;
        }
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (pc != null) {
            for (var e : pc.getAllEffects()) {
                if (e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- pricing ----------------------------------------------------------------------------------------------

    /** Price of ONE item, never below its {@link ItemValues} value (so selling it back can't make credits). */
    public static int price(Item item) {
        Integer memo = PRICE_MEMO.get(item);
        if (memo != null) {
            return memo;
        }
        PRICE_MEMO.put(item, 1); // recursion guard (storage blocks look up their item)
        int p = Math.max(1, Math.max(computePrice(item), ItemValues.unitValue(new ItemStack(item))));
        PRICE_MEMO.put(item, p);
        return p;
    }

    private static int materialValue(String path) {
        if (path.startsWith("wooden_")) {
            return 2;
        }
        if (path.startsWith("stone_")) {
            return 1;
        }
        if (path.startsWith("leather_")) {
            return 5;
        }
        if (path.startsWith("chainmail_")) {
            return 8;
        }
        if (path.startsWith("iron_")) {
            return 6;
        }
        if (path.startsWith("golden_")) {
            return 20;
        }
        if (path.startsWith("diamond_")) {
            return 100;
        }
        return -1;
    }

    private static int pieces(String path) {
        if (path.endsWith("_pickaxe") || path.endsWith("_axe")) {
            return 3;
        }
        if (path.endsWith("_sword") || path.endsWith("_hoe")) {
            return 2;
        }
        if (path.endsWith("_shovel")) {
            return 1;
        }
        if (path.endsWith("_helmet")) {
            return 5;
        }
        if (path.endsWith("_chestplate")) {
            return 8;
        }
        if (path.endsWith("_leggings")) {
            return 7;
        }
        if (path.endsWith("_boots")) {
            return 4;
        }
        if (path.endsWith("_horse_armor")) {
            return 7;
        }
        return 0;
    }

    private static int computePrice(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        String path = id.getPath();
        Mod m = modEntry(item);
        if (m != null) {
            return m.price();
        }
        if ("minecraft".equals(id.getNamespace())) {
            Integer p = PRICE.get(path);
            if (p != null) {
                return p;
            }
        }
        int pieces = pieces(path);
        if (pieces > 0) {
            if (path.startsWith("netherite_")) {
                return (int) ((100 * pieces + 600) * 1.25f) + 5;
            }
            int mat = materialValue(path);
            if (mat > 0) {
                return (int) (mat * pieces * 1.25f) + 5;
            }
        }
        // Storage blocks: 9x their item (iron_block -> iron_ingot, raw_iron_block -> raw_iron, lapis_block -> lapis_lazuli).
        if (path.endsWith("_block") && "minecraft".equals(id.getNamespace())) {
            String base = path.substring(0, path.length() - "_block".length());
            for (String cand : new String[]{base + "_ingot", base, base + "_lazuli"}) {
                Item b = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(cand));
                if (b != Items.AIR && b != item) {
                    return 9 * price(b);
                }
            }
        }
        // Raw metals smelt into the ingot: never cheaper than it.
        if (path.startsWith("raw_") && "minecraft".equals(id.getNamespace())) {
            Item ingot = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(path.substring(4) + "_ingot"));
            if (ingot != Items.AIR) {
                return price(ingot);
            }
        }
        if (path.endsWith("_ore") || path.equals("ancient_debris")) {
            String base = path.replace("deepslate_", "").replace("nether_", "").replace("_ore", "");
            for (String cand : new String[]{"raw_" + base, base, base + "_ingot", base + "_lazuli"}) {
                Item b = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(cand));
                if (b != Items.AIR && b != item && !(b instanceof BlockItem)) {
                    return price(b) + 4;
                }
            }
            return 8;
        }
        FoodProperties food = item.components().get(DataComponents.FOOD);
        int byRarity = switch (new ItemStack(item).getRarity()) {
            case EPIC -> 300;
            case RARE -> 80;
            case UNCOMMON -> 20;
            default -> 0;
        };
        if (food != null) {
            return Math.max(byRarity, Math.max(1, food.nutrition() + Math.round(food.saturation() / 2)));
        }
        int byCategory = switch (category(item)) {
            case BUILDING, NATURE -> 1;
            case DECOR, MATERIALS -> 2;
            case REDSTONE -> 4;
            case FUNCTIONAL -> 10;
            case TOOLS -> 15;
            case COMBAT -> 20;
            case MISC -> 40;
            case ACADEMY -> 50;
            default -> 5;
        };
        return Math.max(byRarity, byCategory);
    }

    // ---- selling ----------------------------------------------------------------------------------------------

    /** Credits a clerk of {@code shop} pays for one {@code stack} item, or 0 when they don't buy it. */
    public static int sellPrice(Shop shop, ItemStack stack) {
        Integer v = sellValues().get(stack.getItem());
        if (v == null || stack.isDamaged() || stack.isEnchanted()) {
            return 0;
        }
        return Math.max(1, (int) (v * (shop.isSpecialty(stack.getItem()) ? SPECIALTY_RATE : SELL_RATE)));
    }

    public static Map<Item, Integer> sellValues() {
        if (sell == null) {
            Map<Item, Integer> s = new HashMap<>();
            for (Item it : new Item[]{ModItems.ROBOT_SCRAP.get(), ModItems.SERVO_MOTOR.get(), ModItems.CIRCUIT_BOARD.get(),
                    ModItems.ROBOT_CORE.get(), ModItems.DATA_CHIP.get(), ModItems.CALC_CHIP.get(), ModItems.MATRIX_CORE.get(),
                    ModItems.CRYSTAL_LOW.get(), ModItems.CRYSTAL_NORMAL.get(), ModItems.CRYSTAL_PURE.get(), ModItems.RESO_CRYSTAL.get(),
                    ModItems.IMAG_SILICON_INGOT.get(), ModItems.RAW_IMAG_SILICON.get(), ModItems.CONSTRAINT_INGOT.get(),
                    ModItems.RAW_CONSTRAINT_METAL.get(), ModItems.BLOOD_SAMPLE.get(),
                    Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.RAW_IRON, Items.RAW_GOLD, Items.DIAMOND,
                    Items.EMERALD, Items.NETHERITE_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.ENDER_PEARL}) {
                s.put(it, ItemValues.unitValue(new ItemStack(it)));
            }
            sell = s;
        }
        return sell;
    }

    private static int bestSell(Item item) {
        int best = 0;
        for (Shop s : Shop.values()) {
            best = Math.max(best, sellPrice(s, new ItemStack(item)));
        }
        return best;
    }

    /**
     * Logs any way to make credits by buying here and selling to a clerk (should never happen): the same item, or a
     * plain conversion -- storage block -> 9 items, raw metal -> ingot (smelting), 9 nuggets -> ingot.
     */
    private static void checkNoArbitrage() {
        Map<Item, Integer> cost = new HashMap<>();
        for (Entry en : all) {
            if (en.stack().getComponentsPatch().isEmpty()) {
                cost.put(en.stack().getItem(), en.price());
            }
        }
        java.util.function.BiConsumer<String, Object[]> err = (msg, args) -> LogUtils.getLogger().error("ShopCatalog arbitrage: " + msg, args);
        for (var c : cost.entrySet()) {
            Item item = c.getKey();
            int price = c.getValue();
            int back = bestSell(item);
            if (back > 0 && back >= price) {
                err.accept("{} costs {} but sells for {}", new Object[]{item, price, back});
            }
            String path = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (path.endsWith("_block")) {
                String base = path.substring(0, path.length() - 6);
                for (String cand : new String[]{base + "_ingot", base, base + "_lazuli"}) {
                    Item b = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(cand));
                    if (b != Items.AIR && b != item && 9 * bestSell(b) >= price) {
                        err.accept("{} costs {} but its 9 {} sell for {}", new Object[]{item, price, b, 9 * bestSell(b)});
                    }
                }
            }
            if (path.startsWith("raw_") && !path.endsWith("_block")) {
                Item ingot = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(path.substring(4) + "_ingot"));
                if (ingot != Items.AIR && bestSell(ingot) >= price) {
                    err.accept("{} costs {} but smelts into {} selling for {}", new Object[]{item, price, ingot, bestSell(ingot)});
                }
            }
            if (path.endsWith("_nugget")) {
                Item ingot = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(path.replace("_nugget", "_ingot")));
                if (ingot != Items.AIR && bestSell(ingot) >= 9 * price) {
                    err.accept("9 {} cost {} but craft into {} selling for {}", new Object[]{item, 9 * price, ingot, bestSell(ingot)});
                }
            }
        }
    }
}
