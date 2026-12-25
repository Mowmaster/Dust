package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.DustDataGen.DustTags;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// What an Elemental Foundry is built from, cell by cell (FoundryLayout), round a Foundry Heart (its front the way the heart
// faces). From the bottom up, front row last:
//     bricks bricks bricks    metal  bricks  metal     metal  bricks metal     bricks bricks bricks
//     bricks bricks bricks    piston HEART   piston    piston bricks piston    bricks hopper bricks
//     bricks MOUTH  bricks    metal  WINDOW  metal     metal  bricks metal     bricks bricks bricks
// Each kind takes anything in its block tag, so packs can allow more: any bricks, iron or copper (or gold) blocks, either
// piston, a blast furnace for the mouth, any glass for the window, a hopper for the top.
public final class FoundryPattern
{
    // A kind of block it's built from: its tag, and the block shown for it (the preview, the guide)
    public enum Kind
    {
        BRICKS(DustTags.Blocks.FOUNDRY_BRICKS, () -> Blocks.POLISHED_BLACKSTONE_BRICKS),
        METAL(DustTags.Blocks.FOUNDRY_METAL, () -> Blocks.IRON_BLOCK),
        BELLOWS(DustTags.Blocks.FOUNDRY_BELLOWS, () -> Blocks.PISTON),
        MOUTH(DustTags.Blocks.FOUNDRY_MOUTH, () -> Blocks.BLAST_FURNACE),
        WINDOW(DustTags.Blocks.FOUNDRY_WINDOW, () -> Blocks.GLASS),
        HOPPER(DustTags.Blocks.FOUNDRY_HOPPER, () -> Blocks.HOPPER),
        HEART(null, () -> DustBlockRegistry.FOUNDRY_HEART.get());

        private final @Nullable TagKey<Block> tag;
        private final Supplier<Block> example;

        Kind(@Nullable TagKey<Block> tag, Supplier<Block> example)
        {
            this.tag = tag;
            this.example = example;
        }

        public boolean matches(BlockState state)
        {
            return tag == null ? state.is(example.get()) : state.is(tag);
        }

        public Block example()
        {
            return example.get();
        }
    }

    private FoundryPattern() {}

    // What goes in a cell
    public static Kind kind(int cell)
    {
        if (cell == FoundryLayout.HEART) return Kind.HEART;
        if (cell == FoundryLayout.MOUTH) return Kind.MOUTH;
        if (cell == FoundryLayout.WINDOW) return Kind.WINDOW;
        if (cell == FoundryLayout.HOPPER) return Kind.HOPPER;
        int x = FoundryLayout.x(cell), y = FoundryLayout.y(cell), z = FoundryLayout.z(cell);
        if (y == 1 || y == 2) {
            if (x != 1 && z != 1) return Kind.METAL;
            if (x != 1) return Kind.BELLOWS;
        }
        return Kind.BRICKS;
    }

    // The block shown for a cell, turned as it would be put there: pistons pushing in on the heart, the mouth facing out
    public static BlockState example(int cell, Direction facing)
    {
        BlockState state = kind(cell).example().defaultBlockState();
        Direction side = facing.getClockWise();
        if (kind(cell) == Kind.BELLOWS) return state.setValue(BlockStateProperties.FACING, FoundryLayout.x(cell) == 0 ? side : side.getOpposite());
        if (kind(cell) == Kind.MOUTH || kind(cell) == Kind.HEART) return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        return state;
    }

    // The cells that don't hold what they should, for a foundry facing this way
    public static List<Integer> wrong(BlockGetter level, BlockPos heart, Direction facing)
    {
        List<Integer> wrong = new ArrayList<>();
        for (int cell = 0; cell < FoundryLayout.CELLS; cell++) {
            if (!kind(cell).matches(level.getBlockState(FoundryLayout.at(heart, facing, cell)))) wrong.add(cell);
        }
        return wrong;
    }

    // Which way a finished one faces (the way its heart does if it can, else whichever way it's been built), or null if it
    // isn't finished
    public static @Nullable Direction finished(BlockGetter level, BlockPos heart)
    {
        BlockState state = level.getBlockState(heart);
        if (!Kind.HEART.matches(state)) return null;
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        for (int turn = 0; turn < 4; turn++) {
            if (wrong(level, heart, facing).isEmpty()) return facing;
            facing = facing.getClockWise();
        }
        return null;
    }
}
