package com.mowmaster.dust.Features.Foundry;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.DustRegistries.DustRecipeRegistry;
import com.mowmaster.dust.Features.Crafting.ElementCraftingRecipe.ElementCost;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import org.jspecify.annotations.Nullable;

import java.util.List;

// An Elemental Foundry recipe (type dust:foundry), for what plain smelting can't do: any number of things in and out, each
// thing out with a chance, and dust of any elements. The foundry runs one whenever everything it takes is waiting in it and
// it has the dust (it draws these elements from its tubes too). Recipes are tried before plain smelting, the ones that take
// the most elements first (then the most things in): so a recipe can have a richer twin that also takes Air, used
// while there's Air. Everything the foundry does as a furnace (any smelting recipe, breaking ores up with Fracture, the
// nuggets Air gives) needs no recipe here: FoundryWork.
//
// JSON (data/<namespace>/recipe/<name>.json):
//   {
//     "type": "dust:foundry",
//     "ingredients": [                                      (one of a thing: just the item or tag; more: with a count)
//       "minecraft:raw_iron_block",
//       { "ingredient": "#minecraft:coals", "count": 4 }
//     ],
//     "elements": [ { "element": "dust:fire", "amount": 9 } ],              (optional: the dust it uses up; the Fire a
//                                                                            plain smelt takes isn't added to it)
//     "results": [
//       { "id": "minecraft:iron_block" },
//       { "id": "minecraft:iron_nugget", "count": 9, "chance": 0.5 }        (count and chance: 1 if left out)
//     ],
//     "experience": 6.3                                                     (optional)
//   }
public class FoundryRecipe implements Recipe<FoundryRecipe.Input>
{
    // Everything waiting in a foundry
    public record Input(List<ItemStack> items) implements RecipeInput
    {
        @Override
        public ItemStack getItem(int slot)
        {
            return items.get(slot);
        }

        @Override
        public int size()
        {
            return items.size();
        }
    }

    // Something it makes, chance of the time (0-1)
    public record Result(ItemStackTemplate item, float chance)
    {
        public static final Codec<Result> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStackTemplate.MAP_CODEC.forGetter(Result::item),
                Codec.floatRange(0F, 1F).optionalFieldOf("chance", 1F).forGetter(Result::chance)
        ).apply(i, Result::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, Result> STREAM_CODEC = StreamCodec.composite(
                ItemStackTemplate.STREAM_CODEC, Result::item, ByteBufCodecs.FLOAT, Result::chance, Result::new);
    }

    // An ingredient: {"ingredient": ..., "count": 4}, or just the ingredient for one. (Either: a value that is one thing or
    // the other; Codec.either reads whichever fits)
    private static final Codec<SizedIngredient> INGREDIENT_CODEC = Codec.either(SizedIngredient.NESTED_CODEC, Ingredient.CODEC).xmap(
            read -> read.map(sized -> sized, one -> new SizedIngredient(one, 1)),
            sized -> sized.count() == 1 ? Either.right(sized.ingredient()) : Either.left(sized));

    private final List<SizedIngredient> ingredients;
    private final List<ElementCost> elements;
    private final List<Result> results;
    private final float experience;

    public FoundryRecipe(List<SizedIngredient> ingredients, List<ElementCost> elements, List<Result> results, float experience)
    {
        this.ingredients = List.copyOf(ingredients);
        this.elements = List.copyOf(elements);
        this.results = List.copyOf(results);
        this.experience = experience;
    }

    public static final MapCodec<FoundryRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            INGREDIENT_CODEC.listOf().validate(list -> list.isEmpty() ? DataResult.error(() -> "A foundry recipe needs an ingredient") : DataResult.success(list))
                    .fieldOf("ingredients").forGetter(FoundryRecipe::ingredients),
            ElementCost.CODEC.listOf().optionalFieldOf("elements", List.of()).forGetter(FoundryRecipe::elements),
            Result.CODEC.listOf().validate(list -> list.isEmpty() ? DataResult.error(() -> "A foundry recipe needs a result") : DataResult.success(list))
                    .fieldOf("results").forGetter(FoundryRecipe::results),
            Codec.FLOAT.optionalFieldOf("experience", 0F).forGetter(FoundryRecipe::experience)
    ).apply(i, FoundryRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, FoundryRecipe> STREAM_CODEC = StreamCodec.composite(
            SizedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list()), FoundryRecipe::ingredients,
            ElementCost.STREAM_CODEC.apply(ByteBufCodecs.list()), FoundryRecipe::elements,
            Result.STREAM_CODEC.apply(ByteBufCodecs.list()), FoundryRecipe::results,
            ByteBufCodecs.FLOAT, FoundryRecipe::experience,
            FoundryRecipe::new);

    public List<SizedIngredient> ingredients() { return ingredients; }
    public List<ElementCost> elements() { return elements; }
    public List<Result> results() { return results; }
    public float experience() { return experience; }

    // How many it takes from each stack waiting, or null if they aren't all there
    public int @Nullable [] take(List<ItemStack> waiting)
    {
        int[] taken = new int[waiting.size()];
        for (SizedIngredient need : ingredients) {
            int left = need.count();
            for (int slot = 0; slot < taken.length && left > 0; slot++) {
                ItemStack stack = waiting.get(slot);
                if (stack.isEmpty() || !need.ingredient().test(stack)) continue;
                int some = Math.min(left, stack.getCount() - taken[slot]);
                taken[slot] += some;
                left -= some;
            }
            if (left > 0) return null;
        }
        return taken;
    }

    // Whether it uses this for anything
    public boolean uses(ItemStack stack)
    {
        for (SizedIngredient need : ingredients) if (need.ingredient().test(stack)) return true;
        return false;
    }

    @Override
    public boolean matches(Input input, Level level)
    {
        return take(input.items()) != null;
    }

    @Override
    public ItemStack assemble(Input input)
    {
        return results.getFirst().item().create();
    }

    // ---- the rest of what a recipe has to say (it isn't in the recipe book) ----

    @Override
    public boolean showNotification() { return false; }

    @Override
    public String group() { return ""; }

    @Override
    public boolean isSpecial() { return true; }

    @Override
    public PlacementInfo placementInfo() { return PlacementInfo.NOT_PLACEABLE; }

    @Override
    public RecipeBookCategory recipeBookCategory() { return RecipeBookCategories.CRAFTING_MISC; }

    @Override
    public RecipeSerializer<FoundryRecipe> getSerializer() { return DustRecipeRegistry.FOUNDRY.get(); }

    @Override
    public RecipeType<FoundryRecipe> getType() { return DustRecipeRegistry.FOUNDRY_TYPE.get(); }
}
