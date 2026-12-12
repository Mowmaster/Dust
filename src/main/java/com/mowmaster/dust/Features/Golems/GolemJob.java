package com.mowmaster.dust.Features.Golems;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

// One small order a Work Rune has posted (GolemJobs): what to do and where (a block, or a creature or dropped item:
// entity), for which rune, and which golem has taken it (claimedBy: no other golem takes it meanwhile) since when.
public final class GolemJob
{
    public enum Kind
    {
        HARVEST, PLANT, CARRY, COLLECT, GROW, SHEAR, MILK, REPAIR, GUARD, BREED, FISH, SMELT_FILL, SMELT_FUEL, SMELT_EMPTY, MINE, WOODCUT, HUNT, LIGHT, COMPOST_FILL, COMPOST_EMPTY, BUILD, USE;

        // Kinds that need something fetched from a linked inventory first (seeds, bone meal, a bucket, animal food,
        // something to smelt, fuel). A Use rune's job does too, but only while it has an inventory linked
        // (GolemJobs.usesSupply)
        public boolean needsSupply()
        {
            return this == PLANT || this == GROW || this == MILK || this == BREED || this == SMELT_FILL || this == SMELT_FUEL || this == LIGHT
                    || this == COMPOST_FILL || this == BUILD;
        }

        // Kinds whose results it carries away (to the rune's linked inventories): only collecting. Every other job leaves
        // what it makes on the ground, for a Collect rune's golems to pick up.
        public boolean gathers()
        {
            return this == COLLECT;
        }

        // Kinds it fights at (a hit at a time until the creature's dead)
        public boolean fights()
        {
            return this == GUARD || this == HUNT;
        }

        // A Smelt rune's three jobs share their block (the furnace), a Compost rune's two theirs (the composter): they're
        // filed by kind as well
        public boolean sharesBlock()
        {
            return this == SMELT_FILL || this == SMELT_FUEL || this == SMELT_EMPTY || this == COMPOST_FILL || this == COMPOST_EMPTY;
        }
    }

    public final RuneRef rune;
    public final Kind kind;
    // Where it is (an entity's: where it was when posted; GolemWorkGoal follows the entity)
    public BlockPos target;
    public final @Nullable UUID entity;
    @Nullable UUID claimedBy;
    long claimedAt;

    GolemJob(RuneRef rune, Kind kind, BlockPos target, @Nullable UUID entity)
    {
        this.rune = rune;
        this.kind = kind;
        this.target = target.immutable();
        this.entity = entity;
    }

    // What it's filed under on its rune's board: its entity, or its block (with its kind, for a Smelt rune's jobs)
    public Object key()
    {
        return entity != null ? entity : key(kind, target);
    }

    public static Object key(Kind kind, BlockPos target)
    {
        return kind.sharesBlock() ? java.util.List.of(kind, target) : target;
    }
}
