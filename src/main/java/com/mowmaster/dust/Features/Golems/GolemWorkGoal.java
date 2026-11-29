package com.mowmaster.dust.Features.Golems;

import com.mowmaster.mowlib.storage.StorageInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

// What a Work Golem does with its orders (GolemJobs), one step at a time:
//   SUPPLY    (planting, with no seed for the job) walks to one of the rune's linked inventories and takes a stack of a
//             seed that will grow there
//   TARGET    walks to the job's spot and does it:
//               harvest   the crop is broken as a player would break it; one seed from what drops is planted again where
//                         it stood; the rest it carries (anything that doesn't fit drops there)
//               plant     one seed from what it carries goes in
//             each job done uses its fuel (WorkGolem.FUEL_PER_JOB)
//   DEPOSIT   once it carries things it can't use (a harvest's drops: once it's full or there's no more harvesting to
//             take), walks to the first of the rune's linked inventories with room and puts them in; with nowhere to put
//             them, it leaves them by the rune
// A step that takes longer than STEP_TICKS (it can't get there) gives up: the job goes back on the board, and anything it
// meant to put away is left where it stands. Out of fuel it takes no jobs, and fills up from Dust Jars when it can.
public class GolemWorkGoal extends Goal
{
    private enum Step { SUPPLY, TARGET, DEPOSIT }

    private static final int STEP_TICKS = 20 * 20;
    private static final double REACH = 2.2;

    private final WorkGolem golem;
    private @Nullable GolemJob job;
    private @Nullable Step step;
    // The rune the last job came from (where a harvest's drops go)
    private @Nullable RuneRef rune;
    private @Nullable BlockPos goal;
    private int stepTicks;
    private int cooldown;

