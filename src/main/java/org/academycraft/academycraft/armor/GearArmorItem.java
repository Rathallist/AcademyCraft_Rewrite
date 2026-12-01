package org.academycraft.academycraft.armor;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.academycraft.academycraft.Academycraft;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * One piece of a Phase 6b {@link ArmorSet}, worn as the set's GeckoLib model ({@code client.ArmorClient}, pattern from
 * the Fate addon's GoldenArmorItem). Perks are counted per worn piece by {@link ArmorPerks}; a set's speed modifier
 * is a regular attribute modifier of the piece (so it stacks with Speed potions).
 */
public class GearArmorItem extends ArmorItem implements GeoItem {

    public final ArmorSet set;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ItemAttributeModifiers modifiers;

    public GearArmorItem(ArmorSet set, Holder<ArmorMaterial> material, ArmorItem.Type type, int durability, Properties properties) {
        super(material, type, properties.stacksTo(1).durability(type.getDurability(durability)));
        this.set = set;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        ItemAttributeModifiers base = super.getDefaultAttributeModifiers();
        double speed = set.speedPerPiece();
        if (speed == 0) {
            return base;
        }
        if (modifiers == null) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "armor_speed." + getType().getName());
            modifiers = base.withModifierAdded(Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(id, speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    EquipmentSlotGroup.bySlot(getEquipmentSlot()));
        }
        return modifiers;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("armor.academycraft." + set.model + ".perk").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
