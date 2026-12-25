package com.mowmaster.dust.Features.Facades.Client;

import com.mowmaster.dust.Features.Facades.FacadeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.stream.IntStream;

// A facade's colours (FacadeBlock): each tint index passes on to the same one of the block it looks like, there: grass and
// leaves in the colours of the biome. Registered for more indexes than any block uses (DustClient). 0xAARRGGBB.
public class FacadeTint implements BlockTintSource
{
    private static final int INDEXES = 8;

    private final int index;

    private FacadeTint(int index)
    {
        this.index = index;
    }

    public static List<BlockTintSource> all()
    {
        return IntStream.range(0, INDEXES).<BlockTintSource>mapToObj(FacadeTint::new).toList();
    }

    private @Nullable BlockTintSource source(@Nullable BlockState look)
    {
        return look == null ? null : Minecraft.getInstance().getBlockColors().getTintSource(look, index);
    }

    @Override
    public int color(BlockState state)
    {
        return 0xFFFFFFFF;
    }

    @Override
    public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos)
    {
        BlockState look = level.getModelData(pos).get(FacadeBlockEntity.LOOK);
        BlockTintSource source = source(look);
        return source == null ? 0xFFFFFFFF : source.colorInWorld(look, level, pos);
    }

    @Override
    public int colorAsTerrainParticle(BlockState state, BlockAndTintGetter level, BlockPos pos)
    {
        BlockState look = level.getModelData(pos).get(FacadeBlockEntity.LOOK);
        BlockTintSource source = source(look);
        return source == null ? 0xFFFFFFFF : source.colorAsTerrainParticle(look, level, pos);
    }
}
