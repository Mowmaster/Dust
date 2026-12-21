package com.mowmaster.dust.Features.DustComposition;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.mowmaster.dust.Features.DustComposition.DustElements.*;

// What goes on top of an item's dust (DustCompositions, CraftedCompositions):
//   Units     raw materials count by how much they hold: glass 3 (a pane about 1), a log 4 (a plank 1); a metal nugget is 1 of its elements, an ingot (or raw metal,
//             a diamond, an emerald) 9, so a block of 9 is 81; coal, redstone and lapis 1 (their blocks 9); a quartz
//             or amethyst shard (4 to a block) 2, so its block is 8.
//   Ores      the most it can drop when mined without Fortune or Silk Touch, as that drop's own dust, plus the rock
//             it's set in: an iron ore is one raw iron (9) and stone, a redstone ore five redstone (5), a lapis ore
//             nine lapis (9), a copper ore five raw copper (45). So a silk-touched ore is never worth more than mining
//             it would give (no dust loop out of ores). Ores not listed in ORE_DROPS keep their data map entry as it
//             is.
//   Weathered copper (exposed, weathered, oxidized) is its unweathered block, plus rust for each stage.
//   Extras    a crafted item is what goes into it, plus whatever of its dust:elements data map entry that misses (a
//             torch's light, a pickaxe's tool, a door's protection), and its traits (below). Each missing element
//             gets the share it has in the entry: a pickaxe of 31 elements whose entry lists 3 gets ~10 Tool.
//   Traits    from what the item is, for items any data map misses (other mods' too):
//               Tool        pickaxes, axes, shovels, hoes, shears, flint and steel, brushes, fishing rods
//               Damage      swords, spears, maces, tridents
//               Protection  anything that gives armour
//               Armor       shields, and anything that gives armour toughness (diamond, netherite)
//               Light       blocks that give off light (in any state: a lit furnace, a lit candle)
//               Sound       note blocks, jukeboxes, bells, music discs and their fragment, horns, sculk sensors
public final class ElementExtras
{
    private static final TagKey<Item> INGOTS = itemTag("c", "ingots");
    private static final TagKey<Item> NUGGETS = itemTag("c", "nuggets");
    private static final TagKey<Item> RAW_MATERIALS = itemTag("c", "raw_materials");

    // A nugget is 1 unit; an ingot is 9 nuggets
    public static final int NUGGET = 1;
    public static final int INGOT = 9;
    // The most of one missing element an item is given
    private static final int MOST_SCALE = 32;

    // Raw materials (vanilla), by how many units each is. Other mods' ingots, nuggets and raw metals go by their c: tags.
    private static final Map<Identifier, Integer> UNITS = Map.ofEntries(
            vanilla("iron_nugget", NUGGET), vanilla("gold_nugget", NUGGET), vanilla("copper_nugget", NUGGET),
            vanilla("iron_ingot", INGOT), vanilla("gold_ingot", INGOT), vanilla("copper_ingot", INGOT),
            vanilla("netherite_ingot", INGOT), vanilla("netherite_scrap", INGOT),
            vanilla("raw_iron", INGOT), vanilla("raw_gold", INGOT), vanilla("raw_copper", INGOT),
            vanilla("diamond", INGOT), vanilla("emerald", INGOT),
            vanilla("quartz", 2), vanilla("amethyst_shard", 2),
            // Glass: 3, so a pane (16 from 6 glass) is about 1
            vanilla("glass", 3));
    // Logs (and stems, wood): 4, a plank's worth each (4 planks to a log)
    private static final int LOG = 4;

    // An ore's drop (mined without Fortune or Silk Touch) and the most of it one ore gives. Deepslate ores drop the
    // same as their stone ones. Ancient debris drops itself, but is only worth the scrap it smelts into.
    private record OreDrop(Identifier item, int most) {}

    private static final Map<Identifier, OreDrop> ORE_DROPS = oreDrops();

