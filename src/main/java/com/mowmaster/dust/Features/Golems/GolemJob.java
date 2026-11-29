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
        HARVEST, PLANT, CARRY, COLLECT, GROW, SHEAR, MILK, REPAIR;

        // Kinds that need something fetched from a linked inventory first (seeds, bone meal, a bucket)
        public boolean needsSupply()
        {
            return this == PLANT || this == GROW || this == MILK;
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

    // What it's filed under on its rune's board: its entity, or its block
    public Object key()
    {
        return entity != null ? entity : target;
    }
}
