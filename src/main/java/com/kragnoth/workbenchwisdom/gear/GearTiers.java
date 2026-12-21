package com.kragnoth.workbenchwisdom.gear;

import com.kragnoth.workbenchwisdom.compat.ItemKinds;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tiered gear, read from the game itself rather than from lists: tools on tiers and armour on armour materials (nearly
 * every mod's) are grouped by kind: pickaxe, axe, shovel, hoe and sword by class, any other tiered tool by the last
 * word of its name (iron_paxel and osmium_paxel are both "paxel"), armour by slot.
 * <ul>
 *   <li>Tools rank by what they can mine: iron ore, diamond ore, obsidian. Wood and gold mine the same, so they're one
 *       tier; so are copper and stone.</li>
 *   <li>Armour ranks by what its whole set gives, read from the pieces' own stats: armour plus toughness (plus a
 *       little for knockback resistance), durability breaking ties. A material is one tier in every slot: leather,
 *       copper, gold, chainmail, iron, diamond.</li>
 * </ul>
 * Each entry's material is its repair ingredient: what the anvil mends it with.
 */
public final class GearTiers {
    private GearTiers() {}

    /** A tiered item: its kind ("tool:pickaxe", "armor:helmet"), rank within the kind, and material. */
    public record Entry(Item item, String kind, double rank, Ingredient material, boolean target) {
        /** "pickaxe", "helmet": the part of the kind after the colon. */
        public String type() {
            return kind.substring(kind.indexOf(':') + 1);
        }
    }

    private static final BlockState[] LEVELS = {
            Blocks.IRON_ORE.defaultBlockState(), Blocks.DIAMOND_ORE.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState()};

