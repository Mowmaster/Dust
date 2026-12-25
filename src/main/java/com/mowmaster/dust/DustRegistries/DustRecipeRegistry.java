package com.mowmaster.dust.DustRegistries;

import com.mojang.serialization.MapCodec;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.AncientLanguage.AncientInscribeRecipe;
import com.mowmaster.dust.Features.DustComposition.DustRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class DustRecipeRegistry
{
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, DustReferences.MODID);

    // The recipe has no settings, so both codecs just produce the single instance
    public static final Supplier<RecipeSerializer<AncientInscribeRecipe>> ANCIENT_INSCRIBE = RECIPE_SERIALIZERS.register("ancient_inscribe",
            () -> new RecipeSerializer<>(MapCodec.unit(AncientInscribeRecipe.INSTANCE), StreamCodec.unit(AncientInscribeRecipe.INSTANCE)));

    // Dust recipes: ingredients by the dust in them, and a research entry the crafter needs (Features/DustComposition)
    // A Spell Scroll locked with a gold ingot, or reset on its own (Features/Spells/SpellScrollRecipe)
    public static final Supplier<RecipeSerializer<com.mowmaster.dust.Features.Spells.SpellScrollRecipe>> SPELL_SCROLL_CRAFTING = RECIPE_SERIALIZERS.register("spell_scroll_crafting",
            () -> new RecipeSerializer<>(MapCodec.unit(com.mowmaster.dust.Features.Spells.SpellScrollRecipe.INSTANCE),
                    StreamCodec.unit(com.mowmaster.dust.Features.Spells.SpellScrollRecipe.INSTANCE)));
    // A dust container labelled, or its label sheared off (Features/DustStorage/Pouches/PouchLabelRecipe)
    public static final Supplier<RecipeSerializer<com.mowmaster.dust.Features.DustStorage.Pouches.PouchLabelRecipe>> POUCH_LABEL = RECIPE_SERIALIZERS.register("pouch_label",
            () -> new RecipeSerializer<>(MapCodec.unit(com.mowmaster.dust.Features.DustStorage.Pouches.PouchLabelRecipe.INSTANCE),
                    StreamCodec.unit(com.mowmaster.dust.Features.DustStorage.Pouches.PouchLabelRecipe.INSTANCE)));
    // Spell gear made to hold more dust with a dust container (Features/Spells/SpellGearRecipe)
    public static final Supplier<RecipeSerializer<com.mowmaster.dust.Features.Spells.SpellGearRecipe>> SPELL_GEAR = RECIPE_SERIALIZERS.register("spell_gear",
            () -> new RecipeSerializer<>(MapCodec.unit(com.mowmaster.dust.Features.Spells.SpellGearRecipe.INSTANCE),
                    StreamCodec.unit(com.mowmaster.dust.Features.Spells.SpellGearRecipe.INSTANCE)));
    // A Fruit Medley: a bowl and six elemental fruits (Features/Trees/FruitMedleyRecipe)
    public static final Supplier<RecipeSerializer<com.mowmaster.dust.Features.Trees.FruitMedleyRecipe>> FRUIT_MEDLEY = RECIPE_SERIALIZERS.register("fruit_medley",
            () -> new RecipeSerializer<>(MapCodec.unit(com.mowmaster.dust.Features.Trees.FruitMedleyRecipe.INSTANCE),
                    StreamCodec.unit(com.mowmaster.dust.Features.Trees.FruitMedleyRecipe.INSTANCE)));
    public static final Supplier<RecipeSerializer<DustRecipe>> DUST_CRAFTING = RECIPE_SERIALIZERS.register("dust_crafting",
            () -> new RecipeSerializer<>(DustRecipe.MAP_CODEC, DustRecipe.STREAM_CODEC));

    // The Element Crafter's recipes (Features/Crafting): their own recipe type, so the vanilla table never uses them
    public static final Supplier<RecipeSerializer<com.mowmaster.dust.Features.Crafting.ElementCraftingRecipe>> ELEMENT_CRAFTING = RECIPE_SERIALIZERS.register("element_crafting",
            () -> new RecipeSerializer<>(com.mowmaster.dust.Features.Crafting.ElementCraftingRecipe.MAP_CODEC, com.mowmaster.dust.Features.Crafting.ElementCraftingRecipe.STREAM_CODEC));

    // The Elemental Foundry's own recipes (Features/Foundry/FoundryRecipe): several things in, several out, element dust
    public static final Supplier<RecipeSerializer<com.mowmaster.dust.Features.Foundry.FoundryRecipe>> FOUNDRY = RECIPE_SERIALIZERS.register("foundry",
            () -> new RecipeSerializer<>(com.mowmaster.dust.Features.Foundry.FoundryRecipe.MAP_CODEC, com.mowmaster.dust.Features.Foundry.FoundryRecipe.STREAM_CODEC));

    // Recipe types: what a recipe is for. RecipeType.simple names one by its id.
    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, DustReferences.MODID);
    public static final Supplier<net.minecraft.world.item.crafting.RecipeType<com.mowmaster.dust.Features.Crafting.ElementCraftingRecipe>> ELEMENT_CRAFTING_TYPE =
            RECIPE_TYPES.register("element_crafting", id -> net.minecraft.world.item.crafting.RecipeType.simple(id));
    public static final Supplier<net.minecraft.world.item.crafting.RecipeType<com.mowmaster.dust.Features.Foundry.FoundryRecipe>> FOUNDRY_TYPE =
            RECIPE_TYPES.register("foundry", id -> net.minecraft.world.item.crafting.RecipeType.simple(id));

    public static void register(IEventBus eventBus)
    {
        RECIPE_SERIALIZERS.register(eventBus);
        RECIPE_TYPES.register(eventBus);
    }
}
