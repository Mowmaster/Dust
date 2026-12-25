package com.mowmaster.dust.Features.Golems;

import com.mowmaster.mowlib.storage.StorageInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.IShearable;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

// What a Work Golem does with its orders (GolemJobs), one step at a time. Each job is simple: what it makes is left on
// the ground (a Collect rune's golems pick it up).
//   SUPPLY    (planting, fertilising, milking, feeding, smelting, with nothing to do it with) walks to a linked inventory
//             holding seeds, bone meal, empty buckets, food or fuel and takes up to a stack; (fishing, mining, without the
//             tool) takes a tool from one into its hand (what it held goes back there)
//   PICKUP    (carrying) walks to its rune's inventory and takes as much as it can carry of what goes to one place
//             (GolemJobs.carryTarget: sorting)
//   TARGET    walks to the job's block or creature and does it:
//               harvest   breaks the crop as a hand would, the drops left where they fall (a Gold Golem sometimes gets
//                         one more)
//               plant     one of its seeds goes in
//               grow      one of its bone meal is used on it
//               collect   picks up the items lying there (its rune's filter allowing)
//               shear     shears it (the wool falls off)
//               milk      fills one of its buckets (the milk is left on the ground)
//               guard     fights the monster (a hit every GUARD_EVERY ticks) until it's dead or gone from the area
//               breed     feeds the animal one of its food
//               fish      fishes there with its rod for golems.fish_seconds (half for a Gold Golem): a fish comes out alive,
//                         reeled out of the water to land past the golem; anything else lands on the shore; the rod wears down
//               smelt     fills its furnace's input or fuel with what it fetched, or takes out what's done (dropped)
//               mine      digs the block (longer for harder blocks, quicker with a better tool), its drops left there
//               woodcut   chops a while, then fells the whole tree, its logs left on the ground and its leaves
//                         falling away fast (FastLeafDecay)
//               hunt      fights the creature (as guard) until it's dead
//               light     sets one of its lights there; build: one of its blocks
//               compost   fills the composter with what it fetched; empties a full one (the bone meal pops out)
//               use       clicks the block as a player would (the rune's action: right-click, sneak right-click,
//                         left-click, sneak left-click) holding one of what it fetched, or nothing with no inventory
//                         linked; what's in its hand after stays with it (a filled bucket...), and once what it fetched
//                         is used up it fetches more. It's clicked again every GolemJobs.USE_INTERVAL
//               repair    stays by the hurt golem (which sits still meanwhile) mending REPAIR_HEALTH every REPAIR_EVERY
//                         ticks for one Armor and one Tool dust from Dust Jars near the rune, until it's whole or the
//                         dust runs out
//             it waits a moment there first (WorkGolem.workDelay: hardly at all for gold, or straw at crops); each job done
//             uses its fuel (golems.fuel_per_job; mining, felling and fishing golems.heavy_job_fuel times as much). With a
//             Magnet it pulls in items lying near it while it collects.
//   DEPOSIT   puts away what it carries: a carried load where it was going; what it collected in the first of the rune's
//             linked inventories with room, else the rune's own inventory, else by the rune. It collects on (more jobs
//             from the same rune) until it's full or there's nothing left.
// Each job done earns it a point of experience (WorkGolem.gainExperience).
// Seeds, bone meal and buckets it has left over it keeps for that rune's next jobs; anything else left over goes back (a
// Carry rune's load to its inventory). A step that takes longer than STEP_TICKS (it can't get there) gives up: the job
// goes back on the board, and anything it meant to put away is left where it stands. Out of fuel it takes no jobs, and
// fills up from Dust Jars when it can. It only works while its order is WORK (a Golem Wand), and a Copper Golem hurries
// with a Carry rune's loads.
public class GolemWorkGoal extends Goal
{
    private enum Step { SUPPLY, PICKUP, TARGET, DEPOSIT }

    private static final int STEP_TICKS = 20 * 20;
    private static final double REACH = 2.2;
    private static final int SUPPLY_STACK = 16;
    private static final int REPAIR_EVERY = 20;
    private static final int GUARD_EVERY = 20;
    private static final int WOODCUT_TICKS = 20;
    // How far past the golem a reeled-in fish lands
    private static final double REEL_PAST = 2.0;
    // Who a Use rune's click is made as when its golem's owner isn't online
    private static final com.mojang.authlib.GameProfile USE_PROFILE = com.mowmaster.mowlib.util.MowLibFakePlayer.profile("[Dust Golem]");

    private final WorkGolem golem;
    private @Nullable GolemJob job;
    private @Nullable Step step;
    // The rune the last job came from (where what it gathers goes)
    private @Nullable RuneRef rune;
    private @Nullable BlockPos goal;
    private int stepTicks;
    private int cooldown;
    // Ticks spent at the job so far (its wait, or its fishing)
    private int waited;
    private int fishFor;
    // Fetching a tool (SUPPLY) rather than supplies
    private boolean fetchingTool;

    public GolemWorkGoal(WorkGolem golem)
    {
        this.golem = golem;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        // Golems loaded together don't all look for work on the same tick
        cooldown = golem.getRandom().nextInt(20);
    }

    private @Nullable WorkRune workRune(ServerLevel level)
    {
        return rune == null ? null : WorkRunes.at(level, rune.space(), rune.side());
    }

