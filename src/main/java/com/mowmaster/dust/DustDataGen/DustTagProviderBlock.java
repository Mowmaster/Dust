package com.mowmaster.dust.DustDataGen;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;

import java.util.concurrent.CompletableFuture;

// Tag appenders take ResourceKey<Block>; DeferredBlock.key() is that key.
public class DustTagProviderBlock extends BlockTagsProvider {
    public DustTagProviderBlock(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider) {
        super(output, lookupProvider, DustReferences.MODID);
    }

    // A vanilla block's registry key (the tag builder takes keys)
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.Block> key(net.minecraft.world.level.block.Block block)
    {
        return block.builtInRegistryHolder().key();
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        tag(BlockTags.MINEABLE_WITH_SHOVEL).add(DustBlockRegistry.DUST_PILE.key());
        tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .add(DustBlockRegistry.SPELL_CASTER.key())
                .add(DustBlockRegistry.ELEMENT_CRAFTER.key())
                .add(DustBlockRegistry.ELEMENT_REPLICATOR.key())
                .add(DustBlockRegistry.DUST_GRINDER.key())
                .add(DustBlockRegistry.VOID_POT.key())
                .add(DustBlockRegistry.ABYSSAL_POT.key())
                .add(DustBlockRegistry.DUST_CRYSTALIZER.key())
                .add(DustBlockRegistry.GROWTH_LAMP.key())
                .add(DustBlockRegistry.STILL_FIREBOX.key())
                .add(DustBlockRegistry.STILL_POT.key())
                .add(DustBlockRegistry.STILL_TOWER.key())
                .add(DustBlockRegistry.STILL_TOP.key())
                .add(DustBlockRegistry.DUST_CHUTE.key())
                .add(DustBlockRegistry.DUST_COLLECTOR.key())
                .add(DustBlockRegistry.DUST_SEPARATOR.key())
                .add(DustBlockRegistry.DUST_SEPARATOR_EXTENSION.key())
                .add(DustBlockRegistry.DUST_MIXER.key())
                .add(DustBlockRegistry.DUST_MIXER_WET.key())
                .add(DustBlockRegistry.DUST_CYCLONE.key())
                .add(DustBlockRegistry.DUST_CYCLONE_HOPPER.key())
                .add(DustBlockRegistry.DUST_CENTRIFUGE.key())
                .add(DustBlockRegistry.CRYSTAL_DISPLAY.key())
                .add(DustBlockRegistry.DUST_TUBE.key())
                .add(DustBlockRegistry.LOVELY_LAMP.key())
                .add(DustBlockRegistry.LUMINANCE_LAMP.key())


                .add(DustBlockRegistry.GLYPH_STONE.key())
                .add(DustBlockRegistry.CRACKED_GLYPH_STONE.key())
                .add(DustBlockRegistry.INERT_CRYSTAL_ORE.key())
                .add(DustBlockRegistry.INERT_CRYSTAL_ORE_DEEPSLATE.key());
        // The Elemental Foundry (Features/Foundry): mined with a pickaxe; spells can't pick its blocks up. What it's built from
        // (FoundryPattern): any bricks, a metal for the frame, pistons, a blast furnace, any glass, a hopper. What muffles it: wool
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(DustBlockRegistry.FOUNDRY_HEART.key()).add(DustBlockRegistry.ELEMENTAL_FOUNDRY.key()).add(DustBlockRegistry.FOUNDRY_PART.key());
        tag(net.neoforged.neoforge.common.Tags.Blocks.RELOCATION_NOT_SUPPORTED).add(DustBlockRegistry.ELEMENTAL_FOUNDRY.key()).add(DustBlockRegistry.FOUNDRY_PART.key());
        var bricks = tag(DustTags.Blocks.FOUNDRY_BRICKS).addTag(BlockTags.STONE_BRICKS);
        for (net.minecraft.world.level.block.Block brick : java.util.List.of(net.minecraft.world.level.block.Blocks.BRICKS, net.minecraft.world.level.block.Blocks.MUD_BRICKS,
                net.minecraft.world.level.block.Blocks.NETHER_BRICKS, net.minecraft.world.level.block.Blocks.CRACKED_NETHER_BRICKS, net.minecraft.world.level.block.Blocks.CHISELED_NETHER_BRICKS,
                net.minecraft.world.level.block.Blocks.RED_NETHER_BRICKS, net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE_BRICKS,
                net.minecraft.world.level.block.Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, net.minecraft.world.level.block.Blocks.DEEPSLATE_BRICKS,
                net.minecraft.world.level.block.Blocks.CRACKED_DEEPSLATE_BRICKS, net.minecraft.world.level.block.Blocks.DEEPSLATE_TILES, net.minecraft.world.level.block.Blocks.CRACKED_DEEPSLATE_TILES,
                net.minecraft.world.level.block.Blocks.TUFF_BRICKS, net.minecraft.world.level.block.Blocks.CHISELED_TUFF_BRICKS, net.minecraft.world.level.block.Blocks.RESIN_BRICKS,
                net.minecraft.world.level.block.Blocks.CHISELED_RESIN_BRICKS, net.minecraft.world.level.block.Blocks.PRISMARINE_BRICKS, net.minecraft.world.level.block.Blocks.END_STONE_BRICKS,
                net.minecraft.world.level.block.Blocks.QUARTZ_BRICKS)) bricks.add(key(brick));
        tag(DustTags.Blocks.FOUNDRY_METAL).add(key(net.minecraft.world.level.block.Blocks.IRON_BLOCK), key(net.minecraft.world.level.block.Blocks.GOLD_BLOCK),
                key(net.minecraft.world.level.block.Blocks.NETHERITE_BLOCK)).addTag(BlockTags.COPPER);
        tag(DustTags.Blocks.FOUNDRY_BELLOWS).add(key(net.minecraft.world.level.block.Blocks.PISTON), key(net.minecraft.world.level.block.Blocks.STICKY_PISTON));
        tag(DustTags.Blocks.FOUNDRY_MOUTH).add(key(net.minecraft.world.level.block.Blocks.BLAST_FURNACE));
        tag(DustTags.Blocks.FOUNDRY_WINDOW).addTag(net.neoforged.neoforge.common.Tags.Blocks.GLASS_BLOCKS);
        tag(DustTags.Blocks.FOUNDRY_HOPPER).add(key(net.minecraft.world.level.block.Blocks.HOPPER));
        tag(DustTags.Blocks.FOUNDRY_MUFFLING).addTag(BlockTags.WOOL);
        // Facades (Features/Facades): quick to take off with an axe. They can't look like what's drawn by a block entity.
        tag(BlockTags.MINEABLE_WITH_AXE).add(DustBlockRegistry.FACADE.key());
        tag(DustTags.Blocks.NOT_FOR_FACADES).addTag(net.neoforged.neoforge.common.Tags.Blocks.CHESTS).addTag(BlockTags.BEDS).addTag(BlockTags.ALL_SIGNS)
                .addTag(BlockTags.BANNERS).addTag(BlockTags.SHULKER_BOXES)
                .add(key(net.minecraft.world.level.block.Blocks.CONDUIT), key(net.minecraft.world.level.block.Blocks.DECORATED_POT))
                .add(DustBlockRegistry.DUST_TUBE.key()).add(DustBlockRegistry.ELEMENTAL_FOUNDRY.key()).add(DustBlockRegistry.FOUNDRY_PART.key());
        // The primal ores: mined like the inert ores (deepslate ones need iron)
        DustBlockRegistry.PRIMAL_ORES.values().forEach(ore -> tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ore.key()));
        DustBlockRegistry.PRIMAL_ORES_DEEPSLATE.values().forEach(ore -> tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ore.key()));
        DustBlockRegistry.PRIMAL_ORES_DEEPSLATE.values().forEach(ore -> tag(BlockTags.NEEDS_IRON_TOOL).add(ore.key()));

        tag(BlockTags.NEEDS_IRON_TOOL)
                .add(DustBlockRegistry.INERT_CRYSTAL_ORE_DEEPSLATE.key());
        // Element crystals: mined with a pickaxe (as amethyst); one research family for all of them
        for (net.minecraft.world.level.block.Block crystal : com.mowmaster.dust.Features.Crystals.ElementCrystals.all()) {
            tag(BlockTags.MINEABLE_WITH_PICKAXE).add(key(crystal));
            tag(DustTags.Blocks.RESEARCH_FAMILY_CRYSTALS).add(key(crystal));
        }

        // Research's "Found in" biomes: world generation's everyday blocks aren't noted; these crafted ones are
        tag(DustTags.Blocks.NO_BIOME_NOTES)
                .add(key(net.minecraft.world.level.block.Blocks.STONE), key(net.minecraft.world.level.block.Blocks.DEEPSLATE), key(net.minecraft.world.level.block.Blocks.GRANITE),
                        key(net.minecraft.world.level.block.Blocks.DIORITE), key(net.minecraft.world.level.block.Blocks.ANDESITE), key(net.minecraft.world.level.block.Blocks.TUFF),
                        key(net.minecraft.world.level.block.Blocks.DIRT), key(net.minecraft.world.level.block.Blocks.GRASS_BLOCK), key(net.minecraft.world.level.block.Blocks.COARSE_DIRT),
                        key(net.minecraft.world.level.block.Blocks.GRAVEL), key(net.minecraft.world.level.block.Blocks.SAND), key(net.minecraft.world.level.block.Blocks.COBBLESTONE),
                        key(net.minecraft.world.level.block.Blocks.NETHERRACK), key(net.minecraft.world.level.block.Blocks.BEDROCK), key(net.minecraft.world.level.block.Blocks.SHORT_GRASS),
                        key(net.minecraft.world.level.block.Blocks.TALL_GRASS), key(net.minecraft.world.level.block.Blocks.WATER), key(net.minecraft.world.level.block.Blocks.LAVA));
        tag(DustTags.Blocks.BIOME_NOTES)
                .add(key(net.minecraft.world.level.block.Blocks.SNOW_BLOCK), key(net.minecraft.world.level.block.Blocks.PACKED_ICE), key(net.minecraft.world.level.block.Blocks.BLUE_ICE));
        var magicalCrystalBlocks = tag(DustTags.Blocks.MAGICAL_CRYSTAL_BLOCKS);
        com.mowmaster.dust.Features.Crystals.ElementCrystals.BLOCKS.values().forEach(block -> magicalCrystalBlocks.add(block.key()));

        tag(DustTags.Blocks.NEEDS_CRYSTAL_TOOL)
                .addTags(BlockTags.NEEDS_DIAMOND_TOOL);
        tag(DustTags.Blocks.INCORRECT_FOR_CRYSTAL_TOOL)
                .addTags(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)
                .remove(DustTags.Blocks.NEEDS_CRYSTAL_TOOL);

        tag(DustTags.Blocks.MATTOCK_MINEABLE)
                .addTags(BlockTags.MINEABLE_WITH_AXE)
                .addTags(BlockTags.MINEABLE_WITH_SHOVEL)
                .addTags(BlockTags.MINEABLE_WITH_HOE);

        // The elemental flowers (the Windwheel Aster among them) and their pots
        for (com.mowmaster.dust.Features.Flora.ElementalFlower flower : com.mowmaster.dust.Features.Flora.ElementalFlower.values()) {
            tag(BlockTags.SMALL_FLOWERS).add(com.mowmaster.dust.Features.Flora.ElementalFlowers.FLOWERS.get(flower).key());
            tag(BlockTags.FLOWER_POTS).add(com.mowmaster.dust.Features.Flora.ElementalFlowers.POTS.get(flower).key());
        }

        // The elemental woods (Features/Trees), tagged as vanilla's woods are: logs (26.3 has no logs_that_burn block
        // tag; logs is enough on both versions), planks and their family, leaves, saplings, wooden chests; axes for the
        // wood, hoes for the leaves. Each wood is one Research family.
        for (com.mowmaster.dust.Features.Trees.WoodSet set : com.mowmaster.dust.Features.Trees.ElementalWoods.all()) {
            var logs = tag(DustTags.Blocks.logs(set.type()));
            set.logs().forEach(log -> logs.add(log.key()));
            tag(BlockTags.LOGS).addTag(DustTags.Blocks.logs(set.type()));
            tag(BlockTags.PLANKS).add(set.planks().key());
            tag(BlockTags.WOODEN_STAIRS).add(set.stairs().key());
            tag(BlockTags.WOODEN_SLABS).add(set.slab().key());
            tag(BlockTags.WOODEN_FENCES).add(set.fence().key());
            tag(net.neoforged.neoforge.common.Tags.BlockItems.FENCES_WOODEN.block()).add(set.fence().key());
            tag(BlockTags.FENCE_GATES).add(set.fenceGate().key());
            tag(net.neoforged.neoforge.common.Tags.BlockItems.FENCE_GATES_WOODEN.block()).add(set.fenceGate().key());
            tag(BlockTags.WOODEN_BUTTONS).add(set.button().key());
            tag(BlockTags.WOODEN_PRESSURE_PLATES).add(set.pressurePlate().key());
            tag(net.neoforged.neoforge.common.Tags.BlockItems.CHESTS_WOODEN.block()).add(set.chest().key());
            tag(BlockTags.GUARDED_BY_PIGLINS).add(set.chest().key());
            tag(BlockTags.LEAVES).add(set.leaves().key());
            tag(BlockTags.SAPLINGS).add(set.sapling().key());
            tag(BlockTags.FLOWER_POTS).add(set.pottedSapling().key());
            var axe = tag(BlockTags.MINEABLE_WITH_AXE);
            set.logs().forEach(log -> axe.add(log.key()));
            axe.add(set.planks().key()).add(set.stairs().key()).add(set.slab().key()).add(set.verticalSlab().key()).add(set.fence().key())
                    .add(set.fenceGate().key()).add(set.button().key()).add(set.pressurePlate().key()).add(set.chest().key()).add(set.fruitPod().key());
            tag(BlockTags.MINEABLE_WITH_HOE).add(set.leaves().key());
            var family = tag(DustTags.Blocks.researchFamily(set.type()));
            set.itemBlocks().forEach(block -> family.add(block.key()));
        }
    }
}