    public GolemWorkGoal(WorkGolem golem)
    {
        this.golem = golem;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse()
    {
        if (!(golem.level() instanceof ServerLevel level)) return false;
        if (job != null || step != null) return true;
        if (--cooldown > 0) return false;
        cooldown = 20;
        if (golem.fuel() < WorkGolem.REFUEL_BELOW) golem.refuel(level);
        // Things left over from earlier work: put them away first
        if (golem.carrying() && rune != null && !carriesSeedsOnly()) return startDeposit(level);
        if (!golem.canWork()) return false;
        GolemJob claimed = GolemJobs.claim(level, golem);
        if (claimed == null) return false;
        start(level, claimed);
        return true;
    }

    @Override
    public boolean canContinueToUse()
    {
        return step != null;
    }

    @Override
    public boolean requiresUpdateEveryTick()
    {
        return true;
    }

    @Override
    public void stop()
    {
        if (job != null && golem.level() instanceof ServerLevel level) GolemJobs.release(level, job);
        job = null;
        step = null;
        goal = null;
        golem.getNavigation().stop();
    }

    private void start(ServerLevel level, GolemJob claimed)
    {
        job = claimed;
        rune = claimed.rune;
        WorkRune workRune = WorkRunes.at(level, rune.space(), rune.side());
        if (claimed.kind == GolemJob.Kind.PLANT && workRune != null && seedIn(level, workRune, claimed.target) == null) {
            BlockPos supply = supplyFor(level, workRune);
            if (supply == null) {
                giveUp(level);
                return;
            }
            go(Step.SUPPLY, supply);
            return;
        }
        go(Step.TARGET, claimed.target);
    }

    private void go(Step next, BlockPos where)
    {
        step = next;
        goal = where;
        stepTicks = 0;
        moveTo(where);
    }

    private void moveTo(BlockPos where)
    {
        golem.getNavigation().moveTo(where.getX() + 0.5, where.getY(), where.getZ() + 0.5, 1.0);
    }

    // The job goes back on the board (or what it meant to put away is left here)
    private void giveUp(ServerLevel level)
    {
        if (job != null) GolemJobs.release(level, job);
        if (step == Step.DEPOSIT) golem.dropCarried(level);
        job = null;
        step = null;
        goal = null;
    }

    @Override
    public void tick()
    {
        if (!(golem.level() instanceof ServerLevel level) || step == null || goal == null) return;
        golem.getLookControl().setLookAt(Vec3.atCenterOf(goal));
        if (++stepTicks > STEP_TICKS) {
            giveUp(level);
            return;
        }
        if (!near(goal)) {
            if (stepTicks % 10 == 0 || golem.getNavigation().isDone()) moveTo(goal);
            return;
        }
        golem.getNavigation().stop();
        switch (step) {
            case SUPPLY -> fetchSeeds(level);
            case TARGET -> work(level);
            case DEPOSIT -> deposit(level);
        }
    }

    private boolean near(BlockPos pos)
    {
        Vec3 centre = Vec3.atBottomCenterOf(pos);
        double dx = golem.getX() - centre.x, dz = golem.getZ() - centre.z;
        return dx * dx + dz * dz <= REACH * REACH && Math.abs(golem.getY() - centre.y) <= 2.0;
    }

    // ---- the steps ----

    private void fetchSeeds(ServerLevel level)
    {
        WorkRune workRune = rune == null ? null : WorkRunes.at(level, rune.space(), rune.side());
        ResourceHandler<ItemResource> handler = goal == null ? null : GolemJobs.handler(level, goal);
        ItemStack taken = workRune == null || handler == null || job == null ? ItemStack.EMPTY : takeSeeds(level, workRune, handler, job.target);
        if (taken.isEmpty()) {
            giveUp(level);
            return;
        }
        ItemStack left = golem.carry(taken);
        if (!left.isEmpty()) StorageInteractions.insertStack(handler, left, false);
        level.playSound(null, goal, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.NEUTRAL, 0.6F, 1.0F);
        go(Step.TARGET, job.target);
    }

    // Up to a stack of the first seed in the inventory that will grow at spot
    private static ItemStack takeSeeds(ServerLevel level, WorkRune rune, ResourceHandler<ItemResource> handler, BlockPos spot)
    {
        for (int slot = 0; slot < handler.size(); slot++) {
            ItemResource resource = handler.getResource(slot);
            if (resource.isEmpty() || !GolemJobs.seedFor(rune, resource.toStack(1), level, spot)) continue;
            // try-with-resources: the transaction closes however the block is left, undone unless committed
            try (Transaction transaction = Transaction.openRoot()) {
                int amount = handler.extract(slot, resource, Math.min(16, resource.getMaxStackSize()), transaction);
                if (amount <= 0) continue;
                transaction.commit();
                return resource.toStack(amount);
            }
        }
        return ItemStack.EMPTY;
    }

    private void work(ServerLevel level)
    {
        GolemJob done = job;
        if (done == null) {
            step = null;
            return;
        }
        boolean worked = GolemJobs.stillThere(level, done) && switch (done.kind) {
            case HARVEST -> harvest(level, done.target);
            case PLANT -> plant(level, done.target);
        };
        GolemJobs.finish(level, done);
        job = null;
        if (worked) golem.useFuel();
        golem.workSwing();
        // Harvesting: carry on with the next job while there's room; full (or nothing left nearby), put it all away
        if (done.kind == GolemJob.Kind.HARVEST && golem.carrying()) {
            boolean full = golem.inventory().getItems().stream().noneMatch(ItemStack::isEmpty);
            GolemJob next = full || !golem.canWork() ? null : GolemJobs.claim(level, golem);
            if (next != null) {
                start(level, next);
                return;
            }
            startDeposit(level);
            return;
        }
        step = null;
        goal = null;
    }

    // Breaks a grown crop (its drops as a player's hand would get them), plants one of its seeds again, carries the rest
    private boolean harvest(ServerLevel level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        List<ItemStack> drops = Block.getDrops(state, level, pos, blockEntity, golem, ItemStack.EMPTY);
        BlockState replant = state.getBlock() instanceof CropBlock crop ? crop.getStateForAge(0) : state.getBlock().defaultBlockState();
        boolean seedKept = false;
        net.minecraft.world.item.Item seed = state.getBlock().asItem();
        for (ItemStack stack : drops) {
            if (!seedKept && stack.is(seed)) {
                stack.shrink(1);
                seedKept = true;
            }
        }
        // Level event 2001: the block's breaking particles and sound
        level.levelEvent(2001, pos, Block.getId(state));
        level.setBlock(pos, seedKept ? replant : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (!level.getGameRules().get(GameRules.BLOCK_DROPS)) return true;
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            ItemStack left = golem.carry(stack);
            if (!left.isEmpty()) level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, left));
        }
        return true;
    }

    private boolean plant(ServerLevel level, BlockPos spot)
    {
        WorkRune workRune = rune == null ? null : WorkRunes.at(level, rune.space(), rune.side());
        if (workRune == null) return false;
        Integer slot = seedIn(level, workRune, spot);
        if (slot == null) return false;
        ItemStack seed = golem.inventory().getItem(slot);
        if (!(seed.getItem() instanceof BlockItem item)) return false;
        BlockState plant = item.getBlock().defaultBlockState();
        level.setBlock(spot, plant, Block.UPDATE_ALL);
        level.playSound(null, spot, plant.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.8F, 1.0F);
        seed.shrink(1);
        golem.inventory().setChanged();
        golem.updateCarrying();
        return true;
    }

    // The slot of a seed it carries that would grow at spot, or null
    private @Nullable Integer seedIn(ServerLevel level, WorkRune workRune, BlockPos spot)
    {
        for (int slot = 0; slot < golem.inventory().getContainerSize(); slot++) {
            if (GolemJobs.seedFor(workRune, golem.inventory().getItem(slot), level, spot)) return slot;
        }
        return null;
    }

    // The first of the rune's linked inventories holding a seed for it
    private static @Nullable BlockPos supplyFor(ServerLevel level, WorkRune workRune)
    {
        for (BlockPos link : workRune.links()) {
            ResourceHandler<ItemResource> handler = GolemJobs.handler(level, link);
            if (handler == null) continue;
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource resource = handler.getResource(slot);
                if (!resource.isEmpty() && GolemJobs.seedFor(workRune, resource.toStack(1), level, null)) return link;
            }
        }
        return null;
    }

    // Whether all it carries is seeds for its rune (kept for planting, not put away)
    private boolean carriesSeedsOnly()
    {
        if (!(golem.level() instanceof ServerLevel level) || rune == null) return false;
        WorkRune workRune = WorkRunes.at(level, rune.space(), rune.side());
        if (workRune == null || workRune.type() != RuneType.PLANT) return false;
        for (ItemStack stack : golem.inventory().getItems()) {
            if (!stack.isEmpty() && !GolemJobs.seedFor(workRune, stack, level, null)) return false;
        }
        return true;
    }

    // Off to put away what it carries: the first linked inventory with room for some of it, else by the rune
    private boolean startDeposit(ServerLevel level)
    {
        WorkRune workRune = rune == null ? null : WorkRunes.at(level, rune.space(), rune.side());
        if (workRune != null) {
            for (BlockPos link : workRune.links()) {
                ResourceHandler<ItemResource> handler = GolemJobs.handler(level, link);
                if (handler != null && fitsSome(handler)) {
                    go(Step.DEPOSIT, link);
                    return true;
                }
            }
            go(Step.DEPOSIT, workRune.space());
            return true;
        }
        golem.dropCarried(level);
        step = null;
        return false;
    }

    private boolean fitsSome(ResourceHandler<ItemResource> handler)
    {
        for (ItemStack stack : golem.inventory().getItems()) {
            if (!stack.isEmpty() && StorageInteractions.insertStack(handler, stack, true) > 0) return true;
        }
        return false;
    }

    private void deposit(ServerLevel level)
    {
        ResourceHandler<ItemResource> handler = goal == null ? null : GolemJobs.handler(level, goal);
        if (handler == null) {
            // By the rune: left there
            golem.dropCarried(level);
        } else {
            for (int slot = 0; slot < golem.inventory().getContainerSize(); slot++) {
                ItemStack stack = golem.inventory().getItem(slot);
                if (stack.isEmpty()) continue;
                int put = StorageInteractions.insertStack(handler, stack, false);
                stack.shrink(put);
            }
            golem.inventory().setChanged();
            golem.updateCarrying();
            level.playSound(null, goal, SoundEvents.BUNDLE_INSERT, SoundSource.NEUTRAL, 0.6F, 1.0F);
            // What didn't fit: the next linked inventory, or by the rune
            if (golem.carrying()) {
                level.sendParticles(ParticleTypes.SMOKE, goal.getX() + 0.5, goal.getY() + 1.1, goal.getZ() + 0.5, 4, 0.2, 0.1, 0.2, 0);
                step = null;
                goal = null;
                return;
            }
        }
        step = null;
        goal = null;
    }
}
