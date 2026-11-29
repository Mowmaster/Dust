package com.mowmaster.dust.Features.Sanctums;

import com.mowmaster.dust.DustRegistries.DustFeatureRegistry;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.dust.Features.Bosses.LootBags;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Trees.ElementalWood;
import com.mowmaster.dust.Features.Trees.ElementalWoods;
import com.mowmaster.dust.Features.Trees.WoodSet;
import com.mowmaster.mowlib.structure.StandInTemplatePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

// One sanctum: a structure template (SanctumTemplates) placed turned some way, its stand-in blocks swapped for its
// element's (MowLib's StandInTemplatePiece with SanctumStandIns; structure blocks aren't placed). Minecraft builds it a
// chunk at a time: the template's blocks in that chunk, its data markers emptied, and then, in the same chunk, the
// ground layer shored up where the ground dips, empty chests and barrels filled with the element's loot, and the
// keystone given its spawners, its vaults, its portal and the return point. Saved as the template's name, where it is,
// its turn and its element ("set"), so every chunk builds the same sanctum.
public class SanctumPiece extends StandInTemplatePiece
{
    // How far down the ground layer is shored up
    private static final int FOUNDATION = 8;

    private final ElementalArmorSet set;

    public SanctumPiece(StructureTemplateManager templates, Identifier template, BlockPos position, Rotation rotation, ElementalArmorSet set)
    {
        super(DustFeatureRegistry.SANCTUM_PIECE.get(), templates, template, position, rotation, SanctumStandIns.ID, "set", set.id);
        this.set = set;
    }

    public SanctumPiece(StructurePieceSerializationContext context, CompoundTag tag)
    {
        super(DustFeatureRegistry.SANCTUM_PIECE.get(), context, tag, SanctumStandIns.ID, "set");
        this.set = SanctumStandIns.set(variant);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox chunkBox,
                            ChunkPos chunkPos, BlockPos pivot)
    {
        super.postProcess(level, structures, generator, random, chunkBox, chunkPos, pivot);
        SanctumTemplates.Layout layout = SanctumTemplates.layout(makeTemplateLocation(), template);
        SanctumPalette palette = SanctumPalette.of(set);
        shoreUp(level, layout.ground(), layout.filled(), chunkBox, FOUNDATION, () -> palette.wall(random));
        fillEmptyContainers(level, layout.containers(), chunkBox, random, this::loot);
        setUpKeystone(level, layout, chunkBox);
    }

    // The element's dust and crystals, its tree's fruit (and maybe a sapling), now and then a loot bag
    private void loot(Container container, RandomSource random)
    {
        int size = container.getContainerSize();
        DustElement element = set.element();
        container.setItem(random.nextInt(size), new ItemStack(DustItemRegistry.DUSTS.get(element).get(), 8 + random.nextInt(17)));
        container.setItem(random.nextInt(size), new ItemStack(DustItemRegistry.CRYSTALS.get(element).get(), 2 + random.nextInt(4)));
        for (ElementalWood type : ElementalWood.values()) {
            if (!type.element().equals(element)) continue;
            WoodSet wood = ElementalWoods.set(type);
            container.setItem(random.nextInt(size), new ItemStack(wood.fruit().get(), 2 + random.nextInt(3)));
            if (random.nextBoolean()) container.setItem(random.nextInt(size), new ItemStack(wood.sapling().get()));
        }
        if (random.nextInt(10) == 0) container.setItem(random.nextInt(size), LootBags.bag(set, 1));
    }

    // The keystone, in the chunk that holds it: where its spawners and vaults are, its portal's opening (the corner
    // nearest the start of the axis it runs along: the keystone fills it towards east or south) and the return point,
    // facing away
    private void setUpKeystone(WorldGenLevel level, SanctumTemplates.Layout layout, BoundingBox chunkBox)
    {
        SanctumTemplates.Portal portal = layout.portal();
        if (portal == null) return;
        BlockPos at = world(portal.keystone());
        if (!chunkBox.isInside(at) || !(level.getBlockEntity(at) instanceof SanctumKeystoneBlockEntity keystone)) return;
        List<BlockPos> spawners = new ArrayList<>(), vaults = new ArrayList<>();
        for (BlockPos local : layout.spawners()) spawners.add(world(local));
        for (BlockPos local : layout.vaults()) vaults.add(world(local));
        Rotation rotation = placeSettings.getRotation();
        Direction.Axis axis = rotation.rotate(Direction.fromAxisAndDirection(portal.axis(), Direction.AxisDirection.POSITIVE)).getAxis();
        BlockPos first = world(portal.first()), second = world(portal.second());
        BlockPos corner = first.get(axis) <= second.get(axis) ? first : second;
        Direction front = rotation.rotate(portal.front());
        keystone.setup(set, spawners, vaults, corner, axis, Vec3.atBottomCenterOf(world(portal.returnPos())), front.toYRot());
    }
}
