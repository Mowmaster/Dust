package com.mowmaster.dust.Features.DustStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// The Element Vat (models/block/element_vat.json: a glass decorated pot): a Dust Jar that holds 100,000 dust, with all a
// jar's clicks, its label, its comparator signal and its tubes. It can't be picked up or mined while it holds any dust
// (ElementVatBlockEntity.canPickUp).
public class ElementVatBlock extends DustJarBlock
{
    // The pot's body, its neck and its rim (which stand up out of its block, as a decorated pot's do)
    private static final VoxelShape SHAPE = Shapes.or(Block.box(1, 0, 1, 15, 16, 15), Block.box(5, 16, 5, 11, 17, 11), Block.box(4, 17, 4, 12, 20, 12));

    public ElementVatBlock(Properties properties)
    {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new ElementVatBlockEntity(pos, state);
    }

    // Its glass is a pixel in from its sides
    @Override
    public double attachInset(BlockState state, Direction side)
    {
        return side.getAxis().isHorizontal() ? 1 : 0;
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos)
    {
        if (level.getBlockEntity(pos) instanceof DustJarBlockEntity vat && vat.amount() > 0) return 0;
        return super.getDestroyProgress(state, player, level, pos);
    }
}
