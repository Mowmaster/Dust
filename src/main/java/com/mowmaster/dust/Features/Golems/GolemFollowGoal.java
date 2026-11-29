package com.mowmaster.dust.Features.Golems;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

// A Work Golem told to follow (WorkGolem.Mode.FOLLOW, with a Golem Wand) walks after that player, keeping within
// STOP_DISTANCE to START_DISTANCE of them. It doesn't follow through dimensions, nor past a Ball and Chain's radius.
public class GolemFollowGoal extends Goal
{
    private static final double START_DISTANCE = 4.0;
    private static final double STOP_DISTANCE = 2.5;

    private final WorkGolem golem;
    private @Nullable Player player;
    private int repath;

    public GolemFollowGoal(WorkGolem golem)
    {
        this.golem = golem;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private @Nullable Player leader()
    {
        if (golem.mode() != WorkGolem.Mode.FOLLOW || golem.followed() == null || !(golem.level() instanceof ServerLevel level)) return null;
        Player found = level.getPlayerByUUID(golem.followed());
        if (found == null || found.isSpectator() || !found.isAlive()) return null;
        return golem.mayReach(found.blockPosition()) ? found : null;
    }

    @Override
    public boolean canUse()
    {
        Player found = leader();
        if (found == null || golem.sitting() || golem.distanceToSqr(found) < START_DISTANCE * START_DISTANCE) return false;
        player = found;
        return true;
    }

    @Override
    public boolean canContinueToUse()
    {
        Player found = leader();
        return found != null && found == player && !golem.sitting() && golem.distanceToSqr(found) > STOP_DISTANCE * STOP_DISTANCE;
    }

    @Override
    public void start()
    {
        repath = 0;
    }

    @Override
    public void stop()
    {
        player = null;
        golem.getNavigation().stop();
    }

    @Override
    public void tick()
    {
        if (player == null) return;
        golem.getLookControl().setLookAt(player, 10.0F, golem.getMaxHeadXRot());
        if (--repath <= 0) {
            repath = 10;
            golem.getNavigation().moveTo(player, 1.1);
        }
    }
}