    private static Map<Identifier, OreDrop> oreDrops()
    {
        Map<Identifier, OreDrop> drops = new java.util.HashMap<>();
        for (String prefix : List.of("", "deepslate_")) {
            drops.put(Identifier.withDefaultNamespace(prefix + "coal_ore"), new OreDrop(Identifier.withDefaultNamespace("coal"), 1));
            drops.put(Identifier.withDefaultNamespace(prefix + "iron_ore"), new OreDrop(Identifier.withDefaultNamespace("raw_iron"), 1));
            drops.put(Identifier.withDefaultNamespace(prefix + "gold_ore"), new OreDrop(Identifier.withDefaultNamespace("raw_gold"), 1));
            drops.put(Identifier.withDefaultNamespace(prefix + "copper_ore"), new OreDrop(Identifier.withDefaultNamespace("raw_copper"), 5));
            drops.put(Identifier.withDefaultNamespace(prefix + "redstone_ore"), new OreDrop(Identifier.withDefaultNamespace("redstone"), 5));
            drops.put(Identifier.withDefaultNamespace(prefix + "lapis_ore"), new OreDrop(Identifier.withDefaultNamespace("lapis_lazuli"), 9));
            drops.put(Identifier.withDefaultNamespace(prefix + "diamond_ore"), new OreDrop(Identifier.withDefaultNamespace("diamond"), 1));
            drops.put(Identifier.withDefaultNamespace(prefix + "emerald_ore"), new OreDrop(Identifier.withDefaultNamespace("emerald"), 1));
        }
        drops.put(Identifier.withDefaultNamespace("nether_quartz_ore"), new OreDrop(Identifier.withDefaultNamespace("quartz"), 1));
        drops.put(Identifier.withDefaultNamespace("nether_gold_ore"), new OreDrop(Identifier.withDefaultNamespace("gold_nugget"), 6));
        drops.put(Identifier.withDefaultNamespace("ancient_debris"), new OreDrop(Identifier.withDefaultNamespace("netherite_scrap"), 1));
        // Dust's crystal ores: one crystal each
        Map<String, String> crystals = Map.of("fire", "crystal_red", "water", "crystal_blue", "earth", "crystal_green",
                "order", "crystal_white", "chaos", "crystal_black", "inert", "crystal_inert");
        crystals.forEach((element, crystal) -> {
            Identifier drop = Identifier.fromNamespaceAndPath(com.mowmaster.dust.DustReferences.MODID, crystal);
            for (String suffix : List.of("", "_deepslate")) {
                drops.put(Identifier.fromNamespaceAndPath(com.mowmaster.dust.DustReferences.MODID, "block_" + element + "_crystal_ore" + suffix), new OreDrop(drop, 1));
            }
        });
        return Map.copyOf(drops);
    }

    private static final Set<Item> TOOLS = Set.of(Items.SHEARS, Items.FLINT_AND_STEEL, Items.BRUSH, Items.FISHING_ROD);
    private static final Set<Item> WEAPONS = Set.of(Items.MACE, Items.TRIDENT);
    private static final Set<Item> SOUNDS = Set.of(Items.NOTE_BLOCK, Items.JUKEBOX, Items.BELL, Items.DISC_FRAGMENT_5,
            Items.SCULK_SENSOR, Items.CALIBRATED_SCULK_SENSOR, Items.SCULK_SHRIEKER);

    // Whether a block gives off light in any of its states (worked out once per block)
    private static final Map<Block, Boolean> GLOWS = new ConcurrentHashMap<>();

    private ElementExtras() {}

