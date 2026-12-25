package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.Features.DustStorage.DustNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Bringing an Elemental Foundry to life: strike any block of a finished one (FoundryPattern) with a Magical Flint and
// Steel (by hand: MagicalFlintAndSteelItem; a dispenser's or a fire spell does too: StationAutomation). Its 36 blocks turn
// into the foundry, which remembers what each was (FoundryBlockEntity.builtFrom). Struck too soon, its heart shows the
// player what's missing.
public final class FoundryForming
{
    // Blocks change with only this: clients are told, but the blocks round them (and a powered piston among them) aren't
    // until they've all changed (settle)
    static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private FoundryForming() {}

    // The Foundry Heart whose foundry this block belongs to, finished or not (the heart itself, or a block that's right for
    // its place round it), or null
    public static @Nullable BlockPos heartNear(BlockGetter level, BlockPos pos)
    {
        // A heart is at most one block to the side of any block of its foundry, two below it or one above. (A finished one
        // comes before a spare heart that happens to stand beside it.)
        BlockPos unfinished = null;
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, -2, -1), pos.offset(1, 1, 1))) {
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof FoundryHeartBlock)) continue;
            BlockPos heart = at.immutable();
            Direction finished = FoundryPattern.finished(level, heart);
            int cell = FoundryLayout.cellAt(heart, finished != null ? finished : state.getValue(FoundryHeartBlock.FACING), pos);
            if (cell < 0 || !FoundryPattern.kind(cell).matches(level.getBlockState(pos))) continue;
            if (finished != null) return heart;
            if (unfinished == null) unfinished = heart;
        }
        return unfinished;
    }

    // Lights the foundry this block is part of. False if there isn't a finished one.
    public static boolean light(ServerLevel level, BlockPos pos)
    {
        BlockPos heart = heartNear(level, pos);
        Direction facing = heart == null ? null : FoundryPattern.finished(level, heart);
        if (facing == null) return false;
        form(level, heart, facing);
        return true;
    }

    // Struck too soon: the heart of the foundry this block is part of shows the player what's missing
    public static void showPlan(ServerLevel level, BlockPos pos, Player player)
    {
        BlockPos heart = heartNear(level, pos);
        if (heart == null || !(level.getBlockEntity(heart) instanceof FoundryHeartBlockEntity waiting)) return;
        waiting.setShowingPlan(true);
        player.sendOverlayMessage(FoundryHeartBlock.progress(level, heart, level.getBlockState(heart).getValue(FoundryHeartBlock.FACING)));
    }

    private static void form(ServerLevel level, BlockPos heart, Direction facing)
    {
        List<BlockState> built = new ArrayList<>(FoundryLayout.CELLS);
        for (int cell = 0; cell < FoundryLayout.CELLS; cell++) built.add(level.getBlockState(FoundryLayout.at(heart, facing, cell)));
        // The heart first, so the rest find it
        level.setBlock(heart, DustBlockRegistry.ELEMENTAL_FOUNDRY.get().defaultBlockState().setValue(FoundryCellBlock.FACING, facing), QUIETLY);
        if (level.getBlockEntity(heart) instanceof FoundryBlockEntity foundry) foundry.setBuiltFrom(built);
        BlockState part = DustBlockRegistry.FOUNDRY_PART.get().defaultBlockState().setValue(FoundryCellBlock.FACING, facing);
        for (int cell = 0; cell < FoundryLayout.CELLS; cell++) {
            if (cell != FoundryLayout.HEART) level.setBlock(FoundryLayout.at(heart, facing, cell), part.setValue(FoundryPartBlock.PART, cell), QUIETLY);
        }
        settle(level, heart, facing);
        level.blockEvent(heart, DustBlockRegistry.ELEMENTAL_FOUNDRY.get(), FoundryBlockEntity.EVENT_BORN, 0);
        Vec3 middle = FoundryLayout.point(heart, facing, 24, 32, 24);
        level.sendParticles(ParticleTypes.FLAME, middle.x, middle.y, middle.z, 120, 0.9, 1.1, 0.9, 0.06);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, middle.x, middle.y + 1.2, middle.z, 40, 0.8, 0.8, 0.8, 0.02);
    }

    // The blocks round it look again, now that it's all changed: tubes under it join on or let go, redstone reaches it
    static void settle(ServerLevel level, BlockPos heart, Direction facing)
    {
        DustNetwork.changed(level);
        for (int cell = 0; cell < FoundryLayout.CELLS; cell++) {
            BlockPos pos = FoundryLayout.at(heart, facing, cell);
            BlockState state = level.getBlockState(pos);
            state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
            level.updateNeighborsAt(pos, state.getBlock());
        }
    }
}
