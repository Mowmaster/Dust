package com.mowmaster.dust.Features.Facades;

import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustStorage.DustNetwork;
import com.mowmaster.dust.Features.DustStorage.DustTubeBlock;
import com.mowmaster.dust.Features.DustStorage.TubeJoin;
import com.mowmaster.mowlib.blockentity.CBSyncedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.model.data.ModelProperty;
import org.jspecify.annotations.Nullable;

// What a facade (FacadeBlock) looks like, and the Glass Dust Tube inside it, if there is one (its whole block state: how it's
// joined on each side, waxed or not).
public class FacadeBlockEntity extends CBSyncedBlockEntity
{
    // What its model is told (Client/FacadeModel): the look, and the tube if the look lets it show (glass)
    public static final ModelProperty<BlockState> LOOK = new ModelProperty<>();
    public static final ModelProperty<BlockState> TUBE = new ModelProperty<>();

    private @Nullable BlockState look;
    private @Nullable BlockState tube;

    public FacadeBlockEntity(BlockPos pos, BlockState state)
    {
        super(DustBlockEntityRegistry.FACADE.get(), pos, state);
    }

    public @Nullable BlockState look() { return look; }
    public @Nullable BlockState tube() { return tube; }

    // ---- the look ----

    public void setLook(@Nullable BlockState state)
    {
        look = state;
        boolean solid = FacadeBlock.hides(look);
        if (level != null && getBlockState().getValue(FacadeBlock.SOLID) != solid) level.setBlock(worldPosition, getBlockState().setValue(FacadeBlock.SOLID, solid), Block.UPDATE_ALL);
        sync();
    }

    // The look and the tube as they'd be with what's round them now (just put down, or given a look)
    void fitIn()
    {
        if (level == null) return;
        if (look != null) {
            BlockState fitted = Block.updateFromNeighbourShapes(look, level, worldPosition);
            if (fitted.is(look.getBlock()) && fitted != look) setLook(fitted);
        }
    }

    // ---- the tube ----

    public void setTube(@Nullable BlockState state)
    {
        // Whether dust shows in it doesn't matter in here
        BlockState next = state == null ? null : state.setValue(DustTubeBlock.FILLED, false);
        if (next == tube) return;
        tube = next;
        sync();
        if (level instanceof ServerLevel server) {
            DustNetwork.changed(server);
            // The tubes and machines round it join on to it, or let go
            getBlockState().updateNeighbourShapes(server, worldPosition, Block.UPDATE_ALL);
            if (tube != null && DustTubeBlock.pulls(tube)) server.scheduleTick(worldPosition, getBlockState().getBlock(), DustTubeBlock.PULL_TICKS);
        }
    }

    // The tube out of it, to stand on its own again
    @Nullable BlockState takeTube()
    {
        BlockState taken = tube;
        tube = null;
        return taken;
    }

    void neighborChanged(LevelReader level, ScheduledTickAccess ticks, Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random)
    {
        if (tube != null) setTube(DustTubeBlock.neighborChanged(tube, level, worldPosition, direction, neighborPos, neighborState));
        if (look == null) return;
        BlockState fitted = look.updateShape(level, ticks, worldPosition, direction, neighborPos, neighborState, random);
        // Only how it joins on: a look never falls off (a torch with nothing to stand on)
        if (fitted != look && fitted.is(look.getBlock())) setLook(fitted);
    }

    // Gone some other way than by a player's hand (an explosion): the tube inside goes with it, and drops
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level == null || tube == null) return;
        Block.popResource(level, pos, new ItemStack(DustBlockRegistry.DUST_TUBE.get()));
        for (Direction side : Direction.values()) {
            if (tube.getValue(DustTubeBlock.CONNECTIONS.get(side)) == TubeJoin.PULL) Block.popResource(level, pos, new ItemStack(Items.REDSTONE));
        }
    }

    // ---- drawing it ----

    @Override
    public ModelData getModelData()
    {
        ModelData.Builder data = ModelData.builder();
        if (look != null) data.with(LOOK, look);
        // A full block that can be seen through shows the tube in it
        if (look != null && tube != null && level != null && !look.isSolidRender() && look.isCollisionShapeFullBlock(level, worldPosition)) data.with(TUBE, tube);
        return data.build();
    }

    // ---- saving, and what clients get ----

    @Override
    protected void saveAdditional(ValueOutput output)
    {
        super.saveAdditional(output);
        if (look != null) output.store("look", BlockState.CODEC, look);
        if (tube != null) output.store("tube", BlockState.CODEC, tube);
    }

    @Override
    protected void loadAdditional(ValueInput input)
    {
        super.loadAdditional(input);
        look = input.read("look", BlockState.CODEC).orElse(null);
        tube = input.read("tube", BlockState.CODEC).orElse(null);
        // On a client: drawn again with its new look
        if (level != null && level.isClientSide()) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    // Put down from an item that had already taken a look (FacadeItem)
    @Override
    protected void applyImplicitComponents(DataComponentGetter components)
    {
        super.applyImplicitComponents(components);
        BlockState given = components.get(DustComponentDataRegistry.FACADE_LOOK.get());
        if (given != null) look = given;
    }

    // Part of a structure that's been turned: the look turns with it
    @Override
    public void applyStructureRotation(Mirror mirror, Rotation rotation)
    {
        super.applyStructureRotation(mirror, rotation);
        if (look != null) look = look.mirror(mirror).rotate(rotation);
    }
}