    private static TagKey<Item> itemTag(String namespace, String path)
    {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static Map.Entry<Identifier, Integer> vanilla(String path, int units)
    {
        return Map.entry(Identifier.withDefaultNamespace(path), units);
    }

    // ---- units ----

    // A data map entry as the item's units: its elements that many times over (an ore's stone just once)
    public static DustComposition scaled(ItemStack stack, DustComposition listed)
    {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        OreDrop ore = ORE_DROPS.get(id);
        if (ore != null) {
            DustComposition drop = BuiltInRegistries.ITEM.getOptional(ore.item())
                    .map(item -> DustCompositions.ofUncrafted(new ItemStack(item))).orElse(null);
            if (drop == null) return listed;
            // What it's set in, as its entry lists it: stone, deepslate (stone and chaos), netherrack (stone and fire)
            Set<DustElement> host = path.startsWith("deepslate_") || path.endsWith("_deepslate") ? Set.of(STONE, CHAOS)
                    : path.startsWith("nether_") ? Set.of(STONE, FIRE) : Set.of(STONE);
            List<DustElement> elements = new ArrayList<>();
            listed.counted().forEach((element, count) -> {
                if (host.contains(element)) elements.add(element);
            });
            for (int i = 0; i < ore.most(); i++) elements.addAll(drop.elements());
            return new DustComposition(elements);
        }
        Integer units = UNITS.get(id);
        if (units == null && stack.is(ItemTags.LOGS)) units = LOG;
        if (units == null) {
            if (stack.is(NUGGETS)) units = NUGGET;
            else if (stack.is(INGOTS) || stack.is(RAW_MATERIALS)) units = INGOT;
        }
        return units == null || units <= 1 ? listed : times(listed, units);
    }

    private static DustComposition times(DustComposition composition, int units)
    {
        List<DustElement> elements = new ArrayList<>();
        composition.counted().forEach((element, count) -> {
            for (int i = 0; i < count * units; i++) elements.add(element);
        });
        return new DustComposition(elements);
    }

    // ---- weathered copper ----

    // The unweathered form of an exposed / weathered / oxidized copper block's item, or null if it isn't one
    public static @Nullable Item unweathered(Item item)
    {
        if (!(item instanceof BlockItem blockItem) || !(blockItem.getBlock() instanceof WeatheringCopper copper)) return null;
        if (copper.getAge() == WeatheringCopper.WeatherState.UNAFFECTED) return null;
        Block first = WeatheringCopper.getFirst(blockItem.getBlock());
        Item firstItem = first.asItem();
        return first == blockItem.getBlock() || firstItem == Items.AIR ? null : firstItem;
    }

    // The unweathered block's dust, plus rust for each stage: about a twelfth of it per stage (at least 1)
    public static DustComposition weathered(Item item, DustComposition unweathered)
    {
        int stage = item instanceof BlockItem blockItem && blockItem.getBlock() instanceof WeatheringCopper copper ? copper.getAge().ordinal() : 1;
        int perStage = Math.max(1, Math.round(unweathered.elements().size() / 12F));
        List<DustElement> elements = new ArrayList<>(unweathered.elements());
        for (int i = 0; i < perStage * stage; i++) elements.add(RUST);
        return new DustComposition(elements);
    }

    // ---- extras ----

    // The composition with what its data map entry and traits add on top (see the top). null stays null unless the
    // item has traits; an entry listed as empty (no dust) stays empty.
    public static @Nullable DustComposition withExtras(ItemStack stack, @Nullable DustComposition base)
    {
        DustComposition listed = stack.typeHolder().getData(DustDataMaps.ELEMENTS);
        if (listed != null && listed.isEmpty()) return base;
        Map<DustElement, Integer> wanted = new LinkedHashMap<>();
        if (listed != null) wanted.putAll(listed.counted());
        for (DustElement trait : traits(stack)) wanted.putIfAbsent(trait, 1);
        if (wanted.isEmpty()) return base;
        if (base == null || base.elements().isEmpty()) {
            List<DustElement> elements = new ArrayList<>();
            wanted.forEach((element, count) -> {
                for (int i = 0; i < count; i++) elements.add(element);
            });
            return new DustComposition(elements);
        }
        Map<DustElement, Integer> has = base.counted();
        int wantedTotal = wanted.values().stream().mapToInt(Integer::intValue).sum();
        int scale = Math.clamp(Math.round(base.elements().size() / (float) wantedTotal), 1, MOST_SCALE);
        List<DustElement> elements = new ArrayList<>(base.elements());
        wanted.forEach((element, count) -> {
            if (has.containsKey(element)) return;
            for (int i = 0; i < count * scale; i++) elements.add(element);
        });
        return elements.size() == base.elements().size() ? base.capped() : new DustComposition(elements).capped();
    }

    // ---- traits ----

    public static List<DustElement> traits(ItemStack stack)
    {
        List<DustElement> traits = new ArrayList<>();
        Item item = stack.getItem();
        boolean sword = stack.is(ItemTags.SWORDS) || stack.is(ItemTags.SPEARS);
        if (TOOLS.contains(item) || (!sword && stack.has(DataComponents.TOOL))
                || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES)) {
            traits.add(TOOL);
        }
        if (sword || WEAPONS.contains(item)) traits.add(DAMAGE);
        boolean armor = false, tough = false;
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
            if (entry.modifier().amount() <= 0) continue;
            if (entry.attribute().value() == Attributes.ARMOR.value()) armor = true;
            if (entry.attribute().value() == Attributes.ARMOR_TOUGHNESS.value()) tough = true;
        }
        if (armor) traits.add(PROTECTION);
        if (tough || stack.has(DataComponents.BLOCKS_ATTACKS)) traits.add(ARMOR);
        if (item instanceof BlockItem blockItem && glows(blockItem.getBlock())) traits.add(LIGHT);
        if (SOUNDS.contains(item) || stack.has(DataComponents.JUKEBOX_PLAYABLE) || stack.has(DataComponents.INSTRUMENT)) traits.add(SOUND);
        return traits;
    }

    private static boolean glows(Block block)
    {
        return GLOWS.computeIfAbsent(block, key -> key.getStateDefinition().getPossibleStates().stream().anyMatch(state -> state.getLightEmission() > 0));
    }
}
