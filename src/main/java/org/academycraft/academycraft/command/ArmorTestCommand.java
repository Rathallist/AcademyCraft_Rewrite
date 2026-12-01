package org.academycraft.academycraft.command;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.armor.ArmbandRecipe;
import org.academycraft.academycraft.armor.ArmorItems;
import org.academycraft.academycraft.armor.ArmorPerks;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.contract.AffiliationData;
import org.academycraft.academycraft.contract.ShopCatalog;
import org.academycraft.academycraft.entity.ModEntityTypes;

/**
 * {@code /academycraft armor test} (op, dev): NoAI husks wearing nothing / the riot set / the insulated suit are hit by
 * 10 damage of each kind (bullet, arrow-type projectile, electric ability, robot melee); the amount reaching the
 * LOWEST stage of the damage event is logged ({@code ARMORTEST}) -- vanilla armour points come later (they don't change
 * this number), so it isolates the perks. Also checks the armband pin/unpin recipe and the law shops' stock.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class ArmorTestCommand {

    /** Amount seen at LOWEST for the husk currently being probed. */
    private static LivingEntity probe;
    private static float seen = -1;

    private ArmorTestCommand() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() == probe) {
            seen = event.getAmount();
            event.setCanceled(true); // measure only
        }
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("academycraft").requires(s -> s.hasPermission(2))
                .then(Commands.literal("armor").then(Commands.literal("test").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    Vec3 base = ctx.getSource().getPosition().add(0, 0, 6);
                    List<String> out = new ArrayList<>();
                    var bot = ModEntityTypes.SECURITY_BOT.get().create(level);
                    bot.moveTo(base.x, base.y, base.z - 2);
                    bot.setNoAi(true);
                    level.addFreshEntity(bot);
                    String[] sets = {"none", "riot", "insulated"};
                    ItemStack[][] gear = {
                            {},
                            {new ItemStack(ArmorItems.RIOT_HELMET.get()), new ItemStack(ArmorItems.RIOT_VEST.get()),
                                    new ItemStack(ArmorItems.RIOT_LEGGINGS.get()), new ItemStack(ArmorItems.RIOT_BOOTS.get())},
                            {new ItemStack(ArmorItems.INSULATED_HOOD.get()), new ItemStack(ArmorItems.INSULATED_SUIT.get()),
                                    new ItemStack(ArmorItems.INSULATED_LEGGINGS.get()), new ItemStack(ArmorItems.INSULATED_BOOTS.get())}};
                    EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                    for (int k = 0; k < sets.length; k++) {
                        Husk husk = EntityType.HUSK.create(level);
                        husk.moveTo(base.x + k * 3, base.y, base.z);
                        husk.setNoAi(true);
                        for (int s = 0; s < gear[k].length; s++) {
                            husk.setItemSlot(slots[s], gear[k][s]);
                        }
                        level.addFreshEntity(husk);
                        StringBuilder line = new StringBuilder("ARMORTEST " + sets[k] + ":");
                        Object[][] kinds = {
                                {"bullet", (Function<LivingEntity, DamageSource>) h -> ModDamageTypes.source(ModDamageTypes.BULLET, h, null)},
                                {"arrow", (Function<LivingEntity, DamageSource>) h -> level.damageSources().arrow(null, null)},
                                {"energy_bolt", (Function<LivingEntity, DamageSource>) h -> {
                                    var bolt = ModEntityTypes.ENERGY_BOLT.get().create(level);
                                    return level.damageSources().mobProjectile(bolt, bot);
                                }},
                                {"electric", (Function<LivingEntity, DamageSource>) h -> ModDamageTypes.source(ModDamageTypes.ELECTRIC, bot, bot)},
                                {"robot_melee", (Function<LivingEntity, DamageSource>) h -> level.damageSources().mobAttack(bot)},
                                {"fall", (Function<LivingEntity, DamageSource>) h -> level.damageSources().fall()}};
                        for (Object[] kind : kinds) {
                            probe = husk;
                            seen = -1;
                            @SuppressWarnings("unchecked")
                            DamageSource src = ((Function<LivingEntity, DamageSource>) kind[1]).apply(husk);
                            husk.invulnerableTime = 0;
                            husk.hurt(src, 10f);
                            line.append(' ').append(kind[0]).append('=').append(Math.round(seen * 100) / 100f);
                        }
                        probe = null;
                        line.append(" fullInsulation=").append(ArmorPerks.fullInsulation(husk)).append(" stunFactor=").append(ArmorPerks.stunFactor(husk));
                        out.add(line.toString());
                        husk.discard();
                    }
                    bot.discard();
                    out.add("ARMORTEST expected: riot bullet/arrow/energy_bolt=5.2 robot_melee=6.0; insulated electric=4.0 energy_bolt/robot_melee=7.0; rest 10");

                    // Armband recipe: pin, refuse double pin, unpin (armband stays in the grid), non-chest refused.
                    ArmbandRecipe recipe = new ArmbandRecipe(net.minecraft.world.item.crafting.CraftingBookCategory.EQUIPMENT);
                    ItemStack vest = new ItemStack(Items.IRON_CHESTPLATE), band = new ItemStack(ArmorItems.JUDGMENT_ARMBAND.get());
                    CraftingInput pin = CraftingInput.of(2, 1, List.of(vest, band));
                    ItemStack pinned = recipe.matches(pin, level) ? recipe.assemble(pin, level.registryAccess()) : ItemStack.EMPTY;
                    boolean doublePin = recipe.matches(CraftingInput.of(2, 1, List.of(pinned, band)), level);
                    CraftingInput unpin = CraftingInput.of(1, 1, List.of(pinned));
                    ItemStack unpinned = recipe.assemble(unpin, level.registryAccess());
                    ItemStack left = recipe.getRemainingItems(unpin).get(0);
                    boolean helmet = recipe.matches(CraftingInput.of(2, 1, List.of(new ItemStack(Items.IRON_HELMET), band)), level);
                    out.add("ARMORTEST armband: pinned=" + ArmorItems.hasArmband(pinned) + " doublePin=" + doublePin
                            + " unpinned=" + (!unpinned.isEmpty() && !ArmorItems.hasArmband(unpinned)) + " leftInGrid=" + left.getItem()
                            + " helmetAccepted=" + helmet + " (expected true false true judgment_armband false)");

                    // Law shops: what a member sees (rank not checked here).
                    for (ShopCatalog.Shop shop : new ShopCatalog.Shop[]{ShopCatalog.Shop.JUDGMENT, ShopCatalog.Shop.ANTI_SKILL,
                            ShopCatalog.Shop.ROBOTICS_LAB, ShopCatalog.Shop.BIOTECH_CENTER, ShopCatalog.Shop.GENERAL}) {
                        List<String> ids = new ArrayList<>();
                        for (ShopCatalog.Entry e : shop.entries()) {
                            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.stack().getItem()).getPath();
                            if (ShopCatalog.accepts(shop, e, (AffiliationData) null) && (id.startsWith("riot_") || id.startsWith("insulated_")
                                    || id.startsWith("judgment_") || id.equals("stun_gun"))) {
                                ids.add(id + "@" + e.price() + "/" + e.minRank());
                            }
                        }
                        out.add("ARMORTEST shop " + shop + ": " + ids);
                    }
                    out.add("ARMORTEST Shop.of(JUDGMENT)=" + ShopCatalog.Shop.of(Affiliation.JUDGMENT) + " Shop.of(ANTI_SKILL)="
                            + ShopCatalog.Shop.of(Affiliation.ANTI_SKILL));
                    for (String s : out) {
                        LogUtils.getLogger().info(s);
                        ctx.getSource().sendSuccess(() -> Component.literal(s), false);
                    }
                    return 1;
                }))));
    }
}