    @Override
    public boolean canUse()
    {
        if (!(golem.level() instanceof ServerLevel level) || golem.beingMended() || golem.mode() != WorkGolem.Mode.WORK) return false;
        if (step != null) return true;
        if (--cooldown > 0) return false;
        cooldown = golem.material() == GolemMaterial.GOLD ? 8 : 20;
        if (golem.fuel() < WorkGolem.REFUEL_BELOW) golem.refuel(level);
        // Things left over from earlier work: put away first (unless they're what that rune's jobs need)
        WorkRune workRune = workRune(level);
        // ...or, the rune they were for taken up (its chunk loaded, the rune gone), left where it stands
        if (golem.carrying() && rune != null && workRune == null && level.isLoaded(rune.space())) {
            golem.dropCarried(level);
            rune = null;
        }
        if (golem.carrying() && workRune != null && !carriesSupplyFor(level, workRune)) {
            startDeposit(level, workRune, workRune.type() == RuneType.CARRY ? carryLeftovers(level, workRune) : null);
            if (step != null) return true;
        }
        if (!golem.canWork()) return false;
        GolemJob claimed = GolemJobs.claim(level, golem);
        if (claimed == null) return false;
        start(level, claimed);
        return step != null;
    }

    // Where a Carry rune's load goes when it couldn't all be put away: another linked inventory with room, else back
    private BlockPos carryLeftovers(ServerLevel level, WorkRune workRune)
    {
        for (ItemStack stack : golem.inventory().getItems()) {
            BlockPos to = stack.isEmpty() ? null : GolemJobs.carryTarget(level, workRune, stack);
            if (to != null) return to;
        }
        return workRune.attached();
    }

    @Override
    public boolean canContinueToUse()
    {
        return step != null && !golem.beingMended() && golem.mode() == WorkGolem.Mode.WORK;
    }

    @Override
    public boolean requiresUpdateEveryTick()
    {
        return true;
    }

    @Override
    public void start()
    {
        golem.setWorking(true);
    }

    @Override
    public void stop()
    {
        if (job != null && golem.level() instanceof ServerLevel level) GolemJobs.release(level, job);
        if (job != null && job.kind == GolemJob.Kind.MINE && golem.level() instanceof ServerLevel level) level.destroyBlockProgress(golem.getId(), job.target, -1);
        job = null;
        step = null;
        goal = null;
        golem.setDoing(null);
        golem.setWorking(false);
        golem.getNavigation().stop();
    }

