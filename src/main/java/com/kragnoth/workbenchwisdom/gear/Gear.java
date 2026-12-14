package com.kragnoth.workbenchwisdom.gear;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;  // PORT? 0.00 import net.minecraft.world.item.ArmorItem: class removed
import net.minecraft.world.item.BookItem;  // PORT? 0.00 import net.minecraft.world.item.BookItem: class removed
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.ElytraItem;  // PORT? 0.00 import net.minecraft.world.item.ElytraItem: class removed
import net.minecraft.world.item.EnchantedBookItem;  // PORT? 0.00 import net.minecraft.world.item.EnchantedBookItem: class removed
import net.minecraft.world.item.Equipable;  // PORT? 0.00 import net.minecraft.world.item.Equipable: class removed
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;  // PORT? 0.00 import net.minecraft.world.item.TieredItem: class removed
import net.minecraft.world.item.TridentItem;

/**
 * What counts as gear, whatever mod it's from: something worn (armour) or something used (tools and weapons). Tags
 * first ({@code c:armors}, {@code c:tools}); then what the item is: armour items and anything else worn in an armour
 * slot that wears out or takes enchantments (an elytra...); tools, weapons, shields, shears, fishing rods by class;
 * and anything else that wears out and takes enchantments. Nothing here needs durability left, so gear a "no
 * durability" mod made unbreakable still counts. Pumpkins and heads are worn but neither wear out nor take
 * enchantments; horse and wolf armour isn't worn by players.
 */
public final class Gear {
    private Gear() {}

    public static final TagKey<Item> TOOLS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "tools"));
    public static final TagKey<Item> ARMOR = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "armors"));

    public enum Kind { NONE, TOOL, ARMOR }

    public static Kind kind(ItemStack s) {
        if (s.isEmpty()) {
            return Kind.NONE;
        }
        Item item = s.getItem();
        if (item instanceof ArmorItem a && a.getType() == ArmorItem.Type.BODY) {  // PORT? 0.32 ArmorItem.Type.BODY : ArmorItem.Type -> Items.RESIN_BRICK_SLAB : Item [callsite 0.5/1] | 0.00 class ArmorItem removed | 0.00 ArmorItem.getType() -> ArmorItem.Type: removed, no replacement found | 0.00 class ArmorItem removed
            return Kind.NONE;
        }
        if (s.is(ARMOR) || item instanceof ArmorItem) {  // PORT? 0.00 class ArmorItem removed
            return Kind.ARMOR;
        }
        if (s.is(TOOLS)) {
            return Kind.TOOL;
        }
        boolean wears = s.isDamageableItem() || item.getDefaultInstance().has(DataComponents.MAX_DAMAGE);
        boolean enchantable = item.getEnchantmentValue(s) > 0 && !(item instanceof BookItem) && !(item instanceof EnchantedBookItem);  // PORT? 0.00 IItemExtension.getEnchantmentValue(ItemStack) -> int: removed, no replacement found | 0.00 class BookItem removed | 0.00 class EnchantedBookItem removed
        Equipable eq = Equipable.get(s);  // PORT? 0.71 Equipable.get(ItemStack) -> Equipable -> Equippable.slot() -> EquipmentSlot [callsite 3/3] | 0.00 class Equipable removed | 0.00 class Equipable removed
        if (eq != null && eq.getEquipmentSlot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR  // PORT? 0.81 Equipable.getEquipmentSlot() -> EquipmentSlot -> Equippable.slot() -> EquipmentSlot [callsite 3/3; other class]
                && (wears || enchantable || item instanceof ElytraItem)) {  // PORT? 0.00 class ElytraItem removed
            return Kind.ARMOR;
        }
        if (item instanceof TieredItem || item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof MaceItem  // PORT? 0.00 class TieredItem removed
                || item instanceof ShieldItem || item instanceof FishingRodItem || item instanceof ShearsItem
                || item instanceof FlintAndSteelItem || item instanceof BrushItem || s.has(DataComponents.TOOL)) {
            return Kind.TOOL;
        }
        return wears && (enchantable || s.isEnchantable()) ? Kind.TOOL : Kind.NONE;
    }

    public static boolean isGear(ItemStack s) {
        return kind(s) != Kind.NONE;
    }

    /** Both the same kind of gear (tool and tool, armour and armour). */
    public static boolean sameKind(ItemStack a, ItemStack b) {
        Kind k = kind(a);
        return k != Kind.NONE && k == kind(b);
    }
}