    /** Every tiered tool and armour piece in the game. */
    public static List<Entry> scan() {
        List<Entry> out = new ArrayList<>();
        // each armour material's whole-set protection, and each piece's own
        // 26.1.2: armour is an item with an equippable component in a humanoid armour slot and armour stats; its
        // "material" is the equipment asset id (minecraft:iron ...), which is what ArmorItem.getMaterial() named.
        Map<Object, Integer> pieces = new java.util.HashMap<>();
        Map<Object, Double> sets = new java.util.HashMap<>();
        Map<Item, Double> own = new java.util.HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack st = item.getDefaultInstance();
            Object mat = armorMaterial(st);
            if (mat != null) {
                pieces.merge(mat, 1, Integer::sum);
                try {
                    double p = protection(item);
                    own.put(item, p);
                    sets.merge(mat, p, Double::sum);
                } catch (RuntimeException ignored) {
                    // a modded piece that can't report its stats outside the game: it counts for nothing
                }
            }
        }
        // A lone piece (the turtle shell) has no set to compare. It ranks with the best set whose piece in the same
        // slot it matches (a turtle shell protects like an iron helmet), and it's never upgraded into: it's a special
        // item, not a tier, though it upgrades onward itself.
        Map<Item, Double> setScore = new java.util.HashMap<>();
        for (Item item : own.keySet()) {
            ItemStack a = item.getDefaultInstance();
            Object am = armorMaterial(a);
            if (pieces.get(am) >= 2) {
                setScore.put(item, sets.get(am));
                continue;
            }
            double best = 0;
            for (Map.Entry<Item, Double> other : own.entrySet()) {
                ItemStack b = other.getKey().getDefaultInstance();
                Object bm = armorMaterial(b);
                if (ItemKinds.armorSlot(b) == ItemKinds.armorSlot(a) && pieces.get(bm) >= 2 && other.getValue() <= own.get(item) + 1e-9) {
                    best = Math.max(best, sets.get(bm));
                }
            }
            setScore.put(item, best);
        }
        for (Item item : BuiltInRegistries.ITEM) {
            try {
                Entry e = entry(item, setScore);
                if (e != null) {
                    Object m = armorMaterial(item.getDefaultInstance());
                    boolean lone = m != null && pieces.getOrDefault(m, 0) < 2;
                    out.add(lone ? new Entry(e.item(), e.kind(), e.rank(), e.material(), false) : e);
                }
            } catch (RuntimeException ex) {
                // a modded item that doesn't behave like its class: leave it out
            }
        }
        return out;
    }

    /** The armour material of a humanoid armour piece (its equipment asset id), or null. */
    private static Object armorMaterial(ItemStack st) {
        return ItemKinds.isArmor(st) ? ItemKinds.armorMaterialId(st).orElse(null) : null;
    }

    private static String armorKind(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "helmet";
            case CHEST -> "chestplate";
            case LEGS -> "leggings";
            case FEET -> "boots";
            default -> slot.getName();
        };
    }

    /** What the item is repaired with (its repairable component), or an empty ingredient. */
    private static Ingredient repair(ItemStack st) {
        Repairable r = st.get(DataComponents.REPAIRABLE);
        return r == null ? Ingredient.of() : Ingredient.of(r.items());
    }

    private static Entry entry(Item item, Map<Item, Double> setScore) {
        ItemStack st = item.getDefaultInstance();
        if (armorMaterial(st) != null) {
            int durability = Math.min(9999, st.getMaxDamage());
            double rank = setScore.getOrDefault(item, 0.0) * 1000.0 + durability / 1_000_000.0;
            return new Entry(item, "armor:" + armorKind(ItemKinds.armorSlot(st)), rank, repair(st), true);
        }
        // 26.1.2: TieredItem is gone; a tiered tool is a tool/weapon with a repair material (ItemKinds.isTool)
        if (ItemKinds.isTool(st)) {
            String kind = st.is(ItemTags.PICKAXES) ? "pickaxe" : st.is(ItemTags.AXES) ? "axe" : st.is(ItemTags.SHOVELS) ? "shovel"
                    : st.is(ItemTags.HOES) ? "hoe" : st.is(ItemTags.SWORDS) ? "sword" : st.is(ItemTags.SPEARS) ? "spear" : lastWord(item);
            if (kind == null) {
                return null;
            }
            // mining level: the tier's "incorrect for drops" tag is the tool component's rule that denies drops
            HolderSet<Block> incorrect = incorrectBlocks(st);
            int level = 0;
            for (BlockState s : LEVELS) {
                if (incorrect == null || !s.is(incorrect)) {
                    level++;
                }
            }
            return new Entry(item, "tool:" + kind, level, repair(st), true);
        }
        return null;
    }

    /**
     * The blocks a tool of this tier can't get drops from. Swords and spears have no such rule themselves (a sword's
     * tool component only covers cobwebs and the like), so they rank with the tools of their repair material.
     */
    private static HolderSet<Block> incorrectBlocks(ItemStack st) {
        HolderSet<Block> own = deniedDrops(st);
        Repairable a = st.get(DataComponents.REPAIRABLE);
        if (own != null || a == null || a.items().unwrapKey().isEmpty()) {
            return own;
        }
        for (Item other : BuiltInRegistries.ITEM) {
            ItemStack o = other.getDefaultInstance();
            Repairable b = o.get(DataComponents.REPAIRABLE);
            if (b != null && a.items().unwrapKey().equals(b.items().unwrapKey())) {
                HolderSet<Block> denied = deniedDrops(o);
                if (denied != null) {
                    return denied;
                }
            }
        }
        return null;
    }

    private static HolderSet<Block> deniedDrops(ItemStack st) {
        Tool tool = st.get(DataComponents.TOOL);
        if (tool != null) {
            for (Tool.Rule r : tool.rules()) {
                if (r.correctForDrops().isPresent() && !r.correctForDrops().get()) {
                    return r.blocks();
                }
            }
        }
        return null;
    }

    /**
     * What a piece protects, as its tooltip shows it: armour plus toughness (each point of toughness counts like a
     * point of armour), plus ten points per whole of knockback resistance. Read from the item's own attribute
     * modifiers, so a mod that sets its stats there rather than on the armour material is ranked by what it really
     * gives.
     */
    private static double protection(Item item) {
        double total = 0;
        for (var e : item.getDefaultInstance().getAttributeModifiers().modifiers()) {
            if (e.modifier().operation() != net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE) {
                continue;
            }
            double v = e.modifier().amount();
            if (e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR)
                    || e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS)) {
                total += v;
            } else if (e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)) {
                total += v * 10;
            }
        }
        return total;
    }

    private static String lastWord(Item item) {
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        int i = path.lastIndexOf('_');
        return i < 0 || i == path.length() - 1 ? null : path.substring(i + 1);
    }

    /**
     * For each entry not in {@code skip}: the entries one rank up in its kind (all of them, if several mods have one
     * there). Items nothing can pay for, or that only the smithing table makes ({@code smithed}: netherite), are never
     * targets. Items of the same rank don't upgrade into each other.
     */
    public static Map<Entry, List<Entry>> next(List<Entry> all, Set<Item> skip, Predicate<Item> smithed) {
        Map<String, List<Entry>> byKind = new LinkedHashMap<>();
        for (Entry e : all) {
            byKind.computeIfAbsent(e.kind(), k -> new ArrayList<>()).add(e);
        }
        Map<Entry, List<Entry>> out = new LinkedHashMap<>();
        for (List<Entry> kind : byKind.values()) {
            for (Entry from : kind) {
                if (skip.contains(from.item())) {
                    continue;
                }
                double best = Double.MAX_VALUE;
                for (Entry to : kind) {
                    if (to.rank() > from.rank() && to.rank() < best && usable(to, smithed)) {
                        best = to.rank();
                    }
                }
                List<Entry> targets = new ArrayList<>();
                for (Entry to : kind) {
                    if (to.rank() == best && usable(to, smithed)) {
                        targets.add(to);
                    }
                }
                if (!targets.isEmpty()) {
                    out.put(from, targets);
                }
            }
        }
        return out;
    }

    private static boolean usable(Entry to, Predicate<Item> smithed) {
        return to.target() && !to.material().isEmpty() && !smithed.test(to.item());
    }
}
