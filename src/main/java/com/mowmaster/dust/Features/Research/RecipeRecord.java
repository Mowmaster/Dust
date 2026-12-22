package com.mowmaster.dust.Features.Research;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// One way something was seen being made: the station it was made at (a crafting table, furnace, smoker, campfire...;
// empty for the 2x2 inventory grid), the ingredient grid (width columns, slots row by row, minecraft:air for an empty
// slot), and the item made. Saved on the result's entry ("Crafted from") and on each ingredient's ("Crafted into").
// elements: dust an Element Crafter recipe uses from its jars (none for anything else; RecipeCatalog fills it in).
// tags: for each slot, the item tag its ingredient takes (any planks: minecraft:planks), or minecraft:air for a slot
// that takes one item; empty for a recipe without tags (anything seen being made). The book shows a tagged slot's item
// with a "!" and the tag in its tooltip, and lists one recipe for all the ways of making it with the tag's items.
public record RecipeRecord(Optional<Identifier> station, int width, List<Identifier> slots, Identifier output, List<Cost> elements, List<Identifier> tags)
{
    public static final Identifier EMPTY = Identifier.withDefaultNamespace("air");

    // amount of an element's dust
    public record Cost(DustElement element, int amount)
    {
        public static final Codec<Cost> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                DustElements.CODEC.fieldOf("element").forGetter(Cost::element),
                Codec.INT.fieldOf("amount").forGetter(Cost::amount)
        ).apply(instance, Cost::new));
    }

    public static final Codec<RecipeRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.optionalFieldOf("station").forGetter(RecipeRecord::station),
            Codec.INT.fieldOf("width").forGetter(RecipeRecord::width),
            Identifier.CODEC.listOf().fieldOf("slots").forGetter(RecipeRecord::slots),
            Identifier.CODEC.fieldOf("output").forGetter(RecipeRecord::output),
            // optionalFieldOf with a default: research saved before this existed still loads
            Cost.CODEC.listOf().optionalFieldOf("elements", List.of()).forGetter(RecipeRecord::elements),
            Identifier.CODEC.listOf().optionalFieldOf("tags", List.of()).forGetter(RecipeRecord::tags)
    ).apply(instance, RecipeRecord::new));

    // Without element costs (what a crafting grid shows)
    public RecipeRecord(Optional<Identifier> station, int width, List<Identifier> slots, Identifier output)
    {
        this(station, width, slots, output, List.of(), List.of());
    }

    // Without tags
    public RecipeRecord(Optional<Identifier> station, int width, List<Identifier> slots, Identifier output, List<Cost> elements)
    {
        this(station, width, slots, output, elements, List.of());
    }

    // The item tag slot i takes, or null if it takes one item
    public @Nullable Identifier tagAt(int i)
    {
        if (i < 0 || i >= tags.size()) return null;
        Identifier tag = tags.get(i);
        return tag.equals(EMPTY) ? null : tag;
    }

    public boolean hasTags()
    {
        for (int i = 0; i < tags.size(); i++) if (tagAt(i) != null) return true;
        return false;
    }

    // Whether this recipe (one with tags) is another way of writing that one (seen being made with particular items):
    // same station and result, and the same ingredients, each the same item or one of the tag's items. Ingredients are
    // matched in any order (a shapeless recipe is laid out three to a row, whatever the grid held).
    public boolean covers(RecipeRecord seen)
    {
        if (!station.equals(seen.station) || !output.equals(seen.output)) return false;
        List<Integer> mine = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) if (!slots.get(i).equals(EMPTY)) mine.add(i);
        List<Identifier> theirs = seen.slots.stream().filter(slot -> !slot.equals(EMPTY)).toList();
        if (mine.size() != theirs.size()) return false;
        // Exact items first, then tags
        List<Identifier> left = new ArrayList<>();
        for (Identifier item : theirs) {
            Integer match = null;
            for (Integer slot : mine) if (slots.get(slot).equals(item)) { match = slot; break; }
            if (match != null) mine.remove(match);
            else left.add(item);
        }
        for (Identifier item : left) {
            Integer match = null;
            for (Integer slot : mine) {
                Identifier tag = tagAt(slot);
                if (tag != null && inTag(item, tag)) { match = slot; break; }
            }
            if (match == null) return false;
            mine.remove(match);
        }
        return true;
    }

    private static boolean inTag(Identifier item, Identifier tag)
    {
        return BuiltInRegistries.ITEM.getOptional(item)
                .map(found -> found.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, tag))).orElse(false);
    }

    // The same recipe (station, grid and result), whatever its costs: for not listing one twice
    public boolean sameAs(RecipeRecord other)
    {
        return station.equals(other.station) && width == other.width && slots.equals(other.slots) && output.equals(other.output);
    }

    public int rows()
    {
        return width <= 0 ? 0 : (slots.size() + width - 1) / width;
    }
}
