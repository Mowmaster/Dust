package com.mowmaster.dust.DustRegistries;

import com.mowmaster.dust.Features.DustComposition.DustComposition;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.dust.Features.Spells.api.Spell;
import com.mowmaster.dust.Features.Spells.pylons.PylonMemory;
import com.mowmaster.dust.Features.Spells.pylons.SpellTreeLink;

import net.minecraft.world.item.ItemStackTemplate;


import com.mojang.serialization.Codec;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Research.ResearchData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.UnaryOperator;

public class DustComponentDataRegistry
{
    public static final DeferredRegister<DataComponentType<?>> DUST_DATA_COMPONENT_TYPES =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, DustReferences.MODID);

    // The fusion a Fused Crystal carries (a fusion modifier's id: Features/Spells/FusedCrystalItem)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.resources.Identifier>> FUSION = register("fusion",
            builder -> builder.persistent(net.minecraft.resources.Identifier.CODEC).networkSynchronized(net.minecraft.resources.Identifier.STREAM_CODEC));

    // The block a Facade has taken the look of, in the hand (Features/Facades/FacadeItem)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.world.level.block.state.BlockState>> FACADE_LOOK = register("facade_look",
            builder -> builder.persistent(net.minecraft.world.level.block.state.BlockState.CODEC)
                    .networkSynchronized(ByteBufCodecs.idMapper(net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY)));

    // The ancient word written on a tablet or transcription (lowercase a-z)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ANCIENT_WORD = register("ancient_word",
            builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    // Decipher progress, kept on the tablet so closing the screen doesn't reset the game:
    // letters guessed so far (bit 0 = a) and mistakes made
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> DECIPHER_GUESSES = register("decipher_guesses",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> DECIPHER_MISTAKES = register("decipher_mistakes",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    // The dust left in a Large Crystal taken off a Crystal Display (Features/Crystals/LargeCrystalItem; none: full)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CRYSTAL_CHARGE = register("crystal_charge",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    // The Akashic's every-spell mode (Features/Spells/grimoire/AkashicItem): which of the spells is chosen; -1 once a
    // Spell Scroll has been put in it, and the every-spell pages are gone for good
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> AKASHIC_SPELL = register("akashic_spell",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    // An Archon's loot bag's level, the Archon's (Features/Bosses/LootBags)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LOOT_BAG_LEVEL = register("loot_bag_level",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    // A golem item's fuel (Features/Golems/GolemItem): the dust it had when it was picked up
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GOLEM_FUEL = register("golem_fuel",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    // A Work Golem item's experience (its levels: WorkGolem.LEVELS), kept when it's picked up
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GOLEM_EXPERIENCE = register("golem_experience",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    // The Work Rune a Golem Wand has picked, to link inventories to (Features/Golems/GolemWandItem)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mowmaster.dust.Features.Golems.RuneRef>> SELECTED_RUNE = register("selected_rune",
            builder -> builder.persistent(com.mowmaster.dust.Features.Golems.RuneRef.CODEC).networkSynchronized(com.mowmaster.dust.Features.Golems.RuneRef.STREAM_CODEC));

    // The fruits in a Fruit Medley (Features/Trees/FruitMedley)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mowmaster.dust.Features.Trees.FruitMedley>> FRUIT_MEDLEY = register("fruit_medley",
            builder -> builder.persistent(com.mowmaster.dust.Features.Trees.FruitMedley.CODEC).networkSynchronized(com.mowmaster.dust.Features.Trees.FruitMedley.STREAM_CODEC));

    // A Shared Research Guide's copy of its author's research, and the author's name
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResearchData>> RESEARCH_SNAPSHOT = register("research_snapshot",
            builder -> builder.persistent(ResearchData.CODEC).networkSynchronized(ResearchData.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> RESEARCH_AUTHOR = register("research_author",
            builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    // What a process product was made from (crushed stone remembers the stone): see Features/Machines/ProductSource
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemStackTemplate>> SOURCE = register("source",
            builder -> builder.persistent(ItemStackTemplate.CODEC).networkSynchronized(ItemStackTemplate.STREAM_CODEC));

    // What an alchemical compound is made of (the elements separated out together): see Features/Machines/Compounds
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DustComposition>> COMPOUND = register("compound",
            builder -> builder.persistent(DustComposition.CODEC).networkSynchronized(DustComposition.STREAM_CODEC));

    // Alchemical Dust's element (stable dust of one element, made on the Transformation Table): see
    // Features/Machines/AlchemicalDust
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DustElement>> ALCHEMICAL_ELEMENT = register("alchemical_element",
            builder -> builder.persistent(DustElements.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(DustElements.CODEC)));

    // Dust containers (Features/DustStorage/Pouches): the dust in one, the element it's labelled with, and the containers on a
    // belt
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents>> POUCH = register("pouch",
            builder -> builder.persistent(com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents.CODEC)
                    .networkSynchronized(com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DustElement>> POUCH_LABEL = register("pouch_label",
            builder -> builder.persistent(DustElements.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(DustElements.CODEC)));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.world.item.component.ItemContainerContents>> BELT = register("belt",
            builder -> builder.persistent(net.minecraft.world.item.component.ItemContainerContents.CODEC)
                    .networkSynchronized(net.minecraft.world.item.component.ItemContainerContents.STREAM_CODEC));

    // Spell gear (Features/Spells/SpellGear): the dust in it, and how much it holds (missing: SpellGear.DEFAULT_CAPACITY).
    // ignoreSwapAnimation: the held item doesn't dip as its dust goes down.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents>> GEAR_DUST = register("gear_dust",
            builder -> builder.persistent(com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents.CODEC)
                    .networkSynchronized(com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents.STREAM_CODEC).ignoreSwapAnimation());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GEAR_CAPACITY = register("gear_capacity",
            builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    // What a Dust Jar holds (element and amount), on its item: see Features/DustStorage/DustJarContents
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mowmaster.dust.Features.DustStorage.DustJarContents>> DUST_JAR = register("dust_jar",
            builder -> builder.persistent(com.mowmaster.dust.Features.DustStorage.DustJarContents.CODEC)
                    .networkSynchronized(com.mowmaster.dust.Features.DustStorage.DustJarContents.STREAM_CODEC));

    // The spell on a Spell Scroll: see Features/Spells/api/Spell
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Spell>> SPELL = register("spell",
            builder -> builder.persistent(Spell.CODEC).networkSynchronized(Spell.STREAM_CODEC));

    // Which spell tree a scroll's spell came from (casting it gives the tree experience): Features/Spells/pylons
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SpellTreeLink>> SPELL_TREE = register("spell_tree",
            builder -> builder.persistent(SpellTreeLink.CODEC).networkSynchronized(SpellTreeLink.STREAM_CODEC));
    // A locked spell (a scroll crafted with a gold ingot, or one whose Spell Pylon was broken): it no longer follows its
    // tree (Features/Spells/SpellSync). Unit: a component with no value, just there or not.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.util.Unit>> SPELL_LOCKED = register("spell_locked",
            builder -> builder.persistent(net.minecraft.util.Unit.CODEC).networkSynchronized(net.minecraft.util.Unit.STREAM_CODEC));
    // What a broken Spell Pylon keeps (its element and some experience): Features/Spells/pylons/PylonMemory
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PylonMemory>> PYLON_MEMORY = register("pylon_memory",
            builder -> builder.persistent(PylonMemory.CODEC).networkSynchronized(PylonMemory.STREAM_CODEC));

    private static <T> DeferredHolder<DataComponentType<?>, DataComponentType<T>> register(String name,
                                                                                          UnaryOperator<DataComponentType.Builder<T>> builderOperator) {
        return DUST_DATA_COMPONENT_TYPES.register(name, () -> builderOperator.apply(DataComponentType.builder()).build());
    }

    public static void register(IEventBus eventBus) {
        DUST_DATA_COMPONENT_TYPES.register(eventBus);
    }
}
