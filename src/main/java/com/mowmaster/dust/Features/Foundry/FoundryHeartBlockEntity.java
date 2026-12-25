package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.mowlib.blockentity.CBSyncedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

// A Foundry Heart waiting for its foundry: whether it's showing the plan (drawn by Client/FoundryHeartRenderer)
public class FoundryHeartBlockEntity extends CBSyncedBlockEntity
{
    private boolean plan;

    public FoundryHeartBlockEntity(BlockPos pos, BlockState state)
    {
        super(DustBlockEntityRegistry.FOUNDRY_HEART.get(), pos, state);
    }

    public boolean isShowingPlan()
    {
        return plan;
    }

    public void setShowingPlan(boolean show)
    {
        if (plan == show) return;
        plan = show;
        sync();
    }

    @Override
    protected void saveAdditional(ValueOutput output)
    {
        super.saveAdditional(output);
        output.putBoolean("plan", plan);
    }

    @Override
    protected void loadAdditional(ValueInput input)
    {
        super.loadAdditional(input);
        plan = input.getBooleanOr("plan", false);
    }
}
