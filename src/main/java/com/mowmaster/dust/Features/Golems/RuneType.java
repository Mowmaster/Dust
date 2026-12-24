package com.mowmaster.dust.Features.Golems;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

// The kinds of Work Rune (WorkRune), each the order it gives golems (GolemJobs posts the jobs, GolemWorkGoal does them).
// "Its inventory" is the block the rune is laid on, when that holds items; "linked" are the inventories linked to it
// with a Golem Wand. Its filter, if it has one, limits what it works with.
// Each does one simple thing: what a job makes is left on the ground, where a Collect rune's golems pick it up.
//   HARVEST   break fully grown crops in its area (the drops are left where they fall; a Plant rune replants)
//   PLANT     plant seeds from a linked inventory (its filter: which) on empty farmland in its area, and saplings on
//             open ground (dirt, grass, sand or terracotta with no tree or sapling within 2 blocks)
//   CARRY     take items out of its inventory (its filter: which) and put them away in the linked inventories: each in
//             one that already holds that item if it can, else the first with room (sorting)
//   COLLECT   pick up items lying in its area (its filter: which) and put them in a linked inventory (or its
//             inventory, or leave them by the rune)
//   GROW      fertilise growing crops and saplings in its area with bone meal from a linked inventory
//   TEND      shear sheep (anything shears work on) in its area, and milk cows and goats with buckets from a linked
//             inventory (each at most once a minute); the wool and milk are left on the ground
//   GUARD     fight monsters that come into its area (each golem with its material's strength)
//   BREED     feed grown animals in its area that could breed (two or more of a kind, fewer than golems.breed_limit of
//             that kind there) with their food from a linked inventory
//   FISH      fish with a fishing rod (from a linked inventory: held, worn down) in open water in its area (up to
//             golems.fish_spots golems at once): a fish is reeled in alive, onto the shore past the golem; anything else
//             (junk: golems find no treasure) is left on the shore
//   SMELT     laid on a furnace (or smoker, blast furnace): keeps it going with something to smelt (its filter: which) and
//             fuel from linked inventories, and takes out what's done (left on the ground)
//   MINE      only with an Area work card: dig out the blocks in its area from the top down (its filter: which), with a
//             tool from a linked inventory where a block needs one (held, worn down); no block entities, fluids or
//             unbreakable blocks
//   WOODCUT   fell grown trees in its area (logs touching leaves that grew there; any shape, the elemental trees too):
//             every log of it, left on the ground; its leaves fall away fast (Features/Trees/FastLeafDecay)
//   LIGHT     light dark places in its area (block light under LIGHT_LEVEL, on a solid floor) with torches (anything that
//             gives light) from a linked inventory, a few at a time (LIGHT_SPOTS) so each new light counts
//   COMPOST   fill composters in its area with compostables from a linked inventory (its filter: which), and empty the
//             full ones (the bone meal is left on the ground)
//   BUILD     only with an Area work card: fill the empty spaces in its area with blocks from a linked inventory (its
//             filter: which), from the bottom up
//   HUNT      kill fish in its area, and grown animals past golems.hunt_keep of a kind (never babies, pets or named ones)
//   USE       click blocks as a player would: right-click (or sneak right-click, left-click, sneak left-click: its
//             action, WorkRune.action) the block it's laid on, or with an Area work card every block in its area, holding
//             one of what a linked inventory holds (its filter: which; fetched again when it's used up), or with no
//             inventory linked, an empty hand. Clicked again every 2 seconds
//             (GolemJobs.USE_INTERVAL) until the block it's on is powered by redstone
//   REPAIR    mend hurt Work Golems in its area with Armor and Tool dust from Dust Jars near the rune (one of each for
//             every REPAIR_HEALTH health); the golem being mended stops what it's doing and sits until it's done
// Each rune also has settings (WorkRune: on/off, redstone control, priority, golem limit) set with a Golem Wand.
// Each is made in the Element Crafter with 100 of the elements its effect matches (DustProviderBasicRecipe). Its item is
// dust:<id>_rune and its look textures/golem/rune/<id>.png.
public enum RuneType implements StringRepresentable
{
    HARVEST, PLANT, CARRY, COLLECT, GROW, TEND, REPAIR, GUARD, BREED, FISH, SMELT, MINE, WOODCUT, HUNT, LIGHT, COMPOST, BUILD, USE;

    public static final int LIGHT_LEVEL = 8;
    public static final int LIGHT_SPOTS = 4;

    // (configurable: golems.breed_limit, golems.fish_spots, golems.hunt_keep)

    public static final Codec<RuneType> CODEC = StringRepresentable.fromEnum(RuneType::values);

    public final String id = name().toLowerCase(Locale.ROOT);

    @Override
    public String getSerializedName()
    {
        return id;
    }
}
