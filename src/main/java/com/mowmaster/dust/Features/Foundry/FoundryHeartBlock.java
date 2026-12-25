package com.mowmaster.dust.Features.Foundry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// The Foundry Heart: what an Elemental Foundry is built round (FoundryPattern), one block up from the ground. Its front is
// toward whoever placed it, and the foundry's front is the same way.
// Right-click it with an empty hand: it shows the plan (FoundryHeartBlockEntity), small copies of the blocks still to go
// where they go, and says how many are in place. The plan goes again with another click, or once the foundry is lit.
public class FoundryHeartBlock extends Block implements EntityBlock
{
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 16, 15);

    public FoundryHeartBlock(Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context)
    {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new FoundryHeartBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit)
    {
        if (!player.getMainHandItem().isEmpty() || !(level.getBlockEntity(pos) instanceof FoundryHeartBlockEntity heart)) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            heart.setShowingPlan(!heart.isShowingPlan());
            if (heart.isShowingPlan()) player.sendOverlayMessage(progress(level, pos, state.getValue(FACING)));
        }
        return InteractionResult.SUCCESS;
    }

    // "12 of 35 blocks in place"
    public static Component progress(BlockGetter level, BlockPos heart, Direction facing)
    {
        int done = FoundryLayout.CELLS - FoundryPattern.wrong(level, heart, facing).size();
        return Component.translatable(done >= FoundryLayout.CELLS ? "dust.foundry.finished" : "dust.foundry.progress", done - 1, FoundryLayout.CELLS - 1);
    }
}
