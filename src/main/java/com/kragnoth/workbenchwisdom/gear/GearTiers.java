package com.kragnoth.workbenchwisdom.gear;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tiered gear, read from the game itself rather than from lists: tools on tiers and armour on armour materials (nearly
 * every mod's) are grouped by kind: pickaxe, axe, shovel, hoe and sword by class, any other tiered tool by the last
 * word of its name (iron_paxel and osmium_paxel are both "paxel"), armour by slot.
 * <ul>
 *   <li>Tools rank by what they can mine: iron ore, diamond ore, obsidian. Wood and gold mine the same, so they're one
 *       tier; so are a mod's copper and stone.</li>
 *   <li>Armour ranks by what its whole set gives, read from the pieces' own stats: armour plus toughness (plus a
 *       little for knockback resistance), durability breaking ties. A material is one tier in every slot: leather,
 *       gold, chainmail, iron, diamond.</li>
 * </ul>
 * Each entry's material is its repair ingredient: what the anvil mends it with.
 */
public final class GearTiers {
    private GearTiers() {}

    /** What each armour piece protects, by item; upgrades never go down in it. */
    private static final Map<Item, Double> PROTECTION = new java.util.concurrent.ConcurrentHashMap<>();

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
        // each armour material's best piece in each slot, and each piece's own protection
        Map<Object, Integer> pieces = new java.util.HashMap<>();
        Map<Object, Map<ArmorItem.Type, Item>> sets = new LinkedHashMap<>();
        Map<Item, Double> own = new LinkedHashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof ArmorItem a && a.getType() != ArmorItem.Type.BODY) {
                Object mat = a.getMaterial();
                pieces.merge(mat, 1, Integer::sum);
                try {
                    own.put(item, protection(item));
                    sets.computeIfAbsent(mat, k -> new java.util.EnumMap<>(ArmorItem.Type.class))
                            .merge(a.getType(), item, (x, y) -> own.get(y) > own.get(x) ? y : x);
                } catch (RuntimeException ignored) {
                    // a modded piece that can't report its stats outside the game: it counts for nothing
                }
            }
        }
        // A material without a piece in every slot (the turtle shell, a diving helmet and boots) has no whole set to
        // compare. It's the same tier as the whole set mended with the same thing (copper diving gear is copper), or if
        // there's none it can match, the best whole set whose pieces in the same slots it matches (a turtle shell
        // protects like an iron helmet).
        Map<Item, Double> setScore = new java.util.HashMap<>();
        for (Item item : own.keySet()) {
            ArmorItem a = (ArmorItem) item;
            Map<ArmorItem.Type, Item> set = sets.get(a.getMaterial());
            Item like = item;
            double score = total(set, set.keySet(), own);
            if (set.size() < 4) {
                double best = -1;
                boolean kin = false;
                for (Map<ArmorItem.Type, Item> other : sets.values()) {
                    double whole = total(other, other.keySet(), own);
                    if (other.size() < 4 || total(other, set.keySet(), own) > score + 1e-9) {
                        continue;
                    }
                    boolean same = sameRepair(item, other.get(a.getType()));
                    if (same == kin ? whole > best : same) {
                        kin = same;
                        best = whole;
                        like = other.get(a.getType());
                    }
                }
                score = Math.max(best, best < 0 ? score : 0);
            }
            setScore.put(item, score * 1000.0 + Math.min(9999, like.getDefaultInstance().getMaxDamage()) / 1_000_000.0);
        }
        PROTECTION.putAll(own);
        for (Item item : BuiltInRegistries.ITEM) {
            try {
                Entry e = entry(item, setScore);
                if (e != null) {
                    boolean lone = item instanceof ArmorItem a && pieces.getOrDefault(a.getMaterial(), 0) < 2;
                    out.add(lone ? new Entry(e.item(), e.kind(), e.rank(), e.material(), false) : e);
                }
            } catch (RuntimeException ex) {
                // a modded item that doesn't behave like its class: leave it out
            }
        }
        return out;
    }

    private static double total(Map<ArmorItem.Type, Item> set, Set<ArmorItem.Type> slots, Map<Item, Double> own) {
        return slots.stream().mapToDouble(s -> own.get(set.get(s))).sum();
    }

    private static boolean sameRepair(Item a, Item b) {
        try {
            Ingredient other = ((ArmorItem) b).getMaterial().value().repairIngredient().get();
            return java.util.Arrays.stream(((ArmorItem) a).getMaterial().value().repairIngredient().get().getItems()).anyMatch(other);
        } catch (RuntimeException e) {
            return false; // a modded material that can't say
        }
    }

    private static Entry entry(Item item, Map<Item, Double> setScore) {
        if (item instanceof ArmorItem armor) {
            if (armor.getType() == ArmorItem.Type.BODY) {
                return null;
            }
            double rank = setScore.getOrDefault(item, 0.0);
            ArmorMaterial m = armor.getMaterial().value();
            return new Entry(item, "armor:" + armor.getType().getName(), rank, m.repairIngredient().get(), true);
        }
        if (item instanceof TieredItem tiered) {
            String kind = item instanceof PickaxeItem ? "pickaxe" : item instanceof AxeItem ? "axe" : item instanceof ShovelItem ? "shovel"
                    : item instanceof HoeItem ? "hoe" : item instanceof SwordItem ? "sword" : lastWord(item);
            if (kind == null) {
                return null;
            }
            Tier tier = tiered.getTier();
            int level = 0;
            for (BlockState s : LEVELS) {
                if (!s.is(tier.getIncorrectBlocksForDrops())) {
                    level++;
                }
            }
            return new Entry(item, "tool:" + kind, level, tier.getRepairIngredient(), true);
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
                    if (to.rank() > from.rank() && to.rank() < best && usable(to, smithed) && !weaker(to, from)) {
                        best = to.rank();
                    }
                }
                List<Entry> targets = new ArrayList<>();
                for (Entry to : kind) {
                    if (to.rank() == best && usable(to, smithed) && !weaker(to, from)) {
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

    /** A material is one tier in every slot, but a single piece of it may still protect less than what's worn now. */
    private static boolean weaker(Entry to, Entry from) {
        return PROTECTION.getOrDefault(to.item(), 0.0) < PROTECTION.getOrDefault(from.item(), 0.0) - 1e-9;
    }

    private static boolean usable(Entry to, Predicate<Item> smithed) {
        return to.target() && !to.material().isEmpty() && !smithed.test(to.item());
    }
}
