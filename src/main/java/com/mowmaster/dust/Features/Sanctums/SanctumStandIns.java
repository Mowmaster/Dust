package com.mowmaster.dust.Features.Sanctums;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.dust.Features.Trees.ElementalWood;
import com.mowmaster.dust.Features.Trees.ElementalWoods;
import com.mowmaster.dust.Features.Trees.WoodSet;
import com.mowmaster.mowlib.structure.StandInProcessor;
import com.mowmaster.mowlib.structure.StandInSwap;
import com.mowmaster.mowlib.structure.StandIns;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

// Turns a sanctum or labyrinth template's stand-in blocks into an element's (SANCTUMS.md lists them):
//   white concrete        the palette's wall (one in five its second wall block)
//   light gray concrete   the palette's second wall block
//   gray concrete         the palette's floor
//   cyan concrete         the element's crystal block
//   yellow concrete       the palette's light
//   oak blocks, chests    the element's wood: log, wood, stripped log and wood, planks, stairs, slab, fence, fence
//                         gate, button, pressure plate, leaves, and its chest (same facing, shape and so on)
// Everything else stays as built. Arcane Spawners and Arcane Vaults take the element and start waiting; what the
// template saved of their block entities and the keystone's (from the world they were built in) is dropped, so they
// start fresh. The wall choice is seeded by position, so it doesn't change with the chunk being built.
// A MowLib stand-in swap (StandIns, registered as dust:sanctum from Sanctums.init); the variant is the set's id. Templates
// are placed with processor(set) (MowLib's StandInProcessor, mowlib:stand_in).
public final class SanctumStandIns implements StandInSwap
{
    public static final Identifier ID = Identifier.fromNamespaceAndPath(DustReferences.MODID, "sanctum");

    private final ElementalArmorSet set;
    private final Map<Block, Function<RandomSource, BlockState>> stone = new HashMap<>();
    private final Map<Block, Block> wood;

    private SanctumStandIns(ElementalArmorSet set)
    {
        this.set = set;
        SanctumPalette palette = SanctumPalette.of(set);
        stone.put(concrete("white"), palette::wall);
        stone.put(concrete("light_gray"), random -> palette.wallAlt());
        stone.put(concrete("gray"), random -> palette.floor());
        stone.put(concrete("cyan"), random -> palette.accent());
        stone.put(concrete("yellow"), random -> palette.light());
        this.wood = woodSwaps(set);
    }

    public static void register()
    {
        StandIns.register(ID, variant -> new SanctumStandIns(set(variant)));
    }

    public static StandInProcessor processor(ElementalArmorSet set)
    {
        return StandIns.processor(ID, set.id);
    }

    // A set by id (Pyreborn if there's none: a piece saved without one)
    public static ElementalArmorSet set(String id)
    {
        for (ElementalArmorSet set : ElementalArmorSet.values()) if (set.id.equals(id)) return set;
        return ElementalArmorSet.PYREBORN;
    }

    // A concrete, by id (26.3 keeps them in Blocks.CONCRETE, a ColorCollection; 26.1.2 as Blocks.WHITE_CONCRETE and so on)
    private static Block concrete(String color)
    {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(color + "_concrete"));
    }

    @Override
    public @Nullable StructureBlockInfo swap(LevelReader level, StructureBlockInfo current, StructurePlaceSettings settings)
    {
        BlockState state = current.state();
        if (state.is(Sanctums.ARCANE_SPAWNER.get())) {
            return new StructureBlockInfo(current.pos(), state.setValue(ArcaneSpawnerBlock.SET, set)
                    .setValue(ArcaneSpawnerBlock.PHASE, com.mowmaster.mowlib.spawner.WavePhase.WAITING), null);
        }
        if (state.is(Sanctums.ARCANE_VAULT.get())) {
            return new StructureBlockInfo(current.pos(), state.setValue(ArcaneVaultBlock.SET, set)
                    .setValue(ArcaneVaultBlock.STATE, com.mowmaster.mowlib.vault.VaultPhase.INACTIVE), null);
        }
        if (state.is(Sanctums.SANCTUM_KEYSTONE.get())) return new StructureBlockInfo(current.pos(), state, null);
        Function<RandomSource, BlockState> forStone = stone.get(state.getBlock());
        if (forStone != null) return new StructureBlockInfo(current.pos(), forStone.apply(settings.getRandom(current.pos())), current.nbt());
        Block forWood = wood.get(state.getBlock());
        return forWood == null ? current : new StructureBlockInfo(current.pos(), forWood.withPropertiesOf(state), current.nbt());
    }

    // The oak blocks (and the plain chest) each of the element's wood blocks stands in for
    private static Map<Block, Block> woodSwaps(ElementalArmorSet set)
    {
        Map<Block, Block> swaps = new HashMap<>();
        for (ElementalWood type : ElementalWood.values()) {
            if (!type.element().equals(set.element())) continue;
            WoodSet wood = ElementalWoods.set(type);
            swaps.put(Blocks.OAK_LOG, wood.log().get());
            swaps.put(Blocks.OAK_WOOD, wood.wood().get());
            swaps.put(Blocks.STRIPPED_OAK_LOG, wood.strippedLog().get());
            swaps.put(Blocks.STRIPPED_OAK_WOOD, wood.strippedWood().get());
            swaps.put(Blocks.OAK_PLANKS, wood.planks().get());
            swaps.put(Blocks.OAK_STAIRS, wood.stairs().get());
            swaps.put(Blocks.OAK_SLAB, wood.slab().get());
            swaps.put(Blocks.OAK_FENCE, wood.fence().get());
            swaps.put(Blocks.OAK_FENCE_GATE, wood.fenceGate().get());
            swaps.put(Blocks.OAK_BUTTON, wood.button().get());
            swaps.put(Blocks.OAK_PRESSURE_PLATE, wood.pressurePlate().get());
            swaps.put(Blocks.OAK_LEAVES, wood.leaves().get());
            swaps.put(Blocks.CHEST, wood.chest().get());
        }
        return swaps;
    }
}
