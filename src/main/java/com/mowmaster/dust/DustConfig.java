package com.mowmaster.dust;

import net.neoforged.neoforge.common.ModConfigSpec;

// Dust's game settings (config/dust-synced.toml: loaded with the server, sent to clients). Registered in Dust
// as SYNCED (FML 12's config types: LOCAL, CLIENT, SYNCED, STARTUP; there's no COMMON any more).
// [spells.metal]: what Metal's block effect drops from blocks that aren't ores: a nugget, picked by these weights (the
// chance of each is its weight out of the total).
// [dust_clouds]: the dusty air round spilled dust (Features/DustStorage/DustClouds): whether it explodes, how much dust
// it takes, how big the blasts are, how far a pile's cloud reaches.
// [worldgen]: how rare Dust's geodes, ore boulders, flowers and trees are in new terrain (Features/Worldgen), and whether
// sanctums generate (off by default).
// [aura]: how fast chunks' aura changes (Features/Magic/ChunkAura).
// [foundry]: how fast the Elemental Foundry works, the dust it takes, and what Air and Fracture add (Features/Foundry/FoundryWork).
public final class DustConfig
{
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue METAL_COPPER_WEIGHT;
    public static final ModConfigSpec.IntValue METAL_IRON_WEIGHT;
    public static final ModConfigSpec.IntValue METAL_GOLD_WEIGHT;

    public static final ModConfigSpec.BooleanValue DUST_EXPLOSIONS;
    public static final ModConfigSpec.IntValue DUST_TO_EXPLODE;
    public static final ModConfigSpec.DoubleValue DUST_EXPLOSION_POWER;
    public static final ModConfigSpec.DoubleValue DUST_EXPLOSION_MAX_POWER;
    public static final ModConfigSpec.IntValue DUST_CLOUD_SIZE;

    public static final ModConfigSpec.IntValue GEODE_RARITY;
    public static final ModConfigSpec.IntValue BOULDER_RARITY;
    public static final ModConfigSpec.IntValue OCEAN_BOULDER_RARITY;
    public static final ModConfigSpec.IntValue FLOWER_RARITY;
    public static final ModConfigSpec.IntValue TREE_RARITY;
    public static final ModConfigSpec.IntValue RUIN_RARITY;
    public static final ModConfigSpec.BooleanValue SANCTUM_STRUCTURES;
    public static final ModConfigSpec.DoubleValue AURA_CHANGE_RATE;
    public static final ModConfigSpec.IntValue SPAWNER_COOLDOWN;
    public static final ModConfigSpec.BooleanValue LABYRINTH_KEEP_INVENTORY;
    public static final ModConfigSpec.DoubleValue SPAWNER_KEY_CHANCE;
    public static final ModConfigSpec.BooleanValue ALL_RESEARCH_UNLOCKED;
    public static final ModConfigSpec.IntValue GOLEM_MAX_RADIUS;
    public static final ModConfigSpec.IntValue GOLEM_FUEL_PER_JOB;
    public static final ModConfigSpec.IntValue CASTER_USES_PER_ENERGY;
    public static final ModConfigSpec.IntValue ENCHANTMENT_YIELD_PERCENT;
    public static final ModConfigSpec.IntValue GOLEM_ANCHOR_RADIUS;
    public static final ModConfigSpec.IntValue GOLEM_HEAVY_JOB_FUEL;
    public static final ModConfigSpec.IntValue GOLEM_RECRUIT_RADIUS;
    public static final ModConfigSpec.IntValue GOLEM_BREED_LIMIT;
    public static final ModConfigSpec.IntValue GOLEM_HUNT_KEEP;
    public static final ModConfigSpec.IntValue GOLEM_FISH_SPOTS;
    public static final ModConfigSpec.IntValue GOLEM_FISH_SECONDS;
    public static final ModConfigSpec.DoubleValue GOLEM_EXPERIENCE_SCALE;
    public static final ModConfigSpec.DoubleValue FELLED_LEAF_DECAY_SPEED;
    public static final ModConfigSpec.IntValue FOUNDRY_BREATH_TICKS;
    public static final ModConfigSpec.IntValue FOUNDRY_ITEMS_PER_BREATH;
    public static final ModConfigSpec.IntValue FOUNDRY_DUST_HELD;
    public static final ModConfigSpec.IntValue FOUNDRY_FIRE_PER_ITEM;
    public static final ModConfigSpec.IntValue FOUNDRY_AIR_PER_ITEM;
    public static final ModConfigSpec.IntValue FOUNDRY_FRACTURE_PER_ORE;
    public static final ModConfigSpec.IntValue FOUNDRY_NUGGETS;
    public static final ModConfigSpec.IntValue FOUNDRY_FORTUNE;
    public static final ModConfigSpec.BooleanValue TRANSACTION_LEAK_CHECK;

