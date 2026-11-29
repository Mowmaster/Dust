package com.mowmaster.dust.Features.Trees;

import com.mowmaster.dust.DustConfig;
import com.mowmaster.dust.DustReferences;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

// The leaves of a felled tree (a Woodcut golem's, the Trees felling spell's) fall away faster than leaves usually decay:
// trees.felled_leaf_decay_speed times as fast (4 by default). Felling hands its logs to schedule; the natural leaves
// round them (within REACH) each get a time, spread as random ticks would come but that many times sooner. When a leaf's
// time comes and it's still natural and cut off from every log (distance 7, as vanilla decay needs), it drops its
// things and goes, as decaying leaves do. One still joined to a log (another tree) waits one more round, then is left.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class FastLeafDecay
{
    // How far from a felled log its leaves are looked for, and at most how many leaves one felling schedules
    private static final int REACH = 6;
    private static final int MAX_LEAVES = 2048;
    // On average how long a leaf waits for a random tick at the default random tick speed (4096 blocks a section / 3)
    private static final double USUAL_WAIT = 4096.0 / 3.0;

    private record Pending(BlockPos pos, long due, boolean retried) {}

    private static final Map<ResourceKey<Level>, List<Pending>> PENDING = new HashMap<>();

    private FastLeafDecay() {}

    // A tree's logs were felled: its leaves fall away soon
    public static void schedule(ServerLevel level, Collection<BlockPos> logs)
    {
        if (logs.isEmpty()) return;
        double wait = USUAL_WAIT / DustConfig.FELLED_LEAF_DECAY_SPEED.get();
        long now = level.getGameTime();
        Set<BlockPos> seen = new HashSet<>();
        List<Pending> pending = PENDING.computeIfAbsent(level.dimension(), key -> new ArrayList<>());
        for (BlockPos log : logs) {
            for (BlockPos near : BlockPos.betweenClosed(log.offset(-REACH, -REACH, -REACH), log.offset(REACH, REACH, REACH))) {
                if (seen.size() >= MAX_LEAVES) return;
                if (!natural(level.getBlockState(near)) || !seen.add(near.immutable())) continue;
                // Uniform over twice the average wait: the same average as random ticks, sooner by the setting
                pending.add(new Pending(near.immutable(), now + 20 + (long) (level.getRandom().nextDouble() * 2 * wait), false));
            }
        }
    }

    private static boolean natural(BlockState state)
    {
        return state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event)
    {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        List<Pending> pending = PENDING.get(level.dimension());
        if (pending == null || pending.isEmpty()) return;
        long now = level.getGameTime();
        List<Pending> again = new ArrayList<>();
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending leaf = it.next();
            if (leaf.due() > now) continue;
            it.remove();
            if (!level.isLoaded(leaf.pos())) continue;
            BlockState state = level.getBlockState(leaf.pos());
            if (!natural(state)) continue;
            if (state.getValue(LeavesBlock.DISTANCE) < LeavesBlock.DECAY_DISTANCE) {
                // Still joined to a log (its distance may not have caught up yet): one more round
                if (!leaf.retried()) again.add(new Pending(leaf.pos(), now + 40 + level.getRandom().nextInt(100), true));
                continue;
            }
            Block.dropResources(state, level, leaf.pos());
            level.removeBlock(leaf.pos(), false);
        }
        pending.addAll(again);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event)
    {
        PENDING.clear();
    }
}
