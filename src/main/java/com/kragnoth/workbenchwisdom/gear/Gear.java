package com.kragnoth.workbenchwisdom.gear;

import com.kragnoth.workbenchwisdom.compat.ItemKinds;
import net.minecraft.world.item.Items;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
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
        // 26.1.2: ArmorItem / TieredItem / Equipable / ElytraItem / BookItem are gone: read the data components
        EquipmentSlot slot = ItemKinds.equipSlot(s);
        if (slot == EquipmentSlot.BODY) {
            return Kind.NONE; // horse / wolf armour
        }
        if (s.is(ARMOR) || ItemKinds.isArmor(s)) {
            return Kind.ARMOR;
        }
        if (s.is(TOOLS)) {
            return Kind.TOOL;
        }
        boolean wears = s.isDamageableItem() || item.getDefaultInstance().has(DataComponents.MAX_DAMAGE);
        boolean enchantable = ItemKinds.enchantability(s) > 0 && !s.is(Items.BOOK) && !s.is(Items.ENCHANTED_BOOK);
        if (slot != null && slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR
                && (wears || enchantable || s.has(DataComponents.GLIDER))) {
            return Kind.ARMOR;
        }
        if (ItemKinds.isTool(s) || item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof MaceItem
                || item instanceof ShieldItem || item instanceof FishingRodItem || item instanceof ShearsItem
                || item instanceof FlintAndSteelItem || item instanceof BrushItem || s.has(DataComponents.TOOL) || s.has(DataComponents.WEAPON)) {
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
