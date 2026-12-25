package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

// The heart of a living Elemental Foundry, in the middle of its second layer: the block with its block entity, which does
// the work (FoundryBlockEntity) and draws the parts that move (Client/FoundryRenderer).
public class FoundryBlock extends FoundryCellBlock implements EntityBlock
{
    public FoundryBlock(Properties properties)
    {
        super(properties);
    }

    @Override
    public int cell(BlockState state)
    {
        return FoundryLayout.HEART;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new FoundryBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type)
    {
        if (type != DustBlockEntityRegistry.ELEMENTAL_FOUNDRY.get()) return null;
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (!(blockEntity instanceof FoundryBlockEntity foundry)) return;
            if (tickLevel instanceof ServerLevel server) foundry.serverTick(server);
            else foundry.clientTick(tickLevel);
        };
    }

    // Something for the clients to see and hear (Level.blockEvent: sent to the players near it)
    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int event, int value)
    {
        return level.getBlockEntity(pos) instanceof FoundryBlockEntity foundry && foundry.triggerEvent(event, value);
    }
}