    static {
        BUILDER.push("spells").comment("Metal on a block that isn't an ore: the nugget it drops when broken, by weight").push("metal");
        METAL_COPPER_WEIGHT = BUILDER.comment("Copper nugget").defineInRange("copper", 70, 0, 1000);
        METAL_IRON_WEIGHT = BUILDER.comment("Iron nugget").defineInRange("iron", 20, 0, 1000);
        METAL_GOLD_WEIGHT = BUILDER.comment("Gold nugget").defineInRange("gold", 10, 0, 1000);
        BUILDER.pop(2);

        BUILDER.comment("The dusty air round Dust Piles (spilled out of tubes with no jar)").push("dust_clouds");
        DUST_EXPLOSIONS = BUILDER.comment("Whether a spark (a flame, a burning mob, an exploding creeper, a spell, a flint and steel) in a thick enough cloud makes it explode")
                .define("explosions", true);
        DUST_TO_EXPLODE = BUILDER.comment("How much dust has to be in the air at a spark for it to explode (the haze is half see-through at this much)")
                .defineInRange("dust_to_explode", 500, 1, 100000);
        DUST_EXPLOSION_POWER = BUILDER.comment("Explosion power with dust_to_explode dust (TNT is 4); it grows with the square root of the dust")
                .defineInRange("explosion_power", 8.0, 0.0, 64.0);
        DUST_EXPLOSION_MAX_POWER = BUILDER.comment("The most power one blast can have")
                .defineInRange("max_power", 16.0, 0.0, 64.0);
        DUST_CLOUD_SIZE = BUILDER.comment("How wide the cloud round each pile is, in blocks (9: 9x9; even numbers round down to odd)")
                .defineInRange("cloud_size", 9, 1, 17);
        BUILDER.pop();

        BUILDER.comment("What Dust adds to newly generated terrain (Features/Worldgen): about one in this many chunks, where the biome suits it").push("worldgen");
        GEODE_RARITY = BUILDER.comment("Element geodes, underground in biomes rich in a primal (vanilla's amethyst geodes are one in 24)")
                .defineInRange("geode_rarity", 48, 1, 100000);
        BOULDER_RARITY = BUILDER.comment("Ore boulders on the surface (64: about one in a small biome, 4 in a medium one, 16 in a large one)")
                .defineInRange("boulder_rarity", 64, 1, 100000);
        OCEAN_BOULDER_RARITY = BUILDER.comment("Ore boulders on the ocean floor")
                .defineInRange("ocean_boulder_rarity", 48, 1, 100000);
        FLOWER_RARITY = BUILDER.comment("Patches of elemental flowers, in biomes rich in their element")
                .defineInRange("flower_rarity", 32, 1, 100000);
        TREE_RARITY = BUILDER.comment("Elemental trees, in biomes rich in their element")
                .defineInRange("tree_rarity", 24, 1, 100000);
        RUIN_RARITY = BUILDER.comment("Ancient ruins (glyph walls) on the surface, anywhere in the overworld (128: half as common as ore boulders)")
                .defineInRange("ruin_rarity", 128, 1, 100000);
        SANCTUM_STRUCTURES = BUILDER.comment("Whether sanctums (with their Arcane Spawners, vaults and portals to the labyrinths) generate in new terrain. Off while they're being worked on")
                .define("sanctums", false);
        BUILDER.pop();

        BUILDER.comment("The aura of dust in each chunk (Features/Magic/ChunkAura)").push("aura");
        AURA_CHANGE_RATE = BUILDER.comment("How fast a chunk's aura evens out with its neighbours and drifts back to normal (1: the original rate; 3: three times as fast)")
                .defineInRange("change_rate", 3.0, 0.1, 20.0);
        BUILDER.pop();

        BUILDER.comment("Research (Features/Research)").push("research");
        ALL_RESEARCH_UNLOCKED = BUILDER.comment("Whether every discovery in the Research Notes' Research tab (Dust's machines, stations and pylons) counts as",
                        "unlocked for every player from the start: their recipes can be made, and show in JEI, and the Research tab is hidden (the blocks",
                        "are still in the Blocks tab). Only that tab: blocks, items, creatures and the rest are still researched in the world with Research",
                        "Notes. On while the Research tab is being reworked; turn off to unlock its discoveries as normal")
                .define("all_unlocked", true);
        BUILDER.pop();

        BUILDER.comment("Sanctums and their labyrinths (Features/Sanctums, Features/Labyrinth)").push("sanctums");
        SPAWNER_COOLDOWN = BUILDER.comment("Ticks an Arcane Spawner rests once its wave is beaten (36000: half an hour, as a trial spawner)")
                .defineInRange("spawner_cooldown", 36000, 20, 10000000);
        SPAWNER_KEY_CHANCE = BUILDER.comment("The chance that each player who helped beat an Arcane Spawner's wave also gets a Vault Key of its element (0.2: one in five)")
                .defineInRange("spawner_key_chance", 0.2, 0.0, 1.0);
        LABYRINTH_KEEP_INVENTORY = BUILDER.comment("Whether players who die in a labyrinth keep everything they had (they wake in front of the portal they came through either way)")
                .define("labyrinth_keep_inventory", true);
        BUILDER.pop();

        BUILDER.comment("Work Golems and Work Runes (Features/Golems)").push("golems");
        GOLEM_MAX_RADIUS = BUILDER.comment("How far from its rune (across, and up or down) an Area work card may reach for a Work Rune's area. A card reaching",
                        "further is ignored and the rune works its default 9 x 9 area")
                .defineInRange("max_area_radius", 32, 4, 63);
        GOLEM_FUEL_PER_JOB = BUILDER.comment("How much dust a Work Golem uses for each job it does (0: golems need no fuel)")
                .defineInRange("fuel_per_job", 1, 0, 20);
        GOLEM_ANCHOR_RADIUS = BUILDER.comment("How far a golem wearing a Ball and Chain may go from where it was put on (its anchor)")
                .defineInRange("anchor_radius", 16, 4, 64);
        GOLEM_HEAVY_JOB_FUEL = BUILDER.comment("How many times fuel_per_job heavy jobs use: mining a block, felling a tree, a catch")
                .defineInRange("heavy_job_fuel", 2, 1, 10);
        GOLEM_RECRUIT_RADIUS = BUILDER.comment("How close (across, and up or down) a golem must be to a Work Rune to take its orders (golems linked to a",
                        "rune with a Golem Wand take its orders from anywhere)")
                .defineInRange("recruit_radius", 8, 2, 32);
        GOLEM_BREED_LIMIT = BUILDER.comment("A Breed rune stops feeding a kind of animal once its area holds this many of that kind")
                .defineInRange("breed_limit", 16, 2, 128);
        GOLEM_HUNT_KEEP = BUILDER.comment("How many grown animals of a kind a Hunt rune leaves in its area")
                .defineInRange("hunt_keep", 6, 0, 128);
        GOLEM_FISH_SPOTS = BUILDER.comment("How many golems may fish for one Fish rune at once")
                .defineInRange("fish_spots", 4, 1, 16);
        GOLEM_FISH_SECONDS = BUILDER.comment("How long a golem fishes for each catch (seconds; a Gold Golem half as long)")
                .defineInRange("fish_seconds", 15, 2, 120);
        GOLEM_EXPERIENCE_SCALE = BUILDER.comment("How much experience golem levels need, against the default (20, 60, 150, 300, 500)")
                .defineInRange("experience_scale", 1.0, 0.1, 10.0);
        BUILDER.pop();

        BUILDER.comment("Spell Casters (Features/Spells/caster)").push("spell_caster");
        CASTER_USES_PER_ENERGY = BUILDER.comment("How many casts one Energy dust drawn from a jar powers in a Spell Caster")
                .defineInRange("uses_per_energy_dust", 10, 1, 100);
        BUILDER.pop();

        BUILDER.comment("Enchantments' elements (Features/DustComposition/EnchantmentElements; per enchantment in the",
                "dust:elements enchantment data map)").push("enchantments");
        ENCHANTMENT_YIELD_PERCENT = BUILDER.comment("How much of an enchantment's dust (what replicating it costs) the Still and the Dust Separator",
                        "get back out of an enchanted item, in percent")
                .defineInRange("yield_percent", 10, 0, 100);
        BUILDER.pop();

        BUILDER.comment("Trees (Features/Trees)").push("trees");
        FELLED_LEAF_DECAY_SPEED = BUILDER.comment("How many times faster than usual the leaves of a tree felled by a Woodcut golem or the Trees",
                        "felling spell fall away (1: as fast as leaves usually decay)")
                .defineInRange("felled_leaf_decay_speed", 4.0, 1.0, 50.0);
        BUILDER.pop();

        BUILDER.comment("The Elemental Foundry (Features/Foundry)").push("foundry");
        FOUNDRY_BREATH_TICKS = BUILDER.comment("How long each of its breaths is, in ticks: it smelts once a breath")
                .defineInRange("breath_ticks", 40, 10, 1200);
        FOUNDRY_ITEMS_PER_BREATH = BUILDER.comment("How many things it smelts with each breath")
                .defineInRange("items_per_breath", 16, 1, 1024);
        FOUNDRY_DUST_HELD = BUILDER.comment("How much dust of each element it holds, drawn from the tubes under it")
                .defineInRange("dust_held", 500, 10, 100000);
        FOUNDRY_FIRE_PER_ITEM = BUILDER.comment("Fire dust used for each thing smelted")
                .defineInRange("fire_per_item", 1, 0, 1000);
        FOUNDRY_AIR_PER_ITEM = BUILDER.comment("Air dust used for each ore, raw metal or food smelted, for its nuggets")
                .defineInRange("air_per_item", 1, 0, 1000);
        FOUNDRY_FRACTURE_PER_ORE = BUILDER.comment("Fracture dust used to break up each ore")
                .defineInRange("fracture_per_ore", 1, 0, 1000);
        FOUNDRY_NUGGETS = BUILDER.comment("How many nuggets more each ore, raw metal or food gives with Air (something with no nugget gives",
                        "another one of itself this many ninths of the time)")
                .defineInRange("nuggets_per_item", 3, 0, 9);
        FOUNDRY_FORTUNE = BUILDER.comment("The level of Fortune ores are broken up with, with Fracture")
                .defineInRange("fortune_level", 5, 0, 255);
        BUILDER.pop();

        BUILDER.comment("For tracking down problems (Compat/TransactionLeakCheck)").push("debug");
        TRANSACTION_LEAK_CHECK = BUILDER.comment("Log an error when any mod leaves an item/fluid/energy transfer transaction open on the server",
                        "(\"A root transaction ... is already active on this thread\" crashes), naming the class that opened it")
                .define("transaction_leak_check", false);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    // A worldgen rarity, safe to read before the config has loaded (its default then)
    public static int rarity(ModConfigSpec.IntValue value)
    {
        return Math.max(1, com.mowmaster.mowlib.util.SafeConfig.get(value));
    }

    // A setting read where the config may not have loaded yet (worldgen, the aura's first ticks): its default then
    public static boolean flag(ModConfigSpec.BooleanValue value)
    {
        return com.mowmaster.mowlib.util.SafeConfig.get(value);
    }

    public static double number(ModConfigSpec.DoubleValue value)
    {
        return com.mowmaster.mowlib.util.SafeConfig.get(value);
    }

    public static int number(ModConfigSpec.IntValue value)
    {
        return com.mowmaster.mowlib.util.SafeConfig.get(value);
    }

    private DustConfig() {}
}
