package com.mowmaster.dust.Features.Golems;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

// The kinds of Work Rune (WorkRune), each the order it gives golems (GolemJobs posts the jobs, GolemWorkGoal does them).
// "Its inventory" is the block the rune is laid on, when that holds items; "linked" are the inventories linked to it
// with a Golem Wand. Its filter, if it has one, limits what it works with.
//   HARVEST   break fully grown crops in its area, planting a seed from the drops again; the harvest goes to a linked
//             inventory (or its inventory, or is left by the rune)
//   PLANT     plant seeds from a linked inventory (its filter: which) on empty farmland in its area
//   CARRY     take items out of its inventory (its filter: which) and put them away in the linked inventories: each in
//             one that already holds that item if it can, else the first with room (sorting)
//   COLLECT   pick up items lying in its area (its filter: which) and put them away as a harvest is
//   GROW      fertilise growing crops and saplings in its area with bone meal from a linked inventory
//   TEND      shear sheep (anything shears work on) in its area, and milk cows and goats with buckets from a linked
//             inventory (each at most once a minute); the wool and milk are put away as a harvest is
//   GUARD     fight monsters that come into its area (each golem with its material's strength)
//   BREED     feed grown animals in its area that could breed (two or more of a kind, fewer than BREED_LIMIT of that kind
//             there) with their food from a linked inventory
//   FISH      fish in water in its area (up to FISH_SPOTS golems at once): the catch (fish and junk: golems find no
//             treasure) is put away as a harvest is
//   SMELT     laid on a furnace (or smoker, blast furnace): keeps it going with something to smelt (its filter: which) and
//             fuel from linked inventories, and takes out what's done to a linked inventory
//   REPAIR    mend hurt Work Golems in its area with Armor and Tool dust from Dust Jars near the rune (one of each for every
//             REPAIR_HEALTH health); the golem being mended stops what it's doing and sits until it's done
// Each is made in the Element Crafter with 100 of the elements its effect matches (DustProviderBasicRecipe). Its item is
// dust:<id>_rune and its look textures/golem/rune/<id>.png.
public enum RuneType implements StringRepresentable
{
    HARVEST, PLANT, CARRY, COLLECT, GROW, TEND, REPAIR, GUARD, BREED, FISH, SMELT;

    public static final int BREED_LIMIT = 16;
    public static final int FISH_SPOTS = 4;

    public static final Codec<RuneType> CODEC = StringRepresentable.fromEnum(RuneType::values);

    public final String id = name().toLowerCase(Locale.ROOT);

    @Override
    public String getSerializedName()
    {
        return id;
    }
}
