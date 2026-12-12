package com.mowmaster.dust.Features.Golems;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.DustConfig;
import com.mowmaster.mowlib.items.workcards.WorkCardAreaItem;
import com.mowmaster.mowlib.items.workcards.WorkCardItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.List;

// One Work Rune: where it sits (a block space and the side of it it's laid on: up to six runes in one space, one a side),
// what it orders (RuneType), its filter (a MowLib filter item, or empty), its area card (a MowLib Area work card, or
// empty: the default area), the inventories it's linked to (links), its colour (a dye's id, or -1: none; dyed Wool
// Golems only take orders from runes of their colour) and its settings (below). Kept on its chunk (WorkRunes). A
// record: a new one is made for every change (with...).
public record WorkRune(BlockPos space, Direction side, RuneType type, ItemStack filter, ItemStack area, List<BlockPos> links, int color,
                       int priority, int maxGolems, boolean enabled, int redstone, int action)
{
    // Its settings (set with a Golem Wand: GolemWandItem):
    //   priority     1-5 (default 3): golems take jobs from higher-priority runes first
    //   maxGolems    how many golems may work it at once (0: any number)
    //   enabled      off: it gives no orders
    //   redstone     REDSTONE_IGNORED, REDSTONE_POWERED (works only while its space or the block it's on is powered),
    //                REDSTONE_UNPOWERED (only while neither is)
    //   action       a Use rune's click: ACTION_USE (right-click), ACTION_SNEAK_USE, ACTION_HIT (left-click),
    //                ACTION_SNEAK_HIT (a lever in the other hand steps through them)
    public static final int DEFAULT_PRIORITY = 3;
    public static final int MAX_PRIORITY = 5;
    public static final int REDSTONE_IGNORED = 0;
    public static final int REDSTONE_POWERED = 1;
    public static final int REDSTONE_UNPOWERED = 2;
    public static final int ACTION_USE = 0;
    public static final int ACTION_SNEAK_USE = 1;
    public static final int ACTION_HIT = 2;
    public static final int ACTION_SNEAK_HIT = 3;
    public static final int ACTIONS = 4;
    // The golem limits the wand steps through (0: any number)
    public static final int[] GOLEM_LIMITS = {0, 1, 2, 3, 4, 6, 8};

    // The default area: this far round the rune's space across, and this far up and down
    public static final int DEFAULT_RADIUS = 4;
    public static final int DEFAULT_HEIGHT = 2;
    // Golems this close (across and up or down) take its orders: golems.recruit_radius (default 8)
    public static final int MAX_LINKS = 8;

    public static final Codec<WorkRune> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("space").forGetter(WorkRune::space),
            Direction.CODEC.fieldOf("side").forGetter(WorkRune::side),
            RuneType.CODEC.fieldOf("type").forGetter(WorkRune::type),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("filter", ItemStack.EMPTY).forGetter(WorkRune::filter),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("area", ItemStack.EMPTY).forGetter(WorkRune::area),
            BlockPos.CODEC.listOf().optionalFieldOf("links", List.of()).forGetter(WorkRune::links),
            Codec.INT.optionalFieldOf("color", -1).forGetter(WorkRune::color),
            Codec.INT.optionalFieldOf("priority", DEFAULT_PRIORITY).forGetter(WorkRune::priority),
            Codec.INT.optionalFieldOf("max_golems", 0).forGetter(WorkRune::maxGolems),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(WorkRune::enabled),
            Codec.INT.optionalFieldOf("redstone", REDSTONE_IGNORED).forGetter(WorkRune::redstone),
            Codec.INT.optionalFieldOf("action", ACTION_USE).forGetter(WorkRune::action)
    ).apply(i, WorkRune::new));

    // What clients get: they draw the rune and its links (an item's codec, through the registries)
    public static final StreamCodec<RegistryFriendlyByteBuf, WorkRune> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public static WorkRune of(BlockPos space, Direction side, RuneType type)
    {
        return new WorkRune(space, side, type, ItemStack.EMPTY, ItemStack.EMPTY, List.of(), -1, DEFAULT_PRIORITY, 0, true, REDSTONE_IGNORED, ACTION_USE);
    }

    public WorkRune withFilter(ItemStack filter) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withArea(ItemStack area) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withLinks(List<BlockPos> links) { return new WorkRune(space, side, type, filter, area, List.copyOf(links), color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withColor(int color) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withPriority(int priority) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withMaxGolems(int maxGolems) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withEnabled(boolean enabled) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withAction(int action) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }
    public WorkRune withRedstone(int redstone) { return new WorkRune(space, side, type, filter, area, links, color, priority, maxGolems, enabled, redstone, action); }

    // Whether it gives orders now: switched on, and its redstone setting met
    public boolean active(net.minecraft.world.level.Level level)
    {
        if (!enabled) return false;
        if (redstone == REDSTONE_IGNORED || !level.isLoaded(space)) return true;
        boolean powered = level.hasNeighborSignal(space) || level.hasNeighborSignal(attached());
        return redstone == REDSTONE_POWERED ? powered : !powered;
    }

    // The block it's laid on (its inventory, for the runes that use one)
    public BlockPos attached()
    {
        return space.relative(side);
    }

    public boolean at(BlockPos space, Direction side)
    {
        return this.space.equals(space) && this.side == side;
    }

    // Its area: its area card's box if it has one that fits (within the configured radius of the rune), else the default
    public BoundingBox workArea()
    {
        BoundingBox card = cardBox(area, space);
        if (card != null) return card;
        return new BoundingBox(space.getX() - DEFAULT_RADIUS, space.getY() - DEFAULT_HEIGHT, space.getZ() - DEFAULT_RADIUS,
                space.getX() + DEFAULT_RADIUS, space.getY() + DEFAULT_HEIGHT, space.getZ() + DEFAULT_RADIUS);
    }

    // An Area work card's box, if it has both corners and every block of it is within the configured radius of space
    public static BoundingBox cardBox(ItemStack card, BlockPos space)
    {
        if (!(card.getItem() instanceof WorkCardAreaItem)) return null;
        List<BlockPos> corners = WorkCardItem.getStoredPositions(card);
        if (corners.size() < 2) return null;
        BoundingBox box = BoundingBox.fromCorners(corners.get(0), corners.get(1));
        int max = DustConfig.GOLEM_MAX_RADIUS.get();
        int reach = Math.max(Math.max(Math.abs(box.minX() - space.getX()), Math.abs(box.maxX() - space.getX())),
                Math.max(Math.abs(box.minZ() - space.getZ()), Math.abs(box.maxZ() - space.getZ())));
        int height = Math.max(Math.abs(box.minY() - space.getY()), Math.abs(box.maxY() - space.getY()));
        return reach <= max && height <= max ? box : null;
    }

    // Whether a golem at pos takes this rune's orders
    public boolean recruits(BlockPos pos)
    {
        int radius = DustConfig.GOLEM_RECRUIT_RADIUS.get();
        return Math.abs(pos.getX() - space.getX()) <= radius && Math.abs(pos.getZ() - space.getZ()) <= radius
                && Math.abs(pos.getY() - space.getY()) <= radius;
    }

    // The thin slab it fills in its space: 12 x 12 pixels, one pixel deep, against its side (what's clicked and drawn)
    public AABB shape()
    {
        double lo = 2 / 16.0, hi = 14 / 16.0, depth = 1 / 16.0;
        double x = space.getX(), y = space.getY(), z = space.getZ();
        return switch (side) {
            case DOWN -> new AABB(x + lo, y, z + lo, x + hi, y + depth, z + hi);
            case UP -> new AABB(x + lo, y + 1 - depth, z + lo, x + hi, y + 1, z + hi);
            case NORTH -> new AABB(x + lo, y + lo, z, x + hi, y + hi, z + depth);
            case SOUTH -> new AABB(x + lo, y + lo, z + 1 - depth, x + hi, y + hi, z + 1);
            case WEST -> new AABB(x, y + lo, z + lo, x + depth, y + hi, z + hi);
            case EAST -> new AABB(x + 1 - depth, y + lo, z + lo, x + 1, y + hi, z + hi);
        };
    }
}