    // Takes on a job: first fetching what it needs, or picking up the load, then off to do it
    private void start(ServerLevel level, GolemJob claimed)
    {
        job = claimed;
        rune = claimed.rune;
        WorkRune workRune = workRune(level);
        if (workRune == null) {
            giveUp(level);
            return;
        }
        golem.setDoing(claimed);
        if (claimed.kind == GolemJob.Kind.CARRY) {
            go(Step.PICKUP, workRune.attached());
            return;
        }
        if (GolemJobs.needsTool(level, claimed) && !GolemJobs.toolFor(claimed.kind, golem.tool(), level, claimed.target)) {
            BlockPos tools = GolemJobs.toolAt(level, workRune, claimed);
            if (tools == null) {
                giveUp(level);
                return;
            }
            fetchingTool = true;
            go(Step.SUPPLY, tools);
            return;
        }
        boolean needsSupply = claimed.kind.needsSupply() || (claimed.kind == GolemJob.Kind.USE && GolemJobs.usesSupply(workRune));
        if (needsSupply && supplySlot(level, workRune, claimed.kind, claimed.target) < 0) {
            BlockPos supply = GolemJobs.supplyAt(level, workRune, claimed.kind, claimed.target);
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
        waited = 0;
        fishFor = 0;
        moveTo(where);
    }

    private void moveTo(BlockPos where)
    {
        Entity entity = followed();
        double speed = golem.jobSpeed(carryingLoad());
        if (entity != null) golem.getNavigation().moveTo(entity, speed);
        else golem.getNavigation().moveTo(where.getX() + 0.5, where.getY(), where.getZ() + 0.5, speed);
    }

    // Fetching or delivering a Carry rune's load
    private boolean carryingLoad()
    {
        if (step != Step.PICKUP && step != Step.DEPOSIT || !(golem.level() instanceof ServerLevel level)) return false;
        WorkRune workRune = workRune(level);
        return workRune != null && workRune.type() == RuneType.CARRY;
    }

    // The creature or item the job is about, while walking to it
    private @Nullable Entity followed()
    {
        if (step != Step.TARGET || job == null || job.entity == null || !(golem.level() instanceof ServerLevel level)) return null;
        return level.getEntity(job.entity);
    }

    // The job goes back on the board (or what it meant to put away is left here)
    private void giveUp(ServerLevel level)
    {
        if (job != null) GolemJobs.release(level, job);
        if (job != null && job.kind == GolemJob.Kind.MINE) level.destroyBlockProgress(golem.getId(), job.target, -1);
        if (step == Step.DEPOSIT) golem.dropCarried(level);
        job = null;
        step = null;
        goal = null;
        fetchingTool = false;
        golem.setDoing(null);
    }

    private void done()
    {
        job = null;
        step = null;
        goal = null;
        fetchingTool = false;
        golem.setDoing(null);
    }

    @Override
    public void tick()
    {
        if (!(golem.level() instanceof ServerLevel level) || step == null || goal == null) return;
        Entity entity = followed();
        if (entity != null) goal = entity.blockPosition();
        golem.getLookControl().setLookAt(entity != null ? entity.position() : Vec3.atCenterOf(goal));
        if (++stepTicks > STEP_TICKS) {
            giveUp(level);
            return;
        }
        if (!near(entity != null ? entity.position() : Vec3.atBottomCenterOf(goal))) {
            if (stepTicks % 10 == 0 || golem.getNavigation().isDone()) moveTo(goal);
            return;
        }
        golem.getNavigation().stop();
        switch (step) {
            case SUPPLY -> fetchSupply(level);
            case PICKUP -> pickUp(level);
            case TARGET -> {
                if (job != null && job.kind == GolemJob.Kind.REPAIR) repair(level);
                else if (job != null && job.kind.fights()) guard(level);
                else if (job != null && job.kind == GolemJob.Kind.FISH) fish(level);
                else if (job != null && job.kind == GolemJob.Kind.MINE && !mined(level)) return;
                else if (job != null && job.kind == GolemJob.Kind.WOODCUT && waited++ < woodcutTicks()) {
                    // Chopping at it meanwhile
                    if (waited % 10 == 1) golem.workSwing();
                    return;
                }
                else if (job != null && job.kind != GolemJob.Kind.MINE && job.kind != GolemJob.Kind.WOODCUT && waited++ < golem.workDelay(job.kind)) return;
                else work(level);
            }
            case DEPOSIT -> deposit(level);
        }
    }

    private boolean near(Vec3 point)
    {
        double dx = golem.getX() - point.x, dz = golem.getZ() - point.z;
        return dx * dx + dz * dz <= REACH * REACH && Math.abs(golem.getY() - point.y) <= 2.0;
    }

    // ---- fetching ----

    private void fetchSupply(ServerLevel level)
    {
        WorkRune workRune = workRune(level);
        ResourceHandler<ItemResource> handler = GolemJobs.handler(level, goal);
        if (workRune == null || handler == null || job == null) {
            giveUp(level);
            return;
        }
        if (fetchingTool) {
            GolemJob doing = job;
            ItemStack tool = take(handler, stack -> GolemJobs.toolFor(doing.kind, stack, level, doing.target), 1);
            if (tool.isEmpty()) {
                giveUp(level);
                return;
            }
            ItemStack before = golem.holdTool(tool);
            if (!before.isEmpty()) {
                before.shrink(StorageInteractions.insertStack(handler, before, false));
                if (!before.isEmpty()) golem.spawnAtLocation(level, before);
            }
            fetchingTool = false;
            level.playSound(null, goal, SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.NEUTRAL, 0.6F, 1.0F);
            // On to the job (fetching its supplies first, if it needs any)
            start(level, doing);
            return;
        }
        ItemStack taken = take(handler, stack -> GolemJobs.supplyFor(job.kind, workRune, stack, level, job.target), SUPPLY_STACK);
        if (taken.isEmpty()) {
            giveUp(level);
            return;
        }
        ItemStack left = golem.carry(taken);
        if (!left.isEmpty()) StorageInteractions.insertStack(handler, left, false);
        level.playSound(null, goal, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.NEUTRAL, 0.6F, 1.0F);
        go(Step.TARGET, job.target);
    }

    // Up to `max` of the first item the test accepts, out of the inventory (EMPTY if none)
    private static ItemStack take(ResourceHandler<ItemResource> handler, java.util.function.Predicate<ItemStack> test, int max)
    {
        for (int slot = 0; slot < handler.size(); slot++) {
            ItemResource resource = handler.getResource(slot);
            if (resource.isEmpty() || !test.test(resource.toStack(1))) continue;
            // try-with-resources: the transaction closes however the block is left, undone unless committed
            try (Transaction transaction = Transaction.openRoot()) {
                int amount = handler.extract(slot, resource, Math.min(max, resource.getMaxStackSize()), transaction);
                if (amount <= 0) continue;
                transaction.commit();
                return resource.toStack(amount);
            }
        }
        return ItemStack.EMPTY;
    }

    // A Carry rune's load: what goes to one place (the first movable item's), as much as it can carry
    private void pickUp(ServerLevel level)
    {
        WorkRune workRune = workRune(level);
        ResourceHandler<ItemResource> source = workRune == null ? null : GolemJobs.source(level, workRune);
        if (workRune == null || source == null) {
            giveUp(level);
            return;
        }
        BlockPos target = null;
        for (int slot = 0; slot < source.size() && !full(); slot++) {
            ItemResource resource = source.getResource(slot);
            if (resource.isEmpty()) continue;
            ItemStack one = resource.toStack(1);
            if (!GolemJobs.allows(workRune, one)) continue;
            BlockPos to = GolemJobs.carryTarget(level, workRune, one);
            if (to == null || (target != null && !target.equals(to))) continue;
            target = to;
            try (Transaction transaction = Transaction.openRoot()) {
                int amount = source.extract(slot, resource, resource.getMaxStackSize(), transaction);
                if (amount <= 0) continue;
                transaction.commit();
                ItemStack left = golem.carry(resource.toStack(amount));
                // What it can't carry goes back, or is left by the block if it won't take it back (a station's output)
                if (!left.isEmpty()) {
                    left.shrink(StorageInteractions.insertStack(source, left, false));
                    if (!left.isEmpty()) Block.popResource(level, goal, left);
                }
            }
        }
        if (job != null) GolemJobs.finish(level, job);
        job = null;
        if (target == null || !golem.carrying()) {
            done();
            return;
        }
        level.playSound(null, goal, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.NEUTRAL, 0.6F, 1.0F);
        go(Step.DEPOSIT, target);
    }

    private boolean full()
    {
        return golem.inventory().getItems().stream().noneMatch(ItemStack::isEmpty);
    }

    // ---- doing the job ----

    private void work(ServerLevel level)
    {
        GolemJob doing = job;
        WorkRune workRune = workRune(level);
        if (doing == null || workRune == null) {
            giveUp(level);
            return;
        }
        boolean worked = GolemJobs.stillThere(level, doing) && switch (doing.kind) {
            case HARVEST -> harvest(level, doing.target);
            case PLANT -> plant(level, workRune, doing.target);
            case GROW -> grow(level, doing.target);
            case COLLECT -> collect(level, workRune, doing);
            case SHEAR -> shear(level, doing);
            case MILK -> milk(level, doing);
            case BREED -> breed(level, doing);
            case SMELT_FILL -> fillFurnace(level, workRune, doing.target, 0);
            case SMELT_FUEL -> fillFurnace(level, workRune, doing.target, 1);
            case SMELT_EMPTY -> emptyFurnace(level, doing.target);
            case MINE -> mine(level, doing.target);
            case WOODCUT -> fell(level, doing.target);
            case LIGHT, BUILD -> place(level, workRune, doing);
            case COMPOST_FILL -> compost(level, workRune, doing.target);
            case COMPOST_EMPTY -> emptyComposter(level, doing.target);
            case USE -> use(level, workRune, doing.target);
            default -> false;
        };
        finishWork(level, workRune, doing, worked);
    }

    // After a job: its fuel, a swing, a Magnet's pull, then more of the same rune's work while it can (gathering until
    // full, using up what it fetched), else putting away what it gathered
    private void finishWork(ServerLevel level, WorkRune workRune, GolemJob doing, boolean worked)
    {
        GolemJobs.finish(level, doing);
        job = null;
        if (worked) {
            golem.useFuel(doing.kind);
            golem.workSwing();
            golem.gainExperience(1);
        }
        boolean gathering = doing.kind.gathers();
        if (gathering && golem.accessory() == GolemAccessory.MAGNET) magnet(level, workRune);
        // On to the same rune's next job: collecting until full, using up what it fetched, or (jobs that need nothing) right away
        boolean keepGoing = golem.canWork() && (gathering ? !full() : !doing.kind.needsSupply() || carriesSupplyFor(level, workRune));
        GolemJob next = keepGoing ? claimFromSameRune(level) : null;
        if (next != null) {
            start(level, next);
            return;
        }
        if (gathering && golem.carrying()) {
            startDeposit(level, workRune, null);
            return;
        }
        done();
    }

    // Guarding: a hit every GUARD_EVERY ticks while the monster's in reach, until it's dead or gone (a kill uses fuel)
    private void guard(ServerLevel level)
    {
        GolemJob doing = job;
        Entity entity = doing == null || doing.entity == null ? null : level.getEntity(doing.entity);
        if (doing == null || entity == null || !GolemJobs.stillThere(level, doing)) {
            if (doing != null) GolemJobs.finish(level, doing);
            if (entity != null && !entity.isAlive()) {
                golem.useFuel(doing.kind);
                golem.gainExperience(1);
            }
            done();
            return;
        }
        stepTicks = 0;
        if (golem.tickCount % GUARD_EVERY != 0) return;
        golem.workSwing();
        golem.doHurtTarget(level, entity);
    }

    // Fishing: golems.fish_seconds (half for a Gold Golem) by the water, splashes now and then, then the catch (the fishing loot
    // table, as a hook out of open water would get it: fish and junk)
    private void fish(ServerLevel level)
    {
        GolemJob doing = job;
        WorkRune workRune = workRune(level);
        if (doing == null || workRune == null || !GolemJobs.stillThere(level, doing)) {
            if (doing != null) GolemJobs.finish(level, doing);
            done();
            return;
        }
        stepTicks = 0;
        int fishTicks = com.mowmaster.dust.DustConfig.GOLEM_FISH_SECONDS.get() * 20;
        if (fishFor == 0) fishFor = (golem.material() == GolemMaterial.GOLD ? fishTicks / 2 : fishTicks) + golem.getRandom().nextInt(100);
        Vec3 water = Vec3.atCenterOf(doing.target).add(0, 0.5, 0);
        if (golem.getRandom().nextInt(40) == 0) level.sendParticles(ParticleTypes.FISHING, water.x, water.y, water.z, 2, 0.2, 0, 0.2, 0);
        if (++waited < fishFor) return;
        level.sendParticles(ParticleTypes.SPLASH, water.x, water.y, water.z, 8, 0.3, 0, 0.3, 0);
        level.playSound(null, doing.target, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.5F, 1.0F);
        ItemStack rod = golem.tool();
        if (!GolemJobs.toolFor(GolemJob.Kind.FISH, rod, level, doing.target)) {
            giveUp(level);
            return;
        }
        net.minecraft.world.level.storage.loot.LootParams params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, water)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, rod)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, golem)
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.FISHING);
        var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.FISHING);
        for (ItemStack caught : table.getRandomItems(params)) landCatch(level, caught, water);
        rod.hurtAndBreak(1, golem, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        finishWork(level, workRune, doing, true);
    }

    // The creature a caught fish item is (26.3: the vanilla entity types are on EntityTypes; before, on EntityType)
    private static net.minecraft.world.entity.@Nullable EntityType<?> fishFor(ItemStack caught)
    {
        //? if >=26.3 {
        return caught.is(Items.COD) ? net.minecraft.world.entity.EntityTypes.COD
                : caught.is(Items.SALMON) ? net.minecraft.world.entity.EntityTypes.SALMON
                : caught.is(Items.PUFFERFISH) ? net.minecraft.world.entity.EntityTypes.PUFFERFISH
                : caught.is(Items.TROPICAL_FISH) ? net.minecraft.world.entity.EntityTypes.TROPICAL_FISH : null;
        //?} else {
        /*return caught.is(Items.COD) ? net.minecraft.world.entity.EntityType.COD
                : caught.is(Items.SALMON) ? net.minecraft.world.entity.EntityType.SALMON
                : caught.is(Items.PUFFERFISH) ? net.minecraft.world.entity.EntityType.PUFFERFISH
                : caught.is(Items.TROPICAL_FISH) ? net.minecraft.world.entity.EntityType.TROPICAL_FISH : null;
        *///?}
    }

    // A caught fish comes out alive, reeled out of the water to land past the golem (a Hunt rune's golems can kill it);
    // anything else lands on the shore by the golem
    private void landCatch(ServerLevel level, ItemStack caught, Vec3 water)
    {
        net.minecraft.world.entity.EntityType<?> fish = fishFor(caught);
        if (fish != null) {
            for (int i = 0; i < caught.getCount(); i++) {
                Entity alive = fish.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
                if (alive == null) continue;
                // From a bucket: it doesn't despawn
                if (alive instanceof net.minecraft.world.entity.animal.fish.AbstractFish swimmer) swimmer.setFromBucket(true);
                alive.snapTo(water.x, water.y, water.z, golem.getRandom().nextFloat() * 360F, 0);
                // Reeled in: thrown out of the water past the golem, as a hook pulls its catch (vanilla's FishingHook)
                Vec3 landing = golem.position().add(golem.position().subtract(water).multiply(1, 0, 1).normalize().scale(REEL_PAST));
                double dx = landing.x - water.x, dy = landing.y - water.y, dz = landing.z - water.z;
                alive.setDeltaMovement(dx * 0.1, dy * 0.1 + Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08, dz * 0.1);
                level.addFreshEntity(alive);
            }
            return;
        }
        drop(level, caught, golem.position());
    }

    // Mending: the hurt golem sits still while this one works at it; a dust of each every REPAIR_EVERY ticks
    private void repair(ServerLevel level)
    {
        GolemJob doing = job;
        WorkRune workRune = workRune(level);
        Entity entity = doing == null || doing.entity == null ? null : level.getEntity(doing.entity);
        if (doing == null || workRune == null || !(entity instanceof WorkGolem hurt) || !hurt.isAlive() || hurt.getHealth() >= hurt.getMaxHealth()) {
            if (doing != null) GolemJobs.finish(level, doing);
            done();
            return;
        }
        hurt.mendedNow();
        // Keep the step going while it works (it's in reach, so the step's clock isn't a walk)
        stepTicks = 0;
        if (golem.tickCount % REPAIR_EVERY != 0) return;
        var armor = GolemJobs.repairJar(level, workRune, com.mowmaster.dust.Features.DustComposition.DustElements.ARMOR);
        var tool = GolemJobs.repairJar(level, workRune, com.mowmaster.dust.Features.DustComposition.DustElements.TOOL);
        if (armor == null || tool == null || armor.extract(1) < 1 || tool.extract(1) < 1) {
            GolemJobs.finish(level, doing);
            done();
            return;
        }
        Vec3 to = hurt.position().add(0, hurt.getBbHeight() / 2, 0);
        com.mowmaster.dust.Features.DustStorage.DustStream.send(level, Vec3.atCenterOf(armor.getBlockPos()), to,
                com.mowmaster.dust.Features.DustComposition.DustElements.ARMOR.color(), 1);
        com.mowmaster.dust.Features.DustStorage.DustStream.send(level, Vec3.atCenterOf(tool.getBlockPos()), to,
                com.mowmaster.dust.Features.DustComposition.DustElements.TOOL.color(), 1);
        hurt.heal(GolemJobs.REPAIR_HEALTH);
        golem.workSwing();
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, to.x, to.y, to.z, 4, 0.3, 0.3, 0.3, 0);
        level.playSound(null, hurt.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.3F, 1.6F);
        if (hurt.getHealth() >= hurt.getMaxHealth()) {
            GolemJobs.finish(level, doing);
            golem.useFuel();
            golem.gainExperience(1);
            done();
        }
    }

    // The nearest job, as long as it's the same rune's (otherwise it goes back on the board)
    private @Nullable GolemJob claimFromSameRune(ServerLevel level)
    {
        GolemJob next = GolemJobs.claim(level, golem);
        if (next == null || next.rune.equals(rune)) return next;
        GolemJobs.release(level, next);
        return null;
    }

    // Breaks a grown crop, its drops (as a hand would get them) left where they fall (a Plant rune replants)
    private boolean harvest(ServerLevel level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        // With a hoe in hand its enchantments count (Fortune)
        ItemStack hoe = golem.tool().is(net.minecraft.tags.ItemTags.HOES) ? golem.tool() : ItemStack.EMPTY;
        List<ItemStack> drops = new java.util.ArrayList<>(Block.getDrops(state, level, pos, blockEntity, golem, hoe));
        // A Gold Golem: one in four harvests gives one more of something
        if (golem.material() == GolemMaterial.GOLD && golem.getRandom().nextInt(4) == 0 && !drops.isEmpty()) {
            ItemStack bonus = drops.get(golem.getRandom().nextInt(drops.size()));
            if (!bonus.isEmpty()) drops.add(bonus.copyWithCount(1));
        }
        // Level event 2001: the block's breaking particles and sound
        level.levelEvent(2001, pos, Block.getId(state));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (!level.getGameRules().get(GameRules.BLOCK_DROPS)) return true;
        for (ItemStack stack : drops) Block.popResource(level, pos, stack);
        return true;
    }

    // How long it takes to dig the block: its hardness against its tool's speed (a Gold Golem twice as quick, each level a
    // little quicker); every tick it works the block cracks further. True once it's dug through.
    private boolean mined(ServerLevel level)
    {
        if (job == null) return false;
        BlockState state = level.getBlockState(job.target);
        float hardness = state.getDestroySpeed(level, job.target);
        float speed = Math.max(1.0F, golem.tool().getDestroySpeed(state));
        int total = Math.max(golem.workDelay(GolemJob.Kind.MINE), (int) Math.ceil(hardness * 30.0F / speed));
        if (golem.material() == GolemMaterial.GOLD) total = Math.max(1, total / 2);
        total = Math.max(1, (int) (total * (1.0 - 0.05 * golem.golemLevel())));
        waited++;
        if (waited % 8 == 0) golem.workSwing();
        level.destroyBlockProgress(golem.getId(), job.target, Math.min(9, waited * 10 / total));
        stepTicks = 0;
        return waited >= total;
    }

    // Digs out the block (its drops left there; with the tool it needs, if it needs one), wearing its tool down
    private boolean mine(ServerLevel level, BlockPos pos)
    {
        level.destroyBlockProgress(golem.getId(), pos, -1);
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        ItemStack tool = golem.tool();
        // Without the tool it needs (it broke), it's left for when the golem has one again
        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) return false;
        level.levelEvent(2001, pos, Block.getId(state));
        Block.dropResources(state, level, pos, null, golem, tool);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (!tool.isEmpty() && tool.isDamageableItem()) tool.hurtAndBreak(1, golem, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        return true;
    }

    private int woodcutTicks()
    {
        int ticks = golem.material() == GolemMaterial.GOLD ? WOODCUT_TICKS / 4 : WOODCUT_TICKS;
        return Math.max(1, ticks - golem.golemLevel() * 2);
    }

    // Fells the tree standing on base: every log and root (UtilityParts.treeLogs), its drops left on the ground (an axe in hand wears a little)
    private boolean fell(ServerLevel level, BlockPos base)
    {
        List<BlockPos> logs = GolemJobs.treeLogs(level, base);
        if (logs.isEmpty()) return false;
        ItemStack tool = golem.tool();
        int shown = 0;
        for (BlockPos log : logs) {
            BlockState state = level.getBlockState(log);
            if (shown++ < 4) level.levelEvent(2001, log, Block.getId(state));
            Block.dropResources(state, level, log, null, golem, tool);
            // Waterlogged roots leave their water behind
            level.setBlock(log, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
        }
        if (tool.is(net.minecraft.tags.ItemTags.AXES)) tool.hurtAndBreak(1, golem, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        // Its leaves fall away faster than usual (trees.felled_leaf_decay_speed)
        com.mowmaster.dust.Features.Trees.FastLeafDecay.schedule(level, logs);
        return true;
    }

    // Places one of what it fetched (a light, a block) at the job's spot, if nothing's standing in the way
    private boolean place(ServerLevel level, WorkRune workRune, GolemJob doing)
    {
        int slot = supplySlot(level, workRune, doing.kind, doing.target);
        if (slot < 0) return false;
        ItemStack stack = golem.inventory().getItem(slot);
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        BlockState state = item.getBlock().defaultBlockState();
        if (!level.isUnobstructed(state, doing.target, net.minecraft.world.phys.shapes.CollisionContext.empty())) return false;
        level.setBlock(doing.target, state, Block.UPDATE_ALL);
        level.playSound(null, doing.target, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.8F, 1.0F);
        stack.shrink(1);
        used();
        return true;
    }

    // Fills the composter with what it fetched (one at a time, as a hand would), until it's full or it runs out
    private boolean compost(ServerLevel level, WorkRune workRune, BlockPos pos)
    {
        boolean any = false;
        for (int tries = 0; tries < 16; tries++) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.COMPOSTER) || state.getValue(net.minecraft.world.level.block.ComposterBlock.LEVEL) >= net.minecraft.world.level.block.ComposterBlock.MAX_LEVEL) break;
            int slot = supplySlot(level, workRune, GolemJob.Kind.COMPOST_FILL, pos);
            if (slot < 0) break;
            // insertItem uses one of the stack up (whether or not the level went up)
            net.minecraft.world.level.block.ComposterBlock.insertItem(golem, state, level, golem.inventory().getItem(slot), pos);
            any = true;
        }
        if (any) used();
        return any;
    }

    // Empties a full composter: its bone meal pops out on top
    private boolean emptyComposter(ServerLevel level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        if (!GolemJobs.compostWork(level, pos, GolemJob.Kind.COMPOST_EMPTY)) return false;
        net.minecraft.world.level.block.ComposterBlock.extractProduce(golem, state, level, pos);
        return true;
    }

    // Leaves a stack on the ground at a spot
    private static void drop(ServerLevel level, ItemStack stack, Vec3 at)
    {
        if (!stack.isEmpty()) level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, stack));
    }

    // A Magnet: items lying within MAGNET_RANGE (its rune's filter allowing), as many as it can carry
    private void magnet(ServerLevel level, WorkRune workRune)
    {
        boolean any = false;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, golem.getBoundingBox().inflate(GolemAccessory.MAGNET_RANGE),
                item -> item.isAlive() && !item.hasPickUpDelay() && GolemJobs.allows(workRune, item.getItem()))) {
            if (full()) break;
            ItemStack left = golem.carry(item.getItem().copy());
            if (left.getCount() == item.getItem().getCount()) continue;
            any = true;
            if (left.isEmpty()) item.discard();
            else item.setItem(left);
        }
        if (any) level.playSound(null, golem.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.3F, 0.8F);
    }

    // Feeds the animal one of its food: it's ready to breed
    private boolean breed(ServerLevel level, GolemJob doing)
    {
        Entity target = doing.entity == null ? null : level.getEntity(doing.entity);
        if (!(target instanceof net.minecraft.world.entity.animal.Animal animal) || !GolemJobs.breedable(animal)) return false;
        for (int slot = 0; slot < golem.inventory().getContainerSize(); slot++) {
            ItemStack stack = golem.inventory().getItem(slot);
            if (stack.isEmpty() || !animal.isFood(stack)) continue;
            stack.shrink(1);
            used();
            animal.setInLove(null);
            level.sendParticles(ParticleTypes.HEART, animal.getX(), animal.getY() + animal.getBbHeight(), animal.getZ(), 3, 0.3, 0.2, 0.3, 0);
            return true;
        }
        return false;
    }

    // Puts what it fetched for this furnace slot (0: input, 1: fuel) into it, as much as fits
    private boolean fillFurnace(ServerLevel level, WorkRune workRune, BlockPos pos, int slot)
    {
        if (slot == 0 && GolemJobs.foundry(level, pos) != null) return fillFoundry(level, workRune, pos);
        var furnace = GolemJobs.furnace(level, pos);
        if (furnace == null) return false;
        GolemJob.Kind kind = slot == 0 ? GolemJob.Kind.SMELT_FILL : GolemJob.Kind.SMELT_FUEL;
        boolean any = false;
        for (int i = 0; i < golem.inventory().getContainerSize(); i++) {
            ItemStack stack = golem.inventory().getItem(i);
            if (stack.isEmpty() || !GolemJobs.supplyFor(kind, workRune, stack, level, pos)) continue;
            ItemStack in = furnace.getItem(slot);
            if (!in.isEmpty() && !ItemStack.isSameItemSameComponents(in, stack)) continue;
            int room = Math.min(stack.getMaxStackSize(), furnace.getMaxStackSize()) - in.getCount();
            int moved = Math.min(room, stack.getCount());
            if (moved <= 0) continue;
            furnace.setItem(slot, stack.copyWithCount(in.getCount() + moved));
            stack.shrink(moved);
            any = true;
        }
        if (!any) return false;
        furnace.setChanged();
        used();
        level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 0.6F, 1.0F);
        return true;
    }

    // Puts what it fetched into an Elemental Foundry, as much as fits
    private boolean fillFoundry(ServerLevel level, WorkRune workRune, BlockPos pos)
    {
        var foundry = GolemJobs.foundry(level, pos);
        boolean any = false;
        for (int i = 0; foundry != null && i < golem.inventory().getContainerSize(); i++) {
            ItemStack stack = golem.inventory().getItem(i);
            if (stack.isEmpty() || !GolemJobs.supplyFor(GolemJob.Kind.SMELT_FILL, workRune, stack, level, pos)) continue;
            int moved = foundry.putIn(stack);
            if (moved <= 0) continue;
            stack.shrink(moved);
            any = true;
        }
        if (!any) return false;
        used();
        level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 0.6F, 1.0F);
        return true;
    }

    // Takes out what the furnace has made (left on the ground)
    private boolean emptyFurnace(ServerLevel level, BlockPos pos)
    {
        var furnace = GolemJobs.furnace(level, pos);
        if (furnace == null || furnace.getItem(2).isEmpty()) return false;
        ItemStack done = furnace.getItem(2).copy();
        furnace.setItem(2, ItemStack.EMPTY);
        furnace.setChanged();
        drop(level, done, golem.position());
        level.playSound(null, pos, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 0.6F, 1.0F);
        return true;
    }

    private boolean plant(ServerLevel level, WorkRune workRune, BlockPos spot)
    {
        int slot = supplySlot(level, workRune, GolemJob.Kind.PLANT, spot);
        if (slot < 0) return false;
        ItemStack seed = golem.inventory().getItem(slot);
        if (!(seed.getItem() instanceof BlockItem item)) return false;
        BlockState plant = item.getBlock().defaultBlockState();
        level.setBlock(spot, plant, Block.UPDATE_ALL);
        level.playSound(null, spot, plant.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.8F, 1.0F);
        seed.shrink(1);
        used();
        return true;
    }

    private boolean grow(ServerLevel level, BlockPos pos)
    {
        for (int slot = 0; slot < golem.inventory().getContainerSize(); slot++) {
            ItemStack stack = golem.inventory().getItem(slot);
            if (!stack.is(Items.BONE_MEAL)) continue;
            // growCrop uses one up from the stack it's given when it works
            if (!BoneMealItem.growCrop(stack, level, pos)) return false;
            // Level event 1505: bone meal's green sparkles and sound
            level.levelEvent(1505, pos, 15);
            used();
            return true;
        }
        return false;
    }

    // The items lying where the job is (its rune's filter allowing), as many as it can carry
    private boolean collect(ServerLevel level, WorkRune workRune, GolemJob doing)
    {
        boolean any = false;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, golem.getBoundingBox().inflate(REACH),
                item -> item.isAlive() && GolemJobs.allows(workRune, item.getItem()))) {
            ItemStack left = golem.carry(item.getItem().copy());
            if (left.getCount() == item.getItem().getCount()) continue;
            any = true;
            if (left.isEmpty()) item.discard();
            else item.setItem(left);
        }
        if (any) level.playSound(null, golem.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.4F, 1.2F);
        return any;
    }

    private boolean shear(ServerLevel level, GolemJob doing)
    {
        Entity target = doing.entity == null ? null : level.getEntity(doing.entity);
        if (!(target instanceof IShearable shearable)) return false;
        ItemStack shears = new ItemStack(Items.SHEARS);
        if (!shearable.isShearable(null, shears, level, target.blockPosition())) return false;
        for (ItemStack drop : shearable.onSheared(null, shears, level, target.blockPosition())) drop(level, drop, target.position());
        target.gameEvent(net.minecraft.world.level.gameevent.GameEvent.SHEAR, golem);
        return true;
    }

    private boolean milk(ServerLevel level, GolemJob doing)
    {
        Entity target = doing.entity == null ? null : level.getEntity(doing.entity);
        if (target == null || !GolemJobs.milkable(level, target)) return false;
        for (int slot = 0; slot < golem.inventory().getContainerSize(); slot++) {
            ItemStack stack = golem.inventory().getItem(slot);
            if (!stack.is(Items.BUCKET)) continue;
            stack.shrink(1);
            used();
            drop(level, new ItemStack(Items.MILK_BUCKET), target.position());
            GolemJobs.milked(level, target);
            level.playSound(null, target.blockPosition(), target instanceof net.minecraft.world.entity.animal.goat.Goat ? SoundEvents.GOAT_MILK : SoundEvents.COW_MILK,
                    SoundSource.NEUTRAL, 1.0F, 1.0F);
            return true;
        }
        return false;
    }

    // A Use rune's click: made as a player standing where the golem stands (as its owner while they're online, so
    // protection mods treat it as theirs), holding one of what it fetched (or nothing, with no inventory linked), on the
    // block's face towards the golem. Right-clicks go through the block, then the item (a bucket scooping water); a
    // left-click is one punch (instantly broken blocks break). What's in the hand after goes back where it came from (an
    // emptied or filled bucket); anything else the click gave it the golem carries, or drops. The block
    // then rests a moment before its next click (GolemJobs.clicked).
    private boolean use(ServerLevel level, WorkRune workRune, BlockPos pos)
    {
        int slot = -1;
        ItemStack held = ItemStack.EMPTY;
        if (GolemJobs.usesSupply(workRune)) {
            slot = supplySlot(level, workRune, GolemJob.Kind.USE, pos);
            if (slot < 0) return false;
            held = golem.inventory().getItem(slot);
        }
        net.minecraft.server.level.ServerPlayer online = golem.owner() == null ? null : level.getServer().getPlayerList().getPlayer(golem.owner());
        com.mowmaster.mowlib.util.MowLibFakePlayer player = new com.mowmaster.mowlib.util.MowLibFakePlayer(level,
                online == null ? null : com.mowmaster.mowlib.util.MowLibOwner.of(online), USE_PROFILE);
        Vec3 eyes = golem.getEyePosition();
        Vec3 aim = Vec3.atCenterOf(pos);
        player.snapTo(eyes.x, eyes.y - player.getEyeHeight(), eyes.z);
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, aim);
        net.minecraft.core.Direction face = net.minecraft.core.Direction.getApproximateNearest(eyes.subtract(aim));
        int action = workRune.action();
        player.setShiftKeyDown(action == WorkRune.ACTION_SNEAK_USE || action == WorkRune.ACTION_SNEAK_HIT);
        player.holdTool(held);
        BlockState before = level.getBlockState(pos);
        boolean worked;
        if (action == WorkRune.ACTION_USE || action == WorkRune.ACTION_SNEAK_USE) {
            net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(aim.relative(face, 0.5), face, pos, false);
            worked = player.gameMode.useItemOn(player, level, held, net.minecraft.world.InteractionHand.MAIN_HAND, hit).consumesAction();
            ItemStack inHand = player.getMainHandItem();
            if (!worked && !inHand.isEmpty()) {
                worked = player.gameMode.useItem(player, level, inHand, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction();
            }
        } else {
            player.gameMode.handleBlockBreakAction(pos, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    face, level.getMaxY(), 0);
            worked = level.getBlockState(pos) != before;
            // Only a punch: any cracks it started go
            if (!worked) level.destroyBlockProgress(player.getId(), pos, -1);
        }
        // What's in its hand goes back where it came from; anything else it was given, the golem carries (or drops)
        ItemStack after = player.getMainHandItem();
        player.holdTool(ItemStack.EMPTY);
        if (slot >= 0) golem.inventory().setItem(slot, after);
        else keepOrDrop(level, after);
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) keepOrDrop(level, player.getInventory().removeItemNoUpdate(i));
        used();
        GolemJobs.clicked(level, workRune, pos, worked);
        return worked;
    }

    // Carried if it has room, else dropped where it stands
    private void keepOrDrop(ServerLevel level, ItemStack stack)
    {
        if (stack.isEmpty()) return;
        drop(level, golem.carry(stack), golem.position());
    }

    private void used()
    {
        golem.inventory().setChanged();
        golem.updateCarrying();
    }

    // The slot of something it carries that this kind of job of that rune uses (at spot), or -1
    private int supplySlot(ServerLevel level, WorkRune workRune, GolemJob.Kind kind, @Nullable BlockPos spot)
    {
        for (int slot = 0; slot < golem.inventory().getContainerSize(); slot++) {
            if (GolemJobs.supplyFor(kind, workRune, golem.inventory().getItem(slot), level, spot)) return slot;
        }
        return -1;
    }

    // Whether everything it carries is what that rune's jobs use (seeds, bone meal, buckets: kept, not put away)
    private boolean carriesSupplyFor(ServerLevel level, WorkRune workRune)
    {
        List<GolemJob.Kind> kinds = switch (workRune.type()) {
            case PLANT -> List.of(GolemJob.Kind.PLANT);
            case GROW -> List.of(GolemJob.Kind.GROW);
            case TEND -> List.of(GolemJob.Kind.MILK);
            case BREED -> List.of(GolemJob.Kind.BREED);
            case SMELT -> List.of(GolemJob.Kind.SMELT_FILL, GolemJob.Kind.SMELT_FUEL);
            case LIGHT -> List.of(GolemJob.Kind.LIGHT);
            case COMPOST -> List.of(GolemJob.Kind.COMPOST_FILL);
            case BUILD -> List.of(GolemJob.Kind.BUILD);
            case USE -> List.of(GolemJob.Kind.USE);
            default -> List.of();
        };
        if (kinds.isEmpty() || !golem.carrying()) return false;
        for (ItemStack stack : golem.inventory().getItems()) {
            if (stack.isEmpty()) continue;
            boolean supply = false;
            for (GolemJob.Kind kind : kinds) if (GolemJobs.supplyFor(kind, workRune, stack, level, workRune.type() == RuneType.SMELT ? workRune.attached() : null)) supply = true;
            if (!supply) return false;
        }
        return true;
    }

    // ---- putting away ----

    // Off to put away what it carries: to `where` if given, else where the rune's gatherings go, else by the rune
    private void startDeposit(ServerLevel level, WorkRune workRune, @Nullable BlockPos where)
    {
        BlockPos target = where != null ? where : GolemJobs.depositTarget(level, workRune, golem.inventory().getItems());
        go(Step.DEPOSIT, target != null ? target : workRune.space());
    }

    private void deposit(ServerLevel level)
    {
        ResourceHandler<ItemResource> handler = GolemJobs.handler(level, goal);
        if (handler == null) {
            // By the rune: left there
            golem.dropCarried(level);
            done();
            return;
        }
        for (int slot = 0; slot < golem.inventory().getContainerSize(); slot++) {
            ItemStack stack = golem.inventory().getItem(slot);
            if (stack.isEmpty()) continue;
            stack.shrink(StorageInteractions.insertStack(handler, stack, false));
        }
        used();
        level.playSound(null, goal, SoundEvents.BUNDLE_INSERT, SoundSource.NEUTRAL, 0.6F, 1.0F);
        // What didn't fit waits for its next trip (canUse finds it somewhere else to go)
        if (golem.carrying()) level.sendParticles(ParticleTypes.SMOKE, goal.getX() + 0.5, goal.getY() + 1.1, goal.getZ() + 0.5, 4, 0.2, 0.1, 0.2, 0);
        done();
    }
}
