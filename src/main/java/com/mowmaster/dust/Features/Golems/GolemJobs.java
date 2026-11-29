package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.mowlib.filter.HeldFilters;
import com.mowmaster.mowlib.transport.TransportTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

// The orders the Work Runes give, by level (server). Once a second each loaded rune looks over its area (a slice at a
// time: SCAN_PER_SECOND blocks, so a big area doesn't cost much in one go) and posts a job for each thing to do:
//   Harvest   a fully grown crop (a crop at its last age, or nether wart)
//   Plant     empty farmland (air above it), while one of its linked inventories holds a seed it can plant there (its
//             filter decides which seeds, if it has one)
// A golem near the rune (WorkRune.recruits) that has nothing to do takes the nearest job (claim) and no other golem takes
// it meanwhile. A job is handed back (release) when its golem gives up, and forgotten if its golem is gone or has held
// it for CLAIM_TICKS; it's taken off when done (finish), or once it's no longer there to do.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class GolemJobs
{
    public static final int SCAN_PER_SECOND = 1024;
    private static final long CLAIM_TICKS = 20 * 60;

    // A level's jobs, by rune and target, and how far each rune's scan has got
    private static final class Board
    {
        final Map<RuneRef, Map<BlockPos, GolemJob>> jobs = new HashMap<>();
        final Map<RuneRef, Integer> cursors = new HashMap<>();
    }

    private static final Map<ResourceKey<Level>, Board> BOARDS = new HashMap<>();

    private GolemJobs() {}

    private static Board board(Level level)
    {
        return BOARDS.computeIfAbsent(level.dimension(), key -> new Board());
    }

    // ---- what counts as work ----

    public static boolean harvestable(BlockState state)
    {
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        return state.is(Blocks.NETHER_WART) && state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
    }

    // Where a seed could go: an empty space on farmland (or soul sand, for nether wart)
    public static boolean plantable(Level level, BlockPos spot)
    {
        BlockState below = level.getBlockState(spot.below());
        return level.getBlockState(spot).isAir() && (below.is(Blocks.FARMLAND) || below.is(Blocks.SOUL_SAND));
    }

    // Whether a stack is a seed for this rune that would grow at spot (null spot: anywhere it could)
    public static boolean seedFor(WorkRune rune, ItemStack stack, Level level, @Nullable BlockPos spot)
    {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return false;
        BlockState plant = item.getBlock().defaultBlockState();
        if (!(item.getBlock() instanceof CropBlock) && !plant.is(BlockTags.CROPS) && !plant.is(Blocks.NETHER_WART)) return false;
        if (!rune.filter().isEmpty() && !HeldFilters.allows(rune.filter(), ItemResource.of(stack))) return false;
        return spot == null || plant.canSurvive(level, spot);
    }

    // Whether any of the rune's linked inventories holds a seed for it
    static boolean hasSeed(ServerLevel level, WorkRune rune)
    {
        for (BlockPos link : rune.links()) {
            ResourceHandler<ItemResource> handler = handler(level, link);
            if (handler == null) continue;
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource resource = handler.getResource(slot);
                if (!resource.isEmpty() && seedFor(rune, resource.toStack(1), level, null)) return true;
            }
        }
        return false;
    }

    // An inventory's item handler (any side), or null
    public static @Nullable ResourceHandler<ItemResource> handler(Level level, BlockPos pos)
    {
        if (!level.isLoaded(pos)) return null;
        return TransportTypes.ITEMS.get().getBlockHandler(level, pos, null);
    }

    public static boolean stillThere(Level level, GolemJob job)
    {
        if (!level.isLoaded(job.target)) return false;
        return switch (job.kind) {
            case HARVEST -> harvestable(level.getBlockState(job.target));
            case PLANT -> plantable(level, job.target);
        };
    }

    // ---- the golems' side ----

    // The nearest job a golem may take (from a rune it's near), now taken by it; null if there's none
    public static @Nullable GolemJob claim(ServerLevel level, WorkGolem golem)
    {
        Board board = board(level);
        BlockPos at = golem.blockPosition();
        GolemJob best = null;
        double bestDistance = Double.MAX_VALUE;
        for (WorkRune rune : WorkRunes.loaded(level)) {
            if (!rune.recruits(at)) continue;
            Map<BlockPos, GolemJob> jobs = board.jobs.get(RuneRef.of(rune));
            if (jobs == null) continue;
            for (GolemJob job : jobs.values()) {
                if (job.claimedBy != null) continue;
                double distance = job.target.distSqr(at);
                if (distance < bestDistance) {
                    best = job;
                    bestDistance = distance;
                }
            }
        }
        if (best == null) return null;
        if (!stillThere(level, best)) {
            finish(level, best);
            return claim(level, golem);
        }
        best.claimedBy = golem.getUUID();
        best.claimedAt = level.getGameTime();
        return best;
    }

    public static void release(Level level, GolemJob job)
    {
        job.claimedBy = null;
    }

    public static void finish(Level level, GolemJob job)
    {
        Map<BlockPos, GolemJob> jobs = board(level).jobs.get(job.rune);
        if (jobs != null) jobs.remove(job.target);
    }

    // ---- posting (once a second) ----

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event)
    {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 7) return;
        Board board = board(level);
        List<WorkRune> runes = WorkRunes.loaded(level);
        Set<RuneRef> present = new HashSet<>();
        for (WorkRune rune : runes) {
            RuneRef ref = RuneRef.of(rune);
            present.add(ref);
            scan(level, board, rune, ref);
        }
        // Runes taken away (or unloaded): their jobs go
        board.jobs.keySet().removeIf(ref -> !present.contains(ref));
        board.cursors.keySet().removeIf(ref -> !present.contains(ref));
        // Claims held too long, or by golems that are gone, go back on the board
        long now = level.getGameTime();
        for (Map<BlockPos, GolemJob> jobs : board.jobs.values()) {
            for (GolemJob job : jobs.values()) {
                if (job.claimedBy == null) continue;
                Entity golem = level.getEntity(job.claimedBy);
                if (now - job.claimedAt > CLAIM_TICKS || !(golem instanceof WorkGolem) || !golem.isAlive()) job.claimedBy = null;
            }
        }
    }

    // A slice of the rune's area: jobs posted for what's there to do, and jobs dropped for what no longer is
    private static void scan(ServerLevel level, Board board, WorkRune rune, RuneRef ref)
    {
        Map<BlockPos, GolemJob> jobs = board.jobs.computeIfAbsent(ref, key -> new HashMap<>());
        GolemJob.Kind kind = rune.type() == RuneType.HARVEST ? GolemJob.Kind.HARVEST : GolemJob.Kind.PLANT;
        // Planting only while there are seeds to plant
        if (kind == GolemJob.Kind.PLANT && !hasSeed(level, rune)) {
            jobs.values().removeIf(job -> job.claimedBy == null);
            return;
        }
        BoundingBox area = rune.workArea();
        int sizeX = area.getXSpan(), sizeY = area.getYSpan(), sizeZ = area.getZSpan();
        int total = sizeX * sizeY * sizeZ;
        int cursor = board.cursors.getOrDefault(ref, 0);
        if (cursor >= total) cursor = 0;
        int end = Math.min(total, cursor + SCAN_PER_SECOND);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = cursor; i < end; i++) {
            int x = area.minX() + i % sizeX, z = area.minZ() + (i / sizeX) % sizeZ, y = area.minY() + i / (sizeX * sizeZ);
            pos.set(x, y, z);
            if (!level.isLoaded(pos)) continue;
            boolean work = kind == GolemJob.Kind.HARVEST ? harvestable(level.getBlockState(pos)) : plantable(level, pos);
            if (work) jobs.computeIfAbsent(pos.immutable(), target -> new GolemJob(ref, kind, target));
            else {
                GolemJob job = jobs.get(pos);
                if (job != null && job.claimedBy == null) jobs.remove(pos);
            }
        }
        board.cursors.put(ref, end);
        // Jobs left outside the area (its card changed) go
        for (Iterator<GolemJob> it = jobs.values().iterator(); it.hasNext(); ) {
            GolemJob job = it.next();
            if (job.claimedBy == null && !area.isInside(job.target)) it.remove();
        }
    }

    // How many jobs are open (unclaimed) for golems near pos: for the golem's status message
    public static int openNear(ServerLevel level, BlockPos pos)
    {
        int open = 0;
        Board board = board(level);
        for (WorkRune rune : WorkRunes.loaded(level)) {
            if (!rune.recruits(pos)) continue;
            Map<BlockPos, GolemJob> jobs = board.jobs.get(RuneRef.of(rune));
            if (jobs != null) for (GolemJob job : jobs.values()) if (job.claimedBy == null) open++;
        }
        return open;
    }
}
