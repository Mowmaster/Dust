package com.mowmaster.dust.Features.Facades.Client;

import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.Features.Facades.FacadeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.model.data.ModelData;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

// How a facade is drawn (FacadeBlock): with the model of the block it looks like, as that block would be drawn standing there
// (its own random variant for the spot, connected textures, every layer of it), and the tube inside if the look is clear
// enough to see it (glass). Without a look, or with one that has nothing to draw (drawn by a block entity), as itself: a
// plain panel (blank). Colours that depend on the biome come through FacadeTint.
// Glass doesn't draw its sides against more glass: a facade that looks like it leaves the same ones out (hiddenSides), against
// the real thing or another facade.
// What it looks like comes from the block entity as model data (FacadeBlockEntity.getModelData), which is safe to read from
// the threads that build chunks.
public class FacadeModel implements DynamicBlockStateModel
{
    private final BlockStateModel blank;

    private FacadeModel(BlockStateModel blank)
    {
        this.blank = blank;
    }

    // Once all models are made, the facade's own (its blockstate file's) are wrapped in this. (DustClient)
    public static void wrap(ModelEvent.ModifyBakingResult event)
    {
        Map<BlockState, BlockStateModel> models = event.getBakingResult().blockStateModels();
        for (BlockState state : DustBlockRegistry.FACADE.get().getStateDefinition().getPossibleStates()) {
            models.computeIfPresent(state, (key, model) -> new FacadeModel(model));
        }
    }

    private static BlockStateModel model(BlockState state)
    {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts)
    {
        ModelData data = level.getModelData(pos);
        BlockState look = data.get(FacadeBlockEntity.LOOK);
        int before = parts.size();
        if (look != null) {
            int hidden = look.isSolidRender() ? 0 : hiddenSides(level, pos, look);
            if (hidden == 0) model(look).collectParts(level, pos, look, random, parts);
            else {
                List<BlockStateModelPart> whole = new java.util.ArrayList<>();
                model(look).collectParts(level, pos, look, random, whole);
                for (BlockStateModelPart part : whole) parts.add(new WithoutSides(part, hidden));
            }
        }
        if (!draws(parts.subList(before, parts.size()))) {
            blank.collectParts(level, pos, state, random, parts);
            return;
        }
        BlockState tube = data.get(FacadeBlockEntity.TUBE);
        if (tube != null) model(tube).collectParts(level, pos, tube, random, parts);
    }

    // The sides this look wouldn't draw, for what's next to them (a bit for each: 1 << the direction's number). A facade next to
    // it counts as what it looks like.
    private static int hiddenSides(BlockAndTintGetter level, BlockPos pos, BlockState look)
    {
        int hidden = 0;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            BlockState neighbor = level.getBlockState(next);
            if (neighbor.is(DustBlockRegistry.FACADE.get())) {
                BlockState its = level.getModelData(next).get(FacadeBlockEntity.LOOK);
                if (its != null) neighbor = its;
            }
            if (look.skipRendering(neighbor, side)) hidden |= 1 << side.ordinal();
        }
        return hidden;
    }

    // A model part without the faces on some of its sides (hidden: a bit for each)
    private record WithoutSides(BlockStateModelPart part, int hidden) implements BlockStateModelPart
    {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction side)
        {
            return side != null && (hidden & 1 << side.ordinal()) != 0 ? List.of() : part.getQuads(side);
        }

        @Override
        public boolean useAmbientOcclusion()
        {
            return part.useAmbientOcclusion();
        }

        @Override
        public net.minecraft.util.TriState ambientOcclusion()
        {
            return part.ambientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial()
        {
            return part.particleMaterial();
        }

        @Override
        public int materialFlags()
        {
            return part.materialFlags();
        }
    }

    // Whether there's anything at all in these
    private static boolean draws(List<BlockStateModelPart> parts)
    {
        for (BlockStateModelPart part : parts) {
            if (!part.getQuads(null).isEmpty()) return true;
            for (Direction side : Direction.values()) if (!part.getQuads(side).isEmpty()) return true;
        }
        return false;
    }

    private @Nullable BlockState look(BlockAndTintGetter level, BlockPos pos)
    {
        return level.getModelData(pos).get(FacadeBlockEntity.LOOK);
    }

    // The bits that fly off as it's broken, and dust under feet
    @Override
    public Material.Baked particleMaterial()
    {
        return blank.particleMaterial();
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state)
    {
        BlockState look = look(level, pos);
        return look == null ? blank.particleMaterial(level, pos, state) : model(look).particleMaterial(level, pos, look);
    }

    @Override
    public int materialFlags()
    {
        return blank.materialFlags();
    }

    @Override
    public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state)
    {
        BlockState look = look(level, pos);
        if (look == null) return blank.materialFlags(level, pos, state);
        BlockState tube = level.getModelData(pos).get(FacadeBlockEntity.TUBE);
        return model(look).materialFlags(level, pos, look) | (tube == null ? 0 : model(tube).materialFlags(level, pos, tube));
    }

    // What tells two facades' shapes apart, for whatever keeps built shapes to use again
    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random)
    {
        BlockState look = look(level, pos);
        if (look == null) return blank.createGeometryKey(level, pos, state, random);
        Object inner = model(look).createGeometryKey(level, pos, look, random);
        return inner == null ? null : new Key(inner, look.isSolidRender() ? 0 : hiddenSides(level, pos, look), level.getModelData(pos).get(FacadeBlockEntity.TUBE));
    }

    private record Key(Object look, int hidden, @Nullable BlockState tube) {}
}
