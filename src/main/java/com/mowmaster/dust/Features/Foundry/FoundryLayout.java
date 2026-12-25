package com.mowmaster.dust.Features.Foundry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

// Where everything is in an Elemental Foundry: 3 wide, 3 deep and 4 high, 36 cells of a block each. Worked out for one
// facing north (its front, with the mouth, on the north side: z 0) and turned for the others.
//   cells    numbered 0-35: x 0-2 (west to east), then z 0-2 (front to back), then y 0-3 (bottom to top)
//   pixels   points on the whole model: x 0-48, y 0-64 (the chimneys go higher), z 0-48, from the front bottom west corner
// The heart is the cell in the middle of the second layer: the foundry's block entity is there (FoundryBlockEntity), and
// every other cell finds it from its own number and facing (heart).
public final class FoundryLayout
{
    public static final int CELLS = 36;
    public static final int HEART = cell(1, 1, 1);
    public static final int MOUTH = cell(1, 0, 0);
    public static final int WINDOW = cell(1, 1, 0);
    public static final int HOPPER = cell(1, 3, 1);

    // The opening things are dropped into, and how far above the rim they're caught (pixels)
    private static final double[] GULLET = {6, 52, 4, 42, 74, 36};

    private FoundryLayout() {}

    public static int cell(int x, int y, int z)
    {
        return y * 9 + z * 3 + x;
    }

    public static int x(int cell) { return cell % 3; }
    public static int y(int cell) { return cell / 9; }
    public static int z(int cell) { return cell / 3 % 3; }

    // Quarter turns clockwise (from above) that take a north-facing model to this facing, as blockstates turn models
    public static int turns(Direction facing)
    {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    // How far a cell is from the heart, for a foundry facing this way
    private static BlockPos offset(Direction facing, int cell)
    {
        int dx = x(cell) - 1, dy = y(cell) - 1, dz = z(cell) - 1;
        return switch (facing) {
            case EAST -> new BlockPos(-dz, dy, dx);
            case SOUTH -> new BlockPos(-dx, dy, -dz);
            case WEST -> new BlockPos(dz, dy, -dx);
            default -> new BlockPos(dx, dy, dz);
        };
    }

    // Where a cell is in the world, for a foundry with its heart at heart
    public static BlockPos at(BlockPos heart, Direction facing, int cell)
    {
        return heart.offset(offset(facing, cell));
    }

    // The heart of the foundry this cell is part of
    public static BlockPos heart(BlockPos pos, Direction facing, int cell)
    {
        return pos.subtract(offset(facing, cell));
    }

    // Which cell this position is, or -1 if it's outside the foundry
    public static int cellAt(BlockPos heart, Direction facing, BlockPos pos)
    {
        for (int cell = 0; cell < CELLS; cell++) if (at(heart, facing, cell).equals(pos)) return cell;
        return -1;
    }

    // The blocks it stands on (the ones under its bottom layer: tubes come in here, wool here muffles it)
    public static java.util.List<BlockPos> under(BlockPos heart, Direction facing)
    {
        java.util.List<BlockPos> under = new java.util.ArrayList<>(9);
        for (int cell = 0; cell < 9; cell++) under.add(at(heart, facing, cell).below());
        return under;
    }

    // A point on the model (pixels) in the world
    public static Vec3 point(BlockPos heart, Direction facing, double x, double y, double z)
    {
        double dx = (x - 24) / 16, dz = (z - 24) / 16;
        Vec3 turned = switch (facing) {
            case EAST -> new Vec3(-dz, 0, dx);
            case SOUTH -> new Vec3(-dx, 0, -dz);
            case WEST -> new Vec3(dz, 0, -dx);
            default -> new Vec3(dx, 0, dz);
        };
        return turned.add(heart.getX() + 0.5, heart.getY() - 1 + y / 16, heart.getZ() + 0.5);
    }

    // The space in and over the hopper: dropped items in here are swallowed
    public static AABB gullet(BlockPos heart, Direction facing)
    {
        return new AABB(point(heart, facing, GULLET[0], GULLET[1], GULLET[2]), point(heart, facing, GULLET[3], GULLET[4], GULLET[5]));
    }

    // ---- shapes ----

    // The solid parts of the whole foundry (pixels: x0, y0, z0, x1, y1, z1), measured off its model
    private static final double[][] SOLID = {
            // The plinth, the four columns, the body between them (the bellows' space with it, so nothing is caught as they
            // breathe), the collar round the top
            {0, 0, 0, 48, 4, 48},
            {0, 4, 0, 7, 48, 7}, {41, 4, 0, 48, 48, 7}, {0, 4, 41, 7, 48, 48}, {41, 4, 41, 48, 48, 48},
            {1, 4, 4, 47, 48, 47},
            {0, 46, 0, 48, 50, 48},
            // The hopper: its floor and four walls; the chimneys behind it
            {4, 50, 2, 44, 52, 38},
            {2, 50, 0, 46, 62, 4}, {2, 50, 36, 46, 62, 40}, {2, 50, 0, 6, 62, 40}, {42, 50, 0, 46, 62, 40},
            {3, 50, 37, 14, 64, 48}, {34, 50, 37, 45, 64, 48}
    };

    // Each cell's, by facing (worked out as the class loads: chunks are meshed on several threads, which all ask)
    private static final Map<Direction, VoxelShape[]> SHAPES = new EnumMap<>(Direction.class);
    static {
        for (Direction facing : Direction.Plane.HORIZONTAL) SHAPES.put(facing, shapes(facing));
    }

    // The solid part of one cell, turned to this facing
    public static VoxelShape shape(Direction facing, int cell)
    {
        return SHAPES.get(facing)[cell];
    }

    private static VoxelShape[] shapes(Direction facing)
    {
        VoxelShape[] shapes = new VoxelShape[CELLS];
        for (int cell = 0; cell < CELLS; cell++) {
            VoxelShape shape = Shapes.empty();
            double ox = x(cell) * 16, oy = y(cell) * 16, oz = z(cell) * 16;
            for (double[] box : SOLID) {
                double x0 = Math.clamp(box[0] - ox, 0, 16), x1 = Math.clamp(box[3] - ox, 0, 16);
                double y0 = Math.clamp(box[1] - oy, 0, 16), y1 = Math.clamp(box[4] - oy, 0, 16);
                double z0 = Math.clamp(box[2] - oz, 0, 16), z1 = Math.clamp(box[5] - oz, 0, 16);
                if (x1 <= x0 || y1 <= y0 || z1 <= z0) continue;
                shape = Shapes.or(shape, switch (facing) {
                    case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
                    case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
                    case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
                    default -> Block.box(x0, y0, z0, x1, y1, z1);
                });
            }
            shapes[cell] = shape.optimize();
        }
        return shapes;
    }
}
