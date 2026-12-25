package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.mowlib.filter.HeldFilters;
import com.mowmaster.mowlib.storage.StorageInteractions;
import com.mowmaster.mowlib.transport.TransportTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.IShearable;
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
import java.util.UUID;

// The orders the Work Runes give, by level (server). Once a second each loaded rune looks over its area and posts a job
// for each thing to do (RuneType says what each rune wants). Block work is looked for a slice at a time (SCAN_PER_SECOND
// blocks, so a big area doesn't cost much in one go); creatures and dropped items are looked for all at once.
//   Harvest   a fully grown crop (a crop at its last age, or nether wart)
//   Plant     empty farmland (soul sand for nether wart), while a linked inventory holds a seed for it; open ground (dirt
//             or grass, sand or terracotta; no log or sapling within SAPLING_SPACING) while one holds a sapling
//   Grow      a growing crop or sapling that bone meal would help, while a linked inventory holds bone meal
//   Carry     its inventory holding something (its filter allowing) that one of the linked inventories has room for
//   Collect   an item lying in its area (its filter allowing)
//   Tend      a sheep (anything shearable) ready to be sheared; a grown cow or goat not milked in the last minute,
//             while a linked inventory holds an empty bucket
//   Repair    a hurt Work Golem, while Dust Jars near the rune hold Armor and Tool dust
//   Guard     a monster in its area
//   Breed     a grown animal ready to breed, with another of its kind ready too, fewer than golems.breed_limit of its
//             kind in the area, and its food in a linked inventory
//   Fish      water open to the sky above it (up to golems.fish_spots spots at once)
//   Smelt     (an Elemental Foundry: only filling it, it fuels itself and spits out what's done)
//             its furnace's output to take out; its input empty while a linked inventory holds something it smelts; its
//             fuel empty while it has something to smelt and a linked inventory holds fuel
//   Mine      (with an Area work card) a block open from above that a golem may dig (mineable)
//   Woodcut   the bottom log of a grown tree (its joined logs touch leaves that grew there: treeBase)
//   Light     a dark space (block light under RuneType.LIGHT_LEVEL) on a solid floor, while a linked inventory holds a
//             light that would stand there (up to RuneType.LIGHT_SPOTS at once)
//   Compost   a composter not yet full, while a linked inventory holds something compostable; a full one to empty
//   Build     (with an Area work card) an empty space on something solid (or on its area's floor), while a linked
//             inventory holds a block that would stand there
//   Hunt      a fish, or a grown animal of a kind with more than golems.hunt_keep grown ones in the area
//   Use       the block it's laid on (with an Area work card: every block in its area but air, its own space and its
//             linked inventories), while a linked inventory holds something to click with (or none is linked: an empty
//             hand); not a block clicked in the last USE_INTERVAL
// Jobs that need a tool (fishing, mining what needs one) go to golems holding one, or able to fetch one from the rune's
// linked inventories.
// A rune that's off (or its redstone setting not met), or that no working golem would take orders from, isn't looked
// over. A golem near the rune (WorkRune.recruits; a dyed Wool Golem only near runes of its colour), or linked to it with
// a Golem Wand, that has nothing to do takes a job (claim): from the highest-priority rune it may work (not already
// worked by its limit of golems), the nearest its held tool suits, else the nearest; no other golem takes it meanwhile.
// A job is handed back (release) when its golem gives up, and forgotten if its golem is gone or has held it for
// CLAIM_TICKS; it's taken off when done (finish), or once it's no longer there to do.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class GolemJobs
{
    public static final int SCAN_PER_SECOND = 1024;
    private static final long CLAIM_TICKS = 20 * 60;
    public static final long MILK_COOLDOWN = 20 * 60;
    // How far round a Repair rune its Dust Jars may be, and how much one Armor and one Tool dust mend
    public static final int REPAIR_JAR_RANGE = 8;
    public static final float REPAIR_HEALTH = 4.0F;
    public static final int SAPLING_SPACING = 2;
    // How long a block a Use rune's golem clicked is left alone before it's clicked again; and, with an Area work card, one
    // clicked to no effect
    public static final long USE_INTERVAL = 40;
    public static final long USE_REST = 20 * 10;

    // A level's jobs, by rune and key (GolemJob.key), and how far each rune's block scan has got
    private static final class Board
    {
        final Map<RuneRef, Map<Object, GolemJob>> jobs = new HashMap<>();
        final Map<RuneRef, Integer> cursors = new HashMap<>();
        // Blocks a Use rune's golem clicked, and until when they're left alone
        final Map<BlockPos, Long> resting = new HashMap<>();
    }

    private static final Map<ResourceKey<Level>, Board> BOARDS = new HashMap<>();
    // When each cow or goat was last milked by a golem (game time)
    private static final Map<UUID, Long> MILKED = new HashMap<>();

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

    // Where a sapling could go: an empty space on dirt or grass (not farmland), or sand or terracotta (where some
    // elemental saplings grow: whether the sapling itself would grow there is checked when it's planted), no log or
    // sapling within SAPLING_SPACING
    public static boolean saplingSpot(Level level, BlockPos spot)
    {
        if (!level.getBlockState(spot).isAir()) return false;
        BlockState below = level.getBlockState(spot.below());
        if (below.is(Blocks.FARMLAND) || !(below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.TERRACOTTA))) return false;
        for (BlockPos near : BlockPos.betweenClosed(spot.offset(-SAPLING_SPACING, -1, -SAPLING_SPACING), spot.offset(SAPLING_SPACING, 1, SAPLING_SPACING))) {
            BlockState state = level.getBlockState(near);
            if (state.is(BlockTags.SAPLINGS) || state.is(BlockTags.LOGS)) return false;
        }
        return true;
    }

    // A crop seed (or nether wart), as against a sapling
    private static boolean cropSeed(BlockState plant)
    {
        return plant.getBlock() instanceof CropBlock || plant.is(BlockTags.CROPS) || plant.is(Blocks.NETHER_WART);
    }

    // A crop, stem, sapling, cocoa pod or berry bush that bone meal would help (not grass, moss and the like, which
    // bone meal spreads plants from)
    public static boolean growable(Level level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CropBlock crop) return !crop.isMaxAge(state);
        if (state.getBlock() instanceof StemBlock) return state.getValue(StemBlock.AGE) < 7;
        if (state.getBlock() instanceof CocoaBlock) return state.getValue(CocoaBlock.AGE) < 2;
        if (state.getBlock() instanceof SweetBerryBushBlock) return state.getValue(SweetBerryBushBlock.AGE) < 3;
        return state.is(BlockTags.SAPLINGS);
    }

    // Whether its filter (if it has one) lets this through
    public static boolean allows(WorkRune rune, ItemStack stack)
    {
        return rune.filter().isEmpty() || HeldFilters.allows(rune.filter(), ItemResource.of(stack));
    }

    // Whether a stack is a seed for this rune that would grow at spot (null spot: anywhere it could)
    public static boolean seedFor(WorkRune rune, ItemStack stack, Level level, @Nullable BlockPos spot)
    {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return false;
        BlockState plant = item.getBlock().defaultBlockState();
        boolean crop = cropSeed(plant), sapling = plant.is(BlockTags.SAPLINGS);
        if (!crop && !sapling) return false;
        if (!allows(rune, stack)) return false;
        if (spot == null) return true;
        // Crops on farmland (or soul sand), saplings on open ground
        if (plantable(level, spot) ? !crop : !sapling) return false;
        return plant.canSurvive(level, spot);
    }

    // What a job of this kind needs fetched first (seeds, bone meal, an empty bucket); spot: where it'll be used
    public static boolean supplyFor(GolemJob.Kind kind, WorkRune rune, ItemStack stack, Level level, @Nullable BlockPos spot)
    {
        return switch (kind) {
            case PLANT -> seedFor(rune, stack, level, spot);
            case GROW -> stack.is(Items.BONE_MEAL);
            case MILK -> stack.is(Items.BUCKET);
            case BREED -> breedFood(level, rune, stack, spot);
            case SMELT_FILL -> allows(rune, stack) && level instanceof ServerLevel server && smeltable(server, spot != null ? spot : rune.attached(), stack);
            case SMELT_FUEL -> furnaceFuel(level, stack);
            case LIGHT -> allows(rune, stack) && lightFor(stack, level, spot);
            case COMPOST_FILL -> allows(rune, stack) && compostable(stack);
            case BUILD -> allows(rune, stack) && blockFor(stack, level, spot);
            case USE -> usesSupply(rune) && !stack.isEmpty() && allows(rune, stack);
            default -> false;
        };
    }

    // ---- lighting, composting, building ----

    // A dark space a light could go in: empty, on a solid floor, its block light under RuneType.LIGHT_LEVEL
    public static boolean darkSpot(Level level, BlockPos pos)
    {
        return level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                && level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos) < RuneType.LIGHT_LEVEL;
    }

    // A block item that gives light and would stand at spot (null spot: anywhere it could)
    public static boolean lightFor(ItemStack stack, Level level, @Nullable BlockPos spot)
    {
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        BlockState light = item.getBlock().defaultBlockState();
        return light.getLightEmission() > RuneType.LIGHT_LEVEL && (spot == null || light.canSurvive(level, spot));
    }

    // Whether it goes in a composter (26.3: its compostable component; before, NeoForge's compostables data map)
    public static boolean compostable(ItemStack stack)
    {
        if (stack.isEmpty()) return false;
        //? if >=26.3 {
        return stack.has(net.minecraft.core.component.DataComponents.COMPOSTABLE);
        //?} else {
        /*return stack.getItem().builtInRegistryHolder().getData(net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.COMPOSTABLES) != null;
        *///?}
    }

    // Whether a composter needs this done: filling (not full yet), emptying (ready)
    static boolean compostWork(Level level, BlockPos pos, GolemJob.Kind kind)
    {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.COMPOSTER)) return false;
        int fill = state.getValue(net.minecraft.world.level.block.ComposterBlock.LEVEL);
        return kind == GolemJob.Kind.COMPOST_EMPTY ? fill == net.minecraft.world.level.block.ComposterBlock.READY
                : fill < net.minecraft.world.level.block.ComposterBlock.MAX_LEVEL;
    }

    // A space a Build rune fills: empty, not the rune's own, on something solid (or on its area's floor)
    public static boolean buildSpot(Level level, WorkRune rune, BlockPos pos)
    {
        if (!level.getBlockState(pos).isAir() || pos.equals(rune.space())) return false;
        return pos.getY() == rune.workArea().minY() || !level.getBlockState(pos.below()).isAir();
    }

    // A block item (no block entity) that would stand at spot (null spot: anywhere it could)
    public static boolean blockFor(ItemStack stack, Level level, @Nullable BlockPos spot)
    {
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        BlockState block = item.getBlock().defaultBlockState();
        if (block.hasBlockEntity() || block.isAir()) return false;
        return spot == null || block.canSurvive(level, spot);
    }

    // ---- using ----

    // Whether a Use rune's golems click with something from a linked inventory (else with an empty hand)
    public static boolean usesSupply(WorkRune rune)
    {
        return rune.type() == RuneType.USE && !rune.links().isEmpty();
    }

    // A block a Use rune's golems click: without an Area work card the block it's laid on; with one, every block in its
    // area but air, its own space and its linked inventories; not one clicked just now
    public static boolean useTarget(Level level, WorkRune rune, BlockPos pos)
    {
        if (level.getBlockState(pos).isAir() || resting(level, pos)) return false;
        if (!hasCard(rune)) return pos.equals(rune.attached());
        return !pos.equals(rune.space()) && !rune.links().contains(pos);
    }

    // Clicked there: left alone for USE_INTERVAL, then its job is posted again (USE_REST if the click did nothing and the
    // rune has a whole area to click)
    public static void clicked(Level level, WorkRune rune, BlockPos pos, boolean worked)
    {
        board(level).resting.put(pos.immutable(), level.getGameTime() + (worked || !hasCard(rune) ? USE_INTERVAL : USE_REST));
    }

    // Whether a Use rune holds its orders: the block it's on is powered by redstone (not when that block is itself a source
    // of power, like the lever being clicked, or when the rune's own redstone setting asks for power)
    public static boolean heldByRedstone(Level level, WorkRune rune)
    {
        BlockPos pos = rune.attached();
        return rune.redstone() != WorkRune.REDSTONE_POWERED && !level.getBlockState(pos).isSignalSource() && level.hasNeighborSignal(pos);
    }

    private static boolean resting(Level level, BlockPos pos)
    {
        Long until = board(level).resting.get(pos);
        return until != null && level.getGameTime() < until;
    }

    // ---- tools ----

    // Whether this job needs a tool in hand: fishing always (a fishing rod), mining a block that drops nothing without the
    // right tool
    public static boolean needsTool(Level level, GolemJob job)
    {
        if (job.kind == GolemJob.Kind.FISH) return true;
        return job.kind == GolemJob.Kind.MINE && level.isLoaded(job.target) && level.getBlockState(job.target).requiresCorrectToolForDrops();
    }

    // Whether a tool does for this kind of job at target
    public static boolean toolFor(GolemJob.Kind kind, ItemStack stack, Level level, BlockPos target)
    {
        if (stack.isEmpty()) return false;
        if (kind == GolemJob.Kind.FISH) return stack.getItem() instanceof net.minecraft.world.item.FishingRodItem;
        if (kind == GolemJob.Kind.MINE) return stack.isCorrectToolForDrops(level.getBlockState(target));
        return false;
    }

    // The first linked inventory holding a tool for this job, or null
    public static @Nullable BlockPos toolAt(ServerLevel level, WorkRune rune, GolemJob job)
    {
        for (BlockPos link : rune.links()) {
            ResourceHandler<ItemResource> handler = handler(level, link);
            if (handler == null) continue;
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource resource = handler.getResource(slot);
                if (!resource.isEmpty() && toolFor(job.kind, resource.toStack(1), level, job.target)) return link;
            }
        }
        return null;
    }

    // Whether this golem can do the job's tool part: it needs none, holds one, or a linked inventory has one
    private static boolean toolReady(ServerLevel level, WorkGolem golem, WorkRune rune, GolemJob job, Map<RuneRef, List<ItemStack>> linkTools)
    {
        if (!needsTool(level, job) || toolFor(job.kind, golem.tool(), level, job.target)) return true;
        List<ItemStack> tools = linkTools.computeIfAbsent(job.rune, ref -> {
            List<ItemStack> found = new java.util.ArrayList<>();
            for (BlockPos link : rune.links()) {
                ResourceHandler<ItemResource> handler = handler(level, link);
                if (handler == null) continue;
                for (int slot = 0; slot < handler.size(); slot++) {
                    ItemResource resource = handler.getResource(slot);
                    if (!resource.isEmpty()) found.add(resource.toStack(1));
                }
            }
            return found;
        });
        for (ItemStack tool : tools) if (toolFor(job.kind, tool, level, job.target)) return true;
        return false;
    }

    // ---- mining ----

    // A block a Mine rune's golems may dig: in its card's area, open from above (dug top down), breakable, no block entity
    // or fluid, not the block the rune is on or one it's linked to, its filter allowing
    public static boolean mineable(Level level, WorkRune rune, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0) return false;
        if (pos.equals(rune.attached()) || rune.links().contains(pos)) return false;
        BlockState above = level.getBlockState(pos.above());
        if (!above.isAir() && !above.canBeReplaced() && rune.workArea().isInside(pos.above())) return false;
        return rune.filter().isEmpty() || allows(rune, new ItemStack(state.getBlock().asItem()));
    }

    // Whether the rune has an Area work card that fits (a Mine rune does nothing without one)
    public static boolean hasCard(WorkRune rune)
    {
        return WorkRune.cardBox(rune.area(), rune.space()) != null;
    }

    // ---- trees ----

    // The bottom log of a grown tree: a log with no log under it, whose logs (all those joined to it, however its trunk
    // bends or branches: fancy oaks, acacias, the elemental trees) touch leaves that grew there (not placed ones). The
    // same test the Trees felling spell uses (UtilityParts.treeLogs), so a log in a build is never felled. A mangrove's
    // bottom log stands on its roots; the roots come down with the rest of the tree.
    public static boolean treeBase(Level level, BlockPos pos)
    {
        if (!level.getBlockState(pos).is(BlockTags.LOGS) || level.getBlockState(pos.below()).is(BlockTags.LOGS)) return false;
        return com.mowmaster.dust.Features.Spells.effects.UtilityParts.treeLogs(level, pos) != null;
    }

    // Every log of the tree standing on base (as the felling spell finds them), or none if it isn't a grown tree
    public static List<BlockPos> treeLogs(Level level, BlockPos base)
    {
        List<BlockPos> logs = com.mowmaster.dust.Features.Spells.effects.UtilityParts.treeLogs(level, base);
        return logs == null ? List.of() : logs;
    }

    // ---- hunting ----

    // Whether a creature may be hunted at all: a fish, or a grown animal that isn't a pet or named
    private static boolean huntKind(Entity entity)
    {
        if (!(entity instanceof LivingEntity living) || !living.isAlive() || entity.hasCustomName()) return false;
        if (entity instanceof net.minecraft.world.entity.animal.fish.AbstractFish) return true;
        return entity instanceof Animal animal && !animal.isBaby()
                && !(entity instanceof net.minecraft.world.entity.TamableAnimal tame && tame.isTame());
    }

    // ---- breeding ----

    // A grown animal that would breed now (not a baby, not waiting to breed again, not already in love)
    public static boolean breedable(Entity entity)
    {
        return entity instanceof Animal animal && animal.isAlive() && !animal.isBaby() && animal.getAge() == 0 && !animal.isInLove() && animal.canFallInLove();
    }

    // Whether a stack is food (its filter allowing) for the animal at spot, or (null spot) for any breedable animal in its area
    public static boolean breedFood(Level level, WorkRune rune, ItemStack stack, @Nullable BlockPos spot)
    {
        if (stack.isEmpty() || !allows(rune, stack)) return false;
        AABB box = spot != null ? new AABB(spot).inflate(1.5) : area(rune);
        for (Animal animal : level.getEntitiesOfClass(Animal.class, box, GolemJobs::breedable)) if (animal.isFood(stack)) return true;
        return false;
    }

    // ---- smelting ----

    // The furnace (smoker, blast furnace) a rune is laid on, or null
    public static net.minecraft.world.level.block.entity.@Nullable AbstractFurnaceBlockEntity furnace(Level level, BlockPos pos)
    {
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace ? furnace : null;
    }

    // The Elemental Foundry a rune is laid on (on any of its blocks), or null
    public static com.mowmaster.dust.Features.Foundry.@Nullable FoundryBlockEntity foundry(Level level, BlockPos pos)
    {
        return level.isLoaded(pos) ? com.mowmaster.dust.Features.Foundry.FoundryCellBlock.foundry(level, pos) : null;
    }

    // Whether the furnace at pos has a recipe for this (a smoker's or blast furnace's own recipes for those; anything an
    // Elemental Foundry has a use for)
    public static boolean smeltable(ServerLevel level, BlockPos pos, ItemStack stack)
    {
        if (stack.isEmpty()) return false;
        if (foundry(level, pos) != null) return com.mowmaster.dust.Features.Foundry.FoundryWork.uses(level, stack);
        net.minecraft.world.item.crafting.SingleRecipeInput input = new net.minecraft.world.item.crafting.SingleRecipeInput(stack.copyWithCount(1));
        var block = level.getBlockEntity(pos);
        if (block instanceof net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity) {
            return level.recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.BLASTING, input, level).isPresent();
        }
        if (block instanceof net.minecraft.world.level.block.entity.SmokerBlockEntity) {
            return level.recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMOKING, input, level).isPresent();
        }
        return level.recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, input, level).isPresent();
    }

    // Whether it burns in a furnace (26.3: the cooking_fuel component; before, the level's fuel table)
    public static boolean furnaceFuel(Level level, ItemStack stack)
    {
        if (stack.isEmpty()) return false;
        //? if >=26.3 {
        return stack.has(net.minecraft.core.component.DataComponents.COOKING_FUEL);
        //?} else {
        /*return level.fuelValues().isFuel(stack);
        *///?}
    }

    // ---- fishing ----

    // Still water with open air above it
    public static boolean fishable(Level level, BlockPos pos)
    {
        return level.getFluidState(pos).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER) && level.getBlockState(pos.above()).isAir()
                && level.canSeeSky(pos.above());
    }

    // A monster in the rune's area
    public static boolean guardTarget(WorkRune rune, Entity entity)
    {
        return entity instanceof net.minecraft.world.entity.monster.Enemy && entity instanceof LivingEntity living && living.isAlive()
                && area(rune).contains(entity.position());
    }

    // Its work area as a box of space
    public static AABB area(WorkRune rune)
    {
        BoundingBox box = rune.workArea();
        return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
    }

    // Whether any of the rune's linked inventories holds a supply for this kind of job
    static boolean hasSupply(ServerLevel level, WorkRune rune, GolemJob.Kind kind)
    {
        return supplyAt(level, rune, kind) != null;
    }

    // The first linked inventory holding a supply for this kind of job, or null
    public static @Nullable BlockPos supplyAt(ServerLevel level, WorkRune rune, GolemJob.Kind kind)
    {
        return supplyAt(level, rune, kind, null);
    }

    // The same, for a job at spot (an animal's food, a furnace's recipes)
    public static @Nullable BlockPos supplyAt(ServerLevel level, WorkRune rune, GolemJob.Kind kind, @Nullable BlockPos spot)
    {
        for (BlockPos link : rune.links()) {
            if (kind.sharesBlock() && link.equals(rune.attached())) continue;
            ResourceHandler<ItemResource> handler = handler(level, link);
            if (handler == null) continue;
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource resource = handler.getResource(slot);
                if (!resource.isEmpty() && supplyFor(kind, rune, resource.toStack(1), level, spot)) return link;
            }
        }
        return null;
    }

    // An inventory's item handler (any side), or null
    public static @Nullable ResourceHandler<ItemResource> handler(Level level, BlockPos pos)
    {
        if (!level.isLoaded(pos)) return null;
        return TransportTypes.ITEMS.get().getBlockHandler(level, pos, null);
    }

    // Where a Carry rune takes things from: its inventory's underside, where stations, furnaces and the like give out what
    // they made (chests and barrels are the same from every side); the side the rune is laid on if there's nothing to take
    // from underneath
    public static @Nullable ResourceHandler<ItemResource> source(Level level, WorkRune rune)
    {
        BlockPos pos = rune.attached();
        // Nothing comes out of an Elemental Foundry but what it spits out
        if (!level.isLoaded(pos) || foundry(level, pos) != null) return null;
        ResourceHandler<ItemResource> below = TransportTypes.ITEMS.get().getBlockHandler(level, pos, net.minecraft.core.Direction.DOWN);
        return below != null ? below : TransportTypes.ITEMS.get().getBlockHandler(level, pos, rune.side().getOpposite());
    }

    // Where a Carry rune puts a stack: a linked inventory that already holds that item and has room, else the first with
    // room; null if none has
    public static @Nullable BlockPos carryTarget(ServerLevel level, WorkRune rune, ItemStack stack)
    {
        BlockPos firstWithRoom = null;
        for (BlockPos link : rune.links()) {
            if (link.equals(rune.attached())) continue;
            ResourceHandler<ItemResource> handler = handler(level, link);
            if (handler == null || StorageInteractions.insertStack(handler, stack, true) <= 0) continue;
            if (holds(handler, stack)) return link;
            if (firstWithRoom == null) firstWithRoom = link;
        }
        return firstWithRoom;
    }

    private static boolean holds(ResourceHandler<ItemResource> handler, ItemStack stack)
    {
        for (int slot = 0; slot < handler.size(); slot++) {
            ItemResource resource = handler.getResource(slot);
            if (!resource.isEmpty() && resource.toStack(1).is(stack.getItem())) return true;
        }
        return false;
    }

    // Whether its inventory holds something it may carry somewhere
    private static boolean somethingToCarry(ServerLevel level, WorkRune rune)
    {
        ResourceHandler<ItemResource> source = source(level, rune);
        if (source == null) return false;
        for (int slot = 0; slot < source.size(); slot++) {
            ItemResource resource = source.getResource(slot);
            if (resource.isEmpty()) continue;
            ItemStack stack = resource.toStack(1);
            if (allows(rune, stack) && carryTarget(level, rune, stack) != null) return true;
        }
        return false;
    }

    // Where what a golem gathered for this rune goes: the first linked inventory with room for some of it, else its own
    // inventory (the block it's laid on); null: nowhere (it's left by the rune)
    public static @Nullable BlockPos depositTarget(ServerLevel level, WorkRune rune, List<ItemStack> carried)
    {
        for (BlockPos link : rune.links()) {
            // A Smelt rune's furnace isn't where its output goes
            if (rune.type() == RuneType.SMELT && link.equals(rune.attached())) continue;
            ResourceHandler<ItemResource> handler = handler(level, link);
            if (handler != null && fitsSome(handler, carried)) return link;
        }
        if (rune.type() == RuneType.SMELT) return null;
        ResourceHandler<ItemResource> own = handler(level, rune.attached());
        return own != null && fitsSome(own, carried) ? rune.attached() : null;
    }

    private static boolean fitsSome(ResourceHandler<ItemResource> handler, List<ItemStack> carried)
    {
        for (ItemStack stack : carried) if (!stack.isEmpty() && StorageInteractions.insertStack(handler, stack, true) > 0) return true;
        return false;
    }

    public static boolean shearable(Entity entity)
    {
        return entity instanceof IShearable shearable && entity instanceof LivingEntity living && living.isAlive()
                && shearable.isShearable(null, new ItemStack(Items.SHEARS), entity.level(), entity.blockPosition());
    }

    public static boolean milkable(Level level, Entity entity)
    {
        if (!(entity instanceof Animal animal) || !animal.isAlive() || animal.isBaby()) return false;
        if (!(entity instanceof net.minecraft.world.entity.animal.cow.Cow) && !(entity instanceof net.minecraft.world.entity.animal.goat.Goat)) return false;
        Long last = MILKED.get(entity.getUUID());
        return last == null || level.getGameTime() - last >= MILK_COOLDOWN;
    }

    public static void milked(Level level, Entity entity)
    {
        MILKED.put(entity.getUUID(), level.getGameTime());
    }

    // A Dust Jar near the rune holding dust of this element, or null
    public static com.mowmaster.dust.Features.DustStorage.@Nullable DustJarBlockEntity repairJar(ServerLevel level, WorkRune rune,
                                                                                                 com.mowmaster.dust.Features.DustComposition.DustElement element)
    {
        for (var jar : com.mowmaster.dust.Features.DustStorage.DustJars.nearby(level, rune.space(), REPAIR_JAR_RANGE)) {
            if (element.equals(jar.element()) && jar.amount() > 0) return jar;
        }
        return null;
    }

    public static boolean canRepair(ServerLevel level, WorkRune rune)
    {
        return repairJar(level, rune, com.mowmaster.dust.Features.DustComposition.DustElements.ARMOR) != null
                && repairJar(level, rune, com.mowmaster.dust.Features.DustComposition.DustElements.TOOL) != null;
    }

    // Whether the job is still there to do
    public static boolean stillThere(ServerLevel level, GolemJob job)
    {
        if (job.entity != null) {
            Entity entity = level.getEntity(job.entity);
            if (entity == null || !entity.isAlive()) return false;
            return switch (job.kind) {
                case COLLECT -> entity instanceof ItemEntity;
                case SHEAR -> shearable(entity);
                case MILK -> milkable(level, entity);
                case REPAIR -> entity instanceof WorkGolem golem && golem.getHealth() < golem.getMaxHealth();
                case GUARD -> {
                    WorkRune guarding = WorkRunes.at(level, job.rune.space(), job.rune.side());
                    yield guarding != null && guardTarget(guarding, entity);
                }
                case BREED -> breedable(entity);
                case HUNT -> {
                    WorkRune hunting = WorkRunes.at(level, job.rune.space(), job.rune.side());
                    yield hunting != null && huntKind(entity) && area(hunting).contains(entity.position());
                }
                default -> true;
            };
        }
        if (!level.isLoaded(job.target)) return false;
        WorkRune rune = WorkRunes.at(level, job.rune.space(), job.rune.side());
        return switch (job.kind) {
            case HARVEST -> harvestable(level.getBlockState(job.target));
            case PLANT -> plantable(level, job.target) || saplingSpot(level, job.target);
            case GROW -> growable(level, job.target);
            case CARRY -> rune != null && somethingToCarry(level, rune);
            case FISH -> fishable(level, job.target);
            case MINE -> rune != null && hasCard(rune) && mineable(level, rune, job.target);
            case WOODCUT -> treeBase(level, job.target);
            case LIGHT -> darkSpot(level, job.target);
            case COMPOST_FILL, COMPOST_EMPTY -> compostWork(level, job.target, job.kind);
            case BUILD -> rune != null && hasCard(rune) && buildSpot(level, rune, job.target);
            case USE -> rune != null && useTarget(level, rune, job.target);
            case SMELT_EMPTY, SMELT_FILL, SMELT_FUEL -> rune != null && smeltWork(level, rune, job.kind,
                    job.claimedBy != null && level.getEntity(job.claimedBy) instanceof WorkGolem golem ? golem : null);
            default -> false;
        };
    }

    // ---- the golems' side ----

    // The nearest job a golem may take (from a rune it's near), now taken by it; null if there's none
    public static @Nullable GolemJob claim(ServerLevel level, WorkGolem golem)
    {
        golem.pruneLinks(level);
        // Jobs found no longer there are dropped and the next nearest tried (a few times at most in one go)
        for (int tries = 0; tries < 8; tries++) {
            GolemJob best = nearest(level, golem);
            if (best == null) return null;
            if (!stillThere(level, best)) {
                finish(level, best);
                continue;
            }
            best.claimedBy = golem.getUUID();
            best.claimedAt = level.getGameTime();
            return best;
        }
        return null;
    }

    // The job a golem would take: from the highest-priority rune it may work (on, its redstone setting met, not already
    // worked by its limit of golems), the nearest its tool suits, else the nearest of all
    private static @Nullable GolemJob nearest(ServerLevel level, WorkGolem golem)
    {
        Board board = board(level);
        BlockPos at = golem.blockPosition();
        Map<RuneRef, List<ItemStack>> linkTools = new HashMap<>();
        GolemJob best = null;
        int bestPriority = Integer.MIN_VALUE;
        boolean bestSuits = false;
        double bestDistance = Double.MAX_VALUE;
        for (WorkRune rune : WorkRunes.loaded(level)) {
            if (!takesOrdersFrom(golem, rune) || !rune.active(level) || rune.priority() < bestPriority) continue;
            Map<Object, GolemJob> jobs = board.jobs.get(RuneRef.of(rune));
            if (jobs == null || atLimit(jobs, rune, golem)) continue;
            for (GolemJob job : jobs.values()) {
                // Taken, or its own mending (a golem can't mend itself)
                if (job.claimedBy != null || golem.getUUID().equals(job.entity)) continue;
                // A Ball and Chain: nothing past its radius
                if (!golem.mayReach(job.target)) continue;
                double distance = job.target.distSqr(at);
                boolean suits = golem.suits(job.kind, job.target);
                boolean better = rune.priority() > bestPriority
                        || (rune.priority() == bestPriority && (suits && !bestSuits || (suits == bestSuits && distance < bestDistance)));
                if (!better || !toolReady(level, golem, rune, job, linkTools)) continue;
                best = job;
                bestPriority = rune.priority();
                bestSuits = suits;
                bestDistance = distance;
            }
        }
        return best;
    }

    // Whether the rune is worked by as many golems as it allows (not counting this one)
    private static boolean atLimit(Map<Object, GolemJob> jobs, WorkRune rune, WorkGolem golem)
    {
        if (rune.maxGolems() <= 0) return false;
        Set<UUID> working = new HashSet<>();
        for (GolemJob job : jobs.values()) if (job.claimedBy != null && !job.claimedBy.equals(golem.getUUID())) working.add(job.claimedBy);
        return working.size() >= rune.maxGolems();
    }

    public static void release(Level level, GolemJob job)
    {
        job.claimedBy = null;
    }

    public static void finish(Level level, GolemJob job)
    {
        Map<Object, GolemJob> jobs = board(level).jobs.get(job.rune);
        if (jobs != null) jobs.remove(job.key());
    }

    // How many jobs are open (unclaimed) for this golem where it stands: for its status message
    public static int openFor(ServerLevel level, WorkGolem golem)
    {
        int open = 0;
        Board board = board(level);
        for (WorkRune rune : WorkRunes.loaded(level)) {
            if (!takesOrdersFrom(golem, rune) || !rune.active(level)) continue;
            Map<Object, GolemJob> jobs = board.jobs.get(RuneRef.of(rune));
            if (jobs != null) for (GolemJob job : jobs.values()) if (job.claimedBy == null) open++;
        }
        return open;
    }

    // Whether a golem takes this rune's orders: a golem linked to runes (Golem Wand) only from those, wherever they are;
    // else from runes near it (WorkRune.recruits; a dyed Wool Golem only from runes of its colour)
    public static boolean takesOrdersFrom(WorkGolem golem, WorkRune rune)
    {
        if (!golem.linkedRunes().isEmpty()) return golem.linkedRunes().contains(RuneRef.of(rune));
        return rune.recruits(golem.blockPosition()) && golem.answers(rune);
    }

    // ---- posting (once a second) ----

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event)
    {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 7) return;
        Board board = board(level);
        Set<RuneRef> present = new HashSet<>();
        // The golems that could take orders now (working): runes none of them would take from aren't looked over
        List<? extends WorkGolem> golems = level.getEntities(Golems.WORK_GOLEM.get(), golem -> golem.isAlive() && golem.mode() == WorkGolem.Mode.WORK);
        for (WorkRune rune : WorkRunes.loaded(level)) {
            RuneRef ref = RuneRef.of(rune);
            present.add(ref);
            Map<Object, GolemJob> jobs = board.jobs.computeIfAbsent(ref, key -> new HashMap<>());
            // Off (or its redstone setting not met), or no golem would take its orders: not looked over
            if (!rune.active(level) || !served(golems, rune)) {
                jobs.values().removeIf(job -> job.claimedBy == null);
                continue;
            }
            switch (rune.type()) {
                case HARVEST -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.HARVEST);
                case PLANT -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.PLANT);
                case GROW -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.GROW);
                case CARRY -> postCarry(level, rune, ref, jobs);
                case FISH -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.FISH);
                case MINE -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.MINE);
                case WOODCUT -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.WOODCUT);
                case LIGHT -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.LIGHT);
                case BUILD -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.BUILD);
                case USE -> scanBlocks(level, board, rune, ref, jobs, GolemJob.Kind.USE);
                case COMPOST -> scanCompost(level, board, rune, ref, jobs);
                case SMELT -> postSmelt(level, rune, ref, jobs);
                case COLLECT, TEND, REPAIR, GUARD, BREED, HUNT -> scanEntities(level, rune, ref, jobs);
            }
        }
        // Runes taken away (or unloaded): their jobs go
        board.jobs.keySet().removeIf(ref -> !present.contains(ref));
        board.cursors.keySet().removeIf(ref -> !present.contains(ref));
        // Claims held too long, or by golems that are gone, go back on the board
        long now = level.getGameTime();
        for (Map<Object, GolemJob> jobs : board.jobs.values()) {
            for (GolemJob job : jobs.values()) {
                if (job.claimedBy == null) continue;
                Entity golem = level.getEntity(job.claimedBy);
                if (now - job.claimedAt > CLAIM_TICKS || !(golem instanceof WorkGolem) || !golem.isAlive()) job.claimedBy = null;
            }
        }
        // Long-ago milkings forgotten, and blocks done resting
        if (level.getGameTime() % 1200 == 7) MILKED.values().removeIf(time -> now - time > MILK_COOLDOWN);
        board.resting.values().removeIf(until -> now >= until);
    }

    // Whether any of these golems would take this rune's orders
    private static boolean served(List<? extends WorkGolem> golems, WorkRune rune)
    {
        for (WorkGolem golem : golems) if (takesOrdersFrom(golem, rune)) return true;
        return false;
    }

    // A world closing: its jobs and milkings are forgotten (the next world starts afresh)
    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        BOARDS.clear();
        MILKED.clear();
    }

    // A slice of the rune's area: jobs posted for what's there to do, and jobs dropped for what no longer is
    private static void scanBlocks(ServerLevel level, Board board, WorkRune rune, RuneRef ref, Map<Object, GolemJob> jobs, GolemJob.Kind kind)
    {
        // Planting and fertilising only while there's something to do it with; mining only with an area card
        if ((kind.needsSupply() && !hasSupply(level, rune, kind)) || ((kind == GolemJob.Kind.MINE || kind == GolemJob.Kind.BUILD) && !hasCard(rune))
                || (kind == GolemJob.Kind.USE && (heldByRedstone(level, rune) || (usesSupply(rune) && !hasSupply(level, rune, kind))))) {
            jobs.values().removeIf(job -> job.claimedBy == null);
            return;
        }
        // Planting: crops while there are seeds, saplings while there are saplings
        boolean crops = kind == GolemJob.Kind.PLANT && hasSupplyMatching(level, rune, stack -> stack.getItem() instanceof BlockItem item
                && cropSeed(item.getBlock().defaultBlockState()) && allows(rune, stack));
        boolean saplings = kind == GolemJob.Kind.PLANT && hasSupplyMatching(level, rune, stack -> stack.getItem() instanceof BlockItem item
                && item.getBlock().defaultBlockState().is(BlockTags.SAPLINGS) && allows(rune, stack));
        // Building: the blocks its linked inventories hold (looked at once, not for every space)
        List<ItemStack> blocks = kind == GolemJob.Kind.BUILD ? linkedStacks(level, rune, stack -> allows(rune, stack) && blockFor(stack, level, null)) : List.of();
        BoundingBox area = rune.workArea();
        int sizeX = area.getXSpan(), sizeY = area.getYSpan(), sizeZ = area.getZSpan();
        int total = sizeX * sizeY * sizeZ;
        int cursor = board.cursors.getOrDefault(ref, 0);
        if (cursor >= total) cursor = 0;
        int end = Math.min(total, cursor + SCAN_PER_SECOND);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = cursor; i < end; i++) {
            pos.set(area.minX() + i % sizeX, area.minY() + i / (sizeX * sizeZ), area.minZ() + (i / sizeX) % sizeZ);
            if (!level.isLoaded(pos)) continue;
            boolean work = switch (kind) {
                case HARVEST -> harvestable(level.getBlockState(pos));
                case PLANT -> (crops && plantable(level, pos)) || (saplings && saplingSpot(level, pos));
                case FISH -> fishable(level, pos);
                case MINE -> mineable(level, rune, pos);
                case WOODCUT -> treeBase(level, pos);
                case LIGHT -> darkSpot(level, pos);
                case BUILD -> buildSpot(level, rune, pos) && blocks.stream().anyMatch(stack -> blockFor(stack, level, pos));
                case USE -> useTarget(level, rune, pos);
                default -> growable(level, pos);
            };
            // Fishing: only so many spots at once
            if (work && kind == GolemJob.Kind.FISH && !jobs.containsKey(pos) && jobs.size() >= com.mowmaster.dust.DustConfig.GOLEM_FISH_SPOTS.get()) continue;
            // Lighting: a few at a time, so each new light counts before the next is placed
            if (work && kind == GolemJob.Kind.LIGHT && !jobs.containsKey(pos) && jobs.size() >= RuneType.LIGHT_SPOTS) continue;
            if (work) jobs.computeIfAbsent(pos.immutable(), target -> new GolemJob(ref, kind, (BlockPos) target, null));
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

    // One Carry job while its inventory holds something to carry
    private static void postCarry(ServerLevel level, WorkRune rune, RuneRef ref, Map<Object, GolemJob> jobs)
    {
        BlockPos source = rune.attached();
        if (somethingToCarry(level, rune)) jobs.computeIfAbsent(source, target -> new GolemJob(ref, GolemJob.Kind.CARRY, source, null));
        else jobs.values().removeIf(job -> job.claimedBy == null);
    }

    // A Compost rune's jobs: a slice of its area at a time, as block scans go, for composters to fill or empty
    private static void scanCompost(ServerLevel level, Board board, WorkRune rune, RuneRef ref, Map<Object, GolemJob> jobs)
    {
        boolean supply = hasSupply(level, rune, GolemJob.Kind.COMPOST_FILL);
        BoundingBox area = rune.workArea();
        int sizeX = area.getXSpan(), sizeY = area.getYSpan(), sizeZ = area.getZSpan();
        int total = sizeX * sizeY * sizeZ;
        int cursor = board.cursors.getOrDefault(ref, 0);
        if (cursor >= total) cursor = 0;
        int end = Math.min(total, cursor + SCAN_PER_SECOND);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = cursor; i < end; i++) {
            pos.set(area.minX() + i % sizeX, area.minY() + i / (sizeX * sizeZ), area.minZ() + (i / sizeX) % sizeZ);
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(Blocks.COMPOSTER)) continue;
            BlockPos at = pos.immutable();
            for (GolemJob.Kind kind : new GolemJob.Kind[] {GolemJob.Kind.COMPOST_FILL, GolemJob.Kind.COMPOST_EMPTY}) {
                Object key = GolemJob.key(kind, at);
                if (compostWork(level, at, kind) && (kind == GolemJob.Kind.COMPOST_EMPTY || supply)) jobs.computeIfAbsent(key, k -> new GolemJob(ref, kind, at, null));
                else {
                    GolemJob job = jobs.get(key);
                    if (job != null && job.claimedBy == null) jobs.remove(key);
                }
            }
        }
        board.cursors.put(ref, end);
        jobs.values().removeIf(job -> job.claimedBy == null && !area.isInside(job.target));
    }

    // One of each stack its linked inventories hold that the test accepts
    private static List<ItemStack> linkedStacks(ServerLevel level, WorkRune rune, java.util.function.Predicate<ItemStack> test)
    {
        List<ItemStack> found = new java.util.ArrayList<>();
        for (BlockPos link : rune.links()) {
            ResourceHandler<ItemResource> handler = handler(level, link);
            if (handler == null) continue;
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource resource = handler.getResource(slot);
                if (resource.isEmpty()) continue;
                ItemStack one = resource.toStack(1);
                if (test.test(one)) found.add(one);
            }
        }
        return found;
    }

    // Whether a linked inventory holds something the test accepts
    private static boolean hasSupplyMatching(ServerLevel level, WorkRune rune, java.util.function.Predicate<ItemStack> test)
    {
        for (BlockPos link : rune.links()) {
            ResourceHandler<ItemResource> handler = handler(level, link);
            if (handler == null) continue;
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource resource = handler.getResource(slot);
                if (!resource.isEmpty() && test.test(resource.toStack(1))) return true;
            }
        }
        return false;
    }

    // A Smelt rune's jobs: what its furnace needs doing
    private static void postSmelt(ServerLevel level, WorkRune rune, RuneRef ref, Map<Object, GolemJob> jobs)
    {
        BlockPos at = rune.attached();
        for (GolemJob.Kind kind : new GolemJob.Kind[] {GolemJob.Kind.SMELT_EMPTY, GolemJob.Kind.SMELT_FILL, GolemJob.Kind.SMELT_FUEL}) {
            Object key = GolemJob.key(kind, at);
            if (smeltWork(level, rune, kind, null)) jobs.computeIfAbsent(key, k -> new GolemJob(ref, kind, at, null));
            else {
                GolemJob job = jobs.get(key);
                if (job != null && job.claimedBy == null) jobs.remove(key);
            }
        }
    }

    // Whether its furnace needs this done: emptying (something done), filling (input empty, something to smelt linked),
    // fuelling (fuel empty, something in it or coming, fuel linked). doing: the golem on its way to do it, if one is: what it's
    // carrying counts as well as what's linked (it may have fetched the last of it)
    static boolean smeltWork(ServerLevel level, WorkRune rune, GolemJob.Kind kind, @Nullable WorkGolem doing)
    {
        var foundry = foundry(level, rune.attached());
        if (foundry != null) return kind == GolemJob.Kind.SMELT_FILL && foundry.hasRoom() && smeltSupply(level, rune, kind, doing);
        var furnace = furnace(level, rune.attached());
        if (furnace == null) return false;
        return switch (kind) {
            case SMELT_EMPTY -> !furnace.getItem(2).isEmpty();
            case SMELT_FILL -> furnace.getItem(0).isEmpty() && smeltSupply(level, rune, kind, doing);
            case SMELT_FUEL -> furnace.getItem(1).isEmpty() && (!furnace.getItem(0).isEmpty() || supplyAt(level, rune, GolemJob.Kind.SMELT_FILL, rune.attached()) != null)
                    && smeltSupply(level, rune, kind, doing);
            default -> false;
        };
    }

    // Whether there's something for a furnace's input or fuel: in a linked inventory, or already carried by the golem doing it
    private static boolean smeltSupply(ServerLevel level, WorkRune rune, GolemJob.Kind kind, @Nullable WorkGolem doing)
    {
        if (doing != null) {
            for (ItemStack stack : doing.inventory().getItems()) {
                if (!stack.isEmpty() && supplyFor(kind, rune, stack, level, rune.attached())) return true;
            }
        }
        return supplyAt(level, rune, kind, rune.attached()) != null;
    }

    // Dropped items (Collect), sheep, cows and goats (Tend), hurt golems (Repair), monsters (Guard) or animals (Breed) in
    // its area
    private static void scanEntities(ServerLevel level, WorkRune rune, RuneRef ref, Map<Object, GolemJob> jobs)
    {
        BoundingBox box = rune.workArea();
        AABB area = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
        Set<Object> seen = new HashSet<>();
        if (rune.type() == RuneType.COLLECT) {
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area, item -> item.isAlive() && allows(rune, item.getItem()))) {
                seen.add(item.getUUID());
                jobs.computeIfAbsent(item.getUUID(), key -> new GolemJob(ref, GolemJob.Kind.COLLECT, item.blockPosition(), item.getUUID())).target = item.blockPosition();
            }
        } else if (rune.type() == RuneType.GUARD) {
            for (LivingEntity monster : level.getEntitiesOfClass(LivingEntity.class, area, entity -> guardTarget(rune, entity))) {
                seen.add(monster.getUUID());
                jobs.computeIfAbsent(monster.getUUID(), key -> new GolemJob(ref, GolemJob.Kind.GUARD, monster.blockPosition(), monster.getUUID())).target = monster.blockPosition();
            }
        } else if (rune.type() == RuneType.BREED) {
            List<Animal> animals = level.getEntitiesOfClass(Animal.class, area, Animal::isAlive);
            for (Animal animal : animals) {
                if (!breedable(animal)) continue;
                int kind = 0, ready = 0;
                for (Animal other : animals) {
                    if (other.getType() != animal.getType()) continue;
                    kind++;
                    if (breedable(other)) ready++;
                }
                if (ready < 2 || kind >= com.mowmaster.dust.DustConfig.GOLEM_BREED_LIMIT.get() || supplyAt(level, rune, GolemJob.Kind.BREED, animal.blockPosition()) == null) continue;
                seen.add(animal.getUUID());
                jobs.computeIfAbsent(animal.getUUID(), key -> new GolemJob(ref, GolemJob.Kind.BREED, animal.blockPosition(), animal.getUUID())).target = animal.blockPosition();
            }
        } else if (rune.type() == RuneType.HUNT) {
            // Every fish; grown animals past golems.hunt_keep of a kind
            Map<net.minecraft.world.entity.EntityType<?>, Integer> kept = new HashMap<>();
            Map<net.minecraft.world.entity.EntityType<?>, Integer> counts = new HashMap<>();
            List<LivingEntity> creatures = level.getEntitiesOfClass(LivingEntity.class, area, GolemJobs::huntKind);
            for (LivingEntity creature : creatures) counts.merge(creature.getType(), 1, Integer::sum);
            for (LivingEntity creature : creatures) {
                boolean fish = creature instanceof net.minecraft.world.entity.animal.fish.AbstractFish;
                if (!fish) {
                    int spare = counts.get(creature.getType()) - com.mowmaster.dust.DustConfig.GOLEM_HUNT_KEEP.get();
                    int taken = kept.merge(creature.getType(), 1, Integer::sum);
                    if (taken > spare) continue;
                }
                seen.add(creature.getUUID());
                jobs.computeIfAbsent(creature.getUUID(), key -> new GolemJob(ref, GolemJob.Kind.HUNT, creature.blockPosition(), creature.getUUID())).target = creature.blockPosition();
            }
        } else if (rune.type() == RuneType.REPAIR) {
            if (canRepair(level, rune)) {
                for (WorkGolem hurt : level.getEntitiesOfClass(WorkGolem.class, area, golem -> golem.isAlive() && golem.getHealth() < golem.getMaxHealth())) {
                    seen.add(hurt.getUUID());
                    jobs.computeIfAbsent(hurt.getUUID(), key -> new GolemJob(ref, GolemJob.Kind.REPAIR, hurt.blockPosition(), hurt.getUUID())).target = hurt.blockPosition();
                }
            }
        } else {
            boolean buckets = hasSupply(level, rune, GolemJob.Kind.MILK);
            for (LivingEntity animal : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                GolemJob.Kind kind = shearable(animal) ? GolemJob.Kind.SHEAR : buckets && milkable(level, animal) ? GolemJob.Kind.MILK : null;
                if (kind == null) continue;
                seen.add(animal.getUUID());
                jobs.computeIfAbsent(animal.getUUID(), key -> new GolemJob(ref, kind, animal.blockPosition(), animal.getUUID())).target = animal.blockPosition();
            }
        }
        jobs.entrySet().removeIf(entry -> entry.getValue().claimedBy == null && !seen.contains(entry.getKey()));
    }
}
