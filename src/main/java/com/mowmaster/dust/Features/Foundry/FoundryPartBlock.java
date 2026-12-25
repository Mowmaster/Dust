package com.mowmaster.dust.Features.Foundry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

// One of the 35 blocks round a living Elemental Foundry's heart (FoundryCellBlock). PART: which cell of it (FoundryLayout).
// It has no block entity: it works out where the heart is from its cell and its facing.
public class FoundryPartBlock extends FoundryCellBlock
{
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, FoundryLayout.CELLS - 1);

    public FoundryPartBlock(Properties properties)
    {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        super.createBlockStateDefinition(builder);
        builder.add(PART);
    }

    @Override
    public int cell(BlockState state)
    {
        return state.getValue(PART);
    }
}
