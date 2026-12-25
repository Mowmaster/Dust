package com.mowmaster.dust.DustRegistries;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.DustComposition.ElementTesterBlockEntity;
import com.mowmaster.dust.Features.Machines.ResearchCrusherBlockEntity;
import com.mowmaster.dust.Features.Machines.ResearchCombinationBlockEntity;
import com.mowmaster.dust.Features.Spells.pylons.PylonBlockEntity;
import com.mowmaster.dust.Features.Spells.blocks.CorruptedBlockEntity;
import com.mowmaster.dust.Features.Spells.blocks.PhantomBlockEntity;
import com.mowmaster.dust.Features.Spells.pylons.SpellPylonBlockEntity;
import com.mowmaster.dust.Features.Machines.ResearchDistillationBlockEntity;
import com.mowmaster.dust.Features.Machines.ResearchMixingBlockEntity;
import com.mowmaster.dust.Features.Machines.ResearchTransformationBlockEntity;
import com.mowmaster.dust.Features.Machines.ResearchEvaporationBlockEntity;
import com.mowmaster.dust.Features.Machines.ResearchSeparationBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;
import java.util.function.Supplier;

// Dust's own block entity types. (The dust fire uses MowLib's shared tint block entity, which finds it by itself.)
public class DustBlockEntityRegistry
{
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, DustReferences.MODID);

    // new BlockEntityType<>(factory, blocks): how to make one, and the blocks allowed to have one
    public static final Supplier<BlockEntityType<ElementTesterBlockEntity>> ELEMENT_TESTER = BLOCK_ENTITIES.register("element_tester",
            () -> new BlockEntityType<>(ElementTesterBlockEntity::new, Set.of(DustBlockRegistry.ELEMENT_TESTER.get())));
    // The Element Crafter (Features/Crafting): the grid, the jars and the result
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity>> ELEMENT_CRAFTER = BLOCK_ENTITIES.register("element_crafter",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity::new, Set.of(DustBlockRegistry.ELEMENT_CRAFTER.get())));
    // The Element Replicator (Features/Machines): the item to copy, the copy, the run and the dye colour
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Machines.ElementReplicatorBlockEntity>> ELEMENT_REPLICATOR = BLOCK_ENTITIES.register("element_replicator",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Machines.ElementReplicatorBlockEntity::new, Set.of(DustBlockRegistry.ELEMENT_REPLICATOR.get())));

    // Dust storage (Features/DustStorage)
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.DustStorage.DustJarBlockEntity>> DUST_JAR = BLOCK_ENTITIES.register("dust_jar",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.DustStorage.DustJarBlockEntity::new, Set.of(DustBlockRegistry.DUST_JAR.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.DustStorage.ElementVatBlockEntity>> ELEMENT_VAT = BLOCK_ENTITIES.register("element_vat",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.DustStorage.ElementVatBlockEntity::new, Set.of(DustBlockRegistry.ELEMENT_VAT.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.VoidPots.VoidPotBlockEntity>> VOID_POT = BLOCK_ENTITIES.register("void_pot",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.VoidPots.VoidPotBlockEntity::new, Set.of(DustBlockRegistry.VOID_POT.get(), DustBlockRegistry.ABYSSAL_POT.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.DustStorage.DustGrinderBlockEntity>> DUST_GRINDER = BLOCK_ENTITIES.register("dust_grinder",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.DustStorage.DustGrinderBlockEntity::new, Set.of(DustBlockRegistry.DUST_GRINDER.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Crystals.crystalizer.DustCrystalizerBlockEntity>> DUST_CRYSTALIZER = BLOCK_ENTITIES.register("dust_crystalizer",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Crystals.crystalizer.DustCrystalizerBlockEntity::new, Set.of(DustBlockRegistry.DUST_CRYSTALIZER.get())));

    // The Elemental Foundry (Features/Foundry): its heart before it's lit (showing the plan), and after (all it does)
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Foundry.FoundryHeartBlockEntity>> FOUNDRY_HEART = BLOCK_ENTITIES.register("foundry_heart",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Foundry.FoundryHeartBlockEntity::new, Set.of(DustBlockRegistry.FOUNDRY_HEART.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Foundry.FoundryBlockEntity>> ELEMENTAL_FOUNDRY = BLOCK_ENTITIES.register("elemental_foundry",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Foundry.FoundryBlockEntity::new, Set.of(DustBlockRegistry.ELEMENTAL_FOUNDRY.get())));
    // A facade's look and the tube inside it (Features/Facades)
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Facades.FacadeBlockEntity>> FACADE = BLOCK_ENTITIES.register("facade",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Facades.FacadeBlockEntity::new, Set.of(DustBlockRegistry.FACADE.get())));

    // Lamps (Features/Lamps)
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Lamps.GrowthLampBlockEntity>> GROWTH_LAMP = BLOCK_ENTITIES.register("growth_lamp",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Lamps.GrowthLampBlockEntity::new, Set.of(DustBlockRegistry.GROWTH_LAMP.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Lamps.LovelyLampBlockEntity>> LOVELY_LAMP = BLOCK_ENTITIES.register("lovely_lamp",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Lamps.LovelyLampBlockEntity::new, Set.of(DustBlockRegistry.LOVELY_LAMP.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Lamps.LuminanceLampBlockEntity>> LUMINANCE_LAMP = BLOCK_ENTITIES.register("luminance_lamp",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Lamps.LuminanceLampBlockEntity::new, Set.of(DustBlockRegistry.LUMINANCE_LAMP.get())));

    // The Still (Features/Apparatus/still)
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.DustStorage.DustPileBlockEntity>> DUST_PILE = BLOCK_ENTITIES.register("dust_pile",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.DustStorage.DustPileBlockEntity::new, Set.of(DustBlockRegistry.DUST_PILE.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.still.DustChuteBlockEntity>> DUST_CHUTE = BLOCK_ENTITIES.register("dust_chute",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.still.DustChuteBlockEntity::new, Set.of(DustBlockRegistry.DUST_CHUTE.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.DustStorage.DustCollectorBlockEntity>> DUST_COLLECTOR = BLOCK_ENTITIES.register("dust_collector",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.DustStorage.DustCollectorBlockEntity::new, Set.of(DustBlockRegistry.DUST_COLLECTOR.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.separator.DustSeparatorBlockEntity>> DUST_SEPARATOR = BLOCK_ENTITIES.register("dust_seperator",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.separator.DustSeparatorBlockEntity::new, Set.of(DustBlockRegistry.DUST_SEPARATOR.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.separator.DustSeparatorExtensionBlockEntity>> DUST_SEPARATOR_EXTENSION = BLOCK_ENTITIES.register("dust_seperator_extension",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.separator.DustSeparatorExtensionBlockEntity::new, Set.of(DustBlockRegistry.DUST_SEPARATOR_EXTENSION.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.mixer.DustMixerBlockEntity>> DUST_MIXER = BLOCK_ENTITIES.register("dust_mixer",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.mixer.DustMixerBlockEntity::new, Set.of(DustBlockRegistry.DUST_MIXER.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.mixer.DustWetMixerBlockEntity>> DUST_MIXER_WET = BLOCK_ENTITIES.register("dust_mixer_wet",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.mixer.DustWetMixerBlockEntity::new, Set.of(DustBlockRegistry.DUST_MIXER_WET.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.cyclone.DustCycloneBlockEntity>> DUST_CYCLONE = BLOCK_ENTITIES.register("dust_cyclone",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.cyclone.DustCycloneBlockEntity::new, Set.of(DustBlockRegistry.DUST_CYCLONE.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.centrifuge.DustCentrifugeBlockEntity>> DUST_CENTRIFUGE = BLOCK_ENTITIES.register("dust_centrifuge",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.centrifuge.DustCentrifugeBlockEntity::new, Set.of(DustBlockRegistry.DUST_CENTRIFUGE.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Crystals.CrystalDisplayBlockEntity>> CRYSTAL_DISPLAY = BLOCK_ENTITIES.register("crystal_display",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Crystals.CrystalDisplayBlockEntity::new, Set.of(DustBlockRegistry.CRYSTAL_DISPLAY.get())));
    // Every elemental wood's chest (Features/Trees): a vanilla chest's contents
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Trees.ElementalChestBlockEntity>> ELEMENTAL_CHEST = BLOCK_ENTITIES.register("elemental_chest",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Trees.ElementalChestBlockEntity::new,
                    com.mowmaster.dust.Features.Trees.ElementalWoods.all().stream().map(set -> (net.minecraft.world.level.block.Block) set.chest().get())
                            .collect(java.util.stream.Collectors.toSet())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.still.StillFireboxBlockEntity>> STILL_FIREBOX = BLOCK_ENTITIES.register("firebox_burnable",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.still.StillFireboxBlockEntity::new, Set.of(DustBlockRegistry.STILL_FIREBOX.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.still.StillPotBlockEntity>> STILL_POT = BLOCK_ENTITIES.register("still_pot",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.still.StillPotBlockEntity::new, Set.of(DustBlockRegistry.STILL_POT.get())));
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Apparatus.still.StillTowerBlockEntity>> STILL_TOWER = BLOCK_ENTITIES.register("still_tower",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Apparatus.still.StillTowerBlockEntity::new, Set.of(DustBlockRegistry.STILL_TOWER.get())));

    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Spells.caster.SpellCasterBlockEntity>> SPELL_CASTER = BLOCK_ENTITIES.register("spell_caster",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Spells.caster.SpellCasterBlockEntity::new, Set.of(DustBlockRegistry.SPELL_CASTER.get())));

    public static final Supplier<BlockEntityType<ResearchCrusherBlockEntity>> RESEARCH_CRUSHER = BLOCK_ENTITIES.register("research_crusher",
            () -> new BlockEntityType<>(ResearchCrusherBlockEntity::new, Set.of(DustBlockRegistry.RESEARCH_CRUSHER.get())));

    public static final Supplier<BlockEntityType<ResearchSeparationBlockEntity>> RESEARCH_SEPARATION = BLOCK_ENTITIES.register("research_separation",
            () -> new BlockEntityType<>(ResearchSeparationBlockEntity::new, Set.of(DustBlockRegistry.RESEARCH_SEPARATION.get())));

    public static final Supplier<BlockEntityType<ResearchEvaporationBlockEntity>> RESEARCH_EVAPORATION = BLOCK_ENTITIES.register("research_evaporation",
            () -> new BlockEntityType<>(ResearchEvaporationBlockEntity::new, Set.of(DustBlockRegistry.RESEARCH_EVAPORATION.get())));
    public static final Supplier<BlockEntityType<ResearchDistillationBlockEntity>> RESEARCH_DISTILLATION = BLOCK_ENTITIES.register("research_distalation",
            () -> new BlockEntityType<>(ResearchDistillationBlockEntity::new, Set.of(DustBlockRegistry.RESEARCH_DISTILLATION.get())));
    public static final Supplier<BlockEntityType<CorruptedBlockEntity>> CORRUPTED = BLOCK_ENTITIES.register("corrupted_block",
            () -> new BlockEntityType<>(CorruptedBlockEntity::new, Set.of(DustBlockRegistry.CORRUPTED.get())));
    public static final Supplier<BlockEntityType<PhantomBlockEntity>> PHANTOM = BLOCK_ENTITIES.register("phantom_block",
            () -> new BlockEntityType<>(PhantomBlockEntity::new, Set.of(DustBlockRegistry.VEILED.get(), DustBlockRegistry.PHASED.get())));
    // A rune's spell (Features/Spells/blocks/RuneBlockEntity)
    public static final Supplier<BlockEntityType<com.mowmaster.dust.Features.Spells.blocks.RuneBlockEntity>> RUNE = BLOCK_ENTITIES.register("rune",
            () -> new BlockEntityType<>(com.mowmaster.dust.Features.Spells.blocks.RuneBlockEntity::new, Set.of(DustBlockRegistry.RUNE.get())));
    public static final Supplier<BlockEntityType<SpellPylonBlockEntity>> SPELL_PYLON = BLOCK_ENTITIES.register("spell_pylon",
            () -> new BlockEntityType<>(SpellPylonBlockEntity::new, Set.of(DustBlockRegistry.SPELL_PYLON.get())));
    public static final Supplier<BlockEntityType<PylonBlockEntity>> PYLON = BLOCK_ENTITIES.register("pylon",
            () -> new BlockEntityType<>(PylonBlockEntity::new, Set.of(DustBlockRegistry.SHAPE_PYLON.get(), DustBlockRegistry.NEUTRAL_PYLON.get(),
                    DustBlockRegistry.THRIFTY_PYLON.get(), DustBlockRegistry.GIANT_PYLON.get(), DustBlockRegistry.DAMAGE_PYLON.get(), DustBlockRegistry.EXPERIENCED_PYLON.get(),
                    DustBlockRegistry.PREVENTION_PYLON.get())));
    public static final Supplier<BlockEntityType<ResearchTransformationBlockEntity>> RESEARCH_TRANSFORMATION = BLOCK_ENTITIES.register("research_transformational",
            () -> new BlockEntityType<>(ResearchTransformationBlockEntity::new, Set.of(DustBlockRegistry.RESEARCH_TRANSFORMATION.get())));
    public static final Supplier<BlockEntityType<ResearchCombinationBlockEntity>> RESEARCH_COMBINATION = BLOCK_ENTITIES.register("research_combination",
            () -> new BlockEntityType<>(ResearchCombinationBlockEntity::new, Set.of(DustBlockRegistry.RESEARCH_COMBINATION.get())));
    public static final Supplier<BlockEntityType<ResearchMixingBlockEntity>> RESEARCH_MIXING = BLOCK_ENTITIES.register("research_mixing",
            () -> new BlockEntityType<>(ResearchMixingBlockEntity::new, Set.of(DustBlockRegistry.RESEARCH_MIXING.get())));

    public static void register(IEventBus eventBus)
    {
        BLOCK_ENTITIES.register(eventBus);
    }
}
