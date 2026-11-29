package com.mowmaster.dust.Features.Golems;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

// One small order a Work Rune has posted (GolemJobs): what to do and where, for which rune, and which golem has taken
// it (claimedBy: no other golem takes it meanwhile) since when.
public final class GolemJob
{
    public enum Kind { HARVEST, PLANT }

    public final RuneRef rune;
    public final Kind kind;
    public final BlockPos target;
    @Nullable UUID claimedBy;
    long claimedAt;

    GolemJob(RuneRef rune, Kind kind, BlockPos target)
    {
        this.rune = rune;
        this.kind = kind;
        this.target = target.immutable();
    }
}
