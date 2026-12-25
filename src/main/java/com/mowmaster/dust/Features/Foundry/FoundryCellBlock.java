package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.Features.DustStorage.DustNetwork;
import com.mowmaster.dust.Features.DustStorage.DustTubeConnectable;
import com.mowmaster.dust.Features.DustStorage.IDustHolder;
import com.mowmaster.dust.Features.DustStorage.TubeJoin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.List;

// What every cell of a living Elemental Foundry shares: its heart (FoundryBlock, with the block entity) and the 35 blocks
// round it (FoundryPartBlock). Each draws its own slice of the foundry (models/block/foundry/part_<cell>.json), and passes
// everything on to the block entity: clicks, redstone, comparators, dust from tubes under it.
//   dropped or right-clicked in at the top   goes in (FoundryBlockEntity)
//   right-click with an empty hand           what it's doing; sneaking: it spits out what's waiting in it
//   breaking any of it                       the whole foundry goes back to the blocks it was built from: the one broken
//                                            drops what it was, the rest stand there again
// No item: it's made by lighting a finished one (FoundryForming).
public abstract class FoundryCellBlock extends Block implements DustTubeConnectable
{
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    protected FoundryCellBlock(Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    // Which cell this block is (FoundryLayout)
    public abstract int cell(BlockState state);

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING, LIT);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation)
    {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror)
    {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    // The foundry this block is part of, or null if there isn't one (its heart is gone)
    public static @Nullable FoundryBlockEntity foundry(BlockGetter level, BlockPos pos, BlockState state)
    {
        if (!(state.getBlock() instanceof FoundryCellBlock block)) return null;
        BlockPos heart = FoundryLayout.heart(pos, state.getValue(FACING), block.cell(state));
        return level.getBlockEntity(heart) instanceof FoundryBlockEntity foundry ? foundry : null;
    }

    public static @Nullable FoundryBlockEntity foundry(BlockGetter level, BlockPos pos)
    {
        return foundry(level, pos, level.getBlockState(pos));
    }

    // ---- shape ----

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        return FoundryLayout.shape(state.getValue(FACING), cell(state));
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state)
    {
        return FoundryLayout.y(cell(state)) == 3;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type)
    {
        return false;
    }

    // ---- clicks ----

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        // Into the hopper: anything at all, as if it had been dropped in
        FoundryBlockEntity foundry = foundry(level, pos, state);
        if (stack.isEmpty() || foundry == null || !foundry.inHopper(hit.getLocation())) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        int moved = foundry.putIn(stack);
        if (moved <= 0) return InteractionResult.CONSUME;
        stack.consume(moved, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit)
    {
        FoundryBlockEntity foundry = foundry(level, pos, state);
        if (foundry == null || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) {
            if (player.isShiftKeyDown()) foundry.spitOutWaiting(server);
            else player.sendOverlayMessage(foundry.status());
        }
        return InteractionResult.SUCCESS;
    }

    // ---- redstone ----

    // A redstone signal into any of it pauses it
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston)
    {
        super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        if (level.isClientSide()) return;
        FoundryBlockEntity foundry = foundry(level, pos, state);
        if (foundry != null) foundry.powerMayHaveChanged();
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state)
    {
        return true;
    }

    // A comparator reads how full it is of things waiting
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction side)
    {
        FoundryBlockEntity foundry = foundry(level, pos, state);
        return foundry == null ? 0 : foundry.fullness();
    }

    // ---- dust ----

    // Tubes only join it from underneath
    @Override
    public boolean connectsDustTube(BlockState state, Direction side)
    {
        return side == Direction.DOWN && FoundryLayout.y(cell(state)) == 0;
    }

    @Override
    public TubeJoin tubeJoin(BlockState state, Direction side)
    {
        return TubeJoin.TUBE;
    }

    @Override
    public @Nullable IDustHolder dustHolder(BlockGetter level, BlockPos pos, BlockState state)
    {
        return foundry(level, pos, state);
    }

    // ---- coming and going ----

    // A block without a block entity that gives out an item handler has to say when that starts and stops
    // (invalidateCapabilities: hoppers and pipes remember what they found). A cell that has lost its heart (or never had
    // one: /setblock) looks for it in a moment, and goes back to a plain block if it isn't there (tick).
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston)
    {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (oldState.is(this)) return;
        level.invalidateCapabilities(pos);
        DustNetwork.changed(level);
        level.scheduleTick(pos, this, 2);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random)
    {
        if (foundry(level, pos, state) == null) level.setBlock(pos, FoundryPattern.example(cell(state), state.getValue(FACING)), Block.UPDATE_ALL);
    }

    // Any of it broken: the rest goes back to what it was built from. (The heart's own block entity sees to it when it's the
    // heart that goes: FoundryBlockEntity.preRemoveSideEffects.)
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston)
    {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        level.invalidateCapabilities(pos);
        DustNetwork.changed(level);
        FoundryBlockEntity foundry = foundry(level, pos, state);
        if (foundry != null) foundry.comeApart(level, pos);
    }

    // What this cell was before the foundry came to life
    private BlockState builtFrom(BlockGetter level, BlockPos pos, BlockState state)
    {
        FoundryBlockEntity foundry = foundry(level, pos, state);
        return foundry == null ? FoundryPattern.example(cell(state), state.getValue(FACING)) : foundry.builtFrom(cell(state));
    }

    // Broken by a player: from here on it counts as the block it was (what the player needs to harvest it, what drops)
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player)
    {
        BlockState built = level.isClientSide() ? state : builtFrom(level, pos, state);
        super.playerWillDestroy(level, pos, state, player);
        return built;
    }

    // Destroyed any other way (an explosion, a mob): what the block it was drops
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params)
    {
        net.minecraft.world.phys.Vec3 origin = params.getOptionalParameter(LootContextParams.ORIGIN);
        BlockPos pos = origin == null ? null : BlockPos.containing(origin);
        BlockState built = pos == null ? FoundryPattern.example(cell(state), state.getValue(FACING)) : builtFrom(params.getLevel(), pos, state);
        return built.getDrops(params);
    }

    // Picked with the middle mouse button: the block it was
    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData)
    {
        return new ItemStack(builtFrom(level, pos, state).getBlock());
    }
}
