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
        HARVEST, PLANT, CARRY, COLLECT, GROW, SHEAR, MILK, REPAIR, GUARD, BREED, FISH, SMELT_FILL, SMELT_FUEL, SMELT_EMPTY;

        // Kinds that need something fetched from a linked inventory first (seeds, bone meal, a bucket, animal food,
        // something to smelt, fuel)
        public boolean needsSupply()
        {
            return this == PLANT || this == GROW || this == MILK || this == BREED || this == SMELT_FILL || this == SMELT_FUEL;
        }

        // Kinds whose results it carries away (to the rune's linked inventories)
        public boolean gathers()
        {
            return this == HARVEST || this == COLLECT || this == SHEAR || this == MILK || this == FISH || this == SMELT_EMPTY;
        }

        // A Smelt rune's three jobs share their block (the furnace): they're filed by kind as well
        public boolean sharesBlock()
        {
            return this == SMELT_FILL || this == SMELT_FUEL || this == SMELT_EMPTY;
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
